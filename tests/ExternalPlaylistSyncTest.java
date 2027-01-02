package studio.flow;

import java.util.*;
import java.util.concurrent.*;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.OnlineTrack.Platform;
import studio.flow.provider.RemotePlaylist;

/** Controlled scheduler: real controller, two synthetic sources, no credentials or network. */
final class ExternalPlaylistSyncTest implements ExternalPlaylistSync.Host {
    private final Studio ui = new Studio(new Library());
    private final Deque<Runnable> work = new ArrayDeque<>(), posted = new ArrayDeque<>();
    private final ExecutorService pages = new ThreadPoolExecutor(1,1,1,TimeUnit.SECONDS,new LinkedBlockingQueue<>()) {
        public void execute(Runnable task) { work.add(task); }
    };
    private final ExternalPlaylistSync sync = new ExternalPlaylistSync(this, work::add, work::add, pages);
    private int declared=2;
    private int account = 1, resets, extended, loaded;
    private boolean fail, online = true;

    public Studio view() { return ui; }
    public boolean online() { return online; }
    public void post(Runnable r) { posted.add(r); }
    public void notice(String message) {}
    public void repaint() {}
    public void saveBookmarks() {}
    public void loaded(RemotePlaylist list, String error) { loaded++; }
    public void extend(RemotePlaylist list, boolean reset) { extended++; if (reset) resets++; }

    public ExternalPlaylistSync.Source bind(Platform platform, boolean requireAccount) {
        int owner = account;
        return new ExternalPlaylistSync.Source() {
            RemotePlaylist list(boolean saved) {
                return new RemotePlaylist(platform, owner, "合成", "", "", declared, saved);
            }
            public Collection<RemotePlaylist> playlists() { return Arrays.asList(list(false), list(true)); }
            public List<RemotePlaylist> discover() { return Collections.singletonList(list(false)); }
            public void load(RemotePlaylist p, ExternalPlaylistSync.Page page) throws Exception {
                List<OnlineTrack> batch = new ArrayList<>();
                batch.add(OnlineTrack.netease(1,"甲","合成","",1000,"",false));
                page.append(batch, 2, false);
                if (fail) throw new java.io.IOException("合成中断");
                batch.clear();
                batch.add(OnlineTrack.netease(2,"乙","合成","",1000,"",false));
                page.append(batch, 2, true);
            }
        };
    }
    private static void check(boolean value) { if (!value) throw new AssertionError(); }
    private static void drain(Deque<Runnable> q) { while (!q.isEmpty()) q.remove().run(); }

    private void exercise() {
        sync.refresh(true);
        sync.refresh(true);
        check(work.size() == 4);
        drain(work);
        sync.invalidate();
        account++;
        sync.refresh(true);
        drain(posted);
        check(ui.extLoading && ui.neteaseCreated.isEmpty() && ui.feed.isEmpty());
        drain(work);
        drain(posted);
        check(ui.neteaseCreated.get(0).id == 2 && ui.qqSubscribed.get(0).id == 2 && ui.feed.size() == 2);
        RemotePlaylist a = ui.neteaseCreated.get(0), b = ui.qqSubscribed.get(0);
        sync.load(a);
        drain(work);
        ui.activeExtPlaylist = b;
        sync.load(b);
        sync.load(b);
        check(work.size() == 1);
        drain(work);
        drain(posted);
        check(a.tracks.isEmpty() && b.tracks.size() == 2 && "甲".equals(b.tracks.get(0).title));
        check(sync.complete(b) && !sync.loading(b) && loaded == 1 && resets == 1 && extended == 2);
        fail = true;
        sync.load(b);
        drain(work);
        drain(posted);
        check(b.tracks.size() == 1 && ui.extRetry && !sync.complete(b));
        fail = false;
        sync.load(b);
        drain(work);
        drain(posted);
        check(b.tracks.size() == 2 && sync.complete(b) && !ui.extRetry);
        declared=0;
        sync.refresh(true);
        drain(work);drain(posted);
        check(ui.qqSubscribed.get(0).trackCount==2);
        check(ui.neteaseCreated.get(0).trackCount==0);
        RemotePlaylist partial=ui.neteaseCreated.get(0);
        partial.tracks.add(b.tracks.get(0));
        check(partial.countLabel().equals("已载入 1 首"));
        sync.invalidate();
        sync.refresh(true);
        drain(work);drain(posted);
        check(ui.qqSubscribed.get(0).trackCount==0);
        sync.load(a);
        drain(work);
        sync.invalidate();
        drain(posted);
        online = false;
        sync.load(a);
        sync.refresh(true);
        check(work.isEmpty() && a.tracks.isEmpty() && !sync.complete(b) && loaded == 3);
    }

    public static void main(String[] args) {
        new ExternalPlaylistSyncTest().exercise();
        System.out.println("PASS playlist sync: dual sources, account change, old pages, partial failure, retry and offline");
    }
}
