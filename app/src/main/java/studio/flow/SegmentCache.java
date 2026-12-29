package studio.flow;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import java.util.zip.CRC32;

/**
 * Disposable, private cache for verified ranges only. A fresh, authorised
 * response is required to open a namespace. Never looks in cached_audio.
 */
final class SegmentCache {
    private static final long CAP = 96L << 20, RESERVE = 32L << 20;
    private static final long TTL = 24L * 3600_000;
    private static final Pattern OWN = Pattern.compile("[0-9a-f]{64}_[0-9a-f]{1,16}\\.(seg|tmp)");
    private static final Executor WRITER = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(12), r -> {
            Thread t = new Thread(r, "flow-segment-write");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        }, new ThreadPoolExecutor.DiscardPolicy());

    // Playback and the standby player share a single per-app budget.
    private static Budget current;
    private static synchronized Budget budget(File root) {
        File dir = new File(root, "stream-segments-v1");
        if (current == null || !dir.equals(current.dir)) current = new Budget(dir, CAP);
        return current;
    }

    static String digest(String... fields) {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            for (String field : fields) {
                byte[] value = field.getBytes(StandardCharsets.UTF_8);
                int n = value.length;
                for (int i = 24; i >= 0; i -= 8) sha.update((byte)(n >>> i));
                sha.update(value);
            }
            StringBuilder hex = new StringBuilder(64);
            for (byte b : sha.digest()) hex.append(Character.forDigit((b & 255) >>> 4, 16))
                                             .append(Character.forDigit(b & 15, 16));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    static SegmentCache open(File root, String account, String track, AudioWindow.Part first) {
        if (root == null || track == null || track.isEmpty() || account == null || !first.storable) return null;
        // Store no URL, account, track ID, or validator as plaintext metadata.
        String id = digest(account, track, first.resource, first.etag, Long.toString(first.total));
        return new SegmentCache(budget(root), id, WRITER);
    }

    private final Budget space;
    private final long epoch;
    private final String prefix;
    private final Executor writer;
    SegmentCache(Budget space, String id, Executor writer) {
        this.space = space;
        this.epoch = space.epoch;
        this.prefix = id + "_";
        this.writer = writer;
    }

    private File file(long start, String ext) {
        return new File(space.dir, prefix + Long.toHexString(start) + ext);
    }

    byte[] get(long start, int count) {
        if (epoch != space.epoch) return null;
        File f = file(start, ".seg");
        try {
            long age = System.currentTimeMillis() - f.lastModified();
            if (age < 0 || age >= TTL || f.length() != count + 4L) return null;
            byte[] data = new byte[count];
            try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f)))) {
                int hash = in.readInt();
                in.readFully(data);
                CRC32 check = new CRC32();
                check.update(data);
                if ((int)check.getValue() != hash || epoch != space.epoch) return null;
            }
            if (age > 3600_000L) f.setLastModified(System.currentTimeMillis());
            return data;
        } catch (IOException | SecurityException unavailable) { return null; }
    }

    // Arrays are immutable once a block has been filled. Drop speculative writes
    // under pressure; decoder reads must never wait behind a full disk queue.
    void put(long start, byte[] data) {
        if (epoch == space.epoch) writer.execute(() ->
            space.write(epoch, file(start, ".tmp"), file(start, ".seg"), data));
    }

    static long diskBytes(File root) { return budget(root).size(); }
    static int clearDisk(File root) { return budget(root).clear(); }

    static final class Budget {
        final File dir;
        final long limit;
        volatile long epoch;
        private long bytes = -1;
        Budget(File dir, long limit) { this.dir = dir; this.limit = limit; }

        private File[] list() {
            return dir.listFiles(f -> f.isFile() && OWN.matcher(f.getName()).matches());
        }

        synchronized int clear() {
            ++epoch; // old windows and pending writes cannot repopulate a cleared cache
            int count = 0;
            bytes = -1;
            File[] files = list();
            if (files != null) for (File f : files) if (f.delete()) ++count;
            return count;
        }

        synchronized long size() {
            long total = 0;
            File[] files = list();
            if (files != null) for (File f : files) total += f.length();
            return total;
        }

        private boolean trim(long incoming) {
            File[] files = list();
            if (files == null) return false;
            long now = System.currentTimeMillis();
            bytes = 0;
            Map<File, Long> modified = new HashMap<>();
            for (File f : files) {
                long touched = f.lastModified();
                if ((f.getName().endsWith(".tmp") || now - touched >= TTL) && f.delete()) continue;
                bytes += f.length();
                modified.put(f, touched);
            }
            if (bytes + incoming > limit) {
                ArrayList<File> retained = new ArrayList<>(modified.keySet());
                retained.sort(Comparator.comparingLong(modified::get));
                for (File f : retained) {
                    if (bytes <= Math.min(limit - incoming, limit * 4 / 5)) break;
                    long n = f.length();
                    if (f.delete()) bytes -= n;
                }
            }
            return bytes + incoming <= limit;
        }

        synchronized void write(long ticket, File temp, File target, byte[] data) {
            if (epoch != ticket) return;
            try {
                long n = data.length + 4L;
                if (n > limit || (!dir.isDirectory() && !dir.mkdirs())) return;
                if ((bytes < 0 || bytes + n > limit) && !trim(n)) return;
                if (dir.getUsableSpace() < RESERVE + n) return;
                CRC32 check = new CRC32();
                check.update(data);
                try (DataOutputStream out = new DataOutputStream(new FileOutputStream(temp))) {
                    out.writeInt((int)check.getValue());
                    out.write(data);
                }
                long old = target.length();
                if (temp.renameTo(target)) bytes += n - old;
            } catch (IOException | SecurityException ignored) {
                // A cache write is always optional, including on a full disk.
                bytes = -1;
            } finally {
                if (temp.exists() && !temp.delete()) bytes = -1;
            }
        }
    }
}
