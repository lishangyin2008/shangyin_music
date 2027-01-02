package studio.flow;
import studio.flow.provider.UnifiedSearch;
import java.util.*;
import java.nio.file.*;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;
import studio.flow.match.TrackMatcher;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;
import java.io.File;
import javax.imageio.ImageIO;



public final class FlowTest {
    static int checks;
    static void check(boolean ok,String description){
        if(!ok)throw new AssertionError(description);
        checks++;
    }
    static Song item(String name,String file,int ms,String codec){
        Song s=new Song(name,"Flow Studio","",ms,-1,Library.LOCAL);
        s.files.add(new FileRef(file,codec,48000,16,320));return s;
    }
    static List<Song> fixture(String name,int origin)throws Exception{
        return Library.parse(java.nio.file.Files.readString(Paths.get("examples",name+"-demo.csv")),origin);
    }
    static void verifyLinks()throws Exception{
        check(PlaylistLink.playlistId("https://music.163.com/playlist?id=3778678")==3778678L,"playlist link");
        check(PlaylistLink.playlistId("https://music.163.com/#/playlist?id=3778678&userid=1")==3778678L,"playlist fragment link");
        check(PlaylistLink.playlistId("分享歌单: https://y.music.163.com/m/playlist?id=3778678&userid=123 (来自@网易云音乐)")==3778678L,"playlist share text");
        check(PlaylistLink.playlistId("3778678")==3778678L,"playlist id");
        check(PlaylistLink.playlistId("not a link")==-1,"invalid playlist link");
        check(PlaylistLink.cookie("abc").equals("MUSIC_U=abc"),"cookie value");
        check(PlaylistLink.cookie(" MUSIC_U=abc; __csrf=def ").equals("MUSIC_U=abc; __csrf=def"),"cookie header");
        check(PlaylistLink.cookie("Cookie: MUSIC_U=abc").equals("MUSIC_U=abc"),"cookie prefix");
    }
    static void verifyData()throws Exception{
        Library lib=new Library();
        check(lib.adjacent(-1)==3&&lib.adjacent(1)==1,"queue wraps both ways");
        for(Song s:fixture("netease",4))lib.add(s);
        for(Song s:fixture("qq",8))lib.add(s);
        check(lib.songs.size()==9,"one common version, four distinct versions");
        check(lib.songs.get(5).origins==12,"dual platform flags");
        check(lib.shown("LIVE",0).size()==1,"live not folded");
        check(lib.shown("QQ音乐",0).size()==3,"source search");
        check(lib.shown("",4).isEmpty(),"no export of catalogue items or demos");
        lib.songs.get(5).liked=true;
        int local=lib.add(item("红色时差","content://one",32040,"audio/mpeg"));
        check(local==5&&lib.songs.get(local).liked,"local match preserves favorite");
        check(lib.songs.get(local).origins==14,"local plus two providers");
        check(lib.shown("",4).equals(Arrays.asList(5)),"MP3 copy filter");
        check(lib.add(item("红色时差","content://one",32040,"audio/mpeg"))==5&&lib.songs.get(5).files.size()==1,"URI deduplication");
        lib.add(item("红色时差","content://two",32500,"audio/flac"));
        lib.prefer=2;check(lib.candidates(lib.songs.get(5)).equals(Arrays.asList(1,0)),"lossless first");
        lib.prefer=1;check(lib.candidates(lib.songs.get(5)).equals(Arrays.asList(0,1)),"HD first");
        lib.prefer=3;check(lib.candidates(lib.songs.get(5)).size()==2,"missing quality does not block playback");
        check(lib.add(item("红色时差","content://three",38000,"audio/mpeg"))!=5,"duration guard");
        check(lib.add(item("红色时差","content://four",0,"audio/mpeg"))!=5,"require durations");
        check(new FileRef("","audio/flac",96000,24,0).tier().equals("Hi-Res"),"24 bit / 96 kHz");
        check(new FileRef("","audio/flac",44100,16,0).tier().equals("无损"),"16 bit / 44.1 kHz");
        check(new FileRef("","audio/mpeg",44100,0,128).tier().isEmpty(),"no HD for low bitrate");
        for(int i:new int[]{0,1,0,3,0})lib.remember(i);
        check(lib.history.equals(Arrays.asList(0,3,1)),"MRU unique");
        lib.setQueue(Arrays.asList(4,5,6,1));check(lib.queue.equals(Arrays.asList(5,1)),"nonplayable rows excluded");
        check(Library.parse("\ufeffsong_name,artist_names\r\n\"One,Two\",\"A\"\"B\"\r\n",4).get(0).artist.equals("A\"B"),"quoted CSV");
        try{Library.parse("junk\nfoo",4);throw new AssertionError();}catch(IllegalArgumentException ok){checks++;}
        Studio view=new Studio(lib);view.tab=1;view.source=8;check(view.browseItems().size()==3,"QQ filter");
        view.query="红色";check(view.browseItems().equals(Arrays.asList(5)),"source and text jointly");
        Song alt=item("same","content://a",30000,"audio/mpeg");
        Song duplicate=item("same","content://b",33000,"audio/mpeg");
        lib.add(alt);lib.add(duplicate);
        int before=lib.songs.size();lib.add(item("same","content://c",31500,"audio/mpeg"));
        check(lib.songs.size()==before+1,"ambiguous matches remain separate");
    }
    static void verifyLayout(int w,int h)throws Exception{
        Library db=new Library();Studio ui=new Studio(db);ui.length=32000;
        Preview.screen(ui,w,h,1);
        String play=ui.at(ui.coverW-24,ui.deckY+ui.coverH-46);
        check(play.equals("deckPlay"),"deck play button");
        // 0.5.0 极简顶栏：首页无冗余 ＋ 号，保留搜索与设置中心
        check(ui.at(w-38,56).equals("settings"),"home top settings");
        check(ui.at(w-86,56).equals("search"),"home search");
        for(Studio.Hit t:ui.hits)check(!t.key.equals("custom")&&!t.key.equals("import"),"home has no redundant plus button");
        float bottom=ui.nav,player=ui.mini;
        for(int i=0;i<4;i++){
            ui.index=i;ui.drag=i%2==0?-.7f:.3f;
            Preview.screen(ui,w,h,1);
            check(ui.nav==bottom&&ui.mini==player&&db.current==0,"stationary dock");
            for(int j=0;j<3;j++)check(ui.at(22+(j+.5f)*(w-44)/3,ui.nav+24).equals("tab:"+j),"tab");
        }
        ui.drag=0;
        for(String sheet:Arrays.asList("custom","import","queue","quality","settings","downloads")){
            ui.sheet=sheet;Preview.screen(ui,w,h,1);
            check(ui.at(w-38,ui.sheetY+(sheet.equals("settings")?30:46)).equals("dismiss"),"dismiss "+sheet);
            check(!ui.at(42,bottom+28).startsWith("tab"),"modal blocks taps");
        }
        // 全屏播放与歌词视图
        ui.sheet="";ui.player=true;Preview.screen(ui,w,h,1);
        check(ui.at(w/2,ui.seekY).equals("seek"),"seek");
        float seg=(w-60)/4f;
        check(ui.at(30+seg*3.5f,ui.nav+30).equals("queue"),"queue button");
        check(ui.at(30+seg*1.5f,ui.nav+30).equals("toggleLyrics"),"lyrics button");
        for(Studio.Hit t:ui.hits)check(t.y+t.h<=h&&t.w>0,"control visible "+t.key);
        ui.lyricsOpen=true;ui.lyricsSheet=Lyrics.parse("[00:00.00]第一句\n[00:10.00]第二句",null);
        Preview.screen(ui,w,h,1);
        check(!ui.hits.isEmpty(),"lyrics view renders cleanly");
        ui.lyricsOpen=false;ui.player=false;ui.tab=1;Preview.screen(ui,w,h,1);
        check(ui.at(110,26+90).equals("input"),"search");
        // 资料库保留全站唯一统一 ＋ 入口，打开 2×2 Bento 面板
        ui.player=false;ui.tab=2;Preview.screen(ui,w,h,1);
        check(ui.at(w-134,56).equals("import"),"library top unified plus");
        ui.sheet="import";Preview.screen(ui,w,h,1);
        HashSet<String> impKeys=new HashSet<>();
        for(Studio.Hit t:ui.hits){
            impKeys.add(t.key);
            if(t.key.equals("importList")||t.key.equals("importLyrics"))check(t.y>=ui.top&&t.y+t.h<=h,"import button visible "+t.key);
        }
        check(impKeys.contains("audio")&&impKeys.contains("importList")&&impKeys.contains("importLyrics")
            &&impKeys.contains("newPlaylist")&&!impKeys.contains("netease")&&!impKeys.contains("qq")
            &&!impKeys.contains("accounts")&&!impKeys.contains("downloads"),"import limited to four actions");
        ui.menus.transition("import","importList");ui.sheet="importList";
        Preview.screen(ui,w,h,1);
        for(String key:Arrays.asList("playlist","qq","netease"))
            check(ui.hits.stream().anyMatch(t->t.key.equals(key)),"playlist import "+key);
        check(ui.menus.back(ui)&&ui.sheet.equals("import"),"return to import menu");
        ui.sheet="";ui.tab=0;
    }
    static void verifyInsets(int top,int bottom){
        int w=412,h=892;
        Studio ui=new Studio(new Library());
        Preview brush=new Preview(new java.awt.image.BufferedImage(w,h,1).createGraphics());
        try{
            ui.draw(brush,w,h,top,bottom);
            check(ui.at(w-38,top+30).equals("settings"),"header offset");
            check(ui.nav==h-bottom-70,"dock offset");
            check(ui.at(w/2,top-1).isEmpty(),"system status area");
            check(ui.at(w/2,h-bottom+1).isEmpty(),"system navigation area");
            for(int i=0;i<3;i++)
                check(ui.at(22+(i+.5f)*(w-44)/3,ui.nav+24).equals("tab:"+i),"safe tab");
            ui.player=true;ui.draw(brush,w,h,top,bottom);
            float seg=(w-60)/4f;
            check(ui.at(30+seg*3.5f,ui.nav+30).equals("queue"),"player respects navigation inset");
        }finally{brush.g.dispose();}
    }
    static void verifyTrackMatcher(){
        // 1. 多歌手分隔符差异 + feat. 剥离 + 全角半角标点
        TrackMatcher.Candidate n1=new TrackMatcher.Candidate("晴天（feat. 某嘉宾）","周杰伦 / 方文山","叶惠美",269000,Library.NETEASE,false);
        TrackMatcher.Candidate q1=new TrackMatcher.Candidate("晴天","周杰伦, 方文山, 某嘉宾","叶惠美",269800,Library.QQ,false);
        TrackMatcher.Result r1=TrackMatcher.match(n1,q1);
        check(r1.isAutoMerge()&&r1.score>=95,"matcher merges cross-platform feat & separators: "+r1);

        // 2. 常用繁体与简体归一化
        TrackMatcher.Candidate trad=new TrackMatcher.Candidate("紅色的風","陳某","專輯A",200000,Library.NETEASE,false);
        TrackMatcher.Candidate simp=new TrackMatcher.Candidate("红色的风","陳某","专辑A",200500,Library.QQ,false);
        check(TrackMatcher.match(trad,simp).isAutoMerge(),"matcher merges trad/simp title & album");

        // 3. 版本词强约束（Live / Cover / Inst / Remix / Acoustic / Remaster / Demo / Sped Up）
        String[] variants={"(Live)","(现场版)","(Cover)","(伴奏)","(Instrumental)","(Remix)","(Acoustic)","(Remastered)","(Demo)","(Sped Up)"};
        TrackMatcher.Candidate studio=new TrackMatcher.Candidate("夜曲","Flow Studio","原声",220000,Library.NETEASE,false);
        for(String v:variants){
            TrackMatcher.Candidate alt=new TrackMatcher.Candidate("夜曲 "+v,"Flow Studio","原声",220000,Library.QQ,false);
            TrackMatcher.Result rv=TrackMatcher.match(studio,alt);
            check(!rv.isAutoMerge()&&rv.level==TrackMatcher.Level.NONE,"matcher blocks version mismatch "+v+": "+rv);
        }

        // 4. 副标题冲突应判 AMBIGUOUS，绝不自动合并
        TrackMatcher.Candidate p1=new TrackMatcher.Candidate("星河 (Part 1)","A","X",180000,Library.NETEASE,false);
        TrackMatcher.Candidate p2=new TrackMatcher.Candidate("星河 (Part 2)","A","X",180000,Library.QQ,false);
        check(TrackMatcher.match(p1,p2).level==TrackMatcher.Level.AMBIGUOUS,"matcher flags subtitle mismatch");

        // 5. 时长分级：≤2000ms EXACT，2001..4000ms LIKELY，>4000ms NONE，缺时长 AMBIGUOUS
        TrackMatcher.Candidate d0=new TrackMatcher.Candidate("海风","A","X",180000,Library.NETEASE,false);
        check(TrackMatcher.match(d0,new TrackMatcher.Candidate("海风","A","X",181500,Library.QQ,false)).isAutoMerge(),"matcher 1.5s exact");
        check(TrackMatcher.match(d0,new TrackMatcher.Candidate("海风","A","X",183200,Library.QQ,false)).level==TrackMatcher.Level.LIKELY,"matcher 3.2s likely");
        check(TrackMatcher.match(d0,new TrackMatcher.Candidate("海风","A","X",185500,Library.QQ,false)).level==TrackMatcher.Level.NONE,"matcher 5.5s reject");
        check(TrackMatcher.match(d0,new TrackMatcher.Candidate("海风","A","X",0,Library.QQ,false)).level==TrackMatcher.Level.AMBIGUOUS,"matcher missing duration ambiguous");

        // 6. 专辑冲突与内置曲保护
        check(TrackMatcher.match(d0,new TrackMatcher.Candidate("海风","A","Y",180000,Library.QQ,false)).level==TrackMatcher.Level.AMBIGUOUS,"matcher album conflict");
        check(TrackMatcher.match(d0,new TrackMatcher.Candidate("海风","A","X",180000,Library.DEMO,true)).level==TrackMatcher.Level.NONE,"matcher protects demo");

        // 7. 批量对账报告（Library.previewImport）
        Library lib=new Library();
        lib.add(new Song("红色时差","Flow Studio","原声",32000,-1,Library.NETEASE));
        lib.add(new Song("雨夜","A / B","集",200000,-1,Library.NETEASE));
        ArrayList<Song> incoming=new ArrayList<>();
        incoming.add(new Song("红色时差","Flow Studio","原声",32400,-1,Library.QQ));          // EXACT
        incoming.add(new Song("雨夜","A, B","集",203000,-1,Library.QQ));                     // LIKELY (3s)
        incoming.add(new Song("雨夜","A & B","集",0,-1,Library.QQ));                         // AMBIGUOUS (no dur)
        incoming.add(new Song("雨夜 (Live)","A / B","集",200000,-1,Library.QQ));             // UNMATCHED (live)
        TrackMatcher.BatchReport rep=lib.previewImport(incoming);
        check(rep.exact.size()==1&&rep.likely.size()==1&&rep.ambiguous.size()==1&&rep.unmatched.size()==1,
            "batch report counts exact="+rep.exact.size()+" likely="+rep.likely.size()+" amb="+rep.ambiguous.size()+" new="+rep.unmatched.size());
    }
    static void verifyMotionAndBugs(){
        // 1. 阻尼弹簧收敛、稳定性与颜色/橡皮筋工具
        Spring sp=new Spring(0f,Spring.STIFF_CARD,Spring.DAMP_CARD);
        sp.setTarget(1f);sp.impulse(4f);
        for(int i=0;i<240;i++)sp.step(1f/120f);
        check(sp.settled()&&Math.abs(sp.value-1f)<0.01f,"spring converges stably at 120Hz");
        check(Spring.lerpColor(0xff000000,0xffffffff,0.5f)==0xff808080,"lerpColor midpoint");
        check(Spring.rubber(100f,100f)>0f&&Spring.rubber(100f,100f)<100f,"rubber damps overflow");

        // 2. Library.adjacent 防越界（current 不在队列、空队列）与 Song.fileAt 越界保护
        Library edge=new Library();
        edge.current=2;edge.setQueue(Arrays.asList(0,1));
        int safeNext=edge.adjacent(-1);
        check(safeNext==0||safeNext==1,"adjacent handles current outside queue");
        edge.queue.clear();
        check(edge.adjacent(1)==edge.current,"adjacent handles empty queue");
        Song noFiles=new Song("仅清单","歌手","",0,-1,Library.NETEASE);
        check(noFiles.fileAt(0)==null&&noFiles.fileAt(9)==null,"fileAt safe on empty list");
        check(edge.songs.get(0).fileAt(99)!=null,"fileAt clamps index");

        // 3. 转场中间帧、长按浮起与液态胶囊渲染回归（零崩溃）
        for(int[] sz:new int[][]{{350,650},{412,892}}){
            Studio anim=new Studio(new Library());anim.length=32000;anim.position=12000;anim.status="下载中 1/5 · 歌曲";
            anim.cardScale=1.02f;anim.cardTilt=-2.2f;anim.shimmerX=0.72f;
            anim.drag=0.35f;anim.tabPill=1.5f;anim.tabStretch=12f;anim.filterPill=2.3f;
            anim.player=true;anim.playerOpen=0.52f;anim.sheet="import";anim.renderSheet="import";anim.sheetOpen=0.64f;
            anim.coverBreath=0.96f;anim.toastAlpha=0.8f;anim.overscrollY=24f;anim.ambientPhase=1.1f;anim.trackSlide=-0.45f;
            Preview brush=new Preview(new java.awt.image.BufferedImage(sz[0],sz[1],1).createGraphics());
            try{
                anim.draw(brush,sz[0],sz[1],26,14);
                check(!anim.hits.isEmpty(),"animated mid-frame draws and keeps hits "+sz[0]);
                // 卡片跃入展开中间帧 + 左右滑换歌帧回归
                anim.sheet="";anim.renderSheet="";anim.sheetOpen=0f;
                for(float p:new float[]{0.12f,0.45f,0.82f}){
                    anim.playerOpen=p;anim.draw(brush,sz[0],sz[1],26,14);
                }
                anim.playerOpen=0f;anim.player=false;anim.trackSlide=0.55f;
                anim.draw(brush,sz[0],sz[1],26,14);
                anim.player=true;anim.playerOpen=1f;anim.sheet="quality";anim.renderSheet="quality";anim.sheetOpen=1f;
                anim.lib.activeFile=99;
                anim.draw(brush,sz[0],sz[1],26,14);
                check(anim.at(sz[0]-40,anim.sheetY+47).equals("dismiss"),"quality sheet survives stale activeFile");
            }finally{brush.g.dispose();}
        }
    }
    static void verifyDownloadOptionsAndDeckContinuity()throws Exception{
        // 1. 歌单下载音质与输出格式请求计划
        List<DownloadOptions.RequestSpec> mp3Plan=DownloadOptions.requestPlan(DownloadOptions.Quality.EXHIGH,DownloadOptions.Format.MP3);
        check(mp3Plan.size()==2&&"exhigh".equals(mp3Plan.get(0).level)&&"mp3".equals(mp3Plan.get(0).encodeType),"MP3 exhigh plan starts with native mp3");
        List<DownloadOptions.RequestSpec> mp3Lossless=DownloadOptions.requestPlan(DownloadOptions.Quality.LOSSLESS,DownloadOptions.Format.MP3);
        check("mp3".equals(mp3Lossless.get(0).encodeType)&&mp3Lossless.size()>=3,"MP3 lossless plan prefers native 320k then falls back to flac transcode");
        List<DownloadOptions.RequestSpec> flacPlan=DownloadOptions.requestPlan(DownloadOptions.Quality.HIRES,DownloadOptions.Format.FLAC);
        check("hires".equals(flacPlan.get(0).level)&&"flac".equals(flacPlan.get(0).encodeType),"FLAC hires plan starts with hires flac");
        List<DownloadOptions.RequestSpec> stdPlan=DownloadOptions.requestPlan(DownloadOptions.Quality.STANDARD,DownloadOptions.Format.MP3);
        check(stdPlan.size()==1&&"standard".equals(stdPlan.get(0).level),"Standard MP3 stays at 128k");
        check(!DownloadOptions.dedupeKey(123L,DownloadOptions.Format.MP3,DownloadOptions.Quality.EXHIGH)
            .equals(DownloadOptions.dedupeKey(123L,DownloadOptions.Format.FLAC,DownloadOptions.Quality.LOSSLESS)),
            "dedupe key separates different formats/qualities");

        // 2. ID3v2.3 UTF-16 中文标签头与真实纯 Java jump3r MP3 编码测试
        byte[] id3=Mp3Encoder.buildId3v23("海风来信","Flow Studio","流音原声");
        check(id3.length>20&&id3[0]=='I'&&id3[1]=='D'&&id3[2]=='3'&&id3[3]==3,"valid ID3v2.3 header");
        String id3Ascii=new String(id3,java.nio.charset.StandardCharsets.ISO_8859_1);
        check(id3Ascii.contains("TIT2")&&id3Ascii.contains("TPE1")&&id3Ascii.contains("TALB"),"ID3v2.3 contains title/artist/album frames");
        java.io.ByteArrayOutputStream mp3Out=new java.io.ByteArrayOutputStream();
        byte[] sine=new byte[44100*2*2/2]; // 0.5 秒 44.1kHz 立体声 16-bit PCM
        for(int i=0;i<sine.length/4;i++){
            short v=(short)(Math.sin(2*Math.PI*440*i/44100.0)*12000);
            sine[i*4]=(byte)(v&255);sine[i*4+1]=(byte)((v>>8)&255);
            sine[i*4+2]=(byte)(v&255);sine[i*4+3]=(byte)((v>>8)&255);
        }
        try(Mp3Encoder enc=new Mp3Encoder(mp3Out,44100,2,128,"测试歌","测试歌手","专辑")){
            enc.writePcm16(sine,0,sine.length);
            enc.finish();
        }
        byte[] mp3Bytes=mp3Out.toByteArray();
        check(mp3Bytes.length>1024&&MediaKind.sniff(mp3Bytes,Math.min(16,mp3Bytes.length)).equals("mp3"),"pure Java jump3r encodes playable MP3");

        // 3. 连续 deckPos 双向插值与背景色温实时融合
        Studio s=new Studio(new Library());s.length=32000;
        Preview brush=new Preview(new java.awt.image.BufferedImage(412,892,1).createGraphics());
        try{
            int sky0=0,skyMid=0,sky1=0;
            for(float p:new float[]{-0.97f,-0.4f,0.0f,0.35f,0.5f,0.78f,0.96f,0.99f,1.0f,1.4f,1.97f,3.85f,3.96f,4.0f}){
                s.deckPos=p;
                s.draw(brush,412,892,26,14);
                int blended=s.light.sky;
                if(p==0.0f)sky0=blended;
                if(p==0.5f)skyMid=blended;
                if(p==1.0f)sky1=blended;
                check(!s.hits.isEmpty(),"deckPos="+p+" renders cleanly");
            }
            check(sky0==Studio.SKY[0]&&sky1==Studio.SKY[1]&&skyMid!=sky0&&skyMid!=sky1,"background sky blends continuously with deckPos");
            // 齿轮切歌微小残差归零回归渲染
            s.trackSlide=0.004f;s.draw(brush,412,892,26,14);
            s.trackSlide=-0.004f;s.player=true;s.playerOpen=1f;s.draw(brush,412,892,26,14);
            check(!s.hits.isEmpty(),"trackSlide micro-residual snaps cleanly");
        }finally{brush.g.dispose();}

        // 4. 无限循环齿轮棘轮判定（轻拨距离 / 快速轻弹速度 / 微小抖动回弹）
        check(Spring.gearStep(-28f,0f,28f,180f)==1,"gearStep left distance snaps next");
        check(Spring.gearStep(-6f,-210f,28f,180f)==1,"gearStep left velocity flick snaps next");
        check(Spring.gearStep(28f,0f,28f,180f)==-1,"gearStep right distance snaps prev");
        check(Spring.gearStep(5f,210f,28f,180f)==-1,"gearStep right velocity flick snaps prev");
        check(Spring.gearStep(-12f,-60f,28f,180f)==0,"gearStep tiny jitter returns 0");
        check(Spring.gearStep(12f,60f,28f,180f)==0,"gearStep tiny right jitter returns 0");
        // 齿轮弹簧在双向切卡与切歌入场时均在 0.40s 内干净收敛，不卡一半
        Spring gear=Spring.fromResponse(0.18f,0.25f,0.90f,0.004f);
        gear.setTarget(1f);gear.velocity=3.6f;
        for(int i=0;i<24;i++)gear.step(1f/60f); // 0.40s
        check(Math.abs(gear.value-1f)<0.02f,"gear detent spring settles within 0.40s");
        Spring gearBack=Spring.fromResponse(-0.22f,0.25f,0.90f,0.004f);
        gearBack.setTarget(-1f);gearBack.velocity=-3.6f;
        for(int i=0;i<24;i++)gearBack.step(1f/60f);
        check(Math.abs(gearBack.value+1f)<0.02f,"gear detent reverse swipe settles within 0.40s");
        Spring slideIn=Spring.fromResponse(0.62f,0.24f,0.88f,0.004f);
        slideIn.setTarget(0f);slideIn.velocity=-2.2f;
        for(int i=0;i<24;i++)slideIn.step(1f/60f);
        check(Math.abs(slideIn.value)<0.008f,"trackSlide settles cleanly to center within 0.40s");
    }
    static void verifyUnifiedSearchAndPlaylists(){
        // 1. 双平台搜索合并：同曲自动合并保留双方 ID，Live 版本保留独立
        List<OnlineTrack> nList=Arrays.asList(
            OnlineTrack.netease(1001L,"晴天","周杰伦","叶惠美",269000,"",false),
            OnlineTrack.netease(1002L,"夜曲 (Live)","周杰伦","演唱会",230000,"",false)
        );
        List<OnlineTrack> qList=Arrays.asList(
            OnlineTrack.qq("0039MnYb0qxYhV","晴天","周杰伦","叶惠美",269800,"",false),
            OnlineTrack.qq("00112233445566","夜曲","周杰伦","十一月的萧邦",226000,"",true)
        );
        UnifiedSearch.Result res=UnifiedSearch.merge(nList,qList);
        check(res.tracks.size()==3&&res.mergedCount==1,"unified search merges identical track and keeps live separate");
        check(res.tracks.get(0).neteaseId==1001L&&res.tracks.get(0).qqMid.equals("0039MnYb0qxYhV"),"merged track retains both platform IDs for auto switch");
        check(res.tracks.get(0).sourceLabel().equals("网易云 · QQ音乐"),"dual source label");

        // 2. 自建歌单 CRUD 与在线歌曲入库
        Library lib=new Library();
        Library.Playlist pl=lib.createPlaylist("通勤精选");
        check(lib.playlists.size()==1&&pl.name.equals("通勤精选"),"create playlist");
        int idx=lib.addOnline(res.tracks.get(0));
        check(idx>=4&&lib.songs.get(idx).hasOnline()&&lib.songs.get(idx).playable(),"online track playable for auto source switch");
        check(lib.songs.get(idx).exportable()==null,"online track never exportable as local MP3");
        check(lib.toggleInPlaylist(pl.id,idx)&&pl.songIds.size()==1,"add song to playlist");
        check(!lib.toggleInPlaylist(pl.id,idx)&&pl.songIds.isEmpty(),"toggle removes song from playlist");
        check(lib.renamePlaylist(pl.id,"夜跑歌单")&&lib.findPlaylist(pl.id).name.equals("夜跑歌单"),"rename playlist");
        check(lib.deletePlaylist(pl.id)&&lib.playlists.isEmpty(),"delete playlist");

        // 3. 外部歌单模型与液态玻璃新面板渲染/命中回归（onlineAction / pickPlaylist / extPlaylist / 歌单总览）
        RemotePlaylist created=new RemotePlaylist(OnlineTrack.Platform.NETEASE,3778678L,"我的私藏","我","",42,false);
        RemotePlaylist sub=new RemotePlaylist(OnlineTrack.Platform.NETEASE,19723756L,"云音乐飙升榜","网易云音乐","",100,true);
        sub.tracks.add(res.tracks.get(0));
        check(created.badge().equals("网易云 · 我创建")&&sub.badge().equals("网易云 · 我收藏"),"remote playlist badges");
        check(created.shareUrl().equals("https://music.163.com/playlist?id=3778678"),"remote playlist share url");

        Studio ui=new Studio(lib);ui.length=32000;
        lib.createPlaylist("通勤精选");
        ui.neteaseBound=true;ui.qqBound=true;
        ui.neteaseCreated.add(created);ui.neteaseSubscribed.add(sub);
        ui.tab=2;ui.filter=2;
        Preview brush=new Preview(new java.awt.image.BufferedImage(412,892,1).createGraphics());
        try{
            ui.draw(brush,412,892,26,14);
            boolean hasNc=false,hasNs=false,hasRefresh=false,hasNew=false;
            for(Studio.Hit h:ui.hits){
                if(h.key.equals("extPl:nc:0"))hasNc=true;
                if(h.key.equals("extPl:ns:0"))hasNs=true;
                if(h.key.equals("refreshExtPl"))hasRefresh=true;
                if(h.key.equals("newPlaylist"))hasNew=true;
            }
            check(hasNc&&hasNs&&hasRefresh&&hasNew,"library playlists tab exposes local, netease created/subscribed, refresh and new");

            ui.pendingOnlineTrack=res.tracks.get(0);
            ui.sheet="onlineAction";ui.renderSheet="onlineAction";ui.sheetOpen=1f;
            ui.draw(brush,412,892,26,14);
            boolean hasPlay=false,hasAdd=false,hasLike=false,hasCache=false;
            for(Studio.Hit h:ui.hits){
                if(h.key.equals("oaPlay"))hasPlay=true;
                if(h.key.equals("oaPlaylist"))hasAdd=true;
                if(h.key.equals("oaLike"))hasLike=true;
                if(h.key.equals("oaCache"))hasCache=true;
            }
            check(hasPlay&&hasAdd&&hasLike&&hasCache,"onlineAction liquid glass sheet exposes all actions");

            ui.sheet="pickPlaylist";ui.renderSheet="pickPlaylist";ui.draw(brush,412,892,26,14);
            boolean hasPick=false;
            for(Studio.Hit h:ui.hits)if(h.key.startsWith("pickPl:"))hasPick=true;
            check(hasPick,"pickPlaylist sheet renders local playlists");

            ui.activeExtPlaylist=sub;ui.sheet="extPlaylist";ui.renderSheet="extPlaylist";ui.draw(brush,412,892,26,14);
            boolean hasAll=false,hasExtDl=false,hasTrack=false;
            for(Studio.Hit h:ui.hits){
                if(h.key.equals("extPlayAll"))hasAll=true;
                if(h.key.equals("extDownload"))hasExtDl=true;
                if(h.key.equals("extTrack:0"))hasTrack=true;
            }
            check(hasAll&&hasExtDl&&hasTrack,"extPlaylist sheet renders play all, download and tracks");
        }finally{brush.g.dispose();}
    }
    static void verifyV050Modules(){
        // 1. Theme 动态强调色与对比度
        check(Theme.accentFor(Theme.ACCENT_CORAL,0)==Theme.CORAL,"coral accent");
        check(Theme.accentFor(Theme.ACCENT_SILVER,1)==Theme.SILVER,"silver accent");
        check(Theme.accentFor(Theme.ACCENT_COVER,1)==Theme.COVER_ACCENT[1],"cover accent follows tone");
        check(Theme.onAccent(0xffffffff)==0xff0d0d11,"dark text on bright accent");

        // 2. Lyrics LRC 解析、乱序排序、多时间戳与译文合并
        Lyrics.Sheet sh=Lyrics.parse("[00:12.50]第二句\n[00:05.00][00:20.00]副歌\n[00:08.5]过渡", "[00:12.50]Line Two");
        check(sh.synced&&sh.lines.size()==4,"lrc parses multi-timestamp and sorts");
        check(sh.indexAt(4900)==-1&&sh.indexAt(5000)==0&&sh.indexAt(13000)==2,"lrc binary index lookup");
        check(sh.lines.get(2).trans.equals("Line Two"),"lrc merges translation");
        check(Lyrics.parse("").isEmpty(),"empty lrc safe");

        // 3. DownloadQueue 状态机（入队/去重/进度/暂停/继续/失败重试/清理已完成）
        DownloadQueue dq=new DownloadQueue();
        DownloadQueue.Task t1=dq.upsertTrack(10L,"A","S","",DownloadOptions.Quality.EXHIGH,DownloadOptions.Format.MP3,true);
        dq.upsertTrack(10L,"A","S","",DownloadOptions.Quality.EXHIGH,DownloadOptions.Format.MP3,true);
        check(dq.items.size()==1,"download queue dedupes identical track/format/quality");
        dq.update(t1.id,DownloadQueue.RUNNING,55,"下载中");
        check(dq.togglePause(t1.id)&&t1.state==DownloadQueue.PAUSED,"download pause toggle");
        check(dq.togglePause(t1.id)&&t1.state==DownloadQueue.QUEUED,"download resume toggle");
        dq.update(t1.id,DownloadQueue.FAILED,0,"网络超时");
        check(dq.failedCount()==1&&dq.retryAllFailed()==1&&t1.state==DownloadQueue.QUEUED,"download retry failed");
        dq.update(t1.id,DownloadQueue.DONE,100,"MP3");
        check(dq.clearCompleted()==1&&dq.items.isEmpty(),"download clear completed");

        // 4. Settings 面板、Downloads 队列面板与 4 段音源条回归
        Library lib=new Library();
        Studio ui=new Studio(lib);ui.length=32000;
        DownloadQueue.Task td=ui.downloadQueue.upsertTrack(2L,"红","S","",DownloadOptions.Quality.EXHIGH,DownloadOptions.Format.MP3,true);
        ui.downloadQueue.update(td.id,DownloadQueue.FAILED,0,"失败");
        Preview brush=new Preview(new java.awt.image.BufferedImage(412,892,1).createGraphics());
        try{
            ui.sheet="settings";ui.renderSheet="settings";ui.sheetOpen=1f;ui.sheetScroll=0f;
            ui.draw(brush,412,892,26,14);
            HashSet<String> sKeys=new HashSet<>();
            for(Studio.Hit h:ui.hits)sKeys.add(h.key);
            check(!sKeys.contains("clearHistory")&&!sKeys.contains("accent:0"),"directory hides destructive and detailed controls");
            for(int section=1;section<=5;section++){
                check(sKeys.contains("settingsSection:"+section),"settings section "+section);
                ui.preferences.select(ui,section);
                ui.draw(brush,412,892,26,14);
                for(Studio.Hit h:ui.hits)sKeys.add(h.key);
                check(ui.at(32,56).equals("dismiss"),"detail back");
                if(section==3){
                    ui.preferences.transition(ui,"sound");
                    ui.sheet="sound";
                    check(ui.preferences.back(ui)&&ui.sheet.equals("settings"),"restore playback details");
                    ui.draw(brush,412,892,26,14);
                    check(ui.hits.stream().anyMatch(t->t.key.equals("sound")),"sound button restored");
                }
                check(ui.preferences.back(ui),"restore directory");
            }
            check(!ui.preferences.back(ui),"directory can close");
            for(String key:Arrays.asList("motion","toggleHaptics","toggleAutoSync","cycleSourceOrder","quality","playOptions","sound","downloadQuality","downloadFormat","settingsDevice","clearHistory","updates","verifyApp"))
                check(sKeys.contains(key),"settings control "+key);
            check(sKeys.contains("accent:0")&&sKeys.contains("accent:1")&&sKeys.contains("accent:2")
                &&sKeys.contains("accounts")&&sKeys.contains("downloads")&&sKeys.contains("clearCache")
                &&sKeys.contains("cycleBioPriority")&&sKeys.contains("undoMerge")&&sKeys.contains("audioMotion")
                &&sKeys.contains("backupExport")&&sKeys.contains("backupImport"),"settings center exposes all sections");
            ui.activeArtist=new studio.flow.provider.ArtistInfo("周杰伦","",6452L,"0025NhlN2yWrP4",Library.NETEASE|Library.QQ);
            ui.activeArtist.neteaseBio="网易云歌手简介测试文本";
            ui.activeArtist.qqBio="QQ 音乐歌手简介测试文本";
            ui.activeArtist.applyMergedTracks(
                Collections.singletonList(studio.flow.provider.OnlineTrack.netease(1,"稻香","周杰伦","魔杰座",223000,"",false)),
                Collections.singletonList(studio.flow.provider.OnlineTrack.qq("Q1","稻香","周杰伦","魔杰座",223400,"",false)));
            ui.sheet="artist";ui.renderSheet="artist";ui.sheetScroll=0f;
            ui.draw(brush,412,892,26,14);
            HashSet<String> aKeys=new HashSet<>();
            for(Studio.Hit h:ui.hits)aKeys.add(h.key);
            check(aKeys.contains("artistPlayAll")&&aKeys.contains("artistTrack:0")&&aKeys.contains("cycleBioPriority"),"artist sheet exposes play, track and bio priority");
            ui.sheet="downloads";ui.renderSheet="downloads";
            ui.draw(brush,412,892,26,14);
            HashSet<String> dKeys=new HashSet<>();
            for(Studio.Hit h:ui.hits)dKeys.add(h.key);
            check(dKeys.contains("pauseDownload")&&dKeys.contains("dlRetryAll")&&dKeys.contains("dlClearDone")
                &&dKeys.contains("dlTask:"+td.id),"downloads sheet exposes queue controls");
        }finally{brush.g.dispose();}
    }
    static void verifyDownloadsPanel(){
        int[][] viewports={{350,660},{412,892},{490,940}};
        for(int[] vp:viewports){
            int vw=vp[0],vh=vp[1];
            Preview brush=new Preview(new java.awt.image.BufferedImage(vw,vh,1).createGraphics());
            try{
                // 1. 空列表：保留批量按钮与添加路径，无任务命中区
                Studio empty=new Studio(new Library());
                empty.sheet="downloads";empty.renderSheet="downloads";empty.sheetOpen=1f;empty.sheetScroll=0f;
                empty.draw(brush,vw,vh,26,14);
                check(hitCenterMatches(empty,"playlist")&&!hitCenterMatches(empty,"exportPlaylist"),"separate online download entry");
                check(hitCenterMatches(empty,"pauseDownload")&&hitCenterMatches(empty,"dlRetryAll")&&hitCenterMatches(empty,"dlClearDone"),
                    "downloads empty batch hits "+vw+"x"+vh);
                check(empty.hits.stream().noneMatch(h->h.key.startsWith("dlTask:")),"downloads empty has no task hits");

                // 2. 单项 + 混合 6 状态 + 长中英文标题 + 多冒号 ID + 进度 0/62/100 + 失败原因
                Studio single=new Studio(new Library());
                DownloadQueue.Task only=new DownloadQueue.Task("ne:1:cache:exhigh:mp3");
                only.title="单曲测试 Single Track";only.artist="艺人";only.state=DownloadQueue.RUNNING;only.progress=62;
                single.downloadQueue.restoreTask(only);
                single.sheet="downloads";single.renderSheet="downloads";single.sheetOpen=1f;single.sheetScroll=0f;
                single.draw(brush,vw,vh,26,14);
                check(hitCenterMatches(single,"dlTask:ne:1:cache:exhigh:mp3"),"downloads single task hit "+vw+"x"+vh);

                Studio mixed=new Studio(new Library());
                String colonId="ne:99:cache:lossless:flac:extra:tag";
                DownloadQueue.Task[] sample={
                    makeTask("ne:10:mp3:std","Queued 超长中英文标题测试 Very Long Track Title For Narrow Layout",DownloadQueue.QUEUED,0,"等待下载"),
                    makeTask("ne:11:mp3:exhigh","Running 正在下载曲目",DownloadQueue.RUNNING,62,"320k"),
                    makeTask("ne:12:flac:lossless","Paused 已暂停",DownloadQueue.PAUSED,0,"已暂停"),
                    makeTask("ne:13:mp3:exhigh","Done 完成任务",DownloadQueue.DONE,100,"MP3"),
                    makeTask(colonId,"Failed 失败任务超长标题测试 Long English Subtitle",DownloadQueue.FAILED,0,"版权或登录态已失效，请重新验证"),
                    makeTask("ne:15:m4a:std","Cancelled 已取消",DownloadQueue.CANCELLED,0,"用户取消")
                };
                for(DownloadQueue.Task tk:sample)mixed.downloadQueue.restoreTask(tk);
                mixed.sheet="downloads";mixed.renderSheet="downloads";mixed.sheetOpen=1f;mixed.sheetScroll=0f;
                mixed.draw(brush,vw,vh,26,14);
                // 滚动到底确保失败与取消任务均能命中且 ID 完整保留（含多冒号）
                for(DownloadQueue.Task tk:sample){
                    boolean found=false;
                    for(float sc=0;sc<=mixed.sheetMax+1f;sc+=60f){
                        mixed.sheetScroll=Math.min(mixed.sheetMax,sc);
                        mixed.draw(brush,vw,vh,26,14);
                        if(hitCenterMatches(mixed,"dlTask:"+tk.id)){found=true;break;}
                        if(sc>=mixed.sheetMax)break;
                    }
                    check(found,"downloads mixed row reachable & hit matches "+tk.id+" @"+vw+"x"+vh);
                }
                // 验证已完成任务的操作文案为「移除记录」
                mixed.sheetScroll=0f;mixed.draw(brush,vw,vh,26,14);
                Studio.Hit doneHit=mixed.hits.stream().filter(h->h.key.equals("dlTask:ne:13:mp3:exhigh")).findFirst().orElse(null);
                check(doneHit==null||"移除记录".equals(doneHit.label),"done task clarifies 移除记录");

                // 3. 400 项长列表：仅注册可见行，滚到底可命中末项，不越界裁剪
                Studio bulk=new Studio(new Library());
                for(int i=0;i<400;i++){
                    DownloadQueue.Task bt=makeTask("ne:"+i+":cache:mp3:std","曲目 "+i+" Long Title",i%6,i%6==3?100:(i%6==1?62:0),i%6==4?"网络超时":"");
                    bulk.downloadQueue.restoreTask(bt);
                }
                bulk.sheet="downloads";bulk.renderSheet="downloads";bulk.sheetOpen=1f;bulk.sheetScroll=0f;
                bulk.draw(brush,vw,vh,26,14);
                long visibleHits=bulk.hits.stream().filter(h->h.key.startsWith("dlTask:")).count();
                check(visibleHits>0&&visibleHits<25,"downloads 400 items only registers visible rows: "+visibleHits);
                check(bulk.sheetMax>2000f,"downloads 400 items computes scrollable range");
                // 滚至最底验证第 400 项可点击且标题/底部不越界
                bulk.sheetScroll=bulk.sheetMax;
                bulk.draw(brush,vw,vh,26,14);
                check(hitCenterMatches(bulk,"dlTask:ne:399:cache:mp3:std"),"downloads 400th item reachable at bottom "+vw+"x"+vh);
                check(bulk.hits.stream().noneMatch(h->h.key.startsWith("dlTask:")&&h.y+h.h<=0),"no task hit above top");
                check(bulk.hits.stream().noneMatch(h->h.key.startsWith("dlTask:")&&h.y>=vh),"no task hit below bottom");
            }finally{brush.g.dispose();}
        }
    }
    private static DownloadQueue.Task makeTask(String id,String title,int state,int progress,String msg){
        DownloadQueue.Task t=new DownloadQueue.Task(id);
        t.title=title;t.artist="Artist";t.state=state;t.progress=progress;t.message=msg;
        return t;
    }
    private static boolean hitCenterMatches(Studio ui,String key){
        for(Studio.Hit h:ui.hits){
            if(key.equals(h.key)){
                return key.equals(ui.at(h.x+h.w*0.5f,h.y+h.h*0.5f));
            }
        }
        return false;
    }
    static void verifyV080(){
        Library lib=new Library();Studio ui=new Studio(lib);ui.tab=1;ui.query="海风";
        ArrayList<Integer> cached=ui.browseItems();
        check(cached==ui.browseItems()&&cached.size()==1,"search result reuse");
        lib.mark(0);check(cached!=ui.browseItems(),"explicit invalidation");
        Library.Song s=new Library.Song("录音","测试","",30000,-1,Library.LOCAL|Library.NETEASE|Library.QQ);
        s.files.add(new Library.FileRef("content://example/0","audio/mpeg",44100,0,320));
        s.files.add(new Library.FileRef("content://example/1","audio/flac",44100,16,0));
        s.neteaseId=12345;s.qqMid="id";
        lib.prefer=3;s.preferredSource=Library.QQ;
        java.util.List<QualityPlan.Choice> opts=QualityPlan.options(lib,s,3);
        check(opts.size()==2&&opts.get(0).index==1&&opts.get(1).index==0,"offline beats song override, descend from lossless");
        opts=QualityPlan.options(lib,s,1);
        check(opts.get(0).provider==2&&opts.get(1).provider==1,"same tier compare providers");
        int rank=-1;
        for(QualityPlan.Choice opt:opts){
            int r=QualityPlan.rank(opt.quality,3);check(r>=rank,"quality fallback is monotone");rank=r;
        }
        check(QualityPlan.tier(new studio.flow.provider.MusicProvider.StreamSource("","hires","mp3",320000,true))==1,"lossy response never marked hi-res");
        check(QualityPlan.tier(new studio.flow.provider.MusicProvider.StreamSource("","lossless","flac",0,true))==2,"provider level respected");
        lib.prefer=1;check(QualityPlan.options(lib,s,3).get(0).index==0,"HD exactly matches");
        s.preferredSource=Library.LOCAL;check(QualityPlan.options(lib,s,2).get(0).provider==0,"explicit local priority");
        lib.add(s);
        long rev=lib.revision;
        check(lib.addOnline(OnlineTrack.netease(12345,"其他名称","测试","",30000,"",false))==4&&lib.songs.size()==5,"provider id reused");
        Lyrics.Sheet timed=Lyrics.parse("[offset:+150]\n[00:01.00]<00:01.00>甲<00:02.00>乙<00:03.00>\n[00:05.1]行二");
        check(timed.lines.size()==2&&timed.lines.get(0).timeMs==850,"LRC offset");
        check(timed.lines.get(0).text.equals("甲乙")&&timed.lines.get(0).cursor(1350,4000)==.5f,"enhanced LRC word timing");
        Lyrics.Sheet pair=Lyrics.parse("[00:00]第一行\n[00:00]First line");
        check(pair.lines.size()==1&&pair.lines.get(0).trans.equals("First line"),"dual timestamp LRC");
        check(timed.indexAt(849)==-1&&timed.indexAt(850)==0&&timed.indexAt(4950)==1,"time boundary");
        check(MediaKind.sniff(new byte[0],0).isEmpty(),"empty input rejected");
        check(MediaKind.sniff("fLaC".getBytes(),4).equals("flac"),"flac identification");
        SoundProfile sound=ui.sound;sound.balance=100;
        check(sound.channel(true)==0&&sound.channel(false)==1,"balance without boost");
        SoundPanel.apply(sound,"audioReset",0);check(sound.balance==0&&!sound.eq&&sound.response(1000)==0,"neutral output");
        for(int i=0;i<20;i++)SoundPanel.apply(sound,"peak",3);
        check(sound.response(1000)==10&&sound.response(100)<1,"PEQ shape and cap");
        for(int i=0;i<20;i++)SoundPanel.apply(sound,"peak",4);
        check(sound.q10==2,"minimum Q");
        Preview b=new Preview(new java.awt.image.BufferedImage(960,960,1).createGraphics());
        try{
            ui.tab=0;ui.player=true;ui.lyricsOpen=true;ui.lyricsSheet=Lyrics.guide(0);ui.position=13500;ui.length=32000;
            for(int[] wh:new int[][]{{350,650},{412,892},{892,456}}){
                ui.sheet="";ui.stage.jump();ui.draw(b,wh[0],wh[1],26,14);
                boolean jump=false,seek=false,audio=false;
                for(Studio.Hit h:ui.hits){
                    float x=h.x+h.w/2,y=h.y+h.h/2;
                    String key=ui.at(x,y);
                    if(key.equals("lyric:13500"))jump=true;
                    if(key.equals("seek"))seek=true;
                    if(key.equals("sound"))audio=true;
                }
                check(jump&&seek&&audio,"lyric, seek and sound targets "+wh[0]);
                ui.stage.move(ui.stage.offset(),-155);ui.stage.release(-500);ui.stage.step(.016f,false);
                check(ui.stage.browsing(),"manual hold");
                for(int i=0;i<300;i++)ui.stage.step(1/60f,false);
                check(!ui.stage.browsing(),"auto follow after hold");
                ui.sheet="sound";ui.draw(b,wh[0],wh[1],26,14);
                check(ui.hits.stream().filter(h->h.key.startsWith("eq:")).count()==10,"ten draggable EQ targets");
            }
            ui.sheet="";ui.lyricsSheet=Lyrics.parse("无时间标记\n允许浏览");
            ui.draw(b,412,892,26,14);
            check(ui.hits.stream().noneMatch(h->h.key.startsWith("lyric:")),"plain lyrics never seek");
            ui.lyricsSheet=Lyrics.EMPTY;ui.draw(b,412,892,26,14);
            check(ui.hits.stream().anyMatch(h->h.key.equals("importLyrics")),"lyric import empty state");
        }finally{b.g.dispose();}
    }
    static void verifyV081(){
        // 1. 关闭播放页轻微回弹曲线必须真实产生微幅下冲 (< 0) 并快速稳态归零
        Spring closePlayer=Spring.fromResponse(1f,0.36f,0.72f,0.002f);
        closePlayer.setTarget(0f);
        float minVal=1f;
        for(int i=0;i<60;i++){closePlayer.step(1f/60f);minVal=Math.min(minVal,closePlayer.value);}
        check(minVal<-0.015f&&minVal>-0.08f&&Math.abs(closePlayer.value)<0.01f,"closing player bounces gently and settles: min="+minVal);

        // 2. 负回弹值在 Studio 中安全传导至底栏且零崩溃，正值与全屏歌词模式渲染完整
        Library lib=new Library();
        Studio ui=new Studio(lib);ui.length=32000;ui.position=13500;ui.lyricsSheet=Lyrics.guide(0);ui.guide=true;
        Preview b=new Preview(new java.awt.image.BufferedImage(412,892,1).createGraphics());
        try{
            ui.player=false;ui.playerOpen=-0.04f;
            ui.draw(b,412,892,26,14);
            check(ui.rawPlayer()<0f&&ui.resolvedPlayer()==0f,"close recoil preserved for dock cushioning");

            // 3. 播放菜单提供一键缓存本曲 / 加入歌单 / 导入歌词
            ui.player=true;ui.playerOpen=1f;ui.sheet="quality";ui.renderSheet="quality";ui.sheetOpen=1f;
            ui.draw(b,412,892,26,14);
            HashSet<String> qKeys=new HashSet<>();
            for(Studio.Hit h:ui.hits)qKeys.add(h.key);
            check(qKeys.contains("cacheCurrent")&&qKeys.contains("addCurrentPlaylist")&&qKeys.contains("importLyrics"),"player menu exposes cache, playlist and lyrics");

            // 4. 歌词拖拽指示线返回目标时间戳，且沉浸全屏歌词提供唤醒热区
            ui.sheet="";ui.renderSheet="";ui.lyricsOpen=true;ui.lyricMix=1f;ui.lyricFocus=0f;ui.stage.jump();
            ui.draw(b,412,892,26,14);
            check(ui.stage.targetTimeMs()==-1,"no guide line when following");
            ui.stage.move(ui.stage.offset(),-126f);ui.stage.step(0.016f,false);
            check(ui.stage.targetTimeMs()>=0,"guide line exposes target timestamp while browsing");
            ui.draw(b,412,892,26,14);
            check(ui.hits.stream().anyMatch(h->h.key.equals("follow")),"follow pill visible during lyric scrub");
            ui.stage.follow();ui.lyricFocus=1f;
            ui.draw(b,412,892,26,14);
            check(ui.hits.stream().anyMatch(h->h.key.equals("wakeLyrics")),"fullscreen zen lyrics wakes on tap");

            // 5. 听感面板旁路、防削波余量与交叉馈送控件可见（减少动态效果已收归设置页）
            ui.lyricFocus=0f;ui.lyricsOpen=false;ui.sheet="sound";ui.renderSheet="sound";ui.sheetScroll=0f;
            ui.draw(b,412,892,26,14);
            check(ui.hits.stream().anyMatch(h->h.key.equals("audioBypass"))
                &&ui.hits.stream().anyMatch(h->h.key.equals("audioHeadroom"))
                &&ui.hits.stream().anyMatch(h->h.key.equals("crossfeed")),"sound panel exposes bypass, headroom and crossfeed on 412x892");
        }finally{b.g.dispose();}
    }
    static void verifyV082(){
        Listening time=new Listening();
        java.time.LocalDate d=java.time.LocalDate.of(2026,12,28);
        java.time.ZoneId zone=java.time.ZoneId.of("Asia/Shanghai");
        long end=d.atStartOfDay(zone).toInstant().toEpochMilli()+45000;
        time.add(end,105000,zone);
        check(time.day(d)==45000&&time.day(d.minusDays(1))==60000,"split at local midnight");
        check(time.range(d.minusDays(1),d)==105000,"inclusive listening days");
        check(Listening.shade(0)==0&&Listening.shade(7200000)==5,"calendar range");
        check(!QualityPlan.complete(45000,220000)&&!QualityPlan.complete(30000,120000),"preview is not a cache");
        check(QualityPlan.complete(207000,210000),"allow small encoder drift");
        DownloadQueue q=new DownloadQueue();DownloadQueue.Task task=new DownloadQueue.Task("ne:1:cache:hd");
        q.enqueueCache(task);q.setPausedAll(true);q.pauseActiveOnStop();
        check(q.find(task.id).state==DownloadQueue.QUEUED,"playlist pause independent of cache");
        Library lib=new Library();Studio u=new Studio(lib);
        RemotePlaylist list=new RemotePlaylist();
        for(int i=0;i<2181;i++)list.tracks.add(OnlineTrack.netease(i+1,"测试 "+i,"艺人","专辑",160000,"",false));
        list.trackCount=list.tracks.size();u.activeExtPlaylist=list;u.extTracksLoading=true;
        Preview b=new Preview(new java.awt.image.BufferedImage(448,1000,1).createGraphics());
        try{
            for(int[] size:new int[][]{{350,650},{360,800},{384,854},{412,892},{448,998}}){
                int w=size[0],h=size[1];u.sheet="extPlaylist";u.sheetScroll=0;
                u.draw(b,w,h,26,14);
                check(u.hits.stream().anyMatch(t->t.key.equals("extTrack:0")),"first page playable while loading");
                check(u.hits.stream().anyMatch(t->t.key.equals("moreextTrack:0")),"separate action menu");
                u.sheetScroll=u.sheetMax;u.draw(b,w,h,26,14);
                check(u.hits.size()<44&&u.hits.stream().anyMatch(t->t.key.equals("extTrack:2180")),"virtualized last row");
                u.sheetScroll=0;u.sheet="playOptions";u.draw(b,w,h,26,14);
                check(u.hits.stream().anyMatch(t->t.key.equals("usb")),"USB control");
                u.sheetScroll=u.sheetMax;u.draw(b,w,h,26,14);
                check(u.hits.stream().anyMatch(t->t.key.equals("offlineSongs")),"scrollable offline link");
                u.sheetScroll=0;u.sheet="calendar";u.draw(b,w,h,26,14);
                check(u.hits.stream().anyMatch(t->t.key.equals("month:-1")),"calendar paging");
                u.sheet="records";u.draw(b,w,h,26,14);
                check(u.hits.stream().anyMatch(t->t.key.equals("saveAlbum")),"collect album");
                u.sheet="queue";u.draw(b,w,h,26,14);
                check(u.hits.stream().anyMatch(t->t.key.equals("moveQueue:0")),"queue handle");
                u.sheet="";u.tab=2;u.filter=4;u.offlineIds.clear();u.offlineIds.add(1);u.sizes.put(1,"2 MB");
                u.draw(b,w,h,26,14);
                check(u.hits.stream().anyMatch(t->t.key.equals("filter:4"))&&u.hits.stream().anyMatch(t->t.key.equals("removeOffline:1")),"cache tab and removal");
            }
        }finally{b.g.dispose();}
    }
    public static void main(String[] args)throws Exception{
        verifyData();Preview.covers=ImageIO.read(new File("app/src/main/assets/covers.png"));
        verifyLinks();
        verifyTrackMatcher();
        verifyMotionAndBugs();
        verifyDownloadOptionsAndDeckContinuity();
        verifyDownloadsPanel();
        verifyUnifiedSearchAndPlaylists();
        verifyV050Modules();
        verifyV080();
        verifyV081();verifyV082();FastPathTest.run();InteractionTest.run();ShelfTest.run();ProfileTest.run();PolishTest.run();EvolutionTest.run();PlaybackPathTest.run();
        for(int[] size:new int[][]{{350,650},{360,800},{384,854},{412,892},{448,998}})verifyLayout(size[0],size[1]);
        verifyInsets(24,48);
        verifyInsets(36,16);
        verifyInsets(46,26);
        System.out.println("PASS "+checks+" assertions including five viewports");
    }
}
