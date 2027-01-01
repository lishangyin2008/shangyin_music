package studio.flow.probe;

import android.app.Activity;
import android.app.Instrumentation;
import android.media.MediaDataSource;
import android.os.Bundle;
import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Disposable preview process only. Use the installed decoder source and its real scheduler. */
public final class CachedSeekProbe extends Instrumentation {
    private static final int BLOCK = 65536, TARGET = 8 * BLOCK;
    private static final String HOST = "cached-seek.invalid";
    private final byte[] bytes = new byte[12 * BLOCK];
    private final AtomicInteger opens = new AtomicInteger();
    private CountDownLatch entered, release;
    private String scenario;

    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }

    // No sockets. Block the first speculative body, after range and policy validation.
    private final class Range extends HttpURLConnection {
        int start;
        Range(URL url) { super(url); }
        @Override public void connect() {}
        @Override public void disconnect() {}
        @Override public boolean usingProxy() { return false; }
        @Override public int getResponseCode() {
            String range = getRequestProperty("Range");
            start = Integer.parseInt(range.substring(6, range.length() - 1));
            opens.incrementAndGet();
            return 206;
        }
        @Override public long getContentLengthLong() { return BLOCK; }
        @Override public String getHeaderField(String name) {
            if ("Content-Range".equalsIgnoreCase(name))
                return "bytes " + start + "-" + (start + BLOCK - 1) + "/" + bytes.length;
            if ("ETag".equalsIgnoreCase(name)) return "\"test-v1\"";
            if ("Cache-Control".equalsIgnoreCase(name) && start == BLOCK && scenario.equals("no-store"))
                return "no-store";
            return null;
        }
        @Override public InputStream getInputStream() {
            return new ByteArrayInputStream(bytes, start, BLOCK) {
                @Override public int read(byte[] out, int off, int length) {
                    if (start == BLOCK) {
                        entered.countDown();
                        try {
                            if (!release.await(10, TimeUnit.SECONDS)) throw new AssertionError("worker timeout");
                        } catch (InterruptedException e) { throw new AssertionError(e); }
                    }
                    return super.read(out, off, length);
                }
            };
        }
    }

    private MediaDataSource source(File dir, String account) throws Exception {
        Class<?> scope = Class.forName("studio.flow.NetworkGate$Scope");
        Constructor<?> ticket = scope.getDeclaredConstructor();
        ticket.setAccessible(true);
        Constructor<?> create = Class.forName("studio.flow.SegmentSource").getDeclaredConstructor(
            scope, String.class, Map.class, File.class, String.class, String.class);
        create.setAccessible(true);
        Map<String,String> headers = new HashMap<>();
        headers.put("User-Agent", "fixture");
        headers.put("Referer", "fixture");
        return (MediaDataSource)create.newInstance(ticket.newInstance(), "https://" + HOST + "/test",
                                                 headers, dir, "synthetic", account);
    }

    private static long metric(MediaDataSource source, String name) throws Exception {
        Method method = source.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        return ((Number)method.invoke(source)).longValue();
    }

    private void read(MediaDataSource source, int at, int count) throws IOException {
        byte[] actual = new byte[count];
        if (source.readAt(at, actual, 0, count) != count ||
                !Arrays.equals(actual, Arrays.copyOfRange(bytes, at, at + count)))
            throw new AssertionError("byte mismatch at " + at);
    }

    private void exercise(File root, String mode) throws Exception {
        scenario = mode;
        File dir = new File(root, mode);
        try (MediaDataSource seed = source(dir, "first")) { read(seed, TARGET, 32); }
        File segments = new File(dir, "stream-segments-v1");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        File[] files;
        do {
            files = segments.listFiles((parent, name) -> name.endsWith(".seg"));
            if (files != null && files.length == 1) break;
            if (System.nanoTime() > deadline) throw new AssertionError("seed not committed");
            Thread.sleep(5);
        } while (true);
        if (mode.equals("corrupt")) {
            try (RandomAccessFile data = new RandomAccessFile(files[0], "rw")) {
                int crc = data.readInt();
                data.seek(0);
                data.writeInt(~crc);
            }
        }
        entered = new CountDownLatch(1);
        release = new CountDownLatch(1);
        opens.set(0);
        boolean hit = mode.equals("hit");
        ExecutorService decoder = Executors.newSingleThreadExecutor();
        try (MediaDataSource source = source(dir, mode.equals("other-account") ? "second" : "first")) {
            Future<?> seek;
            try {
                read(source, 0, BLOCK); // schedules the real two-block lookahead
                if (!entered.await(5, TimeUnit.SECONDS)) throw new AssertionError("no read-ahead");
                CountDownLatch started = new CountDownLatch(1);
                seek = decoder.submit(() -> {
                    started.countDown();
                    read(source, TARGET, 32);
                    return null;
                });
                if (!started.await(3, TimeUnit.SECONDS)) throw new AssertionError("decoder not started");
                if (hit) {
                    seek.get(4, TimeUnit.SECONDS);
                    if (opens.get() != 2 || metric(source, "networkBytes") != BLOCK)
                        throw new AssertionError("hit opened another connection");
                } else {
                    try {
                        seek.get(150, TimeUnit.MILLISECONDS);
                        throw new AssertionError("invalid disk hit: " + mode);
                    } catch (TimeoutException waitingForBody) { /* serialized miss */ }
                }
            } finally { release.countDown(); }
            seek.get(5, TimeUnit.SECONDS);
            read(source, TARGET + 32, 32);
            // A subsequent uncached read must still work and join the previous network owner.
            read(source, TARGET + BLOCK, 32);
            if (metric(source, "cacheBytes") != (hit ? BLOCK : 0) || metric(source, "retries") != 0 ||
                    opens.get() != (hit ? 3 : 4) || metric(source, "networkBytes") != (hit ? 3L : 4L) * BLOCK) throw new AssertionError("unexpected traffic: " + mode);
        } finally { decoder.shutdownNow(); }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            if (!"studio.flow.music.preview01811".equals(getTargetContext().getPackageName()))
                throw new AssertionError("preview only");
            new Random(173).nextBytes(bytes);
            // This one-shot factory lives only until this instrumentation process exits.
            URL.setURLStreamHandlerFactory(protocol -> !"https".equals(protocol) ? null : new URLStreamHandler() {
                @Override protected URLConnection openConnection(URL url) throws IOException {
                    if (!HOST.equals(url.getHost())) throw new IOException("fixture only");
                    return new Range(url);
                }
            });
            File root = Files.createTempDirectory(getTargetContext().getCacheDir().toPath(), "seek-").toFile();
            for (String mode : new String[]{"hit", "other-account", "no-store", "corrupt"}) exercise(root, mode);
            result.putString("seek", "readAt disk hit before stalled body, account/no-store/CRC misses, zero retries");
            result.putString("probe", "FLOW_PROBE_PASS");
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("failure", scenario + " " + android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
