package studio.flow;

import java.util.Collections;
import java.util.List;
import java.util.concurrent.Future;
import studio.flow.provider.ArtistInfo;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.UnifiedSearch;

/** One UI-thread owner. Workers see only a bound lookup and its cancellation scope. */
final class SearchController {
    private static final int DEBOUNCE_MS = 350;

    interface Host {
        Studio studio();
        boolean online();
        void repaint();
        void post(Runnable job, int delayMs);
        void remove(Runnable job);
        Lookup prepare(Request request);
        Future<?> launch(Runnable job);
    }

    interface Lookup {
        Result fetch();
    }

    /** Object identity is the generation, including A -> B -> A and repeated queries. */
    static final class Request {
        final String term;
        final int source;
        final boolean artists;
        final NetworkGate.Scope scope = new NetworkGate.Scope();

        Request(Studio ui) {
            term = ui.query.trim();
            source = ui.source;
            artists = ui.searchPage.type == SearchPage.ARTIST;
        }

        <T> T read(Diagnostics.Site site, NetworkGate.Scope.IO<T> lookup) throws java.io.IOException {
            try {
                return scope.io(lookup);
            } catch (java.io.IOException | RuntimeException error) {
                // Changes of query or network policy are expected, not platform failures.
                if (!scope.cancelled && scope.id == NetworkGate.revision()
                        && !Thread.currentThread().isInterrupted()) {
                    Diagnostics.PROCESS.failure(site, error);
                }
                throw error;
            }
        }

        boolean matches(Studio ui) {
            return scope.id == NetworkGate.revision() && !scope.cancelled
                && source == ui.source && term.equals(ui.query.trim())
                && artists == (ui.searchPage.type == SearchPage.ARTIST);
        }
    }

    static final class Result {
        final List<OnlineTrack> tracks;
        final List<ArtistInfo> artists;
        final String status;

        private Result(List<OnlineTrack> tracks, List<ArtistInfo> artists, String status) {
            this.tracks = tracks;
            this.artists = artists;
            this.status = status;
        }

        static Result songs(UnifiedSearch.Result result, int source) {
            String status;
            if (source == 0) status = result.statusLine();
            else {
                boolean netease = source == Library.NETEASE;
                String error = netease ? result.neteaseError : result.qqError;
                status = !error.isEmpty() ? "在线暂不可用" : netease ? "网易云" : "QQ 音乐";
            }
            return new Result(result.tracks, Collections.emptyList(), status);
        }

        static Result artists(List<ArtistInfo> names, int errors, int source) {
            int providers = source == 0 ? 2 : 1;
            String status = errors == 0 ? "歌手" : errors == providers ? "在线暂不可用" : "部分平台暂不可用";
            return new Result(Collections.emptyList(), names, status);
        }
    }

    private final Host host;
    private Request active;
    private Runnable debounce;
    private Future<?> task;
    private boolean destroyed;

    SearchController(Host host) {
        this.host = host;
    }

    private boolean allowed(Studio ui) {
        return !destroyed && ui != null && ui.searchPage.canSearchOnline(ui) && host.online();
    }

    void cancel() {
        if (debounce != null) host.remove(debounce);
        debounce = null;
        if (active != null) active.scope.cancel();
        active = null;
        if (task != null) task.cancel(true);
        task = null;
        Studio ui = host.studio();
        if (ui == null) return;
        ui.searchPage.loading = false;
        ui.onlineStatus = "";
        ui.onlineResults.clear();
        ui.artistResults.clear();
    }

    void destroy() {
        cancel();
        destroyed = true;
    }

    void schedule() {
        if (destroyed) return;
        cancel();
        Studio ui = host.studio();
        if (!allowed(ui)) return;
        Request request = new Request(ui);
        active = request;
        ui.onlineStatus = "等待输入";
        ui.searchPage.loading = true;
        debounce = () -> start(request);
        host.post(debounce, DEBOUNCE_MS);
    }

    void submitNow() {
        if (debounce == null) return;
        host.remove(debounce);
        start(active);
    }

    private boolean current(Request request) {
        if (destroyed || active != request) return false;
        Studio ui = host.studio();
        if (allowed(ui) && request.matches(ui)) return true;
        cancel();
        if (ui != null) host.repaint();
        return false;
    }

    private void start(Request request) {
        if (debounce == null || !current(request)) return;
        debounce = null;
        // Resolve only the selected accounts, after the debounce and on the UI thread.
        Lookup lookup = host.prepare(request);
        host.studio().onlineStatus = "正在检索" + (request.source == 0 ? "双平台"
            : request.source == Library.NETEASE ? "网易云" : "QQ 音乐");
        host.repaint();
        task = host.launch(request.scope.wrap(() -> {
            if (request.scope.cancelled) return;
            Result result = lookup.fetch();
            if (!request.scope.cancelled) host.post(() -> deliver(request, result), 0);
        }));
    }

    private void deliver(Request request, Result result) {
        if (!current(request)) return;
        Studio ui = host.studio();
        // UnifiedSearch may return a partial result while one provider is still timing out.
        request.scope.cancel();
        active = null;
        task = null;
        ui.onlineResults.clear();
        ui.onlineResults.addAll(result.tracks);
        ui.artistResults.clear();
        ui.artistResults.addAll(result.artists);
        ui.onlineStatus = result.status;
        ui.searchPage.loading = false;
        host.repaint();
    }
}
