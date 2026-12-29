package studio.flow;

import android.media.MediaDataSource;
import java.io.*;
import java.util.Map;
import java.util.concurrent.*;

/** MediaPlayer invokes readAt off the UI thread. The small lookahead follows the same scope. */
final class SegmentSource extends MediaDataSource {
    private final NetworkGate.Scope scope;
    private final AudioWindow window;
    private final ThreadPoolExecutor lookahead = new ThreadPoolExecutor(1, 1, 2, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(1), r -> {
            Thread t = new Thread(r, "flow-segment-ahead");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        }, new ThreadPoolExecutor.DiscardOldestPolicy());
    private long scheduled = -1;

    SegmentSource(NetworkGate.Scope scope, String url, Map<String,String> headers) throws IOException {
        this(scope, url, headers, null, null, null);
    }

    SegmentSource(NetworkGate.Scope scope, String url, Map<String,String> headers,
                  File cacheDir, String trackKey, String account) throws IOException {
        this.scope = scope;
        lookahead.allowCoreThreadTimeOut(true);
        window = new AudioWindow(start -> scope.io(() -> AudioWindow.connect(url, headers, start)),
                                 cacheDir, trackKey, account);
    }

    static long diskBytes(File cacheDir) { return SegmentCache.diskBytes(cacheDir); }
    static int clearDisk(File cacheDir) { return SegmentCache.clearDisk(cacheDir); }
    long cacheBytes() { return window.cacheBytes; }
    long networkBytes() { return window.networkBytes; }
    int retries() { return window.retries; }

    @Override public long getSize() { return window.length; }
    @Override public int readAt(long pos, byte[] data, int offset, int count) throws IOException {
        int n = scope.io(() -> window.read(pos, data, offset, count));
        // Ignore tiny header probes. A seek supersedes the queued work, never the owner scope.
        if (n > 0 && pos % AudioWindow.BLOCK + n >= AudioWindow.BLOCK / 2)
            schedule(pos - pos % AudioWindow.BLOCK);
        return n;
    }

    private synchronized void schedule(long start) {
        if (scope.cancelled || scheduled == start || window.length - start <= AudioWindow.BLOCK) return;
        scheduled = start;
        lookahead.execute(scope.wrap(() -> {
            try { window.readAhead(start); }
            catch (IOException ignored) { /* foreground demand owns retries */ }
        }));
    }

    @Override public void close() {
        scope.cancel();
        lookahead.shutdownNow();
        window.close();
    }
}
