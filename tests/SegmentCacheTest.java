package studio.flow;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** JVM-only synthetic byte fixtures. No external services, audio files or credentials. */
public final class SegmentCacheTest {
    private static final int B = AudioWindow.BLOCK;
    private static final String TAG = "\"versionA\"";
    private static final byte[] AUDIO = new byte[20 * B + 17];
    private static int checks;
    static { new Random(982).nextBytes(AUDIO); }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }

    private interface IO { void run() throws IOException; }
    private static void fails(IO job, String message) {
        try { job.run(); throw new AssertionError(message); }
        catch (IOException expected) { checks++; }
    }

    private static AudioWindow.Part part(long start, String tag) {
        return new AudioWindow.Part(new ByteArrayInputStream(AUDIO, (int)start, AUDIO.length - (int)start),
                                    AUDIO.length, AUDIO.length, "same-resource", tag, true);
    }

    private static AudioWindow open(File root, String account, String track, String tag) throws IOException {
        return new AudioWindow(start -> part(start, tag), root, track, account);
    }

    private static void read(AudioWindow w, int start, int length) throws IOException {
        byte[] buffer = new byte[length];
        int n = w.read(start, buffer, 0, buffer.length);
        check(n == length && Arrays.equals(buffer, Arrays.copyOfRange(AUDIO, start, start + length)),
              "byte mismatch at " + start);
    }

    private static void until(BooleanSupplier ready) throws InterruptedException {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!ready.getAsBoolean() && System.nanoTime() < end) Thread.sleep(5);
        check(ready.getAsBoolean(), "asynchronous writer timed out");
    }

    private static void ranges() throws IOException {
        check(AudioWindow.validate(206, 8, "bytes 8-11/12", 4, null)[1] == 12, "inclusive range");
        check(AudioWindow.validate(206, 1, "bytes 1-1/12", -1, "identity")[0] == 2, "chunked");
        for (int code : new int[]{200, 401, 403, 410, 416, 429, 503})
            fails(() -> AudioWindow.validate(code, 0, null, -1, null), "must not splice status " + code);
        fails(() -> AudioWindow.validate(206, 0, "bytes 1-2/7", 2, null), "misaligned range");
        fails(() -> AudioWindow.validate(206, 0, "bytes 0-2/7", 2, null), "bad content length");
        fails(() -> AudioWindow.validate(206, 0, "bytes 0-2/7", 3, "gzip"), "transformed stream");
        fails(() -> AudioWindow.parse("bytes 0-9223372036854775808/9999999999999999999", 0), "overflow");

        try (AudioWindow w = new AudioWindow(start -> {
            int end = Math.min(AUDIO.length, (int)start + 6137);
            return new AudioWindow.Part(new ByteArrayInputStream(AUDIO, (int)start, end - (int)start),
                end, AUDIO.length, "same-resource", TAG, true);
        })) {
            read(w, 0, B);
            read(w, AUDIO.length - 17, 17);
            check(w.read(AUDIO.length, new byte[1], 0, 1) == -1, "end of file");
            check(w.read(Long.MAX_VALUE, new byte[1], 0, 0) == 0, "zero length");
            fails(() -> w.read(1, new byte[1], Integer.MAX_VALUE, 1), "overflowing destination");
        }
    }

    private static void recovery() throws IOException {
        for (String tag : new String[]{TAG, "", "W/\"weak\""}) {
            List<Long> offsets = new ArrayList<>();
            try (AudioWindow w = new AudioWindow(start -> {
                offsets.add(start);
                if (offsets.size() != 1) return part(start, tag);
                return new AudioWindow.Part(new ByteArrayInputStream(AUDIO, 0, 12431),
                    AUDIO.length, AUDIO.length, "same-resource", tag, true);
            })) {
                read(w, 0, B);
                int resumed = tag.equals(TAG) ? 12431 : 0;
                check(offsets.equals(Arrays.asList(0L, (long)resumed)), "correct resume offset");
                check(w.retries == 1 && w.networkBytes == B + 12431 - resumed, "actual traffic count");
            }
        }

        try (AudioWindow w = new AudioWindow(start -> start == 0 ?
                new AudioWindow.Part(new ByteArrayInputStream(AUDIO, 0, 37), AUDIO.length,
                    AUDIO.length, "same-resource", TAG, true) : part(start, "\"changed\""))) {
            fails(() -> read(w, 0, 100), "changed ETag");
            check(w.retries == 1, "do not retry a changed representation");
        }
        try (AudioWindow w = new AudioWindow(start -> start == 0 ? part(0, TAG) :
                new AudioWindow.Part(new ByteArrayInputStream(AUDIO), AUDIO.length - 1,
                    AUDIO.length - 1, "same-resource", TAG, true))) {
            fails(() -> read(w, B, 1), "changed total");
            check(w.retries == 0, "size mismatch must fail fast");
        }
        AtomicInteger opens = new AtomicInteger();
        try (AudioWindow w = new AudioWindow(start -> {
            opens.incrementAndGet();
            return new AudioWindow.Part(new ByteArrayInputStream(new byte[0]), AUDIO.length, AUDIO.length);
        })) {
            fails(() -> read(w, 0, 1), "permanent EOF");
            check(opens.get() == 3 && w.retries == 2, "bounded reconnects");
        }
    }

    // A range can finish opening after the player has moved or cancelled.
    // Hold the opener, not the body, so the ordering doesn't depend on sleeps.
    private static void delayedOpen() throws Exception {
        for (String action : new String[]{"continue", "seek", "cancel"}) {
            CountDownLatch opening = new CountDownLatch(1), resume = new CountDownLatch(1);
            NetworkGate.Scope scope = new NetworkGate.Scope();
            AtomicInteger bytes = new AtomicInteger(), closes = new AtomicInteger();
            ExecutorService worker = Executors.newSingleThreadExecutor();
            try (AudioWindow w = new AudioWindow(start -> {
                if (start == 0) return new AudioWindow.Part(new ByteArrayInputStream(AUDIO, 0, B),
                        B, AUDIO.length, "same-resource", TAG, true);
                if (start != B) return part(start, TAG);
                opening.countDown();
                try {
                    if (!resume.await(5, TimeUnit.SECONDS)) throw new AssertionError("open blocked");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new InterruptedIOException();
                }
                InputStream body = new ByteArrayInputStream(AUDIO, B, AUDIO.length - B) {
                    @Override public int read(byte[] buf, int off, int n) {
                        int count = super.read(buf, off, n);
                        if (count > 0) bytes.addAndGet(count);
                        return count;
                    }
                    @Override public void close() { closes.incrementAndGet(); }
                };
                return new AudioWindow.Part(body, AUDIO.length, AUDIO.length, "same-resource", TAG, true);
            })) {
                read(w, 8 * B, 32); // foreground can seek here without waiting for I/O
                read(w, 0, B);
                Future<Boolean> ahead = worker.submit(() -> {
                    try { return scope.io(() -> { w.readAhead(0); return true; }); }
                    catch (IOException stopped) { return false; }
                });
                try {
                    check(opening.await(5, TimeUnit.SECONDS), "prefetch opening");
                    if (action.equals("seek")) read(w, 8 * B, 32);
                    if (action.equals("cancel")) scope.cancel();
                } finally { resume.countDown(); }
                boolean completed = ahead.get(5, TimeUnit.SECONDS);
                System.out.println("Delayed range " + action + ": body=" + bytes + " retries=" + w.retries);
                check(w.retries == 0, "speculation must never retry");
                if (action.equals("continue")) {
                    check(completed && bytes.get() == 2 * B, "normal lookahead retained");
                    read(w, B, 32);
                    check(bytes.get() == 2 * B, "foreground reuses prefetch");
                } else {
                    check(bytes.get() == 0 && closes.get() == 1, "obsolete body read after " + action);
                    read(w, 9 * B, 32);
                    check(w.networkBytes == 3L * B, "new demand only");
                }
            } finally { resume.countDown(); worker.shutdownNow(); }
        }
    }

    private static void disk(File root) throws Exception {
        String account = "first-user", track = "track-A";
        try (AudioWindow cold = open(root, account, track, TAG)) {
            read(cold, 0, B);
            read(cold, B * 4, 113);
            check(cold.cacheBytes == 0 && cold.networkBytes == B * 2, "cold two ranges");
        }
        until(() -> SegmentCache.diskBytes(root) == (B + 4L) * 2);
        File dir = new File(root, "stream-segments-v1");
        for (File f : Objects.requireNonNull(dir.listFiles()))
            check(f.getName().matches("[0-9a-f]{64}_[0-9a-f]+\\.seg"), "anonymous range filename");
        try (AudioWindow hot = open(root, account, track, TAG)) {
            read(hot, 0, B); read(hot, B * 4, 113); read(hot, 0, 3);
            check(hot.cacheBytes == B * 2 && hot.networkBytes == 0, "warm sparse reuse");
            read(hot, B * 5, 310);
            check(hot.networkBytes == B, "one missing block only");
        }
        fails(() -> new AudioWindow(start -> { throw new IOException("expired"); }, root, track, account),
              "never serve without fresh validation");
        for (String[] params : new String[][]{{"other", track, TAG}, {account, "track-B", TAG},
                {account, track, "\"versionB\""}, {account, track, ""}, {account, track, "W/" + TAG}}) {
            try (AudioWindow other = open(root, params[0], params[1], params[2])) {
                read(other, 0, 12);
                check(other.cacheBytes == 0, "namespace isolation");
            }
        }
        AudioWindow.Part noStore = new AudioWindow.Part(new ByteArrayInputStream(AUDIO), AUDIO.length,
            AUDIO.length, "same-resource", TAG, false);
        check(SegmentCache.open(root, account, track, noStore) == null, "no-store honored");
        File offline = new File(root, "cached_audio");
        check(offline.mkdir(), "fixture directory");
        File saved = new File(offline, "saved.mp3");
        Files.write(saved.toPath(), new byte[]{1, 2, 3});
        try (AudioWindow active = open(root, account, track, TAG)) {
            check(SegmentCache.clearDisk(root) >= 2, "cleared only stream files");
            read(active, B * 3, 90);
            check(active.cacheBytes == 0 && SegmentCache.diskBytes(root) == 0, "active generation invalidated");
        }
        check(Arrays.equals(Files.readAllBytes(saved.toPath()), new byte[]{1, 2, 3}), "saved audio preserved");
    }

    private static void storage(File root) throws Exception {
        String id = SegmentCache.digest("fixture");
        File dir = new File(root, "budget");
        SegmentCache.Budget budget = new SegmentCache.Budget(dir, 3L * (B + 4));
        SegmentCache cache = new SegmentCache(budget, id, Runnable::run);
        byte[] data = Arrays.copyOf(AUDIO, B);
        for (int i = 0; i < 9; i++) {
            cache.put((long)i * B, data);
            check(budget.size() <= budget.limit, "strict byte cap");
            check(Arrays.equals(cache.get((long)i * B, B), data), "newest block kept");
        }
        File last = new File(dir, id + "_" + Long.toHexString(8L * B) + ".seg");
        try (RandomAccessFile f = new RandomAccessFile(last, "rw")) {
            f.seek(123); f.write(data[119] ^ 1);
        }
        check(cache.get(8L * B, B) == null, "CRC mismatch ignored");
        cache.put(8L * B, data);
        check(Arrays.equals(cache.get(8L * B, B), data), "corrupt block replaced");
        try (RandomAccessFile f = new RandomAccessFile(last, "rw")) { f.setLength(22); }
        check(cache.get(8L * B, B) == null, "truncated write ignored");
        cache.put(8L * B, data);
        check(last.setLastModified(1) && cache.get(8L * B, B) == null, "expired ranges ignored");
        ArrayList<Runnable> pending = new ArrayList<>();
        SegmentCache queued = new SegmentCache(budget, id, pending::add);
        queued.put(0, data);
        budget.clear();
        pending.get(0).run();
        check(budget.size() == 0, "queued write cannot undo clear");
        File blocked = new File(root, "not-a-directory");
        check(blocked.createNewFile(), "unavailable storage fixture");
        SegmentCache unavailable = new SegmentCache(new SegmentCache.Budget(blocked, B * 2), id, Runnable::run);
        unavailable.put(0, data);
        check(unavailable.get(0, B) == null, "unavailable disk gracefully skipped");
    }

    private static void pressure() throws Exception {
        for (int i = 0; i < 30; i++) {
            NetworkGate.Scope scope = new NetworkGate.Scope();
            try (AudioWindow w = new AudioWindow(start -> part(start, TAG))) {
                read(w, 0, 1);
                w.readAhead(0);
                check(w.networkBytes == B * 3L, "bounded prefetch");
                read(w, B, 100);
                check(w.networkBytes == B * 3L, "prefetched memory hit");
                read(w, B * 20, 17);
                w.readAhead(0);
                check(w.networkBytes == B * 3L + 17, "stale lookahead dropped");
                scope.cancel();
                fails(() -> scope.io(() -> w.read(0, new byte[1], 0, 1)), "cancel before memory hit");
            }
        }
        try (AudioWindow w = new AudioWindow(start -> part(start, TAG))) {
            Random random = new Random(983);
            for (int i = 0; i < 300; i++) {
                int pos = random.nextInt(AUDIO.length);
                read(w, pos, Math.min(123, Math.min(B - pos % B, AUDIO.length - pos)));
            }
        }
        NetworkGate.Scope scoped = new NetworkGate.Scope();
        try (AudioWindow w = new AudioWindow(start -> part(start, TAG))) {
            NetworkGate.offline(true);
            fails(() -> read(w, 0, 1), "offline blocks existing streams");
            NetworkGate.offline(false);
            fails(() -> scoped.io(() -> w.read(0, new byte[1], 0, 1)), "old connection stays cancelled");
        } finally { NetworkGate.offline(false); }
    }

    private static void verifyBytes(AudioWindow w, int pos) throws IOException {
        byte[] buffer = new byte[32];
        if (w.read(pos, buffer, 0, 32) != 32 ||
                !Arrays.equals(buffer, Arrays.copyOfRange(AUDIO, pos, pos + 32)))
            throw new AssertionError("concurrent mismatch at " + pos);
    }

    // Pin a speculative body read. The foreground should be able to use a verified
    // disk block, just as it can already use an in-memory block during the stall.
    private static void diskDuringPrefetch(File root) throws Exception {
        final int target = 8 * B;
        try (AudioWindow seed = open(root, "reader", "seek", TAG)) {
            read(seed, target, 32);
        }
        until(() -> SegmentCache.diskBytes(root) == B + 4L);
        CountDownLatch entered = new CountDownLatch(1), resume = new CountDownLatch(1);
        AtomicInteger opens = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(5);
        try (AudioWindow w = new AudioWindow(start -> {
            opens.incrementAndGet();
            return new AudioWindow.Part(new ByteArrayInputStream(AUDIO, (int)start, AUDIO.length - (int)start) {
                @Override public int read(byte[] dest, int offset, int length) {
                    if (pos == B) {
                        entered.countDown();
                        try {
                            if (!resume.await(8, TimeUnit.SECONDS)) throw new AssertionError("stalled worker");
                        } catch (InterruptedException e) { throw new AssertionError(e); }
                    }
                    return super.read(dest, offset, length);
                }
            }, AUDIO.length, AUDIO.length, "same-resource", TAG, true);
        }, root, "seek", "reader")) {
            read(w, 0, B);
            Future<?> ahead = pool.submit(() -> { w.readAhead(0); return null; });
            try {
                check(entered.await(3, TimeUnit.SECONDS), "prefetch body started");
                NetworkGate.Scope cancelled = new NetworkGate.Scope();
                cancelled.cancel();
                fails(() -> cancelled.io(() -> w.read(target, new byte[32], 0, 32)), "cancelled disk hit");
                List<Future<?>> hits = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    int pos = target + i * 100;
                    hits.add(pool.submit(() -> { verifyBytes(w, pos); return null; }));
                }
                for (Future<?> hit : hits) hit.get(3, TimeUnit.SECONDS);
                check(!ahead.isDone() && w.networkBytes == B, "hit before body release");
                check(w.cacheBytes == B && opens.get() == 1, "one disk promotion, no extra connection");
            } finally { resume.countDown(); }
            ahead.get(3, TimeUnit.SECONDS);
            read(w, target, 32);
            check(w.cacheBytes == B && w.networkBytes == 2L * B && w.retries == 0, "stable accounting after seek");
            read(w, 9 * B, 32);
            check(opens.get() == 2 && w.networkBytes == 3L * B, "next miss resumes at requested offset");
            System.out.println("PASS four disk readers before prefetch release, one verified block");
        } finally { resume.countDown(); pool.shutdownNow(); SegmentCache.clearDisk(root); }
    }

    private static void concurrentReads() throws Exception {
        int readers = 5;
        ExecutorService pool = Executors.newFixedThreadPool(readers);
        CountDownLatch started = new CountDownLatch(1), ready = new CountDownLatch(1);
        // A partial network read on the prefetch worker must not monopolise cached reads.
        try (AudioWindow w = new AudioWindow(start -> new AudioWindow.Part(
                new ByteArrayInputStream(AUDIO, (int)start, 16 * B - (int)start) {
                    public int read(byte[] data, int offset, int length) {
                        if (pos == B) {
                            started.countDown();
                            try {
                                if (!ready.await(5, TimeUnit.SECONDS)) throw new AssertionError("prefetch stalled");
                            } catch (InterruptedException e) { throw new AssertionError(e); }
                        }
                        return super.read(data, offset, length);
                    }
                }, 16 * B, 16 * B))) {
            verifyBytes(w, 0);
            Future<?> ahead = pool.submit(() -> { w.readAhead(0); return null; });
            check(started.await(5, TimeUnit.SECONDS), "prefetch entered read");
            try {
                pool.submit(() -> { verifyBytes(w, 123); return null; }).get(3, TimeUnit.SECONDS);
            } finally { ready.countDown(); }
            ahead.get();
            Future<?>[] tasks = new Future<?>[readers];
            for (int i = 0; i < readers; i++) {
                final int seed = i;
                tasks[i] = pool.submit(() -> {
                    Random random = new Random(seed);
                    for (int j = 0; j < 1000; j++) {
                        int start = B * random.nextInt(16);
                        verifyBytes(w, start + random.nextInt(B - 32));
                        if (j % 25 == 0) w.readAhead(start);
                    }
                    return null;
                });
            }
            for (Future<?> task : tasks) task.get(8, TimeUnit.SECONDS);
            check(w.networkBytes == 16L * B, "concurrent access reads each resident block once");
        } finally { pool.shutdownNow(); }
    }

    private static void remove(File dir) throws IOException {
        File[] children = dir.listFiles();
        if (children != null) for (File f : children) remove(f);
        Files.deleteIfExists(dir.toPath());
    }

    public static void main(String[] args) throws Exception {
        File root = Files.createTempDirectory("flow-segment-test-").toFile();
        try {
            ranges(); recovery(); delayedOpen(); disk(root); storage(root); pressure(); diskDuringPrefetch(root); concurrentReads();
            System.out.println("SegmentCacheTest: " + checks + " checks passed (synthetic byte streams)");
        } finally { remove(root); }
    }
}
