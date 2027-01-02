package studio.flow;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.OnlineTrack.Platform;
import studio.flow.provider.RemotePlaylist;

/** UI-thread owner. A list refresh and a paged playlist have independent lifetimes. */
final class ExternalPlaylistSync {
    interface Page {
        void append(List<OnlineTrack> batch, int total, boolean complete) throws IOException;
    }

    interface Source {
        Collection<RemotePlaylist> playlists() throws Exception;
        List<RemotePlaylist> discover() throws Exception;
        void load(RemotePlaylist list, Page page) throws Exception;
    }

    interface Host {
        Studio view();
        boolean online();
        Source bind(Platform platform, boolean requireAccount);
        void post(Runnable work);
        void notice(String message);
        void repaint();
        void saveBookmarks();
        void extend(RemotePlaylist list, boolean reset);
        void loaded(RemotePlaylist list, String problem);
    }

    private final Host host;
    private final Executor lists, feeds;
    private final ExecutorService pages;
    private final Set<RemotePlaylist> finished = Collections.newSetFromMap(new WeakHashMap<>());
    private NetworkGate.Scope refresh, request;
    private int pending;
    private Future<?> loading;
    private RemotePlaylist active;

    ExternalPlaylistSync(Host host, Executor lists, Executor feeds, ExecutorService pages) {
        this.host = host;
        this.lists = lists;
        this.feeds = feeds;
        this.pages = pages;
    }

    boolean loading(RemotePlaylist list) { return active == list; }
    boolean complete(RemotePlaylist list) { return finished.contains(list); }

    private void stopPages() {
        if (request != null) request.cancel();
        if (loading != null) loading.cancel(true);
        loading = null;
        request = null;
        active = null;
    }

    void invalidate() {
        stopPages();
        if (refresh != null) refresh.cancel();
        refresh = null;
        pending = 0;
        finished.clear();
        qqTotals.clear();
        Studio ui = host.view();
        if (ui != null) {
            ui.extLoading = ui.extTracksLoading = false;
            ui.extPlaylistStatus = "";
        }
    }

    private boolean current(NetworkGate.Scope token, NetworkGate.Scope expected) {
        return token == expected && token.id == NetworkGate.revision() && host.online();
    }

    // Only carry complete counts within this account. Do not copy tracks or page state.
    private final Map<Long,Integer> qqTotals=new HashMap<>();
    private void rememberQQ(Studio ui,RemotePlaylist list){
        if(list.platform!=Platform.QQ || list.id<0 || (list.id==0&&!"我喜欢".equals(list.name)))return;
        qqTotals.put(list.id,list.trackCount);
        for(RemotePlaylist p:ui.qqPlaylists)if(p.id==list.id)p.trackCount=list.trackCount;
        for(RemotePlaylist p:ui.qqSubscribed)if(p.id==list.id)p.trackCount=list.trackCount;
    }

    void refresh(boolean force) {
        Studio ui = host.view();
        if (!host.online() || ui == null || ui.extLoading) return;
        if (refresh != null) refresh.cancel();
        NetworkGate.Scope token = refresh = new NetworkGate.Scope();
        pending = 0;
        for (Platform platform : new Platform[]{Platform.NETEASE, Platform.QQ}) {
            Source source = host.bind(platform, true);
            if (source == null) continue;
            pending++;
            lists.execute(token.wrap(() -> {
                List<RemotePlaylist> found = new ArrayList<>();
                try {
                    NetworkGate.check();
                    found.addAll(source.playlists());
                } catch (Exception unavailable) {
                    // An empty result preserves the last successful list and reports the provider.
                }
                host.post(() -> {
                    if (!current(token, refresh)) return;
                    boolean ne = platform == Platform.NETEASE;
                    if (found.isEmpty()) {
                        host.notice((ne ? "网易云" : "QQ 音乐") + "未返回歌单，请检查登录状态");
                    } else {
                        List<RemotePlaylist> created = ne ? ui.neteaseCreated : ui.qqPlaylists;
                        List<RemotePlaylist> saved = ne ? ui.neteaseSubscribed : ui.qqSubscribed;
                        if(!ne){
                            for(RemotePlaylist p:found){
                                if(p.trackCount>0)qqTotals.put(p.id,p.trackCount);
                                else p.trackCount=qqTotals.getOrDefault(p.id,0);
                            }
                        }
                        created.clear();
                        saved.clear();
                        for (RemotePlaylist p : found) (p.subscribed ? saved : created).add(p);
                    }
                    ui.extLoading = --pending > 0;
                    ui.extPlaylistStatus = ui.extLoading ? "正在同步…" : "";
                    host.repaint();
                });
            }));
            feeds.execute(token.wrap(() -> {
                try {
                    NetworkGate.check();
                    List<RemotePlaylist> picks = source.discover();
                    host.post(() -> {
                        if (!current(token, refresh) || picks.isEmpty()) return;
                        ui.feed.removeIf(p -> p.platform == platform);
                        ui.feed.addAll(picks);
                        ui.feed.sort(Comparator.comparingInt(p -> p.id == 0 ? 0 : 1));
                        host.repaint();
                    });
                } catch (Exception unavailable) {
                    // Recommendations are optional and never clear the existing list on failure.
                }
            }));
        }
        ui.extLoading = pending > 0;
        ui.extPlaylistStatus = ui.extLoading ? "正在同步外部歌单…" : "";
        if (!ui.extLoading && force) host.notice("先绑定网易云或 QQ 音乐");
        host.repaint();
    }

    void load(RemotePlaylist list) {
        if (!host.online() || list == null || list == active) return;
        Source source = host.bind(list.platform, false);
        stopPages();
        finished.remove(list);
        NetworkGate.Scope token = request = new NetworkGate.Scope();
        active = list;
        Studio ui = host.view();
        ui.extRetry = false;
        ui.extTracksLoading = true;
        loading = pages.submit(token.wrap(() -> {
            String problem = "";
            try {
                NetworkGate.check();
                source.load(list, new Page() {
                    int offset;
                    public void append(List<OnlineTrack> batch, int total, boolean complete) throws IOException {
                        NetworkGate.check();
                        boolean reset = offset == 0;
                        offset += batch.size();
                        List<OnlineTrack> rows = new ArrayList<>(batch);
                        host.post(() -> {
                            if (!current(token, request)) return;
                            if (reset) list.tracks.clear();
                            list.tracks.addAll(rows);
                            list.trackCount = complete?Math.max(total,list.tracks.size()):total;
                            list.useTrackCover(rows);
                            if (complete) {
                                rememberQQ(ui,list);
                                ui.shelf.mix.invalidate();
                                finished.add(list);
                                list.syncedAt = System.currentTimeMillis();
                                if (ui.bookmarks.update(list)) host.saveBookmarks();
                            }
                            host.extend(list, reset);
                            host.repaint();
                        });
                    }
                });
            } catch (Exception error) {
                problem = NetworkGate.reason(error);
            } finally {
                // Close network resources. Already-posted batches still own their generation.
                token.cancel();
            }
            String error = problem;
            host.post(() -> {
                if (!current(token, request)) return;
                active = null;
                loading = null;
                request = null;
                host.loaded(list, error);
                if (ui.activeExtPlaylist != list) return;
                ui.extTracksLoading = false;
                ui.extRetry = !error.isEmpty();
                if (ui.extRetry) host.notice(error + " · 可点重试");
                else if (list.tracks.size() < list.trackCount) {
                    host.notice("平台返回 " + list.tracks.size() + " / " + list.trackCount + " 首");
                }
                host.repaint();
            });
        }));
    }
}
