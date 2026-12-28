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
        MotionStyle fx=new MotionStyle(),loaded=new MotionStyle();
        for(int i=0;i<4;i++){
            fx.preset(i);loaded.decode(fx.encode());
            check(loaded.selected()==i,"motion preset persists");
            Spring open=Spring.fromResponse(0,.3f,.7f,.001f);
            open.settlePlayer(true);
            float previous=0;
            for(int frame=0;frame<90;frame++){
                open.step(1f/60,fx);
                if(open.value<previous||open.value>1)throw new AssertionError("player overshot");
                previous=open.value;
            }
            check(open.settled()&&open.value==1,"player settles");
        }
        loaded.decode("invalid");check(loaded.selected()==0,"invalid motion settings reset");
        loaded.decode("101,-1,90,0,100");check(loaded.speed()<=1.36f&&loaded.blur()==0&&loaded.values[1]==0,"bounded tuning");
        Studio quick=new Studio(new Library());
        quick.sheet="extPlaylist";quick.activeExtPlaylist=n;
        Preview.screen(quick,350,660,1);
        check(shows(quick,"folder")&&shows(quick,"quickextTrack:0")&&quick.lib.playlists.isEmpty(),"folder is opt-in");
        Library.Playlist one=quick.lib.createPlaylist("A"),two=quick.lib.createPlaylist("B");
        quick.folderId=one.id;
        check(quick.cycleFolder(1)==two&&quick.cycleFolder(-1)==two,"folder wraps");
        quick.sheet="";quick.tab=1;quick.query="回声";quick.onlineResults.add(other);
        Preview.screen(quick,350,660,1);
        check(shows(quick,"folder")&&shows(quick,"quickonline:0"),"quick add in cross-platform search");
        quick.player=true;quick.wideTools=0;Preview.screen(quick,860,410,1);
        check(shows(quick,"mode")&&shows(quick,"like:0")&&shows(quick,"prev")&&shows(quick,"next")&&shows(quick,"toggle"),"wide essentials");
        check(!shows(quick,"queue")&&!shows(quick,"quality")&&!shows(quick,"seek"),"hidden toolbar not interactive");
        quick.wideTools=1;Preview.screen(quick,860,410,1);
        check(shows(quick,"queue")&&shows(quick,"quality")&&shows(quick,"seek"),"wide toolbar wakes");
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

        // 0.9.5+ 歌单整合增强验证：批量加入、双源统计、疑似同曲提醒、CSV 转义、防覆盖与去重
        Library lib2=new Library();
        PlaylistMix mix2=new PlaylistMix();
        OnlineTrack ne1=OnlineTrack.netease(501,"晴天, 晚风","周杰\"伦","叶惠美",269000,"https://p1.music.126.net/a.jpg",true);
        OnlineTrack qq1=OnlineTrack.qq("qq501","晴天, 晚风","周杰\"伦","叶惠美",269200,"",false);
        OnlineTrack likely=OnlineTrack.qq("qq502","晴天, 晚风","周杰\"伦","精选",272000,"",false);
        OnlineTrack noId=new OnlineTrack();noId.title="缺ID曲目";
        PlaylistMix.AddSummary sum=mix2.addAll(java.util.Arrays.asList(ne1,ne1.copy(),qq1,likely,noId));
        check(sum.added==3&&sum.alreadyPicked==1&&sum.skippedNoId==1,"addAll counts accurately");
        PlaylistMix.Plan p2=mix2.snapshot(lib2,null,"整合测试");p2.prepare();
        check(p2.added.size()==2&&p2.crossMerged==1&&p2.likelyCount==1&&p2.restricted==1,"crossMerged + likely detection");
        check(p2.neteaseIds().size()==1&&p2.neteaseIds().get(0)==501L,"extract writeback netease IDs");
        String csv=p2.exportCsv();
        check(csv.contains("\"晴天, 晚风\"")&&csv.contains("\"周杰\"\"伦\"")&&csv.contains(",是"),"CSV RFC4180 escaping");
        Library.Playlist dst2=p2.apply(lib2,mix2);
        check(dst2!=null&&dst2.songIds.size()==2,"apply merged playlist");
        // 验证 applyPlannedSongs 不覆盖已有非空 ID / 封面
        Library.Song s0=lib2.songs.get(dst2.songIds.get(0));
        check(s0.neteaseId==501L&&"qq501".equals(s0.qqMid)&&!s0.coverUrl.isEmpty(),"preserve merged ids and cover");
        // 验证本机歌单内去重
        dst2.songIds.add(dst2.songIds.get(0));
        check(lib2.dedupePlaylist(dst2)==1&&dst2.songIds.size()==2,"dedupe removes duplicate slot");
        // 验证 playlistView 新增「整合同步」按钮
        Studio st2=new Studio(lib2);st2.activePlaylistId=dst2.id;st2.sheet="playlistView";
        Preview.screen(st2,412,892,1);
        check(shows(st2,"syncLocal")&&shows(st2,"renamePlaylist")&&shows(st2,"deletePlaylist"),"playlistView syncLocal action");
    }
}
