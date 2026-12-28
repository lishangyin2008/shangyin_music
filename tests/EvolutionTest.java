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
        PlaylistMix m=u.fusion;
        OnlineTrack a=OnlineTrack.netease(111,"回声","歌手","同名",200000,"",false);
        OnlineTrack other=OnlineTrack.qq("q1","回声","歌手","同名",200200,"",true);
        OnlineTrack live=OnlineTrack.qq("q2","回声 (Live)","歌手","同名",200200,"",false);
        n.tracks.add(a);m.selecting=true;
        check(m.add(a)&&!m.add(a.copy())&&m.add(other)&&m.add(live),"stable selection skips identical ID");
        Preview.screen(u,350,660,1);
        check(shows(u,"selectTrack:0")&&shows(u,"reviewMix")&&shows(u,"moreLists"),"select in sheet");
        PlaylistMix.Plan p=m.snapshot(u.lib,null,"合集");p.prepare();
        check(p.added.size()==2&&p.duplicates==1&&p.restricted==1,"strictly distinguish live, show rights");
        check(u.lib.songs.size()==4&&u.lib.playlists.isEmpty(),"no mutation during preview");
        Library.Playlist list=p.apply(u.lib,m);
        check(list.songIds.size()==2&&m.size()==0&&p.apply(u.lib,m)==null,"one confirmation");
        Library.Song merged=u.lib.songs.get(list.songIds.get(0));
        check(merged.neteaseId==111&&merged.qqMid.equals("q1"),"keep both identifiers");
        m.add(a);m.add(OnlineTrack.qq("q3","彼岸","歌手","",190000,"",false));
        p=m.snapshot(u.lib,list,"");p.prepare();
        check(p.added.size()==1&&p.duplicates==1,"skip songs already in destination");
        m.toggle(a);check(p.apply(u.lib,m)==null,"invalidate changed selection");
        p=m.snapshot(u.lib,list,"");p.prepare();p.apply(u.lib,m);
        check(list.songIds.size()==3&&n.tracks.size()==1,"append in order without changing source");
        check(!m.add(new OnlineTrack()),"ignore missing IDs");
        Studio rack=new Studio(new Library());Preview.sampleLibrary(rack);
        rack.sheet="records";Preview.screen(rack,412,892,1);
        CollectionView c=rack.collection;
        check(shows(rack,"focusAlbum:1")&&shows(rack,"sleeve:0"),"spines focus and center opens");
        c.beginBrowse(rack);c.browse(-100);float held=c.rack.value;
        check(held>0&&!c.stepDrawer(.02f,false)&&held==c.rack.value,"hold horizontal rack");
        c.finishBrowse(-220,false);
        for(int i=0;i<160;i++)c.stepDrawer(1f/120,false);
        check(c.rack.value==1,"snap to second cover");
        c.beginBrowse(rack);c.browse(-1200);c.finishBrowse(-4000,false);c.stepDrawer(.02f,true);
        check(c.rack.value==3,"bounded fling and reduced motion");
        c.beginBrowse(rack);c.browse(300);c.finishBrowse(1200,true);c.stepDrawer(.02f,true);
        check(c.rack.value==3,"cancel restores center");
        c.openSleeve(rack,3);c.stepDrawer(.02f,true);Preview.screen(rack,412,892,1);
        check(shows(rack,"albumSong:3")&&shows(rack,"album:3"),"focused jacket plays correct album");
    }
}
