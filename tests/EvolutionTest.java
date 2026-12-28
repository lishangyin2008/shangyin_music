package studio.flow;

import static studio.flow.FlowTest.check;
import studio.flow.provider.*;

final class EvolutionTest {
    static boolean shows(Studio u,String key){return u.hits.stream().anyMatch(h->key.equals(h.key));}
    static void run(){
        Studio u=new Studio(new Library());Bookmarks b=u.bookmarks;
        RemotePlaylist n=new RemotePlaylist(OnlineTrack.Platform.NETEASE,7,"山","甲","",2,false);
        RemotePlaylist q=new RemotePlaylist(OnlineTrack.Platform.QQ,7,"海","乙","",3,false);
        check(b.toggle(n)&&b.toggle(q)&&b.items.size()==2,"platform scopes IDs");
        n.syncedAt=1730000000000L;n.trackCount=4;
        check(b.update(n)&&b.find(n).trackCount==4&&b.find(q).trackCount==3,"refresh summary");
        check(!b.toggle(new RemotePlaylist())&&b.items.size()==2,"dynamic lists use snapshots");
        u.tab=2;u.filter=2;u.playlistPlatform=1;Preview.screen(u,360,800,1);
        check(shows(u,"extPl:saved:0")&&shows(u,"plFold:5"),"local bookmarks section");
        u.activeExtPlaylist=n;u.sheet="extPlaylist";Preview.screen(u,360,800,1);
        check(shows(u,"bookmark")&&shows(u,"refreshTracks")&&shows(u,"saveRemote")&&shows(u,"extDownload"),"entry vs snapshot");
        check(!b.toggle(q)&&b.find(n)!=null,"remove one reference");
    }
}
