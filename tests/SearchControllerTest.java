package studio.flow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import studio.flow.provider.ArtistInfo;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.UnifiedSearch;

/** No clocks, sleeps, accounts or network. The test chooses both queue orders. */
final class SearchControllerTest implements SearchController.Host {
    private final List<Runnable> timers = new ArrayList<>(), deliveries = new ArrayList<>();
    private final List<FutureTask<Void>> workers = new ArrayList<>();
    private final List<SearchController.Request> requests = new ArrayList<>();
    private final Studio ui = new Studio(new Library());
    private final SearchController controller = new SearchController(this);
    private boolean online = true;
    private Runnable duringLookup;
    private int paints;

    private static void check(boolean ok, String test) {
        if (!ok) throw new AssertionError(test);
    }

    @Override public Studio studio() { return ui; }
    @Override public boolean online() { return online; }
    @Override public void repaint() { paints++; }
    @Override public void post(Runnable job, int delay) {
        check(delay == 0 || delay == 350, "unchanged debounce");
        (delay == 0 ? deliveries : timers).add(job);
    }
    @Override public void remove(Runnable job) { timers.remove(job); }

    @Override public Future<?> launch(Runnable job) {
        FutureTask<Void> work = new FutureTask<>(job, null);
        workers.add(work);
        return work;
    }

    @Override public SearchController.Lookup prepare(SearchController.Request request) {
        requests.add(request);
        return () -> {
            if (duringLookup != null) duringLookup.run();
            if (request.artists) {
                ArtistInfo artist = new ArtistInfo(request.term, "", 7, "", Library.NETEASE);
                return SearchController.Result.artists(Collections.singletonList(artist), 1, request.source);
            }
            OnlineTrack hit = OnlineTrack.netease(8, request.term, "合成", "测试", 1000, "", false);
            UnifiedSearch.Result result = UnifiedSearch.merge(Collections.singletonList(hit), Collections.emptyList());
            result.qqError = "synthetic failure detail";
            return SearchController.Result.songs(result, request.source);
        };
    }

    private void type(String term) {
        ui.query = term;
        ui.searchPage.reset(ui);
        controller.schedule();
    }

    private void ready(String term) {
        type(term);
        check(timers.size() == 1 && ui.searchPage.loading && "等待输入".equals(ui.onlineStatus), "one debounce");
        timers.remove(0).run();
        workers.remove(0).run();
        check(deliveries.size() == 1, "UI delivery queued");
    }

    private void empty(String reason) {
        check(!ui.searchPage.loading && ui.onlineStatus.isEmpty()
            && ui.onlineResults.isEmpty() && ui.artistResults.isEmpty(), reason);
    }

    private void run() {
        ui.tab = Navigation.SEARCH;
        type("A");
        Runnable cancelledTimer = timers.get(0);
        type("B");
        cancelledTimer.run();
        check(workers.isEmpty() && timers.size() == 1, "cancelled debounce cannot submit");
        controller.submitNow();
        controller.submitNow();
        check(timers.isEmpty() && workers.size() == 1, "IME submits once");
        FutureTask<Void> first = workers.remove(0);
        SearchController.Request old = requests.get(0);
        type("C");
        check(old.scope.cancelled && first.isCancelled(), "cancel both worker and HTTP scope");
        controller.cancel();

        ready("A");
        Runnable late = deliveries.remove(0);
        ready("B");
        deliveries.remove(0).run();
        int before = paints;
        late.run();
        check(paints == before && "B".equals(ui.onlineResults.get(0).title), "late A cannot replace B");
        check(ui.onlineStatus.contains("暂不可用") && !ui.onlineStatus.contains("synthetic"),
            "partial failure displays surviving source without exception");
        ready("A");
        late = deliveries.remove(0);
        ready("A");
        late.run();
        check(ui.searchPage.loading && ui.onlineResults.isEmpty(), "same text, different generation");
        deliveries.remove(0).run();

        ui.searchPage.type = SearchPage.ARTIST;
        ready("合成歌手");
        deliveries.remove(0).run();
        check(ui.artistResults.size() == 1 && ui.onlineResults.isEmpty()
            && "部分平台暂不可用".equals(ui.onlineStatus), "artist-only result");
        ui.searchPage.type = SearchPage.SONG;
        ui.source = Library.QQ;
        ready("切换平台");
        ui.source = Library.NETEASE;
        deliveries.remove(0).run();
        empty("source changed while result queued");
        ready("单平台");
        deliveries.remove(0).run();
        check("网易云".equals(ui.onlineStatus), "single selected provider");
        check(requests.get(requests.size() - 1).scope.cancelled, "release unused provider work");
        ui.source = 0;
        ready("切换类型");
        ui.searchPage.type = SearchPage.ALBUM;
        deliveries.remove(0).run();
        empty("category changed while result queued");
        ui.searchPage.type = SearchPage.SONG;
        ready("清空");
        type("");
        deliveries.remove(0).run();
        empty("clear");
        ready("返回");
        controller.cancel();
        ui.navigation.back(ui);
        deliveries.remove(0).run();
        empty("return");
        ui.tab = Navigation.SEARCH;
        ready("断网");
        online = false;
        deliveries.remove(0).run();
        empty("offline during delivery");
        online = true;
        type("离线切换");
        NetworkGate.offline(true);
        NetworkGate.offline(false);
        timers.remove(0).run();
        empty("old network epoch");
        check(workers.isEmpty(), "offline debounce cannot start after reconnect");

        ready("账户切换");
        late = deliveries.remove(0);
        controller.cancel();
        ready("新会话");
        late.run();
        check(ui.searchPage.loading && ui.onlineResults.isEmpty(), "old account discarded");
        deliveries.remove(0).run();
        duringLookup = controller::cancel;
        type("途中取消");
        controller.submitNow();
        workers.remove(0).run();
        duringLookup = null;
        check(deliveries.isEmpty(), "cancelled work does not post");

        ui.source = Library.LOCAL;
        ui.lib.songs.add(new Library.Song("本地测试", "合成", "本机", 1000, 0, Library.LOCAL));
        type("本地");
        check(timers.isEmpty() && ui.browseItems().size() == 1, "local search independent");
        ui.source = 0;
        for (int type : new int[]{SearchPage.ALBUM, SearchPage.PLAYLIST}) {
            ui.searchPage.type = type;
            type("合成");
            check(timers.isEmpty(), "no remote directory lookup");
        }
        ui.searchPage.type = SearchPage.SONG;
        ready("销毁");
        controller.destroy();
        before = paints;
        deliveries.remove(0).run();
        type("销毁后");
        controller.submitNow();
        empty("destroyed");
        check(paints == before && timers.isEmpty() && workers.isEmpty(), "no more work after destroy");
    }

    public static void main(String[] args) {
        new SearchControllerTest().run();
        System.out.println("PASS search lifecycle: debounce, IME, late A/B, account, cancel, clear, return, offline, partial, local, destroy");
    }
}
