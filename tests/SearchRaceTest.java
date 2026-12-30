package studio.flow;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.*;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.UnifiedSearch;

/** Exercise actual fan-out, cancellation and partial results without contacting either provider. */
public final class SearchRaceTest implements SearchController.Host {
    private final Studio ui = new Studio(new Library());
    private final ExecutorService workers = Executors.newSingleThreadExecutor();
    private final SearchController controller = new SearchController(this);
    private final BlockingQueue<Runnable> deliveries = new LinkedBlockingQueue<>();
    private final CountDownLatch started = new CountDownLatch(2);
    private final CountDownLatch release = new CountDownLatch(1);

    public Studio studio() { return ui; }
    public boolean online() { return true; }
    public void repaint() {}
    public void post(Runnable job, int delay) { if (delay == 0) deliveries.add(job); }
    public void remove(Runnable job) {}
    public Future<?> launch(Runnable job) { return workers.submit(job); }

    private List<OnlineTrack> lookup(SearchController.Request request, Diagnostics.Site site) throws IOException {
        return request.read(site, () -> {
            if (request.term.equals("A")) {
                started.countDown();
                try {
                    if (!release.await(8, TimeUnit.SECONDS)) throw new IOException("late fixture");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                NetworkGate.check();
            }
            if (site == Diagnostics.Site.QQ_SEARCH) throw new IOException("fixture unavailable");
            return Collections.singletonList(OnlineTrack.netease(17, request.term, "合成", "测试", 1000, "", false));
        });
    }

    public SearchController.Lookup prepare(SearchController.Request request) {
        return () -> SearchController.Result.songs(UnifiedSearch.searchSongs(request.term,
            () -> lookup(request, Diagnostics.Site.NETEASE_SEARCH),
            () -> lookup(request, Diagnostics.Site.QQ_SEARCH)), 0);
    }

    private void query(String term) {
        ui.query = term;
        controller.schedule();
        controller.submitNow();
    }

    private void run() throws Exception {
        try {
            ui.tab = Navigation.SEARCH;
            query("A");
            if (!started.await(6, TimeUnit.SECONDS)) throw new AssertionError("both providers must start");
            query("B");
            release.countDown();
            Runnable answer = deliveries.poll(8, TimeUnit.SECONDS);
            if (answer == null) throw new AssertionError("missing result");
            answer.run();
            workers.submit(() -> {}).get(4, TimeUnit.SECONDS);
            if (!deliveries.isEmpty() || ui.onlineResults.size() != 1
                    || !"B".equals(ui.onlineResults.get(0).title)
                    || !ui.onlineStatus.contains("暂不可用") || ui.onlineStatus.contains("fixture")) {
                throw new AssertionError("expected only B with one provider unavailable");
            }
        } finally {
            controller.destroy();
            release.countDown();
            workers.shutdownNow();
        }
    }

    public static void main(String[] args) {
        // Standalone JVM. UnifiedSearch owns a process-lifetime pool of non-daemon threads.
        try {
            for (int i = 0; i < 100; i++) new SearchRaceTest().run();
            StringWriter text = new StringWriter();
            Diagnostics.PROCESS.dump(new PrintWriter(text));
            String[] lines = text.toString().split("\\R");
            if (lines.length != 2 || !lines[1].contains("site=QQ_SEARCH reason=IO count=100 ")) {
                throw new AssertionError("only actual failures should count");
            }
            System.out.println("PASS 100 double-provider races: only B delivered, no cancellations counted");
        } catch (Throwable error) {
            error.printStackTrace();
            System.exit(1);
        }
        System.exit(0);
    }
}
