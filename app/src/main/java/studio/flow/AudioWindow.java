package studio.flow;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/** A seekable byte window. One live connection, a 1 MiB LRU and optional disposable ranges. */
final class AudioWindow implements Closeable {
    static final int BLOCK = 65536;
    private static final Pattern RANGE = Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern STRONG = Pattern.compile("\"[!#-~]{1,512}\"");
    interface Opener { Part open(long start) throws IOException; }
    static final class Part implements Closeable {
        final InputStream stream;
        final long end, total;
        final String etag, resource;
        final boolean strong, storable;
        Part(InputStream stream, long end, long total) { this(stream, end, total, "", "", false); }
        Part(InputStream stream, long end, long total, String resource, String tag, boolean allowDisk) {
            this.stream = stream;
            this.end = end;
            this.total = total;
            this.resource = resource;
            etag = tag == null ? "" : tag;
            strong = STRONG.matcher(etag).matches();
            storable = allowDisk && strong && !resource.isEmpty();
        }
        public void close() throws IOException { stream.close(); }
    }

    // No retries for revoked URLs, malformed ranges, unsupported CDNs or changed representations.
    private static final class Rejected extends IOException {
        Rejected(String message) { super(message); }
    }

    static long[] parse(String value, long start) throws IOException {
        Matcher m = RANGE.matcher(value == null ? "" : value.trim());
        try {
            if (m.matches() && Long.parseLong(m.group(1)) == start) {
                long end = Long.parseLong(m.group(2)), total = Long.parseLong(m.group(3));
                if (start >= 0 && end >= start && end < total) return new long[]{end + 1, total};
            }
        } catch (NumberFormatException ignored) {}
        throw new Rejected("分段范围无效");
    }

    static long[] validate(int code, long start, String range, long contentLength, String encoding) throws IOException {
        if (code == 408 || code == 500 || code == 502 || code == 503 || code == 504)
            throw new IOException("音频服务器暂时不可用");
        if (code == 401 || code == 403 || code == 410) throw new Rejected("音频地址已过期");
        if (code != 206) throw new Rejected("服务器不支持分段");
        long[] values = parse(range, start);
        if (contentLength >= 0 && contentLength != values[0] - start)
            throw new Rejected("分段长度无效");
        if (encoding != null && !"identity".equalsIgnoreCase(encoding.trim()))
            throw new Rejected("音频编码不支持分段");
        return values;
    }

    static Part connect(String address, Map<String,String> headers, long start) throws IOException {
        URL url = new URL(address);
        long started = System.nanoTime();
        for (int i = 0; i < 5; i++) {
            NetworkGate.check();
            if (!"https".equalsIgnoreCase(url.getProtocol()) || url.getUserInfo() != null)
                throw new Rejected("无效音频地址");
            final HttpURLConnection c = (HttpURLConnection)url.openConnection();
            NetworkGate.register(c);
            boolean keep = false;
            try {
                int left = 5500 - (int)((System.nanoTime() - started) / 1_000_000L);
                if (left <= 0) throw new Rejected("音频重定向超时");
                c.setConnectTimeout(Math.min(2600, left));
                c.setReadTimeout(Math.min(2900, left));
                c.setInstanceFollowRedirects(false);
                c.setUseCaches(false);
                c.setRequestProperty("User-Agent", headers.get("User-Agent"));
                c.setRequestProperty("Referer", headers.get("Referer"));
                c.setRequestProperty("Accept-Encoding", "identity");
                c.setRequestProperty("Range", "bytes=" + start + "-");
                int code = c.getResponseCode();
                if (code >= 300 && code < 400 && c.getHeaderField("Location") != null) {
                    url = new URL(url, c.getHeaderField("Location"));
                    continue;
                }
                long[] range = validate(code, start, c.getHeaderField("Content-Range"),
                    c.getContentLengthLong(), c.getContentEncoding());
                String control = c.getHeaderField("Cache-Control");
                boolean allow = control == null || !control.toLowerCase(Locale.ROOT).contains("no-store");
                String resource = SegmentCache.digest(url.getAuthority(), url.getPath());
                String tag = c.getHeaderField("ETag");
                InputStream input = new FilterInputStream(c.getInputStream()) {
                    @Override public void close() throws IOException {
                        try { super.close(); } finally { NetworkGate.release(c); }
                    }
                };
                keep = true;
                return new Part(input, range[0], range[1], resource, tag, allow);
            } finally { if (!keep) NetworkGate.release(c); }
        }
        throw new Rejected("音频重定向过多");
    }

    private final Opener source;
    private final Object io = new Object();
    private final LinkedHashMap<Long,byte[]> blocks = new LinkedHashMap<Long,byte[]>(16, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<Long,byte[]> e) { return size() > 16; }
    };
    private final String etag, resource;
    private final boolean strong;
    private volatile SegmentCache disk;
    // Published only while a validated, cacheable speculative body owns io.
    private volatile long aheadRead = -1;
    private Part part;
    private long cursor;
    private volatile boolean closed;
    private volatile long demand = -1;
    volatile long cacheBytes, networkBytes;
    volatile int retries;
    final long length;
    AudioWindow(Opener source) throws IOException { this(source, null, null, null); }
    AudioWindow(Opener source, File root, String track, String account) throws IOException {
        this.source = source;
        part = source.open(0);
        length = part.total;
        etag = part.etag;
        resource = part.resource;
        strong = part.strong;
        if (length < 1 || part.end < 1 || part.end > length) {
            drop();
            throw new Rejected("音频长度无效");
        }
        disk = SegmentCache.open(root, account, track, part);
    }

    private void drop() {
        Part old = part;
        part = null;
        if (old != null) try { old.close(); } catch (IOException ignored) {}
    }

    private void check() throws IOException {
        if (closed) throw new IOException("音频已关闭");
        NetworkGate.check();
    }

    private boolean seek(long start) throws IOException {
        if (part != null && cursor == start && start < part.end) return false;
        drop();
        check();
        cursor = start;
        part = source.open(cursor);
        if (part.total != length || part.end <= cursor || part.end > length ||
                !etag.equals(part.etag) || !resource.equals(part.resource)) {
            drop();
            throw new Rejected("音频版本变化");
        }
        if (!part.storable) disk = null;
        return true;
    }

    private void checkRead(long offset, boolean ahead, long began) throws IOException {
        // Socket timeouts reset on every read. Bound a drip-feed response too.
        if (System.nanoTime() - began > (ahead ? 2_500_000_000L : 6_000_000_000L))
            throw new Rejected("音频读取超时");
        if (ahead && (demand < offset - 2L * BLOCK || demand > offset))
            throw new InterruptedIOException("预读已过期");
    }

    private int readBody(long offset, byte[] data, int done, boolean ahead) throws IOException {
        int count = (int)Math.min(data.length - done, part.end - cursor);
        if (!ahead || disk == null) return part.stream.read(data, done, count);
        aheadRead = offset;
        try { return part.stream.read(data, done, count); }
        finally { aheadRead = -1; }
    }

    private void fill(long offset, byte[] data, boolean ahead) throws IOException {
        long began = System.nanoTime();
        int done = 0, attempts = 0;
        while (done < data.length) {
            check();
            try {
                checkRead(offset, ahead, began);
                if (seek(offset + done)) {
                    // Opening a new range may block across a seek, cancellation or deadline.
                    check();
                    checkRead(offset, ahead, began);
                }
                int n = readBody(offset, data, done, ahead);
                if (n <= 0) throw new EOFException("音频未完整返回");
                networkBytes += n;
                cursor += n;
                done += n;
            } catch (IOException e) {
                drop();
                check();
                if (ahead || e instanceof Rejected || e instanceof javax.net.ssl.SSLException ||
                    attempts >= 2 || System.nanoTime() - began > 4_000_000_000L) throw e;
                // An unvalidated partial block must be discarded, never spliced.
                if (!strong) done = 0;
                retries++;
                try { Thread.sleep(++attempts * 80L); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException("音频重试已取消");
                }
            }
        }
    }

    private byte[] cached(long start) {
        synchronized (blocks) { return blocks.get(start); }
    }

    // Never touch the shared connection from this path. A miss, a changed
    // response policy or a finished read falls back to the serialized path.
    private byte[] diskDuringRead(long start, int size) throws IOException {
        long active = aheadRead;
        if (active < 0 || active == start) return null;
        SegmentCache cache = disk;
        if (cache == null) return null;
        byte[] hit = cache.get(start, size);
        if (hit == null) return null;
        synchronized (blocks) {
            check();
            byte[] resident = blocks.get(start);
            if (resident != null) return resident;
            if (aheadRead != active || disk != cache) return null;
            blocks.put(start, hit);
            cacheBytes += size;
            return hit;
        }
    }

    private byte[] block(long start, long expectedDemand) throws IOException {
        byte[] data = cached(start);
        if (data != null) return data; // decoder can hit memory while read-ahead is in flight
        int size = (int)Math.min(BLOCK, length - start);
        if (expectedDemand < 0) {
            data = diskDuringRead(start, size);
            if (data != null) return data;
        }
        synchronized (io) {
            check();
            if (expectedDemand >= 0 && demand != expectedDemand) return null;
            data = cached(start);
            if (data != null) return data;
            if (disk != null) data = disk.get(start, size);
            if (data != null) {
                synchronized (blocks) { cacheBytes += size; }
                // The opening response authorised the hit. Stop its body now.
                drop();
            } else {
                data = new byte[size];
                fill(start, data, expectedDemand >= 0);
                check();
                if (disk != null) disk.put(start, data);
            }
            check();
            synchronized (blocks) { blocks.put(start, data); }
            return data;
        }
    }

    int read(long position, byte[] dest, int offset, int size) throws IOException {
        check();
        if (position < 0 || offset < 0 || size < 0 || size > dest.length - offset)
            throw new IOException("读取位置无效");
        if (size == 0) return 0;
        if (position >= length) return -1;
        long start = position - position % BLOCK;
        demand = start;
        byte[] data = block(start, -1);
        int inside = (int)(position - start), n = Math.min(size, data.length - inside);
        check();
        System.arraycopy(data, inside, dest, offset, n);
        return n;
    }

    void readAhead(long start) throws IOException {
        for (int i = 1; i <= 2 && demand == start && length - start > (long)i * BLOCK; i++)
            if (block(start + (long)i * BLOCK, start) == null) break;
    }

    public void close() {
        closed = true;
        synchronized (io) {
            synchronized (blocks) { blocks.clear(); }
            drop();
        }
    }
}
