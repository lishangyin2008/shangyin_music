package studio.flow;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import android.net.Uri;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.*;
import studio.flow.Library.Song;
import studio.flow.Library.Playlist;
import studio.flow.auth.AuthManager;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;
import studio.flow.provider.UnifiedSearch;

public final class Main extends Activity {
    Playback media;
    Library lib;
    FlowView canvas;
    final ProfileEditor profileEditor=new ProfileEditor(this);
    Studio ui;
    FrameLayout root;
    EditText field;
    boolean resumed;
    Object backCallback;
    final Handler main=new Handler(Looper.getMainLooper());
    final ExportDialog exportDialog=new ExportDialog(this);
    String pendingPlaylist="",pendingCookie="";
    DownloadOptions.Quality pendingQuality=DownloadOptions.Quality.EXHIGH;
    DownloadOptions.Format pendingFormat=DownloadOptions.Format.ORIGINAL;
    private final AtomicInteger searchGen=new AtomicInteger(0);
    private final Runnable clearStatus=()->{if(ui!=null&&canvas!=null){ui.status="";canvas.syncTargets();}};
    private final Runnable searchDebounce=this::runOnlineSearch;
    final Runnable downloadTick=new Runnable(){public void run(){
        main.removeCallbacks(this);
        if(!resumed||ui==null||canvas==null)return;
        if(DownloadService.running){
            main.removeCallbacks(clearStatus);
            ui.status=DownloadService.status==null?"":DownloadService.status;
            canvas.syncTargets();
            main.postDelayed(this,400);
        }else if(DownloadService.generation>DownloadService.handled){
            DownloadService.handled=DownloadService.generation;
            finishDownload();
        }
    }};
    private final Runnable tick=new Runnable(){public void run(){
        if(!resumed||media==null||canvas==null)return;
        canvas.syncTargets();
        canvas.invalidate();
        if(media.isPlaying()&&ui.player&&ui.sound.reduceMotion)main.postDelayed(this,125);
    }};
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder binder){
            media=((Playback.Local)binder).host();lib=media.lib;
            ui=new Studio(lib);ui.sound=media.rack.profile;
            try{ui.versionLabel=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}
            catch(PackageManager.NameNotFoundException ignored){}
            ui.shelf.mix.day=media.rack.sp.getLong("mix.day",Long.MIN_VALUE);
            ui.shelf.mix.round=Math.max(0,media.rack.sp.getInt("mix.round",0));
            ui.playlistPlatform=Math.max(0,Math.min(3,media.rack.sp.getInt("playlistPlatform",0)));
            ui.foldedPlaylists=media.rack.sp.getInt("foldedPlaylists",0)&63;
            for(int i=0;i<2;i++)ui.shelf.modes[i]=Math.max(0,Math.min(2,media.rack.sp.getInt("shelf.mode."+i,0)));
            for(int i=SearchPage.HISTORY_LIMIT-1;i>=0;i--)
                SearchPage.remember(ui.recentQueries,media.rack.sp.getString("search.recent."+i,""));
            MotionEditor.load(ui,media.rack.sp);
            ui.folderId=media.rack.sp.getString("quickFolder","");
            BookmarkStore.load(media.rack.sp,ui.bookmarks);
            canvas=new FlowView(Main.this,ui);
            profileEditor.load();
            syncAccountFlag();
            root.removeAllViews();root.addView(canvas);
            media.changed=()->{if(ui.tab==2&&ui.filter==4&&lastCacheRevision!=StreamCache.revision)rebuildOffline();main.removeCallbacks(tick);tick.run();};
            canvas.requestApplyInsets();
            main.removeCallbacks(downloadTick);downloadTick.run();
            if(!State.lastLoadMessage.isEmpty()){
                String msg=State.lastLoadMessage;State.lastLoadMessage="";
                notice(msg);
            }
            if(awaiting!=null){Runnable r=awaiting;awaiting=null;r.run();}
        }
        public void onServiceDisconnected(ComponentName n){media=null;}
    };
    void syncPrefsToUi(){
        if(ui==null)return;
        Prefs p=Prefs.get(this);
        AuthManager am=AuthManager.get(this);
        ui.accentMode=p.accentMode;
        ui.hapticsEnabled=p.hapticsEnabled;
        ui.autoSyncPlaylists=p.autoSyncPlaylists;
        ui.backupStatusText=CatalogDb.get(this).isReadOnly()?"资料库只读":"资料库保存在本机";
        ui.globalSourceOrder=p.globalSourceOrder;
        ui.artistBioPriority=p.artistBioPriority;
        ui.defaultQualityLabel=DownloadOptions.Quality.fromKey(p.defaultQualityKey).label.split(" · ")[0];
        ui.defaultFormatLabel=DownloadOptions.Format.fromKey(p.defaultFormatKey).label.split("（")[0];
        ui.neteaseBadge=am.badge(OnlineTrack.Platform.NETEASE);
        ui.qqBadge=am.badge(OnlineTrack.Platform.QQ);
        ui.downloadQueue=p.downloadQueue;
        ui.downloadRunning=DownloadService.running;
        ui.downloadPaused=DownloadService.paused;
        if(media!=null){
            SharedPreferences sp=media.rack.sp;
            ui.directPlay=sp.getBoolean("directPlay",true);ui.lyricDelay=sp.getInt("lyricDelay",2200);
            ui.translation=sp.getBoolean("lyricTranslation",true);ui.fontStep=sp.getInt("lyricSize",1);
            ui.limit=sp.getLong("storageLimit",0L);
            ui.albums.clear();ui.albums.addAll(sp.getStringSet("albums",Collections.emptySet()));
            ui.listening=media.log.data;
            long bytes=media.tempBytes;
            ui.cacheSizeText=String.format(Locale.ROOT,"%.1f MB",bytes/(1024.0*1024.0));
            long offBytes=media.offlineAudioBytes();
            ui.offlineCacheText=String.format(Locale.ROOT,"%.1f MB",offBytes/(1024.0*1024.0));
        }
    }
    private long lastExtSyncKey=-1;
    void syncAccountFlag(){
        if(ui==null)return;
        AuthManager am=AuthManager.get(this);
        boolean nb=am.hasAccount(OnlineTrack.Platform.NETEASE);
        boolean qb=am.hasAccount(OnlineTrack.Platform.QQ);
        ui.neteaseBound=nb;
        ui.qqBound=qb;
        ui.accountActive=nb||qb;
        syncPrefsToUi();
        long syncKey=am.accountRevision();
        if(media!=null)media.accountChanged(syncKey);
        if(media!=null&&!media.offline()&&syncKey!=lastExtSyncKey){
            lastExtSyncKey=syncKey;
            invalidateOnline();
            ui.extPlaylistStatus="";
            if((nb||qb)&&Prefs.get(this).autoSyncPlaylists)loadExternalPlaylists(true);
        }
    }
    private final ExecutorService feeds=Executors.newFixedThreadPool(2),lists=Executors.newFixedThreadPool(2);
    private final ExecutorService pages=Executors.newFixedThreadPool(2),search=Executors.newSingleThreadExecutor();
    private Future<?> loading;
    private NetworkGate.Scope pageRequests;
    private Netease.Recent recentTracks=new Netease.Recent();
    private void stopPages(){
        if(pageRequests!=null)pageRequests.cancel();
        if(loading!=null)loading.cancel(true);
        pageRequests=null;loading=null;
    }
    private int syncGeneration,pageGeneration,syncPending;
    private RemotePlaylist inFlight,queueOrigin,pendingOrigin;
    private int queued;
    private long queueRevision;
    private final Set<RemotePlaylist> finished=Collections.newSetFromMap(new WeakHashMap<>());
    private void invalidateOnline(){
        syncGeneration++;pageGeneration++;stopSearch();
        stopPages();recentTracks=new Netease.Recent();finished.clear();
        inFlight=null;queueOrigin=null;pendingOrigin=null;
        ui.neteaseCreated.clear();ui.neteaseSubscribed.clear();ui.qqPlaylists.clear();ui.qqSubscribed.clear();
        ui.shelf.mix.invalidate();
        ui.fusion.clear();ui.bookmarks.clearDetails();ui.feed.clear();ui.extLoading=false;ui.extTracksLoading=false;ui.activeExtPlaylist=null;
        ui.onlineResults.clear();ui.pendingOnlineTrack=null;
        if("extPlaylist".equals(ui.sheet)||"onlineAction".equals(ui.sheet))showSheet("");
    }
    private boolean validSync(int generation){
        return generation==syncGeneration&&!isDestroyed()&&media!=null&&!media.offline();
    }
    private void loadExternalPlaylists(boolean force){
        if(media==null||media.offline()||ui==null||isDestroyed()||ui.extLoading)return;
        if(force)recentTracks=new Netease.Recent();
        final int generation=++syncGeneration;
        syncPending=0;
        for(OnlineTrack.Platform platform:new OnlineTrack.Platform[]{OnlineTrack.Platform.NETEASE,OnlineTrack.Platform.QQ}){
            final String auth=AuthManager.get(this).cookie(platform);
            if(auth.isEmpty())continue;
            boolean ne=platform==OnlineTrack.Platform.NETEASE;
            syncPending++;
            lists.execute(NetworkGate.scoped(()->{
                ArrayList<RemotePlaylist> found=new ArrayList<>();
                try{found.addAll(ne?Netease.userPlaylists(auth):QqMusic.userPlaylists(auth));}catch(Exception ignored){}
                main.post(()->{
                    if(!validSync(generation))return;
                    if(!found.isEmpty()){
                        if(ne){ui.neteaseCreated.clear();ui.neteaseSubscribed.clear();}
                        else {ui.qqPlaylists.clear();ui.qqSubscribed.clear();}
                        for(RemotePlaylist rp:found)(ne?(rp.subscribed?ui.neteaseSubscribed:ui.neteaseCreated):(rp.subscribed?ui.qqSubscribed:ui.qqPlaylists)).add(rp);
                    }else notice((ne?"网易云":"QQ 音乐")+"未返回歌单，请检查登录状态");
                    ui.extLoading=--syncPending>0;
                    ui.extPlaylistStatus=ui.extLoading?"正在同步…":"";
                    canvas.invalidate();
                });
            }));
            feeds.execute(NetworkGate.scoped(()->{
                List<RemotePlaylist> picks=ne?Netease.discover(auth):QqMusic.discover(auth);
                main.post(()->{
                    if(!validSync(generation)||picks.isEmpty())return;
                    ui.feed.removeIf(p->p.platform==platform);ui.feed.addAll(picks);
                    ui.feed.sort(Comparator.comparingInt(p->p.id==0?0:1));
                    canvas.invalidate();
                });
            }));
        }
        ui.extLoading=syncPending>0;ui.extPlaylistStatus=ui.extLoading?"正在同步外部歌单…":"";
        if(!ui.extLoading&&force)notice("先绑定网易云或 QQ 音乐");
        canvas.invalidate();
    }
    void openExternalPlaylist(String spec){
        if(media.offline()){notice("仅本地模式已开启");return;}
        int sep=spec.indexOf(':');if(sep<0)return;
        String group=spec.substring(0,sep);int idx;
        try{idx=Integer.parseInt(spec.substring(sep+1));}catch(NumberFormatException ignored){return;}
        List<RemotePlaylist> src="saved".equals(group)?ui.bookmarks.items:"nc".equals(group)?ui.neteaseCreated:"ns".equals(group)?ui.neteaseSubscribed:"feed".equals(group)?ui.feed:"qs".equals(group)?ui.qqSubscribed:ui.qqPlaylists;
        if(idx<0||idx>=src.size())return;
        RemotePlaylist rp=src.get(idx);ui.activeExtPlaylist=rp;
        ui.extTracksLoading=inFlight==rp;showSheet("extPlaylist");
        ui.extRetry=false;
        if(inFlight==rp||(finished.contains(rp)&&!"saved".equals(group))||("feed".equals(group)&&rp.id==0))return;
        loadTracks(rp);
    }
    void loadTracks(RemotePlaylist rp){
        if(media==null||media.offline()||rp==null||rp==inFlight)return;
        ui.extRetry=false;finished.remove(rp);
        stopPages();
        final NetworkGate.Scope requests=pageRequests=new NetworkGate.Scope();
        final Netease.Recent recent=recentTracks;
        final int generation=++pageGeneration;
        String auth=AuthManager.get(this).cookie(rp.platform);
        inFlight=rp;ui.extTracksLoading=true;
        loading=pages.submit(requests.wrap(()->{
            Netease.Page callback=new Netease.Page(){
                int offset;
                public void append(List<OnlineTrack> batch,int total,boolean complete)throws java.io.IOException{
                    NetworkGate.check();
                    final int start=offset;offset+=batch.size();
                    main.post(()->{
                        if(generation!=pageGeneration||isDestroyed()||media==null||media.offline())return;
                        if(start==0){rp.tracks.clear();if(queueOrigin==rp)queued=0;}
                        rp.tracks.addAll(batch);rp.trackCount=total;
                        rp.useTrackCover(batch);
                        if(complete){
                            ui.shelf.mix.invalidate();
                            finished.add(rp);rp.syncedAt=System.currentTimeMillis();
                            if(ui.bookmarks.update(rp))BookmarkStore.save(media.rack.sp,ui.bookmarks);
                        }
                        if(queueOrigin==rp)extendQueue(rp);
                        canvas.invalidate();
                    });
                }
            };
            String problem="";
            try{
                if(rp.platform==OnlineTrack.Platform.QQ)QqMusic.pages(rp,auth,callback);
                else Netease.playlist(String.valueOf(rp.id),PlaylistLink.cookie(auth),callback,recent);
            }catch(Exception e){problem=NetworkGate.reason(e);}
            finally{requests.cancel();}
            String error=problem;
            main.post(()->{
                if(generation!=pageGeneration||isDestroyed()||media==null)return;
                inFlight=null;
                exportDialog.loaded(rp,error);
                if(ui.activeExtPlaylist==rp){
                    ui.extTracksLoading=false;
                    ui.extRetry=!error.isEmpty();
                    if(ui.extRetry)notice(error+" · 可点重试");
                    else if(rp.tracks.size()<rp.trackCount)notice("平台返回 "+rp.tracks.size()+" / "+rp.trackCount+" 首");
                    canvas.invalidate();
                }
            });
        }));
    }
    private void chooseTrack(OnlineTrack track,RemotePlaylist origin,boolean menu){
        pendingOrigin=origin;ui.pendingOnlineTrack=track;
        SharedPreferences sp=media.rack.sp;
        boolean first=!sp.getBoolean("seenPlaybackOptions",false);
        if(!menu&&first)sp.edit().putBoolean("seenPlaybackOptions",true).apply();
        if(menu||first||!ui.directPlay)showSheet("onlineAction");else playOnline();
    }
    private void playOnline(){
        if(ui.pendingOnlineTrack==null)return;
        int id=lib.addOnline(ui.pendingOnlineTrack);if(id<0)return;
        lib.setQueue(Collections.singletonList(id));queueRevision=lib.queueVersion;
        queueOrigin=pendingOrigin;queued=0;
        media.play(id);showSheet("");ui.player=true;
        if(queueOrigin!=null)extendQueue(queueOrigin);else media.store();
    }
    private boolean extending;
    private final ArrayList<Integer> assembled=new ArrayList<>();
    private void extendQueue(RemotePlaylist p){
        if(extending||media==null||queueOrigin!=p||queueRevision!=lib.queueVersion)return;
        if(queued==0)assembled.clear();
        long end=System.nanoTime()+2000000;
        do{
            if(queued>=p.tracks.size())break;
            int i=lib.addOnline(p.tracks.get(queued++));
            if(i>=0&&lib.songs.get(i).playable())assembled.add(i);
        }while(System.nanoTime()<end);
        if(lib.dirty.size()>=64)CatalogDb.get(this).save(lib,false);
        if(queued<p.tracks.size()){
            extending=true;
            main.postDelayed(()->{extending=false;if(queueOrigin!=null)extendQueue(queueOrigin);},12);
        }else if(assembled.contains(lib.current)){
            lib.setQueue(assembled);queueRevision=lib.queueVersion;media.queueChanged();
            if(inFlight!=p||finished.contains(p))media.store();
            media.refresh();
        }
    }
    GradientDrawable pillBg(int fillColor,int strokeColor,float radiusDp){
        float d=getResources().getDisplayMetrics().density;
        GradientDrawable gd=new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusDp*d);
        if(strokeColor!=0)gd.setStroke((int)Math.max(1,d),strokeColor);
        return gd;
    }
    void styleGlassDialog(android.app.AlertDialog dialog){
        dialog.show();
        float d=getResources().getDisplayMetrics().density;
        if(dialog.getWindow()!=null){
            dialog.getWindow().setBackgroundDrawable(pillBg(0xf4141419,0x28ffffff,22f));
            WindowManager.LayoutParams lp=dialog.getWindow().getAttributes();
            lp.dimAmount=0.68f;
            dialog.getWindow().setAttributes(lp);
        }
        int titleId=getResources().getIdentifier("alertTitle","id","android");
        TextView tv=titleId>0?dialog.findViewById(titleId):null;
        if(tv!=null){tv.setTextColor(Theme.TEXT_PRIMARY);tv.setTypeface(Typeface.DEFAULT_BOLD);}
        TextView msg=dialog.findViewById(android.R.id.message);
        if(msg!=null)msg.setTextColor(Theme.TEXT_SECONDARY);
        int acc=ui!=null?ui.accent():Theme.SILVER;
        Button pos=dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE);
        Button neg=dialog.getButton(android.app.AlertDialog.BUTTON_NEGATIVE);
        Button neu=dialog.getButton(android.app.AlertDialog.BUTTON_NEUTRAL);
        if(pos!=null){pos.setTextColor(acc);pos.setAllCaps(false);pos.setTypeface(Typeface.DEFAULT_BOLD);}
        if(neg!=null){neg.setTextColor(Theme.TEXT_SECONDARY);neg.setAllCaps(false);}
        if(neu!=null){neu.setTextColor(acc);neu.setAllCaps(false);}
        if(pos!=null)pos.setPadding((int)(14*d),(int)(8*d),(int)(14*d),(int)(8*d));
    }
    int lyricSong=-1;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        AuthManager.get(this);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE|
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        if(Build.VERSION.SDK_INT>=29)getWindow().setNavigationBarContrastEnforced(false);
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        root=new FrameLayout(this);root.setBackgroundColor(0xff0b101a);setContentView(root);
        pendingQuality=DownloadOptions.Quality.fromKey(Prefs.get(this).defaultQualityKey);
        pendingFormat=DownloadOptions.Format.fromKey(Prefs.get(this).defaultFormatKey);
        if(state!=null){
            lyricSong=state.getInt("lyricSong",-1);
            pendingPlaylist=state.getString("pendingPlaylist","");
            pendingQuality=DownloadOptions.Quality.fromKey(state.getString("pendingQuality","exhigh"));
            pendingFormat=DownloadOptions.Format.fromKey(state.getString("pendingFormat","original"));
        }
        if(Build.VERSION.SDK_INT>=33){
            android.window.OnBackInvokedCallback cb=this::handleBack;
            backCallback=cb;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,cb);
        }
        bindService(new Intent(this,Playback.class),connection,BIND_AUTO_CREATE);
    }
    @Override protected void onSaveInstanceState(Bundle out){
        super.onSaveInstanceState(out);
        out.putInt("lyricSong",lyricSong);
        if(!pendingPlaylist.isEmpty())out.putString("pendingPlaylist",pendingPlaylist);
        out.putString("pendingQuality",pendingQuality.apiLevel);
        out.putString("pendingFormat",pendingFormat.key);
    }
    @Override protected void onResume(){super.onResume();resumed=true;syncAccountFlag();if(canvas!=null)canvas.freeze(false);tick.run();main.removeCallbacks(downloadTick);downloadTick.run();}
    @Override protected void onPause(){resumed=false;if(canvas!=null)canvas.freeze(true);main.removeCallbacks(tick);main.removeCallbacks(downloadTick);super.onPause();}
    @Override protected void onDestroy(){
        exportDialog.destroy();
        syncGeneration++;pageGeneration++;stopSearch();
        stopPages();
        lists.shutdownNow();feeds.shutdownNow();pages.shutdownNow();search.shutdownNow();
        main.removeCallbacksAndMessages(null);
        if(Build.VERSION.SDK_INT>=33&&backCallback!=null){
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback)backCallback);
            backCallback=null;
        }
        if(media!=null)media.changed=null;
        unbindService(connection);super.onDestroy();
    }
    void handleBack(){
        if(ui==null){finish();return;}
        if(field!=null)endInput();
        else if(!ui.sheet.isEmpty())closeLevel();
        else if(ui.player)ui.player=false;
        else if(ui.tab==Navigation.SEARCH&&ui.searchPage.back(ui))canvas.scroller.forceFinished(true);
        else if(ui.tab!=0){
            if(ui.tab==Navigation.SEARCH)clearSearch();
            ui.navigation.back(ui);
        }
        else{finish();return;}
        if(canvas!=null)canvas.syncTargets();
    }
    @Override public void onBackPressed(){
        if(ui==null){super.onBackPressed();return;}
        if(field!=null||!ui.sheet.isEmpty()||ui.player||(ui.tab==1&&!ui.query.isEmpty())||ui.tab!=0){
            handleBack();
        }else{
            super.onBackPressed();
        }
    }
    private final java.util.concurrent.atomic.AtomicInteger artistGen=new java.util.concurrent.atomic.AtomicInteger();
    private NetworkGate.Scope searchScope;
    private Future<?> searchTask;
    private void stopSearch(){
        main.removeCallbacks(searchDebounce);
        searchGen.incrementAndGet();
        if(searchScope!=null)searchScope.cancel();
        if(searchTask!=null)searchTask.cancel(true);
        searchScope=null;searchTask=null;
        if(ui==null)return;
        ui.searchPage.loading=false;
        ui.onlineResults.clear();ui.artistResults.clear();ui.onlineStatus="";
    }
    private void clearSearch(){
        stopSearch();ui.query="";ui.searchPage.reset(ui);
        if(field!=null&&!field.getText().toString().isEmpty())field.setText("");
    }
    private void updateQuery(String term){
        canvas.scroller.forceFinished(true);
        ui.query=term.replace('　',' ');ui.searchPage.reset(ui);
        scheduleOnlineSearch();canvas.invalidate();
    }
    private void scheduleOnlineSearch(){
        stopSearch();
        if(ui==null||!ui.searchPage.canSearchOnline(ui)||media==null||media.offline())return;
        ui.onlineStatus="等待输入";ui.searchPage.loading=true;
        main.postDelayed(searchDebounce,350);
    }
    private void runOnlineSearch(){
        if(media==null||media.offline()||ui==null||isDestroyed()||!ui.searchPage.canSearchOnline(ui))return;
        final String q=ui.query.trim();
        final int gen=searchGen.incrementAndGet(),source=ui.source;
        final boolean artists=ui.searchPage.type==SearchPage.ARTIST;
        final boolean ne=source==0||source==Library.NETEASE,qq=source==0||source==Library.QQ;
        AuthManager am=AuthManager.get(this);
        final String nCookie=ne?am.cookie(OnlineTrack.Platform.NETEASE):"";
        final String qCookie=qq?am.cookie(OnlineTrack.Platform.QQ):"";
        final NetworkGate.Scope scope=searchScope=new NetworkGate.Scope();
        ui.onlineStatus="正在检索"+(ne&&qq?"双平台":ne?"网易云":"QQ 音乐");
        canvas.invalidate();
        searchTask=search.submit(scope.wrap(()->{
            if(scope.cancelled)return;
            List<OnlineTrack> tracks=new ArrayList<>();
            List<studio.flow.provider.ArtistInfo> names=new ArrayList<>();
            String status;
            if(artists){
                AtomicInteger errors=new AtomicInteger();
                names.addAll(UnifiedSearch.searchArtistsBoth(q,6,
                    (kw,lim)->{
                        if(!ne)return Collections.emptyList();
                        try{return scope.io(()->Netease.searchArtists(kw,lim,nCookie));}
                        catch(Exception e){errors.incrementAndGet();throw e;}
                    },
                    (kw,lim)->{
                        if(!qq)return Collections.emptyList();
                        try{return scope.io(()->QqMusic.searchArtists(kw,lim,qCookie));}
                        catch(Exception e){errors.incrementAndGet();throw e;}
                    }));
                status=errors.get()==0?"歌手":errors.get()==(ne&&qq?2:1)?"在线暂不可用":"部分平台暂不可用";
            }else{
                UnifiedSearch.Result res=UnifiedSearch.searchSongs(q,
                    ()->ne?scope.io(()->Netease.search(q,15,nCookie)):Collections.emptyList(),
                    ()->qq?scope.io(()->QqMusic.search(q,15,qCookie)):Collections.emptyList());
                tracks.addAll(res.tracks);
                status=ne&&qq?res.statusLine():!(ne?res.neteaseError:res.qqError).isEmpty()?"在线暂不可用":
                    (ne?"网易云":"QQ 音乐");
            }
            if(scope.cancelled)return;
            main.post(()->{
                if(isDestroyed()||ui==null||gen!=searchGen.get()||media==null||media.offline())return;
                ui.onlineResults.clear();ui.onlineResults.addAll(tracks);
                ui.artistResults.clear();ui.artistResults.addAll(names);
                ui.onlineStatus=status;ui.searchPage.loading=false;
                canvas.invalidate();
            });
        }));
    }
    private void openArtistPage(studio.flow.provider.ArtistInfo seed){
        if(seed==null){notice("暂无歌手信息");return;}
        if(media==null||media.offline()){notice("离线模式无法加载在线歌手详情");return;}
        final int gen=artistGen.incrementAndGet();
        ui.activeArtist=seed.copy();
        ui.artistLoading=true;
        ui.artistBioExpanded=false;
        ui.sheetScroll=0;
        showSheet("artist");
        AuthManager am=AuthManager.get(this);
        final String nCookie=am.cookie(OnlineTrack.Platform.NETEASE);
        final String qCookie=am.cookie(OnlineTrack.Platform.QQ);
        final studio.flow.provider.ArtistInfo seedCopy=seed.copy();
        search.execute(NetworkGate.scoped(()->{
            studio.flow.provider.ArtistInfo target=seedCopy;
            // 若是从单曲卡片跳入且尚未取得双平台 ID，先按歌手名聚合
            if(target.neteaseId<=0&&target.qqMid.isEmpty()&&!target.name.isEmpty()){
                List<studio.flow.provider.ArtistInfo> matched=UnifiedSearch.searchArtistsBoth(target.name,4,
                    (kw,lim)->Netease.searchArtists(kw,lim,nCookie),
                    (kw,lim)->QqMusic.searchArtists(kw,lim,qCookie));
                if(!matched.isEmpty())target=matched.get(0);
            }
            final studio.flow.provider.ArtistInfo detail=UnifiedSearch.loadArtistDetailBoth(target,
                (neId,unused)->Netease.artistDetail(neId,nCookie),
                (unused,qqMid)->QqMusic.artistDetail(qqMid,qCookie));
            main.post(()->{
                if(isDestroyed()||ui==null||gen!=artistGen.get())return;
                ui.activeArtist=detail;
                ui.artistLoading=false;
                if(canvas!=null)canvas.invalidate();
            });
        }));
    }
    private void saveQueries(){
        SharedPreferences.Editor e=media.rack.sp.edit();
        for(int i=0;i<SearchPage.HISTORY_LIMIT;i++){
            if(i<ui.recentQueries.size())e.putString("search.recent."+i,ui.recentQueries.get(i));
            else e.remove("search.recent."+i);
        }
        e.apply();
    }
    private void rememberQuery(){
        SearchPage.remember(ui.recentQueries,ui.query);
        saveQueries();
    }
    private void input(){
        if(field!=null){field.requestFocus();keyboard(true);return;}
        field=new EditText(this);field.setSingleLine();field.setHint(ui.searchPage.hint());field.setContentDescription("搜索关键词");
        field.setTextColor(Color.WHITE);field.setHintTextColor(Studio.SECOND);field.setBackgroundColor(0);
        field.setPadding(0,0,0,0);field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);field.setText(ui.query);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,14.5f*canvas.scale);field.setSelection(field.length());
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        float scale=canvas.scale;
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams((int)((ui.w-134)*scale),(int)(48*scale));
        p.leftMargin=(int)(65*scale);p.topMargin=(int)((ui.top+67)*scale);
        field.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable e){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                updateQuery(s.toString());
            }
        });
        field.setOnEditorActionListener((v,action,e)->{
            main.removeCallbacks(searchDebounce);
            rememberQuery();
            if(ui.searchPage.loading&&searchScope==null)runOnlineSearch();
            endInput();
            return true;
        });
        ui.editing=true;root.addView(field,p);field.requestFocus();field.post(()->keyboard(true));canvas.invalidate();
    }
    void endInput(){
        if(field==null)return;
        keyboard(false);ui.editing=false;root.removeView(field);field=null;if(canvas!=null)canvas.invalidate();
    }
    private void keyboard(boolean visible){
        if(field==null)return;
        InputMethodManager im=getSystemService(InputMethodManager.class);
        if(im==null)return;
        if(visible)im.showSoftInput(field,InputMethodManager.SHOW_IMPLICIT);
        else im.hideSoftInputFromWindow(field.getWindowToken(),0);
    }
    private void closeLevel(){
        if(ui.menus.back(ui)||ui.preferences.back(ui)){
            syncPrefsToUi();
            canvas.scroller.forceFinished(true);
            canvas.syncTargets();
        }else showSheet("");
    }
    void showSheet(String name){
        if(canvas!=null)canvas.scroller.forceFinished(true);
        ui.menus.transition(ui.sheet,name);
        ui.preferences.transition(ui,name);
        if(!name.isEmpty()){ui.sheet=name;ui.renderSheet=name;ui.sheetScroll=0;ui.sheetMax=0;}
        else{ui.sheet="";}
        if(canvas!=null)canvas.syncTargets();
    }
    void notice(String message){
        if(ui==null||canvas==null)return;
        ui.status=message;canvas.syncTargets();
        main.removeCallbacks(clearStatus);main.postDelayed(clearStatus,3000);
    }
    void finishDownload(){
        if(ui==null||media==null||isDestroyed())return;
        ArrayList<Song> done=DownloadService.takeResults();
        for(Song s:done){
            int j=lib.add(s);Song record=lib.songs.get(j);
            if(!record.demo())record.art=-1-j;
            Bitmap bm=Files.art.get(s);
            if(bm!=null)Files.art.put(record,bm);
        }
        media.store();
        ui.status="";
        if(!done.isEmpty()&&ui.tab==Navigation.MINE&&ui.filter==4)rebuildOffline();
        canvas.syncTargets();
        String title=DownloadService.reportTitle.isEmpty()?"任务完成":DownloadService.reportTitle;
        String message=DownloadService.report.isEmpty()?"任务已结束":DownloadService.report;
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("知道了",null).show();
    }
    private void retryDownloads(String id,boolean resume){
        if(media.offline()){notice("仅本地模式已开启");return;}
        if(DownloadService.running){notice("请等待本批任务结束");return;}
        DownloadQueue queue=Prefs.get(this).downloadQueue;
        DownloadQueue.Task first=null;ArrayList<Long> ids=new ArrayList<>();
        for(DownloadQueue.Task t:queue.snapshot()){
            if(t.cache())continue;
            if(id!=null&&!id.equals(t.id))continue;
            if(id==null&&(resume?t.state!=DownloadQueue.PAUSED&&t.state!=DownloadQueue.QUEUED:t.state!=DownloadQueue.FAILED))continue;
            if(first==null)first=t;
            if(first.directory.equals(t.directory)&&first.playlistInput.equals(t.playlistInput)&&
               first.qualityKey.equals(t.qualityKey)&&first.formatKey.equals(t.formatKey))ids.add(t.trackId);
        }
        if(first==null){notice(resume?"没有待继续的任务":"没有失败任务");return;}
        Uri folder=Uri.parse(first.directory);boolean allowed=false;
        for(UriPermission p:getContentResolver().getPersistedUriPermissions())
            if(p.isWritePermission()&&p.getUri().equals(folder))allowed=true;
        if(!allowed){pendingPlaylist=first.playlistInput;notice("请重新选择输出目录");dialogs.playlistPrompt();return;}
        long[] selected=new long[ids.size()];
        for(int i=0;i<selected.length;i++)selected[i]=ids.get(i);
        if(DownloadService.startPlaylist(this,first.playlistInput,AuthManager.get(this).cookie(OnlineTrack.Platform.NETEASE),
                folder,DownloadOptions.Quality.fromKey(first.qualityKey),DownloadOptions.Format.fromKey(first.formatKey),selected)){
            askNotify();main.removeCallbacks(downloadTick);downloadTick.run();
        }else notice("任务未启动，请重试");
    }
    void keepTree(Uri tree){
        try{getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(Exception ignored){}
    }
    ArrayList<Uri> collectUris(Intent intent){
        ArrayList<Uri> uris=new ArrayList<>();
        ClipData clips=intent.getClipData();
        if(clips!=null){
            for(int i=0;i<clips.getItemCount();i++)if(clips.getItemAt(i).getUri()!=null)uris.add(clips.getItemAt(i).getUri());
        }else if(intent.getData()!=null)uris.add(intent.getData());
        return uris;
    }
    void askNotify(){
        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},101);
    }
    final MusicDialogs dialogs=new MusicDialogs(this);
    void pickPlaylistForSong(final int songIdx){
        if(songIdx<0||songIdx>=lib.songs.size())return;
        ui.pendingPickSongIdx=songIdx;
        showSheet("pickPlaylist");
    }

    /** 打开在线歌曲液态玻璃底部操作面板（替代系统灰框对话框）。 */
    void onlineActionPrompt(int idx,boolean menu){
        ArrayList<OnlineTrack> shown=ui.filteredOnline();
        if(idx<0||idx>=shown.size())return;
        chooseTrack(shown.get(idx),null,menu);
    }

    private void openQueue(int id,List<Integer> from){
        if(id<0||id>=lib.songs.size()||!lib.songs.get(id).playable()){notice("清单记录还没有匹配的本地或在线音源");return;}
        lib.setQueue(from);media.play(id);showSheet("");
    }
    private long lastCacheRevision=-1;
    private void rebuildOffline(){
        lastCacheRevision=StreamCache.revision;
        ui.offlineIds.clear();ui.sizes.clear();
        for(int i=0;i<lib.songs.size();i++){
            StreamCache.Entry e=StreamCache.get(lib.songs.get(i));if(e==null)continue;
            ui.offlineIds.add(i);ui.sizes.put(i,String.format(Locale.ROOT,"%.1f MB · %s",e.bytes/1048576.0,QualityPlan.NAMES[e.tier]));
        }
    }
    private void rebuildRecords(){
        ui.collection.closeDrawer();
        ui.sleeves.clear();
        Set<String> saved=new HashSet<>(ui.albums);
        for(int i=0;i<lib.songs.size()&&!saved.isEmpty();i++){
            if(saved.remove(CollectionView.key(lib.songs.get(i))))ui.sleeves.add(i);
        }
        ui.shelf.sortAlbums(ui);
    }
    private void askUsb(){
        if(media.usb.enabled){media.usb.enable(false);return;}
        if(Build.VERSION.SDK_INT<34){notice("USB 直通请求需要 Android 14 或更高版本");return;}
        styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("请求 USB 原样输出")
            .setMessage("请先调低耳放音量。设备支持时将请求 Bit-Perfect 并旁路应用音效。部分设备需要用硬件调音量。系统不支持时使用正常混音。")
            .setPositiveButton("已调低，开启",(d,i)->{if(media!=null)media.usb.enable(true);})
            .setNegativeButton("取消",null).create());
    }
    private boolean preparingMix;
    private String pendingExportCsv="";
    private void startExportCsv(String fileName,String csv){
        pendingExportCsv=csv==null?"":csv;
        Intent it=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        it.addCategory(Intent.CATEGORY_OPENABLE);
        it.setType("text/csv");
        it.putExtra(Intent.EXTRA_TITLE,fileName);
        try{startActivityForResult(it,14);}catch(Exception e){notice("无法打开文件保存器");}
    }
    private void writeBackToNetease(List<Long> candidates,int missingCount,Runnable afterSuccess){
        if(media.offline()){notice("仅本地模式下无法写回平台");return;}
        String cookie=AuthManager.get(this).cookie(OnlineTrack.Platform.NETEASE);
        if(cookie.isEmpty()){notice("请先绑定网易云账号");return;}
        if(candidates.isEmpty()){notice("没有含网易云 ID 的可写回曲目，已保留本机歌单");return;}
        ArrayList<RemotePlaylist> writable=new ArrayList<>();
        for(RemotePlaylist rp:ui.neteaseCreated)if(!rp.subscribed&&rp.id>0)writable.add(rp);
        if(writable.isEmpty()){notice("未找到可写入的自建网易云歌单，请先刷新歌单");return;}
        String[] names=new String[writable.size()];
        for(int i=0;i<writable.size();i++)names[i]=writable.get(i).name+" · "+writable.get(i).trackCount+" 首";
        styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("选择目标网易云自建歌单")
            .setItems(names,(d,idx)->confirmNeteaseWrite(writable.get(idx),candidates,missingCount,cookie,afterSuccess))
            .setNegativeButton("取消",null).create());
    }
    private void confirmNeteaseWrite(RemotePlaylist target,List<Long> candidates,int missingCount,String cookie,Runnable afterSuccess){
        if(preparingMix){notice("正在准备歌单操作");return;}
        preparingMix=true;notice("正在核对目标歌单既有曲目");
        lists.execute(()->{
            try{
                Set<Long> existing=Netease.fetchPlaylistTrackIds(target.id,cookie);
                List<Long> fresh=Netease.filterWriteIds(existing,candidates);
                int skipped=Math.max(0,candidates.size()-fresh.size());
                main.post(()->{
                    preparingMix=false;
                    if(isDestroyed()||media==null)return;
                    String msg="目标："+target.name+"\n将新增 "+fresh.size()+" 首 · 已存在跳过 "+skipped+" 首"
                        +(missingCount>0?" · 无网易云 ID 跳过 "+missingCount+" 首":"")
                        +"\n源歌单保持不变，按 50 首/批写入。";
                    android.app.AlertDialog.Builder b=new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                        .setTitle("确认写回网易云？").setMessage(msg).setNegativeButton("取消",null);
                    if(!fresh.isEmpty())b.setPositiveButton("确认写入",(d,w)->executeNeteaseWrite(target,fresh,skipped,cookie,afterSuccess));
                    styleGlassDialog(b.create());
                });
            }catch(Exception e){
                main.post(()->{preparingMix=false;if(!isDestroyed())notice("核对失败："+NetworkGate.reason(e));});
            }
        });
    }
    private void executeNeteaseWrite(RemotePlaylist target,List<Long> fresh,int skippedBefore,String cookie,Runnable afterSuccess){
        notice("正在写回网易云歌单…");
        lists.execute(()->{
            try{
                Netease.WriteResult r=Netease.addTracksToPlaylist(target.id,fresh,cookie);
                String msg="已写回「"+target.name+"」：新增 "+r.added+" · 跳过 "+(skippedBefore+r.skippedExisting)
                    +(r.failed>0?" · 失败 "+r.failed:"")
                    +(r.error.isEmpty()?"":"（"+r.error+"）");
                main.post(()->{
                    if(isDestroyed())return;
                    if(r.added>0)target.trackCount+=r.added;
                    if(r.added>0&&afterSuccess!=null)afterSuccess.run();
                    notice(msg);
                });
            }catch(Exception e){
                main.post(()->{if(!isDestroyed())notice("写回失败（已保留本机结果）："+NetworkGate.reason(e));});
            }
        });
    }
    private void syncLocalPlaylist(){
        Playlist pl=lib.findPlaylist(ui.activePlaylistId);
        if(pl==null)return;
        String[] opts={"歌单内去重（按精确匹配）","写回到网易云自建歌单","导出清单（UTF-8 CSV）"};
        styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("整合与同步 · "+pl.name).setItems(opts,(d,i)->{
                if(i==0){
                    int removed=lib.dedupePlaylist(pl);
                    if(removed>0){media.store();canvas.invalidate();notice("已移除 "+removed+" 首重复曲目");}
                    else notice("歌单内没有重复曲目");
                }else if(i==1){
                    ArrayList<OnlineTrack> tracks=PlaylistMix.fromSongs(lib,pl.songIds);
                    LinkedHashSet<Long> neIds=new LinkedHashSet<>();int miss=0;
                    for(OnlineTrack t:tracks){if(t.neteaseId>0)neIds.add(t.neteaseId);else miss++;}
                    writeBackToNetease(new ArrayList<>(neIds),miss,null);
                }else if(i==2){
                    String csv=PlaylistMix.exportCsv(PlaylistMix.fromSongs(lib,pl.songIds));
                    startExportCsv(pl.name+".csv",csv);
                }
            }).setNegativeButton("取消",null).create());
    }
    private void chooseFolder(Playlist p){
        if(media==null||p==null||lib.findPlaylist(p.id)!=p)return;
        ui.folderId=p.id;
        media.rack.sp.edit().putString("quickFolder",p.id).apply();
        canvas.invalidate();
    }
    private void folderPicker(){
        ArrayList<Playlist> targets=new ArrayList<>(lib.playlists);
        ArrayList<String> names=new ArrayList<>();
        names.add("＋ 新建本机歌单");
        Playlist current=ui.folder();
        for(Playlist p:targets)names.add((p==current?"✓  ":"")+p.name+" · "+p.songIds.size()+" 首");
        styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("收藏到本机").setItems(names.toArray(new String[0]),(dialog,i)->{
                if(i>0){chooseFolder(targets.get(i-1));return;}
                EditText input=new EditText(this);input.setSingleLine();input.setHint(Studio.QUICK_NAME);
                styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("新建歌单").setView(input).setNegativeButton("取消",null)
                    .setPositiveButton("创建并选用",(d,w)->{
                        if(media==null)return;
                        String name=input.getText().toString().trim();
                        if(name.isEmpty())name=Studio.QUICK_NAME;
                        for(Playlist p:lib.playlists)if(name.equals(p.name)){chooseFolder(p);notice("已选用同名歌单");return;}
                        chooseFolder(lib.createPlaylist(name));media.store();
                    }).create());
            }).setNegativeButton("取消",null).create());
    }
    private void quickSave(OnlineTrack t,boolean search){
        if(PlaylistMix.key(t).isEmpty()||t.title==null||t.title.trim().isEmpty()){notice("缺少曲目信息，未收藏");return;}
        int before=search?ui.browseItems().size():0;
        int id=lib.addOnline(t);
        if(id<0)return;
        Playlist target=ui.folder();
        if(target==null)target=lib.createPlaylist(Studio.QUICK_NAME);
        chooseFolder(target);
        boolean added=!target.songIds.contains(id);
        if(added)target.songIds.add(id);
        media.store();
        // A new catalogue match above the online results must not move the next + button.
        if(search)ui.scroll=Math.max(0,ui.scroll+66*(ui.browseItems().size()-before));
        notice((added?"已收藏到「":"已在「")+target.name+"」");
    }
    private void reviewMix(){
        if(ui.fusion.size()==0){notice("先勾选歌曲");return;}
        if(preparingMix){notice("正在核对重复曲目");return;}
        ArrayList<Playlist> targets=new ArrayList<>(lib.playlists);
        Playlist preferred=ui.folder();
        targets.remove(preferred);
        String[] options=new String[targets.size()+4];
        options[0]="合并到「"+(preferred==null?Studio.QUICK_NAME:preferred.name)+"」";
        options[1]="＋ 新建本机歌单";
        options[2]="↗ 写回到网易云自建歌单";
        options[3]="↓ 导出整合清单（CSV）";
        for(int i=0;i<targets.size();i++)options[i+4]=targets.get(i).name+" · "+targets.get(i).songIds.size()+" 首";
        styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("融合与整合（"+ui.fusion.size()+" 首）").setItems(options,(d,i)->{
                if(i==0){planMix(preferred,Studio.QUICK_NAME,false);return;}
                if(i==2){planMix(null,"",true);return;}
                if(i==3){
                    PlaylistMix.Plan draft=ui.fusion.snapshot(lib,null,"导出清单");
                    lists.execute(()->{
                        draft.prepare();
                        String csv=draft.exportCsv();
                        main.post(()->{if(!isDestroyed())startExportCsv("商隐融合歌单-"+java.time.LocalDate.now()+".csv",csv);});
                    });
                    return;
                }
                if(i>=4){planMix(targets.get(i-4),"",false);return;}
                EditText input=new EditText(this);input.setSingleLine();input.setTextColor(Theme.TEXT_PRIMARY);
                input.setText("融合歌单 · "+java.time.LocalDate.now());input.selectAll();
                styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("新歌单名称").setView(input).setNegativeButton("取消",null)
                    .setPositiveButton("预览",(dialog,which)->planMix(null,input.getText().toString().trim(),false)).create());
            }).setNegativeButton("返回",null).create());
    }
    private void planMix(Playlist target,String name,boolean writeRemote){
        if(preparingMix||ui.fusion.size()==0||isDestroyed())return;
        PlaylistMix.Plan draft=ui.fusion.snapshot(lib,target,name.isEmpty()?"融合歌单":name);
        preparingMix=true;notice("正在核对重复曲目");
        lists.execute(()->{
            draft.prepare();
            main.post(()->{
                preparingMix=false;
                if(isDestroyed()||isFinishing()||media==null||ui.fusion.revision!=draft.selectionRevision)return;
                if(writeRemote){
                    writeBackToNetease(draft.neteaseIds(),draft.missingNeteaseId,()->ui.fusion.clear());
                    return;
                }
                String summary=draft.name+"\n"+draft.summaryLine();
                android.app.AlertDialog.Builder dialog=new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle(summary).setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,draft.lines){
                        public View getView(int pos,View view,ViewGroup parent){
                            TextView row=(TextView)super.getView(pos,view,parent);row.setTextColor(Theme.TEXT_PRIMARY);
                            row.setTextSize(14);row.setSingleLine(false);row.setMaxLines(3);return row;
                        }
                    },null).setNegativeButton("返回",null)
                    .setNeutralButton("导出 CSV",(d,w)->startExportCsv(draft.name+".csv",draft.exportCsv()));
                if(!draft.added.isEmpty())dialog.setPositiveButton("确认合并",(d,which)->{
                    if(media==null||isDestroyed())return;
                    Playlist dst=draft.apply(lib,ui.fusion);
                    if(dst==null){notice("资料库或勾选已变化，请重新预览");return;}
                    chooseFolder(dst);media.store();ui.activePlaylistId=dst.id;showSheet("playlistView");
                    notice("已追加 "+draft.added.size()+" 首 · 原歌单未修改");
                });
                styleGlassDialog(dialog.create());
            });
        });
    }
    void act(String code){
        if(media==null||code==null||code.isEmpty())return;
        int colon=code.indexOf(':');
        String key=colon<0?code:code.substring(0,colon);
        String arg=colon<0?"":code.substring(colon+1);
        int value=0;
        if(!arg.isEmpty()&&!key.equals("pl")&&!key.equals("pickPl")&&!key.equals("extPl")&&!key.equals("dlTask"))try{value=Integer.parseInt(arg);}catch(NumberFormatException ignored){}
        if(!key.equals("input")&&!key.equals("searchFilter")&&!key.equals("source")
            &&!key.equals("searchType")&&!key.equals("clear")&&!key.equals("forgetQueries"))endInput();
        SharedPreferences sp=media.rack.sp;
        switch(key){
            case "playOptions":syncPrefsToUi();showSheet("playOptions");break;
            case "rotateFeed":
                if(ui.feed.size()<=3)loadExternalPlaylists(true);
                else Collections.rotate(ui.feed,-3);
                break;
            case "records":
                rebuildRecords();ui.navigation.go(ui,Navigation.SHELF);ui.shelf.change(ui,0);showSheet("");break;
            case "forgetQueries":ui.recentQueries.clear();saveQueries();ui.scroll=0;break;
            case "recentQuery":case "suggest":{
                List<String> terms=key.equals("recentQuery")?ui.recentQueries:ui.searchPage.suggestions;
                if(value>=0&&value<terms.size()){updateQuery(terms.get(value));rememberQuery();}
                break;
            }
            case "searchFilter":ui.searchPage.filters=!ui.searchPage.filters;break;
            case "searchType":
                if(value!=ui.searchPage.type){
                    ui.searchPage.choose(ui,value);
                    if(field!=null)field.setHint(ui.searchPage.hint());
                    scheduleOnlineSearch();
                }else ui.searchPage.back(ui);
                break;
            case "searchGroup":if(ui.searchPage.open(ui,value))rememberQuery();break;
            case "searchUp":ui.searchPage.filters=false;ui.searchPage.back(ui);break;
            case "search":
                ui.navigation.go(ui,Navigation.SEARCH);ui.searchPage.type=SearchPage.SONG;
                ui.searchPage.reset(ui);input();break;
            case "devices":
                if("tools".equals(ui.sheet)){showSheet("");ui.navigation.openToolsDevice(ui);}
                else ui.navigation.go(ui,Navigation.DEVICES);
                break;
            case "shelfMode":case "shelfTools":case "shelfFilter":showSheet(key);break;
            case "section":ui.shelf.change(ui,value);break;
            case "shelfGroup":
                if(ui.shelf.category==0){ui.shelf.sort=value;rebuildRecords();}
                else ui.shelf.filter=value;
                ui.shelf.select(ui,0);ui.scroll=0;showSheet("");break;
            case "shelfView":
                ui.shelf.setMode(ui,value);
                sp.edit().putInt("shelf.mode."+ui.shelf.category,value).apply();showSheet("");break;
            case "shelfFind":dialogs.findShelfPlaylist();break;
            case "shelfFirst":ui.shelf.jump(ui,0);break;
            case "shelfLast":ui.shelf.jump(ui,ui.shelf.count(ui)-1);break;
            case "shelfCenter":
                if(ui.shelf.category==1)ui.shelf.center(ui,value);
                else ui.shelf.rack(ui).focus(ui,value);
                break;
            case "shelfPick":{
                if(value<0||value>=ui.shelf.count(ui))break;
                ui.shelf.select(ui,value);
                if(ui.shelf.category==0){
                    ui.collection.closeDrawer();ui.collection.openSleeve(ui,ui.sleeves.get(value));
                    showSheet("records");
                }else act(ui.shelf.action(ui,value));
                break;
            }
            case "dailyBrowse":ui.shelf.change(ui,1);break;
            case "dailyRefresh":{
                DailyMix mix=ui.shelf.mix;
                mix.update(ui,java.time.LocalDate.now().toEpochDay(),true);
                sp.edit().putLong("mix.day",mix.day).putInt("mix.round",mix.round).apply();
                ui.scroll=0;break;
            }
            case "dailyPlay":case "dailySong":{
                List<Integer> tracks=ui.shelf.mix.ids;
                if(tracks.isEmpty())break;
                int id=key.equals("dailyPlay")?tracks.get(0):value;
                if(!tracks.contains(id)||id<0||id>=lib.songs.size()||lib.songs.get(id).files.isEmpty()){
                    notice("该曲目的本地文件不可用");break;
                }
                lib.setQueue(tracks,true);
                media.play(id);showSheet("");break;
            }
            case "saveAlbum":
                ui.albums.add(CollectionView.key(lib.now()));
                sp.edit().putStringSet("albums",new HashSet<>(ui.albums)).apply();
                rebuildRecords();
                if(ui.tab==Navigation.SHELF&&!ui.player){
                    ui.shelf.change(ui,0);
                    for(int i=0;i<ui.sleeves.size();i++)
                        if(CollectionView.key(lib.songs.get(ui.sleeves.get(i))).equals(CollectionView.key(lib.now()))){
                            ui.shelf.select(ui,i);break;
                        }
                    ui.scroll=0;showSheet("");
                }else showSheet("records");
                break;
            case "unAlbum":
                if(value>=0&&value<lib.songs.size()){
                    ui.albums.remove(CollectionView.key(lib.songs.get(value)));
                    sp.edit().putStringSet("albums",new HashSet<>(ui.albums)).apply();
                    rebuildRecords();ui.sheetScroll=0;
                }break;
            case "focusAlbum":ui.collection.focus(ui,value);break;
            case "sleeve":
                ui.collection.openSleeve(ui,value);break;
            case "albumSong":case "album":{
                List<Integer> album=ui.collection.tracks;
                if(!album.isEmpty()&&("album".equals(key)||album.contains(value))){
                    openQueue("album".equals(key)?album.get(0):value,album);
                }else notice("这张专辑还没有可播放的曲目");
                break;
            }
            case "calendar":showSheet("calendar");break;
            case "day":ui.collection.selected=ui.collection.selected.withDayOfMonth(value);break;
            case "today":ui.collection.selected=java.time.LocalDate.now();break;
            case "month":{
                java.time.LocalDate x=ui.collection.selected.plusMonths(value);
                ui.collection.selected=x.isAfter(java.time.LocalDate.now())?java.time.LocalDate.now():x;
                break;
            }
            case "direct":ui.directPlay=!ui.directPlay;sp.edit().putBoolean("directPlay",ui.directPlay).putBoolean("seenPlaybackOptions",true).apply();break;
            case "usb":askUsb();break;
            case "translation":ui.translation=!ui.translation;sp.edit().putBoolean("lyricTranslation",ui.translation).apply();break;
            case "delay":
                ui.lyricDelay=ui.lyricDelay==2200?3200:ui.lyricDelay==3200?4200:ui.lyricDelay==4200?0:ui.lyricDelay==0?1500:2200;
                sp.edit().putInt("lyricDelay",ui.lyricDelay).apply();break;
            case "fontSize":ui.fontStep=(ui.fontStep+1)%4;sp.edit().putInt("lyricSize",ui.fontStep).apply();break;
            case "offset":
                ui.lyricOffset=value==0?0:Math.max(-10000,Math.min(10000,ui.lyricOffset+value*100));
                sp.edit().putInt("offset:"+lib.now().uid,ui.lyricOffset).apply();ui.stage.jump();break;
            case "cacheLimit":
                ui.limit=(ui.limit==0?1:ui.limit<8589934592L?ui.limit/1073741824*2:0)*1073741824L;
                sp.edit().putLong("storageLimit",ui.limit).apply();break;
            case "offlineSongs":
                rebuildOffline();ui.navigation.filter(ui,4,true);ui.player=false;showSheet("");break;
            case "removeOffline":{
                if(value<0||value>=lib.songs.size())break;
                Song selected=lib.songs.get(value);
                styleGlassDialog(new android.app.AlertDialog.Builder(this,android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("移除离线音频？").setMessage(selected.name+" 的资料库记录和收藏会保留。")
                    .setNegativeButton("取消",null).setPositiveButton("移除",(d,i)->{
                        if(media==null)return;
                        if(media.downloads.busy(selected)){notice("请先暂停缓存任务");return;}
                        media.maintenance.execute(()->{
                            boolean removed=StreamCache.remove(selected);
                            main.post(()->{if(!isDestroyed()&&media!=null){rebuildOffline();media.queueChanged();syncPrefsToUi();notice(removed?"已移除离线音频":"离线音频未移除");}});
                        });
                    }).create());break;
            }
            case "dismiss": ui.pendingPickSongIdx=-1;closeLevel();break;
            case "tab":
                ui.pendingPickSongIdx=-1;
                if(ui.tab==Navigation.SEARCH)clearSearch();
                if(value==1&&ui.tab!=Navigation.SEARCH&&ui.tab!=Navigation.SHELF)rebuildRecords();
                ui.navigation.go(ui,value==1?Navigation.SHELF:value);
                if(value==1&&ui.sleeves.isEmpty()&&!ui.albums.isEmpty())rebuildRecords();
                break;
            case "full":ui.player=true;break;
            case "back":handleBack();break;
            case "all":ui.navigation.filter(ui,0,true);break;
            case "input":input();break;
            case "accounts":if(!ui.sheet.equals("settings"))showSheet("");dialogs.accountsPrompt();break;
            case "profile":showSheet("profile");break;
            case "profileNetease":dialogs.accountsPrompt(OnlineTrack.Platform.NETEASE);break;
            case "profileQq":dialogs.accountsPrompt(OnlineTrack.Platform.QQ);break;
            case "profileName":profileEditor.rename();break;
            case "profileAvatar":case "profileCover":profileEditor.choose(key.equals("profileCover"));break;
            case "settings":syncPrefsToUi();ui.preferences.open();showSheet("settings");break;
            case "settingsSection":ui.preferences.select(ui,value);break;
            case "downloadQuality":case "downloadFormat":dialogs.downloadDefault(key.equals("downloadQuality"));break;
            case "settingsDevice":showSheet("");ui.navigation.openSettingsDevice(ui);break;
            case "downloads":syncPrefsToUi();showSheet("downloads");break;
            case "toggleLyrics":ui.stage.jump();ui.lyricsOpen=!ui.lyricsOpen;break;
            case "wakeLyrics":break;
            case "follow":ui.stage.follow();break;
            case "lyric":ui.stage.jump();media.seek(value);break;
            case "cacheCurrent":
                media.cacheSong(lib.now());
                break;
            case "addCurrentPlaylist":pickPlaylistForSong(lib.current);break;
            case "importLyrics":showSheet("");lyricSong=lib.current;pick(12);break;
            case "sound":ui.output=AudioRack.route(media.player);showSheet("sound");break;
            case "preset":case "peak":case "audioLevel":case "audioGap":case "audioFade":case "audioMotion":
            case "audioReset":case "audioSkip":case "audioVinyl":
            case "audioBypass":case "audioHeadroom":case "clearAutoEq":
                SoundPanel.apply(ui.sound,key,value);media.soundChanged();break;
            case "importAutoEq":showSheet("sound");pick(15);break;
            case "cycleBioPriority":{
                Prefs p=Prefs.get(this);p.artistBioPriority=(p.artistBioPriority+1)%2;p.save();
                syncPrefsToUi();notice("歌手介绍优先级："+Prefs.artistBioLabel(p.artistBioPriority));break;
            }
            case "toggleArtistBio":ui.artistBioExpanded=!ui.artistBioExpanded;break;
            case "artist":{
                rememberQuery();
                ArrayList<studio.flow.provider.ArtistInfo> arts=ui.filteredArtists();
                if(value>=0&&value<arts.size())openArtistPage(arts.get(value));
                break;
            }
            case "artistTrack":case "moreartistTrack":{
                if(ui.activeArtist!=null&&value>=0&&value<ui.activeArtist.tracks.size()){
                    ui.pendingOnlineTrack=ui.activeArtist.tracks.get(value);
                    if(key.startsWith("more")||!ui.directPlay)showSheet("onlineAction");
                    else playOnline();
                }
                break;
            }
            case "quickartistTrack":{
                if(ui.activeArtist!=null&&value>=0&&value<ui.activeArtist.tracks.size()){
                    quickSave(ui.activeArtist.tracks.get(value),false);
                }
                break;
            }
            case "artistPlayAll":{
                if(ui.activeArtist!=null&&!ui.activeArtist.tracks.isEmpty()){
                    ArrayList<Integer> ids=new ArrayList<>();
                    for(OnlineTrack ot:ui.activeArtist.tracks){
                        int idx=lib.addOnline(ot);
                        if(idx>=0)ids.add(idx);
                    }
                    if(!ids.isEmpty()){media.store();showSheet("");openQueue(ids.get(0),ids);}
                }
                break;
            }
            case "undoMerge":{
                int restored=lib.undoLastMerge();
                if(restored>=0){media.store();notice("已撤销最近一次合并，恢复为独立曲目");}
                else notice("当前没有可撤销的合并记录");
                break;
            }
            case "updates":
                try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/lishangyin2008/shangyin_music#readme")));}
                catch(ActivityNotFoundException e){notice("没有可用的浏览器");}break;
            case "verifyApp":pick(13);break;
            case "accent":{
                Prefs p=Prefs.get(this);p.accentMode=Math.max(0,Math.min(2,value));p.save();
                syncPrefsToUi();notice("强调色："+Theme.accentLabel(p.accentMode));break;
            }
            case "toggleAutoSync":{
                Prefs p=Prefs.get(this);p.autoSyncPlaylists=!p.autoSyncPlaylists;p.save();
                syncPrefsToUi();notice(p.autoSyncPlaylists?"已开启外部歌单自动同步":"已关闭自动同步");break;
            }
            case "toggleHaptics":{
                Prefs p=Prefs.get(this);p.hapticsEnabled=!p.hapticsEnabled;p.save();
                syncPrefsToUi();notice(p.hapticsEnabled?"已开启齿轮触觉反馈":"已关闭触觉反馈");break;
            }
            case "cycleSourceOrder":{
                Prefs p=Prefs.get(this);p.globalSourceOrder=(p.globalSourceOrder+1)%4;p.save();
                NetworkGate.offline(p.globalSourceOrder==3);
                syncPrefsToUi();scheduleOnlineSearch();
                if(p.globalSourceOrder==3){invalidateOnline();media.downloads.stopAll();if(DownloadService.running)DownloadService.requestCancel(this);lastExtSyncKey=-1;ui.onlineResults.clear();ui.extLoading=false;}
                else {CoverLoader.clearFailed();syncAccountFlag();}
                media.reloadLyrics();
                if(media.ready||media.isPlaying())media.changeQuality(lib.prefer);
                notice("音源顺序："+Prefs.sourceOrderLabel(p.globalSourceOrder));break;
            }
            case "clearCache":{
                Playback owner=media;
                owner.maintenance.execute(()->{
                    int removed=owner.clearStreamCache();owner.tempBytes=owner.cacheSizeBytes();
                    main.post(()->{if(!isDestroyed()){syncPrefsToUi();notice("已清理 "+removed+" 个临时缓存文件");}});
                });break;
            }
            case "clearHistory":
                if(lib.history.isEmpty()){notice("暂无播放历史");break;}
                styleGlassDialog(new android.app.AlertDialog.Builder(this).setTitle("清空播放历史？")
                    .setMessage("清空后无法撤销。歌曲和歌单会保留。")
                    .setNegativeButton("取消",null).setPositiveButton("清空",(dialog,which)->{
                        lib.clearHistory();media.store();notice("已清空播放历史");
                    }).create());break;
            case "backupExport":
                try{
                    Intent exp=new Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_TITLE,"shangyin-backup.json");
                    startActivityForResult(exp,10);
                }catch(ActivityNotFoundException e){notice("系统无可用的保存选择器");}
                break;
            case "backupImport":
                try{
                    Intent imp=new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json");
                    startActivityForResult(imp,11);
                }catch(ActivityNotFoundException e){notice("系统无可用的文件选择器");}
                break;
            case "pauseDownload":
                if(DownloadService.running){DownloadService.requestPauseToggle(this);syncPrefsToUi();}
                else retryDownloads(null,true);
                break;
            case "dlRetryAll":
                retryDownloads(null,false);break;
            case "dlClearDone":{
                Prefs p=Prefs.get(this);
                int n=p.downloadQueue.clearCompleted();
                p.saveQueue();syncPrefsToUi();
                notice("已清理 "+n+" 项已完成记录");
                break;
            }
            case "dlTask":{
                Prefs p=Prefs.get(this);
                DownloadQueue.Task dt=p.downloadQueue.find(arg);
                if(dt!=null){
                    if(dt.state==DownloadQueue.DONE){p.downloadQueue.remove(arg);notice("已移除记录");}
                    else if(dt.cache())media.downloads.action(dt);
                    else if(!DownloadService.running)retryDownloads(dt.id,true);
                    else if(dt.state==DownloadQueue.RUNNING){DownloadService.requestPauseToggle(this);notice("当前曲目处理完后生效");}
                    else if(!p.downloadQueue.togglePause(arg))notice("本批结束后可重试");
                    p.saveQueue();syncPrefsToUi();
                }
                break;
            }
            case "oaSrc":
                if(ui.pendingOnlineTrack!=null){
                    int sIdx=lib.addOnline(ui.pendingOnlineTrack);
                    if(sIdx>=0){
                        lib.songs.get(sIdx).preferredSource=value;lib.mark(sIdx);
                        if(lib.current==sIdx&&(media.ready||media.requested))media.changeQuality(lib.prefer);
                        else media.queueChanged();
                        media.store();
                        notice("此曲优先音源已设："+(value==0?"自动":value==Library.LOCAL?"本地":value==Library.NETEASE?"网易云":"QQ 音乐"));
                    }
                }
                break;
            case "motion":new MotionEditor(this).show();break;
            case "folder":folderPicker();break;
            case "cycleFolder":{
                if(lib.playlists.isEmpty())folderPicker();
                else if(lib.playlists.size()==1&&ui.folder()!=null)notice("点文件夹可新建歌单");
                else chooseFolder(ui.cycleFolder(value));
                break;
            }
            case "quickonline":case "quickextTrack":{
                boolean search=key.equals("quickonline");
                List<OnlineTrack> tracks=search?ui.filteredOnline():ui.activeExtPlaylist==null?null:ui.activeExtPlaylist.tracks;
                if(tracks!=null&&value>=0&&value<tracks.size())quickSave(tracks.get(value),search);
                break;
            }
            case "selectMode":ui.fusion.selecting=!ui.fusion.selecting;break;
            case "selectTrack":{
                RemotePlaylist rp=ui.activeExtPlaylist;
                if(rp==null||value<0||value>=rp.tracks.size())break;
                OnlineTrack item=rp.tracks.get(value);
                if(PlaylistMix.key(item).isEmpty())notice("缺少曲目标识，已跳过");
                else ui.fusion.toggle(item);
                break;
            }
            case "pickLoaded":{
                if(ui.activeExtPlaylist==null)break;
                PlaylistMix.AddSummary sum=ui.fusion.addAll(ui.activeExtPlaylist.tracks);
                notice("新增勾选 "+sum.added+" 首"+(sum.skippedNoId>0?" · 跳过缺ID "+sum.skippedNoId:""));break;
            }
            case "syncLocal":syncLocalPlaylist();break;
            case "moreLists":showSheet("");ui.navigation.filter(ui,2,true);break;
            case "reviewMix":reviewMix();break;
            case "clearMix":ui.fusion.clear();break;
            case "bookmark":{
                RemotePlaylist rp=ui.activeExtPlaylist;
                if(rp==null||rp.id<=0)break;
                boolean saved=ui.bookmarks.toggle(rp);
                BookmarkStore.save(sp,ui.bookmarks);
                if(saved){
                    ui.foldedPlaylists&=~32;
                    sp.edit().putInt("foldedPlaylists",ui.foldedPlaylists).apply();
                }
                notice(saved?"已收藏到资料库 · 歌单 · 本机":"已移除本机收藏");
                break;
            }
            case "refreshTracks":
                if(ui.activeExtPlaylist!=null&&ui.activeExtPlaylist.id>0)loadTracks(ui.activeExtPlaylist);
                break;
            case "retryTracks":
                if(ui.extRetry)loadTracks(ui.activeExtPlaylist);break;
            case "retryLyrics":
                if(!media.offline()&&!media.lyricsLoading)media.reloadLyrics();break;
            case "plPlatform":
                if(value>=0&&value<=3){
                    ui.playlistPlatform=value;ui.scroll=0;
                    sp.edit().putInt("playlistPlatform",value).apply();
                }break;
            case "foldGroups":
                ui.foldGroups();
                sp.edit().putInt("foldedPlaylists",ui.foldedPlaylists).apply();break;
            case "plFold":
                if(value>=0&&value<6){
                    ui.foldedPlaylists^=1<<value;
                    sp.edit().putInt("foldedPlaylists",ui.foldedPlaylists).apply();
                }break;
            case "refreshExtPl":
                if(media.offline())notice("仅本地模式已开启");
                else loadExternalPlaylists(true);
                break;
            case "extPl":if(ui.tab==Navigation.SEARCH)rememberQuery();openExternalPlaylist(arg);break;
            case "moreextTrack":case "extTrack":
                if(ui.activeExtPlaylist!=null&&value>=0&&value<ui.activeExtPlaylist.tracks.size())
                    chooseTrack(ui.activeExtPlaylist.tracks.get(value),ui.activeExtPlaylist,key.startsWith("more"));
                break;
            case "extPlayAll":
                if(ui.activeExtPlaylist!=null&&!ui.activeExtPlaylist.tracks.isEmpty()){
                    ui.pendingOnlineTrack=ui.activeExtPlaylist.tracks.get(0);pendingOrigin=ui.activeExtPlaylist;playOnline();
                }else notice("歌单暂无可播放曲目");
                break;
            case "saveRemote":{
                RemotePlaylist pl=ui.activeExtPlaylist;
                if(pl==null||pl.tracks.isEmpty()){notice("请等待曲目加载");break;}
                if(ui.extTracksLoading){notice("剩余曲目还在同步，请稍后保存");break;}
                if(ui.extRetry){notice("同步中断，请重试后再保存");break;}
                if(pl.trackCount>pl.tracks.size()){notice("曲目不完整，请刷新后再保存");break;}
                if(preparingMix){notice("正在准备歌单快照");break;}
                String title=pl.name+" · "+pl.platform.label+" · "+java.time.LocalDate.now();
                PlaylistMix.Plan snap=PlaylistMix.snapshotTracks(lib,null,title,pl.tracks);
                preparingMix=true;notice("正在后台保存歌单快照…");
                lists.execute(()->{
                    snap.prepare();
                    main.post(()->{
                        preparingMix=false;
                        if(isDestroyed()||media==null)return;
                        Playlist dst=snap.apply(lib,null);
                        if(dst==null){notice(snap.added.isEmpty()?"歌单暂无可保存曲目":"资料库已变化，请重试");return;}
                        media.store();ui.activePlaylistId=dst.id;showSheet("playlistView");
                        notice("已保存 "+snap.added.size()+" 首 · "+snap.summaryLine());
                    });
                });
                break;
            }
            case "exportPlaylist":
                exportDialog.open(null,null);break;
            case "extDownload":
                if(ui.activeExtPlaylist!=null)exportDialog.open(null,ui.activeExtPlaylist);
                break;
            case "oaPlay":playOnline();break;
            case "oaArtist":
                if(ui.pendingOnlineTrack!=null){
                    String rawArtist=ui.pendingOnlineTrack.artist==null?"":ui.pendingOnlineTrack.artist.trim();
                    String primary=rawArtist.split("[/,、&×]")[0].trim();
                    if(primary.isEmpty())notice("缺少歌手信息");
                    else{
                        studio.flow.provider.ArtistInfo seed=new studio.flow.provider.ArtistInfo(primary,"",0,"",ui.pendingOnlineTrack.origins);
                        openArtistPage(seed);
                    }
                }
                break;
            case "oaPlaylist":
                if(ui.pendingOnlineTrack!=null){
                    int sIdx=lib.addOnline(ui.pendingOnlineTrack);
                    if(sIdx>=0){media.store();pickPlaylistForSong(sIdx);}
                }
                break;
            case "oaLike":
                if(ui.pendingOnlineTrack!=null){
                    int sIdx=lib.addOnline(ui.pendingOnlineTrack);
                    if(sIdx>=0){
                        lib.songs.get(sIdx).liked=true;lib.mark(sIdx);media.store();showSheet("");
                        notice("已收藏「"+ui.pendingOnlineTrack.title+"」");
                    }
                }
                break;
            case "oaDownload":showSheet("");dialogs.playlistPrompt();break;
            case "oaCache":
                if(ui.pendingOnlineTrack!=null){
                    int sIdx=lib.addOnline(ui.pendingOnlineTrack);
                    if(sIdx>=0){
                        media.store();showSheet("");
                        media.cacheSong(lib.songs.get(sIdx));
                    }
                }
                break;
            case "pickPl":
                if(ui.pendingPickSongIdx>=0&&ui.pendingPickSongIdx<lib.songs.size()){
                    Playlist tp=lib.findPlaylist(arg);
                    if(tp!=null){
                        boolean added=lib.toggleInPlaylist(tp.id,ui.pendingPickSongIdx);
                        media.store();showSheet("");
                        notice(added?"已加入「"+tp.name+"」":"已从「"+tp.name+"」移除");
                    }
                }
                break;
            case "newPlaylist":showSheet("");dialogs.createPlaylistPrompt();break;
            case "renamePlaylist":dialogs.renamePlaylistPrompt();break;
            case "deletePlaylist":
                Playlist dp=lib.findPlaylist(ui.activePlaylistId);
                if(dp!=null){
                    android.app.AlertDialog del=new android.app.AlertDialog.Builder(this).setTitle("删除歌单「"+dp.name+"」？")
                        .setMessage("不会删除资料库里的歌曲文件。")
                        .setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{
                            lib.deletePlaylist(dp.id);media.store();ui.activePlaylistId="";showSheet("");notice("已删除歌单");
                        }).create();
                    styleGlassDialog(del);
                }
                break;
            case "playPlaylist":
                Playlist pp=lib.findPlaylist(ui.activePlaylistId);
                if(pp!=null&&!pp.songIds.isEmpty())openQueue(pp.songIds.get(0),pp.songIds);
                else notice("歌单里还没有歌曲");
                break;
            case "pl":if(ui.tab==Navigation.SEARCH)rememberQuery();ui.activePlaylistId=arg;showSheet("playlistView");break;
            case "plRow":
                Playlist cp=lib.findPlaylist(ui.activePlaylistId);
                openQueue(value,cp==null?ui.browseItems():cp.songIds);break;
            case "moreonline":case "online":if(ui.tab==Navigation.SEARCH)rememberQuery();onlineActionPrompt(value,key.startsWith("more"));break;
            case "playlist":if(!ui.sheet.equals("settings"))showSheet("");dialogs.playlistPrompt();break;
            case "cancelDownload":DownloadService.requestCancel(this);notice("正在取消任务…");break;
            case "clear":clearSearch();break;
            case "like":
                if(value>=0&&value<lib.songs.size()){Song s=lib.songs.get(value);s.liked=!s.liked;lib.mark(value);media.store();}break;
            case "recent":case "tools":case "importList":
            case "queue":case "custom":case "import":case "quality":showSheet(key);break;
            case "tier":closeLevel();media.changeQuality(value);break;
            case "mode":
                lib.setMode((lib.mode+1)%3,media.ready);media.store();if(media.ready&&!media.switching){media.handoff.cancel();media.handoff.preload();}
                notice(new String[]{"列表循环","单曲循环","随机播放"}[lib.mode]);break;
            case "source":
                ui.searchPage.filters=false;
                if(ui.source!=value){ui.source=value;ui.searchPage.reset(ui);scheduleOnlineSearch();}
                break;
            case "filter":if(value==4)rebuildOffline();ui.navigation.filter(ui,value,false);break;
            case "card":
                if(value>=0&&value<lib.deck.size())canvas.jumpCard(value);break;
            case "nextCard":canvas.settle(1,0f);break;
            case "deck":case "deckPlay":
                int id=lib.deck.get(ui.index);
                if(id!=lib.current)openQueue(id,lib.deck);
                else if(key.equals("deckPlay")||!media.isPlaying()){lib.setQueue(lib.deck);media.toggle();}
                if(key.equals("deck"))ui.player=true;
                break;
            case "queued":media.play(value);showSheet("");break;
            case "row":
                if(ui.tab==Navigation.SEARCH){rememberQuery();openQueue(value,ui.searchPage.queue(ui));}
                else openQueue(value,ui.browseItems());
                break;
            case "history":openQueue(value,lib.history);break;
            case "tile":openQueue(value,Arrays.asList(0,1,2,3));break;
            case "mix":
                lib.setQueue(lib.shown("",0));lib.setMode(2,media.ready);media.next(1);canvas.animateTrackSwitch(1);break;
            case "toggle":media.toggle();break;
            case "next":media.next(1);canvas.animateTrackSwitch(1);break;
            case "prev":media.next(-1);canvas.animateTrackSwitch(-1);break;
            case "choose":
                if(lib.deck.contains(value)){
                    if(lib.deck.size()==1){notice("请至少保留一张卡片");break;}
                    lib.deck.remove(Integer.valueOf(value));ui.index=Math.min(ui.index,lib.deck.size()-1);
                }else{lib.deck.add(value);ui.index=lib.deck.size()-1;media.fetchArt(value);}
                media.store();ui.scroll=0;break;
            case "addCard":showSheet("");pick(5);break;
            case "audio":case "netease":case "qq":
                showSheet("");pick(key.equals("audio")?1:key.equals("netease")?2:3);break;
            case "select":if(!ui.selected.add(value))ui.selected.remove(value);break;
            case "selectAll":
                List<Integer> ids=ui.browseItems();
                if(ui.selected.size()==ids.size())ui.selected.clear();else ui.selected.addAll(ids);break;
            case "transfer":
                if(ui.selected.isEmpty()){notice("请先勾选要复制的歌曲");break;}
                exportDialog.open(ui.selected,null);break;
        }
        main.removeCallbacks(tick);tick.run();
    }
    void pick(int mode){
        try{
            boolean tree=mode==4||mode==6;
            Intent i=new Intent(tree?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_OPEN_DOCUMENT);
            if(!tree)i.addCategory(Intent.CATEGORY_OPENABLE).setType((mode==1||mode==5)?"audio/*":"*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,mode==1||mode==5);
            startActivityForResult(i,mode);
        }catch(ActivityNotFoundException ex){notice("系统没有可用的文件选择器");}
    }
    Runnable awaiting;
    @Override protected void onActivityResult(int code,int result,Intent data){
        super.onActivityResult(code,result,data);
        if(result!=RESULT_OK||data==null)return;
        Runnable r=()->receive(code,data);if(media==null)awaiting=r;else r.run();
    }
    void receive(int code,Intent intent){
        if(code==ProfileEditor.AVATAR||code==ProfileEditor.COVER){
            showSheet("profile");profileEditor.receive(code,intent.getData());return;
        }
        if(code==12){
            Uri uri=intent.getData();
            if(uri==null||lyricSong<0||lyricSong>=lib.songs.size())return;
            try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}
            catch(SecurityException e){notice("文件提供方不支持长期访问，重启后可能需要重选");}
            lib.songs.get(lyricSong).lyricUri=uri.toString();lib.mark(lyricSong);media.store();
            if(lib.current==lyricSong){media.reloadLyrics();ui.player=true;ui.lyricsOpen=true;ui.stage.jump();}
            lyricSong=-1;canvas.syncTargets();return;
        }
        if(code==14){
            Uri dst=intent.getData();
            String csv=pendingExportCsv;pendingExportCsv="";
            if(dst==null||csv.isEmpty())return;
            Files.worker.execute(()->{
                String msg;
                try(java.io.OutputStream out=getContentResolver().openOutputStream(dst)){
                    if(out==null)throw new java.io.IOException("无法写入");
                    out.write(csv.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    msg="已导出歌单清单（UTF-8 CSV）";
                }catch(Exception e){msg="导出失败，请检查目标目录权限";}
                final String fm=msg;
                main.post(()->{if(!isDestroyed())notice(fm);});
            });
            return;
        }
        if(code==13){
            final Uri uri=intent.getData();if(uri==null)return;
            Files.worker.execute(()->{
                String msg=ReleaseCheck.inspect(this,uri);
                main.post(()->{if(!isDestroyed())notice(msg);});
            });
            return;
        }
        if(code==15){
            final Uri src=intent.getData();
            if(src==null)return;
            final String display=Files.name(getContentResolver(),src);
            Files.worker.execute(()->{
                String msg;
                try(java.io.InputStream in=getContentResolver().openInputStream(src);
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                    if(in==null)throw new java.io.IOException("无法读取");
                    byte[] buf=new byte[4096];int n;
                    while((n=in.read(buf))>0){out.write(buf,0,n);if(out.size()>65536)throw new java.io.IOException("预设文件过大");}
                    final String raw=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
                    final AudioDsp.AutoEqPreset preset=AudioDsp.parseAutoEq(display.replaceFirst("\\.[^.]+$",""),raw);
                    if(preset.filters.isEmpty())throw new java.io.IOException("未识别到有效的 Filter 配置");
                    main.post(()->{
                        if(isDestroyed()||media==null)return;
                        media.rack.setAutoEqPreset(preset.name,raw);
                        media.soundChanged();
                        showSheet("sound");
                        notice("已导入 AutoEq："+preset.name+"（"+preset.filters.size()+" 段）");
                    });
                    return;
                }catch(Exception e){msg="AutoEq 预设无效，请选择 EqualizerAPO 格式 .txt";}
                final String fm=msg;
                main.post(()->{if(!isDestroyed())notice(fm);});
            });
            return;
        }
        if(code==10){
            Uri dst=intent.getData();
            if(dst==null)return;
            java.util.HashMap<String,Integer> listenMap=new java.util.HashMap<>();
            if(media!=null)for(java.util.Map.Entry<Long,Long> e:media.log.data.days.entrySet()){
                int secs=(int)Math.min(Integer.MAX_VALUE,e.getValue()/1000L);
                if(secs>0)listenMap.put(String.valueOf(e.getKey()),secs);
            }
            final String json=Backup.exportJson(lib,ui.albums,listenMap);
            Files.worker.execute(()->{
                String msg;
                try(java.io.OutputStream out=getContentResolver().openOutputStream(dst)){
                    if(out==null)throw new java.io.IOException("无法写入");
                    out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    msg="已导出备份（含歌单、专辑收藏与听歌时长）";
                }catch(Exception e){msg="导出失败，请检查目标目录权限";}
                final String fm=msg;
                main.post(()->{if(!isDestroyed())notice(fm);});
            });
            return;
        }
        if(code==11){
            Uri src=intent.getData();
            if(src==null)return;
            Files.worker.execute(()->{
                String msg;
                try(java.io.InputStream in=getContentResolver().openInputStream(src);
                    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
                    if(in==null)throw new java.io.IOException("无法读取");
                    byte[] buf=new byte[8192];int n;
                    while((n=in.read(buf))>0){out.write(buf,0,n);if(out.size()>8*1024*1024)throw new java.io.IOException("文件过大");}
                    final String raw=new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8);
                    main.post(()->{
                        if(isDestroyed())return;
                        try{
                            java.util.HashMap<String,Integer> listenMap=new java.util.HashMap<>();
                            java.util.HashSet<String> albumSet=new java.util.HashSet<>(ui.albums);
                            Backup.Summary s=Backup.mergeImport(lib,raw,albumSet,listenMap);
                            if(!albumSet.isEmpty()){
                                ui.albums.clear();ui.albums.addAll(albumSet);
                                media.rack.sp.edit().putStringSet("albums",new java.util.HashSet<>(albumSet)).apply();
                            }
                            if(!listenMap.isEmpty()){
                                for(java.util.Map.Entry<String,Integer> e:listenMap.entrySet()){
                                    try{
                                        long epochDay=Long.parseLong(e.getKey());
                                        long ms=e.getValue()*1000L;
                                        Long old=media.log.data.days.get(epochDay);
                                        if(old==null||ms>old){media.log.data.days.put(epochDay,ms);media.log.data.revision++;}
                                    }catch(NumberFormatException ignored){}
                                }
                            }
                            media.store();canvas.invalidate();
                            notice("已恢复备份："+s.text());
                        }catch(Exception e){notice("备份文件无效或已损坏");}
                    });
                    return;
                }catch(Exception e){msg="读取备份文件失败";}
                final String fm=msg;
                main.post(()->{if(!isDestroyed())notice(fm);});
            });
            return;
        }
        if(code==9){
            syncAccountFlag();
            if(canvas!=null)canvas.invalidate();
            String p=intent.getStringExtra(LoginActivity.EXTRA_PLATFORM);
            notice("QQ".equalsIgnoreCase(p)?"QQ 音乐账号已绑定":"网易云音乐账号已绑定");
            return;
        }
        Uri one=intent.getData();
        if(code==6){
            if(one==null||pendingPlaylist.isEmpty())return;
            keepTree(one);
            String playlist=pendingPlaylist,cookie=pendingCookie;
            DownloadOptions.Quality q=pendingQuality;
            DownloadOptions.Format f=pendingFormat;
            pendingPlaylist="";pendingCookie="";
            if(!DownloadService.startPlaylist(this,playlist,cookie,one,q,f)){notice("已有下载任务正在进行");return;}
            askNotify();main.removeCallbacks(downloadTick);downloadTick.run();return;
        }
        if(code==4){exportDialog.folderChosen(one);return;}
        ArrayList<Uri> uris=collectUris(intent);
        if(uris.isEmpty())return;
        notice("正在读取…");
        Files.worker.execute(()->{
            ArrayList<Song> results=new ArrayList<>();int failed=0;
            for(Uri uri:uris){
                try{
                    if(code==1||code==5)results.add(Files.read(this,uri));
                    else results.addAll(Files.readList(this,uri,code==2?Library.NETEASE:Library.QQ));
                }catch(Exception e){failed++;}
            }
            final int skipped=failed;
            main.post(()->{
                if(isDestroyed()||media==null)return;
                if(results.isEmpty()){notice(code==1||code==5?"没有可读取的音频文件":"需要 UTF-8 CSV，含歌名和歌手列");return;}
                List<Integer> added=new ArrayList<>();
                int start=lib.songs.size(),first=-1;
                for(Song s:results){
                    int j=lib.add(s);Song record=lib.songs.get(j);
                    if(code==1)added.add(j);
                    if(!record.demo())record.art=-1-j;
                    if(code==5){
                        if(!lib.deck.contains(j))lib.deck.add(j);
                        if(first<0)first=lib.deck.indexOf(j);
                    }
                    Bitmap bm=Files.art.get(s);
                    if(bm!=null)Files.art.put(record,bm);
                }
                media.store();
                if(code==5){ui.navigation.go(ui,Navigation.HOME_PAGE);ui.scroll=0;ui.index=Math.max(0,first);}
                else if(code==1 && exportDialog.acceptsAudio())exportDialog.added(added);
                else if(ui.tab!=3)ui.navigation.filter(ui,code==1?3:0,true);
                else if(code==1){ui.scroll=0;ui.selected.addAll(added);ui.selected.retainAll(ui.browseItems());}
                canvas.syncTargets();
                notice("读取 "+results.size()+" 条，新增 "+(lib.songs.size()-start)+" 首"+(skipped>0?"，跳过 "+skipped+" 项":""));
            });
        });
    }
}
