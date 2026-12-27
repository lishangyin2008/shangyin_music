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
    Studio ui;
    FrameLayout root;
    EditText field;
    boolean resumed,transferring;
    Object backCallback;
    final Handler main=new Handler(Looper.getMainLooper());
    final ArrayList<Integer> pendingCopies=new ArrayList<>();
    final ArrayList<Uri> pendingNcm=new ArrayList<>();
    String pendingPlaylist="",pendingCookie="";
    DownloadOptions.Quality pendingQuality=DownloadOptions.Quality.EXHIGH;
    DownloadOptions.Format pendingFormat=DownloadOptions.Format.ORIGINAL;
    boolean pendingAutoNcm=true;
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
        syncAccountFlag();
        canvas.syncTargets();
        canvas.invalidate();
        if(media.isPlaying()&&(ui.player||ui.playerOpen>0.01f))main.postDelayed(this,250);
    }};
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder binder){
            media=((Playback.Local)binder).host();lib=media.lib;
            ui=new Studio(lib);canvas=new FlowView(Main.this,ui);
            syncAccountFlag();
            root.removeAllViews();root.addView(canvas);
            media.changed=()->{main.removeCallbacks(tick);tick.run();};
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
    private void syncPrefsToUi(){
        if(ui==null)return;
        Prefs p=Prefs.get(this);
        AuthManager am=AuthManager.get(this);
        ui.accentMode=p.accentMode;
        ui.hapticsEnabled=p.hapticsEnabled;
        ui.autoSyncPlaylists=p.autoSyncPlaylists;
        ui.weakNetCacheFallback=p.weakNetCacheFallback;
        ui.globalSourceOrder=p.globalSourceOrder;
        ui.defaultAutoNcm=p.defaultAutoNcm;
        ui.defaultQualityLabel=DownloadOptions.Quality.fromKey(p.defaultQualityKey).label;
        ui.defaultFormatLabel=DownloadOptions.Format.fromKey(p.defaultFormatKey).label;
        ui.neteaseBadge=am.badge(OnlineTrack.Platform.NETEASE);
        ui.qqBadge=am.badge(OnlineTrack.Platform.QQ);
        ui.downloadQueue=p.downloadQueue;
        ui.downloadRunning=DownloadService.running;
        ui.downloadPaused=DownloadService.paused;
        if(media!=null){
            long bytes=media.cacheSizeBytes();
            ui.cacheSizeText=String.format(Locale.ROOT,"%.1f MB",bytes/(1024.0*1024.0));
        }
    }
    private String lastExtSyncKey="";
    private void syncAccountFlag(){
        if(ui==null)return;
        AuthManager am=AuthManager.get(this);
        boolean nb=am.hasAccount(OnlineTrack.Platform.NETEASE);
        boolean qb=am.hasAccount(OnlineTrack.Platform.QQ);
        ui.neteaseBound=nb;
        ui.qqBound=qb;
        ui.accountActive=nb||qb;
        syncPrefsToUi();
        String syncKey=(nb?"N:"+AuthManager.mask(am.cookie(OnlineTrack.Platform.NETEASE)):"")
            +"|"+(qb?"Q:"+AuthManager.mask(am.cookie(OnlineTrack.Platform.QQ)):"");
        if(!syncKey.equals(lastExtSyncKey)){
            lastExtSyncKey=syncKey;
            if(nb||qb){
                if(Prefs.get(this).autoSyncPlaylists)loadExternalPlaylists(true);
            }else{
                ui.neteaseCreated.clear();ui.neteaseSubscribed.clear();ui.qqPlaylists.clear();
                ui.extPlaylistStatus="";
            }
        }
    }
    private void loadExternalPlaylists(boolean force){
        if(ui==null||isDestroyed())return;
        if(ui.extLoading&&!force)return;
        AuthManager am=AuthManager.get(this);
        final String nc=am.cookie(OnlineTrack.Platform.NETEASE);
        final String qc=am.cookie(OnlineTrack.Platform.QQ);
        if(nc.isEmpty()&&qc.isEmpty())return;
        ui.extLoading=true;ui.extPlaylistStatus="正在同步外部歌单…";
        if(canvas!=null)canvas.invalidate();
        Files.worker.execute(()->{
            ArrayList<RemotePlaylist> nCreated=new ArrayList<>();
            ArrayList<RemotePlaylist> nSub=new ArrayList<>();
            ArrayList<RemotePlaylist> qList=new ArrayList<>();
            String err="";
            if(!nc.isEmpty()){
                try{
                    for(RemotePlaylist rp:Netease.userPlaylists(nc)){
                        if(rp.subscribed)nSub.add(rp);else nCreated.add(rp);
                    }
                }catch(Exception e){
                    err=e.getMessage()==null?"读取网易云歌单失败":e.getMessage();
                }
            }
            if(!qc.isEmpty()){
                try{qList.addAll(QqMusic.userPlaylists(qc));}catch(Exception ignored){}
            }
            final String fErr=err;
            main.post(()->{
                if(isDestroyed()||ui==null)return;
                ui.extLoading=false;
                ui.neteaseCreated.clear();ui.neteaseCreated.addAll(nCreated);
                ui.neteaseSubscribed.clear();ui.neteaseSubscribed.addAll(nSub);
                ui.qqPlaylists.clear();ui.qqPlaylists.addAll(qList);
                if(!fErr.isEmpty())ui.extPlaylistStatus=fErr;
                else if(nCreated.isEmpty()&&nSub.isEmpty())ui.extPlaylistStatus="未找到网易云歌单";
                else ui.extPlaylistStatus="";
                if(canvas!=null)canvas.invalidate();
            });
        });
    }
    private void openExternalPlaylist(String spec){
        if(ui==null||spec==null||spec.isEmpty())return;
        int sep=spec.indexOf(':');
        if(sep<0)return;
        String group=spec.substring(0,sep);
        int idx=-1;
        try{idx=Integer.parseInt(spec.substring(sep+1));}catch(NumberFormatException ignored){}
        ArrayList<RemotePlaylist> src="nc".equals(group)?ui.neteaseCreated:("ns".equals(group)?ui.neteaseSubscribed:ui.qqPlaylists);
        if(idx<0||idx>=src.size())return;
        final RemotePlaylist rp=src.get(idx);
        ui.activeExtPlaylist=rp;
        showSheet("extPlaylist");
        if(rp.platform!=OnlineTrack.Platform.NETEASE){
            ui.extTracksLoading=false;
            if(rp.tracks.isEmpty())notice("QQ 音乐歌单暂不支持直读曲目列表，可点击下载入口");
            return;
        }
        if(!rp.tracks.isEmpty()){ui.extTracksLoading=false;return;}
        final String nc=AuthManager.get(this).cookie(OnlineTrack.Platform.NETEASE);
        ui.extTracksLoading=true;
        if(canvas!=null)canvas.invalidate();
        Files.worker.execute(()->{
            List<OnlineTrack> loaded=Collections.emptyList();
            String err="";
            try{loaded=Netease.playlistTracks(rp.id,nc);}
            catch(Exception e){err=e.getMessage()==null?"读取歌单曲目失败":e.getMessage();}
            final List<OnlineTrack> fLoaded=loaded;final String fErr=err;
            main.post(()->{
                if(isDestroyed()||ui==null)return;
                ui.extTracksLoading=false;
                rp.tracks.clear();rp.tracks.addAll(fLoaded);
                if(!fErr.isEmpty())notice(fErr);
                if(canvas!=null)canvas.invalidate();
            });
        });
    }
    private GradientDrawable pillBg(int fillColor,int strokeColor,float radiusDp){
        float d=getResources().getDisplayMetrics().density;
        GradientDrawable gd=new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusDp*d);
        if(strokeColor!=0)gd.setStroke((int)Math.max(1,d),strokeColor);
        return gd;
    }
    private void styleGlassDialog(android.app.AlertDialog dialog){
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
        if(state!=null){
            if(state.containsKey("outgoing"))pendingCopies.addAll(state.getIntegerArrayList("outgoing"));
            pendingPlaylist=state.getString("pendingPlaylist","");
            pendingQuality=DownloadOptions.Quality.fromKey(state.getString("pendingQuality","exhigh"));
            pendingFormat=DownloadOptions.Format.fromKey(state.getString("pendingFormat","original"));
            pendingAutoNcm=state.getBoolean("pendingAutoNcm",true);
            ArrayList<String> ncmUris=state.getStringArrayList("pendingNcm");
            if(ncmUris!=null)for(String s:ncmUris)pendingNcm.add(Uri.parse(s));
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
        out.putIntegerArrayList("outgoing",pendingCopies);
        if(!pendingPlaylist.isEmpty())out.putString("pendingPlaylist",pendingPlaylist);
        out.putString("pendingQuality",pendingQuality.apiLevel);
        out.putString("pendingFormat",pendingFormat.key);
        out.putBoolean("pendingAutoNcm",pendingAutoNcm);
        if(!pendingNcm.isEmpty()){
            ArrayList<String> uris=new ArrayList<>(pendingNcm.size());
            for(Uri u:pendingNcm)uris.add(u.toString());
            out.putStringArrayList("pendingNcm",uris);
        }
    }
    @Override protected void onResume(){super.onResume();resumed=true;tick.run();main.removeCallbacks(downloadTick);downloadTick.run();}
    @Override protected void onPause(){resumed=false;main.removeCallbacks(tick);main.removeCallbacks(downloadTick);super.onPause();}
    @Override protected void onDestroy(){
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
        else if(!ui.sheet.isEmpty())showSheet("");
        else if(ui.player)ui.player=false;
        else if(ui.tab==1&&!ui.query.isEmpty()){clearSearch();}
        else if(ui.tab!=0){ui.tab=0;ui.scroll=0;}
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
    private void clearSearch(){
        searchGen.incrementAndGet();
        main.removeCallbacks(searchDebounce);
        ui.query="";ui.scroll=0;ui.onlineResults.clear();ui.onlineStatus="";
    }
    private void scheduleOnlineSearch(){
        main.removeCallbacks(searchDebounce);
        if(ui==null||ui.query.trim().isEmpty()){
            searchGen.incrementAndGet();
            if(ui!=null){ui.onlineResults.clear();ui.onlineStatus="";}
            if(canvas!=null)canvas.invalidate();
            return;
        }
        ui.onlineStatus="准备同步检索网易云与 QQ 音乐…";
        main.postDelayed(searchDebounce,350);
    }
    private void runOnlineSearch(){
        if(ui==null||isDestroyed())return;
        final String q=ui.query.trim();
        if(q.isEmpty())return;
        final int gen=searchGen.incrementAndGet();
        AuthManager am=AuthManager.get(this);
        final String nCookie=am.cookie(OnlineTrack.Platform.NETEASE);
        final String qCookie=am.cookie(OnlineTrack.Platform.QQ);
        ui.onlineStatus="正在同时搜索网易云与 QQ 音乐…";
        if(canvas!=null)canvas.invalidate();
        Files.worker.execute(()->{
            UnifiedSearch.Result res=UnifiedSearch.searchBoth(q,15,Netease.provider(),nCookie,QqMusic.provider(),qCookie);
            main.post(()->{
                if(isDestroyed()||ui==null||gen!=searchGen.get())return;
                ui.onlineResults.clear();
                ui.onlineResults.addAll(res.tracks);
                ui.onlineStatus=res.statusLine();
                if(canvas!=null)canvas.invalidate();
            });
        });
    }
    private void input(){
        if(field!=null){field.requestFocus();keyboard(true);return;}
        field=new EditText(this);field.setSingleLine();field.setHint("同时搜索本地、网易云与 QQ 音乐");
        field.setTextColor(Color.WHITE);field.setHintTextColor(Studio.SECOND);field.setBackgroundColor(0);
        field.setPadding(0,0,0,0);field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);field.setText(ui.query);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,14.5f*canvas.scale);field.setSelection(field.length());
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        float scale=canvas.scale;
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams((int)((ui.w-116)*scale),(int)(48*scale));
        p.leftMargin=(int)(65*scale);p.topMargin=(int)((ui.top+67)*scale);
        field.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable e){}
            public void onTextChanged(CharSequence s,int a,int b,int c){
                ui.query=s.toString();ui.scroll=0;
                scheduleOnlineSearch();
                canvas.invalidate();
            }
        });
        field.setOnEditorActionListener((v,action,e)->{
            main.removeCallbacks(searchDebounce);
            runOnlineSearch();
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
    private void showSheet(String name){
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
        if(!done.isEmpty()&&ui.tab!=3){ui.tab=2;ui.filter=0;ui.scroll=0;}
        canvas.syncTargets();
        String title=DownloadService.reportTitle.isEmpty()?"任务完成":DownloadService.reportTitle;
        String message=DownloadService.report.isEmpty()?"任务已结束":DownloadService.report;
        new android.app.AlertDialog.Builder(this).setTitle(title).setMessage(message)
            .setPositiveButton("知道了",null).show();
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
    private String readClipboard(){
        ClipboardManager cm=getSystemService(ClipboardManager.class);
        if(cm!=null&&cm.hasPrimaryClip()&&cm.getPrimaryClip().getItemCount()>0){
            CharSequence clip=cm.getPrimaryClip().getItemAt(0).coerceToText(this);
            if(clip!=null)return clip.toString().trim();
        }
        return "";
    }

    /** 账号与音源绑定管理弹窗（网易云 / QQ 音乐独立配置 + 验证 + 加密存储开关）。 */
    void accountsPrompt(){
        float d=getResources().getDisplayMetrics().density;
        AuthManager am=AuthManager.get(this);
        AuthManager.Session ns=am.session(OnlineTrack.Platform.NETEASE);
        AuthManager.Session qs=am.session(OnlineTrack.Platform.QQ);

        ScrollView scroll=new ScrollView(this);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        scroll.addView(box);

        // 网易云区块
        TextView nTitle=new TextView(this);
        nTitle.setText("网易云音乐  ·  "+am.badge(OnlineTrack.Platform.NETEASE));
        nTitle.setTextSize(15);nTitle.setTextColor(Studio.WHITE);
        nTitle.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(nTitle);

        Button nWeb=new Button(this);
        nWeb.setText("扫码 / 手机号登录（推荐）");nWeb.setAllCaps(false);
        nWeb.setTextColor(0xff0f1a2e);nWeb.setBackground(pillBg(0xff9cc7ff,0x66ffffff,16f));
        nWeb.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams nwlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)(44*d));
        nwlp.topMargin=(int)(8*d);nwlp.bottomMargin=(int)(8*d);
        box.addView(nWeb,nwlp);

        TextView nHint=new TextView(this);
        nHint.setText("或手动粘贴 Cookie（备用）：");nHint.setTextSize(11.5f);nHint.setTextColor(Studio.SECOND);
        box.addView(nHint);

        LinearLayout nRow=new LinearLayout(this);nRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText nInput=new EditText(this);nInput.setSingleLine(true);
        nInput.setHint(ns.cookie.isEmpty()?"填入 MUSIC_U=… 或完整 Cookie":"已绑定："+AuthManager.mask(ns.cookie)+"（留空保持不变）");
        nInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        nInput.setTextColor(Studio.WHITE);nInput.setHintTextColor(Studio.SECOND);
        nRow.addView(nInput,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        Button nPaste=new Button(this);nPaste.setText("粘贴");nPaste.setAllCaps(false);nPaste.setTextColor(Studio.BLUE);nPaste.setBackgroundColor(0);
        nPaste.setOnClickListener(v->nInput.setText(readClipboard()));
        nRow.addView(nPaste);
        box.addView(nRow);

        LinearLayout nActions=new LinearLayout(this);nActions.setOrientation(LinearLayout.HORIZONTAL);
        Button nVerify=new Button(this);nVerify.setText("验证并保存");nVerify.setAllCaps(false);nVerify.setTextColor(Studio.BLUE);nVerify.setBackgroundColor(0);
        Button nClear=new Button(this);nClear.setText("解绑");nClear.setAllCaps(false);nClear.setTextColor(Studio.ROSE);nClear.setBackgroundColor(0);
        nActions.addView(nVerify);nActions.addView(nClear);
        box.addView(nActions);

        // 分隔线
        View div=new View(this);div.setBackgroundColor(0x28ffffff);
        LinearLayout.LayoutParams dlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)Math.max(1,d));
        dlp.topMargin=(int)(10*d);dlp.bottomMargin=(int)(12*d);
        box.addView(div,dlp);

        // QQ 音乐区块
        TextView qTitle=new TextView(this);
        qTitle.setText("QQ 音乐  ·  "+am.badge(OnlineTrack.Platform.QQ));
        qTitle.setTextSize(15);qTitle.setTextColor(Studio.WHITE);
        qTitle.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(qTitle);

        Button qWeb=new Button(this);
        qWeb.setText("QQ / 微信扫码登录（推荐）");qWeb.setAllCaps(false);
        qWeb.setTextColor(0xff0f1a2e);qWeb.setBackground(pillBg(0xff9cc7ff,0x66ffffff,16f));
        qWeb.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams qwlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)(44*d));
        qwlp.topMargin=(int)(8*d);qwlp.bottomMargin=(int)(8*d);
        box.addView(qWeb,qwlp);

        TextView qHint=new TextView(this);
        qHint.setText("或手动粘贴 Cookie（备用）：");qHint.setTextSize(11.5f);qHint.setTextColor(Studio.SECOND);
        box.addView(qHint);

        LinearLayout qRow=new LinearLayout(this);qRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText qInput=new EditText(this);qInput.setSingleLine(true);
        qInput.setHint(qs.cookie.isEmpty()?"填入 uin=…; qqmusic_key=… Cookie":"已绑定："+AuthManager.mask(qs.cookie)+"（留空保持不变）");
        qInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        qInput.setTextColor(Studio.WHITE);qInput.setHintTextColor(Studio.SECOND);
        qRow.addView(qInput,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        Button qPaste=new Button(this);qPaste.setText("粘贴");qPaste.setAllCaps(false);qPaste.setTextColor(Studio.BLUE);qPaste.setBackgroundColor(0);
        qPaste.setOnClickListener(v->qInput.setText(readClipboard()));
        qRow.addView(qPaste);
        box.addView(qRow);

        LinearLayout qActions=new LinearLayout(this);qActions.setOrientation(LinearLayout.HORIZONTAL);
        Button qSave=new Button(this);qSave.setText("保存绑定");qSave.setAllCaps(false);qSave.setTextColor(Studio.BLUE);qSave.setBackgroundColor(0);
        Button qClear=new Button(this);qClear.setText("解绑");qClear.setAllCaps(false);qClear.setTextColor(Studio.ROSE);qClear.setBackgroundColor(0);
        qActions.addView(qSave);qActions.addView(qClear);
        box.addView(qActions);

        CheckBox remember=new CheckBox(this);
        remember.setText("使用系统 Keystore 加密记住本机（不勾选则仅存本次内存）");
        remember.setTextColor(Studio.WHITE);remember.setTextSize(12.5f);
        remember.setChecked(ns.persisted||qs.persisted);
        remember.setPadding(0,(int)(8*d),0,0);
        box.addView(remember);

        TextView note=new TextView(this);
        note.setText("说明：扫码 / 手机号登录通过应用内官方网页完成，本机仅读取对应官方域名的登录 Cookie，绝不传给音频 CDN 或写入日志。QQ 音乐受平台授权限制，在线播放无直链时将自动切换至已匹配的网易云或本地音源。");
        note.setTextSize(11.5f);note.setTextColor(Studio.SECOND);note.setPadding(0,(int)(8*d),0,(int)(4*d));
        box.addView(note);

        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("账号与音源绑定").setView(scroll).setPositiveButton("完成",null).create();

        nWeb.setOnClickListener(v->{
            dialog.dismiss();
            startActivityForResult(new Intent(this,LoginActivity.class)
                .putExtra(LoginActivity.EXTRA_PLATFORM,"NETEASE")
                .putExtra(LoginActivity.EXTRA_PERSIST,remember.isChecked()),9);
        });
        qWeb.setOnClickListener(v->{
            dialog.dismiss();
            startActivityForResult(new Intent(this,LoginActivity.class)
                .putExtra(LoginActivity.EXTRA_PLATFORM,"QQ")
                .putExtra(LoginActivity.EXTRA_PERSIST,remember.isChecked()),9);
        });

        nVerify.setOnClickListener(v->{
            String raw=nInput.getText().toString().trim();
            if(raw.isEmpty())raw=ns.cookie;
            if(raw.isEmpty()){Toast.makeText(this,"请先粘贴网易云 Cookie",Toast.LENGTH_SHORT).show();return;}
            final String cookie=PlaylistLink.cookie(raw);
            final boolean persist=remember.isChecked();
            nTitle.setText("网易云音乐  ·  正在验证…");
            Files.worker.execute(()->{
                String nick=null;String err="";
                try{nick=Netease.verifyAccount(cookie);}catch(Exception e){err=e.getMessage()==null?"验证失败":e.getMessage();}
                final String fNick=nick;final String fErr=err;
                main.post(()->{
                    if(isDestroyed())return;
                    if(fNick!=null){
                        am.save(OnlineTrack.Platform.NETEASE,cookie,fNick,true,persist);
                        nTitle.setText("网易云音乐  ·  "+am.badge(OnlineTrack.Platform.NETEASE));
                        nInput.setText("");
                        Toast.makeText(this,"已绑定网易云："+fNick,Toast.LENGTH_SHORT).show();
                    }else{
                        am.save(OnlineTrack.Platform.NETEASE,cookie,"",false,persist);
                        nTitle.setText("网易云音乐  ·  "+am.badge(OnlineTrack.Platform.NETEASE));
                        Toast.makeText(this,fErr.isEmpty()?"已保存凭证（未读到昵称，可能需检查 Cookie）":"已保存凭证："+fErr,Toast.LENGTH_LONG).show();
                    }
                    syncAccountFlag();if(canvas!=null)canvas.invalidate();
                });
            });
        });
        nClear.setOnClickListener(v->{
            am.clear(OnlineTrack.Platform.NETEASE);
            nInput.setText("");
            nTitle.setText("网易云音乐  ·  未绑定");
            syncAccountFlag();if(canvas!=null)canvas.invalidate();
        });
        qSave.setOnClickListener(v->{
            String raw=qInput.getText().toString().trim();
            if(raw.isEmpty())raw=qs.cookie;
            if(raw.isEmpty()){Toast.makeText(this,"请先粘贴 QQ 音乐 Cookie",Toast.LENGTH_SHORT).show();return;}
            String cookie=QqMusic.normalizeCookie(raw);
            String uin=QqMusic.extractUin(cookie);
            String nick="0".equals(uin)?"":"QQ "+uin;
            am.save(OnlineTrack.Platform.QQ,cookie,nick,!"0".equals(uin),remember.isChecked());
            qInput.setText("");
            qTitle.setText("QQ 音乐  ·  "+am.badge(OnlineTrack.Platform.QQ));
            syncAccountFlag();if(canvas!=null)canvas.invalidate();
            Toast.makeText(this,"已保存 QQ 音乐绑定",Toast.LENGTH_SHORT).show();
        });
        qClear.setOnClickListener(v->{
            am.clear(OnlineTrack.Platform.QQ);
            qInput.setText("");
            qTitle.setText("QQ 音乐  ·  未绑定");
            syncAccountFlag();if(canvas!=null)canvas.invalidate();
        });
        styleGlassDialog(dialog);
    }

    /** 自建歌单新建/重命名对话框（暗色液态玻璃样式）。 */
    void createPlaylistPrompt(){
        float d=getResources().getDisplayMetrics().density;
        LinearLayout wrap=new LinearLayout(this);wrap.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("例如：通勤精选 / 深夜循环");
        name.setTextColor(Studio.WHITE);name.setHintTextColor(Studio.SECOND);
        name.setPadding((int)(14*d),(int)(10*d),(int)(14*d),(int)(10*d));
        name.setBackground(pillBg(0x22ffffff,0x33ffffff,14f));
        wrap.addView(name,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("新建歌单").setView(wrap)
            .setNegativeButton("取消",null).setPositiveButton("创建",(di,w)->{
                String t=name.getText().toString().trim();
                if(t.isEmpty()){notice("歌单名称不能为空");return;}
                Playlist p=lib.createPlaylist(t);
                media.store();
                if(ui.pendingPickSongIdx>=0&&ui.pendingPickSongIdx<lib.songs.size()){
                    lib.toggleInPlaylist(p.id,ui.pendingPickSongIdx);
                    ui.pendingPickSongIdx=-1;
                    media.store();
                    notice("已创建「"+p.name+"」并加入歌曲");
                }else{
                    ui.tab=2;ui.filter=2;ui.scroll=0;ui.activePlaylistId=p.id;
                    notice("已创建歌单「"+p.name+"」");
                }
                canvas.syncTargets();
            }).create();
        styleGlassDialog(dialog);
    }

    void renamePlaylistPrompt(){
        Playlist p=lib.findPlaylist(ui.activePlaylistId);
        if(p==null)return;
        float d=getResources().getDisplayMetrics().density;
        LinearLayout wrap=new LinearLayout(this);wrap.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(p.name);name.setSelection(p.name.length());
        name.setTextColor(Studio.WHITE);
        name.setPadding((int)(14*d),(int)(10*d),(int)(14*d),(int)(10*d));
        name.setBackground(pillBg(0x22ffffff,0x33ffffff,14f));
        wrap.addView(name,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("重命名歌单").setView(wrap)
            .setNegativeButton("取消",null).setPositiveButton("保存",(di,w)->{
                if(lib.renamePlaylist(p.id,name.getText().toString())){
                    media.store();canvas.invalidate();notice("已重命名为「"+p.name+"」");
                }
            }).create();
        styleGlassDialog(dialog);
    }

    /** 将指定歌曲加入任意自建歌单（液态玻璃底部面板）。 */
    void pickPlaylistForSong(final int songIdx){
        if(songIdx<0||songIdx>=lib.songs.size())return;
        ui.pendingPickSongIdx=songIdx;
        showSheet("pickPlaylist");
    }

    /** 打开在线歌曲液态玻璃底部操作面板（替代系统灰框对话框）。 */
    void onlineActionPrompt(int idx){
        ArrayList<OnlineTrack> shown=new ArrayList<>();
        for(OnlineTrack t:ui.onlineResults){
            if(ui.source==Library.LOCAL)continue;
            if(ui.source!=0&&(t.origins&ui.source)==0)continue;
            shown.add(t);
        }
        if(idx<0||idx>=shown.size())return;
        ui.pendingOnlineTrack=shown.get(idx);
        showSheet("onlineAction");
    }

    void playlistPrompt(){
        float d=getResources().getDisplayMetrics().density;
        AuthManager am=AuthManager.get(this);
        ScrollView scroll=new ScrollView(this);
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        scroll.addView(box);

        TextView tip=new TextView(this);
        tip.setText("粘贴网易云歌单链接（支持分享文本和歌单 ID）");
        tip.setTextSize(13);tip.setTextColor(Studio.SECOND);
        box.addView(tip);

        LinearLayout linkRow=new LinearLayout(this);linkRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText link=new EditText(this);link.setSingleLine(true);link.setHint("https://music.163.com/playlist?id=…");
        link.setTextColor(Studio.WHITE);link.setHintTextColor(Studio.SECOND);
        link.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        if(!pendingPlaylist.isEmpty())link.setText(pendingPlaylist);
        linkRow.addView(link,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));

        Button pasteBtn=new Button(this);pasteBtn.setText("粘贴");pasteBtn.setAllCaps(false);pasteBtn.setTextColor(Studio.BLUE);
        pasteBtn.setBackgroundColor(0);
        pasteBtn.setOnClickListener(v->link.setText(readClipboard()));
        linkRow.addView(pasteBtn);
        box.addView(linkRow);

        String boundCookie=am.cookie(OnlineTrack.Platform.NETEASE);
        EditText cookie=new EditText(this);cookie.setSingleLine(true);
        cookie.setHint(boundCookie.isEmpty()?"登录 Cookie（可选，MUSIC_U=…）":"将使用已绑定网易云账号（可在此临时覆盖）");
        cookie.setTextColor(Studio.WHITE);cookie.setHintTextColor(Studio.SECOND);
        box.addView(cookie);

        TextView qLabel=new TextView(this);qLabel.setText("下载音质（最高可用档，无权限自动向下回退）");
        qLabel.setTextSize(13);qLabel.setTextColor(Studio.SECOND);qLabel.setPadding(0,(int)(12*d),0,(int)(2*d));
        box.addView(qLabel);
        Spinner qualitySpinner=new Spinner(this);
        qualitySpinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,DownloadOptions.Quality.labels()));
        qualitySpinner.setSelection(pendingQuality.ordinal());
        box.addView(qualitySpinner);

        TextView fLabel=new TextView(this);fLabel.setText("输出格式（不匹配时自动转码，无损不伪升）");
        fLabel.setTextSize(13);fLabel.setTextColor(Studio.SECOND);fLabel.setPadding(0,(int)(10*d),0,(int)(2*d));
        box.addView(fLabel);
        Spinner formatSpinner=new Spinner(this);
        formatSpinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,DownloadOptions.Format.labels()));
        formatSpinner.setSelection(pendingFormat.ordinal());
        box.addView(formatSpinner);

        CheckBox autoNcm=new CheckBox(this);
        autoNcm.setText("下载到 NCM 时自动解密并输出所选格式");
        autoNcm.setTextColor(Studio.WHITE);autoNcm.setTextSize(13);
        autoNcm.setChecked(pendingAutoNcm);
        autoNcm.setPadding(0,(int)(10*d),0,0);
        box.addView(autoNcm);

        TextView hint=new TextView(this);
        hint.setText("提示：无损 / Hi-Res / 臻音 / 超清母带通常需要会员 Cookie。输出 MP3 时写入 UTF-16 中文标签。");
        hint.setTextSize(11.5f);hint.setTextColor(Studio.SECOND);hint.setPadding(0,(int)(6*d),0,(int)(4*d));
        box.addView(hint);

        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("下载网易云歌单").setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton("下一步：选择文件夹",null).create();
        dialog.setOnShowListener(x->dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String text=link.getText().toString().trim();
            if(PlaylistLink.playlistId(text)<0){Toast.makeText(this,"请粘贴有效的网易云歌单链接",Toast.LENGTH_SHORT).show();return;}
            pendingPlaylist=text;
            String customCookie=cookie.getText().toString().trim();
            pendingCookie=customCookie.isEmpty()?boundCookie:customCookie;
            pendingQuality=DownloadOptions.Quality.values()[qualitySpinner.getSelectedItemPosition()];
            pendingFormat=DownloadOptions.Format.values()[formatSpinner.getSelectedItemPosition()];
            pendingAutoNcm=autoNcm.isChecked();
            Prefs p=Prefs.get(this);
            p.defaultQualityKey=pendingQuality.apiLevel;
            p.defaultFormatKey=pendingFormat.key;
            p.defaultAutoNcm=pendingAutoNcm;
            p.save();syncPrefsToUi();
            dialog.dismiss();pick(6);
        }));
        styleGlassDialog(dialog);
    }

    private void openQueue(int id,List<Integer> from){
        if(id<0||id>=lib.songs.size()||!lib.songs.get(id).playable()){notice("清单记录还没有匹配的本地或在线音源");return;}
        lib.setQueue(from);media.play(id);showSheet("");
    }
    void act(String code){
        if(media==null||code==null||code.isEmpty())return;
        int colon=code.indexOf(':');
        String key=colon<0?code:code.substring(0,colon);
        String arg=colon<0?"":code.substring(colon+1);
        int value=0;
        if(!arg.isEmpty()&&!key.equals("pl")&&!key.equals("pickPl")&&!key.equals("extPl")&&!key.equals("dlTask"))try{value=Integer.parseInt(arg);}catch(NumberFormatException ignored){}
        if(!key.equals("input"))endInput();
        switch(key){
            case "dismiss": ui.pendingPickSongIdx=-1;showSheet("");break;
            case "tab": ui.pendingPickSongIdx=-1;ui.tab=value;ui.scroll=0;break;
            case "full":ui.player=true;break;
            case "back":handleBack();break;
            case "all":ui.tab=2;ui.filter=0;ui.scroll=0;break;
            case "input":input();break;
            case "accounts":showSheet("");accountsPrompt();break;
            case "settings":syncPrefsToUi();showSheet("settings");break;
            case "downloads":syncPrefsToUi();showSheet("downloads");break;
            case "toggleLyrics":ui.lyricsOpen=!ui.lyricsOpen;break;
            case "accent":{
                Prefs p=Prefs.get(this);p.accentMode=Math.max(0,Math.min(2,value));p.save();
                syncPrefsToUi();notice("强调色："+Theme.accentLabel(p.accentMode));break;
            }
            case "toggleAutoSync":{
                Prefs p=Prefs.get(this);p.autoSyncPlaylists=!p.autoSyncPlaylists;p.save();
                syncPrefsToUi();notice(p.autoSyncPlaylists?"已开启外部歌单自动同步":"已关闭自动同步");break;
            }
            case "toggleWeakNetCache":{
                Prefs p=Prefs.get(this);p.weakNetCacheFallback=!p.weakNetCacheFallback;p.save();
                syncPrefsToUi();notice(p.weakNetCacheFallback?"已开启弱网缓存回退":"已关闭弱网缓存回退");break;
            }
            case "toggleHaptics":{
                Prefs p=Prefs.get(this);p.hapticsEnabled=!p.hapticsEnabled;p.save();
                syncPrefsToUi();notice(p.hapticsEnabled?"已开启齿轮触觉反馈":"已关闭触觉反馈");break;
            }
            case "toggleAutoNcm":{
                Prefs p=Prefs.get(this);p.defaultAutoNcm=!p.defaultAutoNcm;p.save();
                pendingAutoNcm=p.defaultAutoNcm;
                syncPrefsToUi();notice(p.defaultAutoNcm?"下载自动解密 NCM：开":"下载自动解密 NCM：关");break;
            }
            case "cycleSourceOrder":{
                Prefs p=Prefs.get(this);p.globalSourceOrder=(p.globalSourceOrder+1)%4;p.save();
                syncPrefsToUi();notice("音源顺序："+Prefs.sourceOrderLabel(p.globalSourceOrder));break;
            }
            case "clearCache":{
                int removed=media.clearStreamCache();
                syncPrefsToUi();notice("已清理 "+removed+" 个临时缓存文件");break;
            }
            case "clearHistory":
                lib.clearHistory();media.store();notice("已清空播放历史");break;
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
                DownloadService.requestPauseToggle(this);
                syncPrefsToUi();
                notice(DownloadService.paused?"已暂停下载队列":"已继续下载队列");
                break;
            case "dlRetryAll":{
                Prefs p=Prefs.get(this);
                int n=p.downloadQueue.retryAllFailed();
                p.saveQueue();syncPrefsToUi();
                notice(n>0?"已将 "+n+" 项失败任务重新排队（点歌单下载可继续执行）":"没有需要重试的失败任务");
                break;
            }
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
                    else if(dt.state==DownloadQueue.FAILED||dt.state==DownloadQueue.CANCELLED){
                        p.downloadQueue.retry(arg);notice("已重新排队，重新启动歌单下载即可补齐");
                    }else{
                        p.downloadQueue.togglePause(arg);
                        notice(dt.state==DownloadQueue.PAUSED?"已暂停":"已恢复排队");
                    }
                    p.saveQueue();syncPrefsToUi();
                }
                break;
            }
            case "oaSrc":
                if(ui.pendingOnlineTrack!=null){
                    int sIdx=lib.addOnline(ui.pendingOnlineTrack);
                    if(sIdx>=0){
                        lib.songs.get(sIdx).preferredSource=value;
                        media.store();
                        notice("此曲优先音源已设："+(value==0?"自动":value==Library.LOCAL?"本地":value==Library.NETEASE?"网易云":"QQ 音乐"));
                    }
                }
                break;
            case "refreshExtPl":loadExternalPlaylists(true);break;
            case "extPl":openExternalPlaylist(arg);break;
            case "extTrack":
                if(ui.activeExtPlaylist!=null&&value>=0&&value<ui.activeExtPlaylist.tracks.size()){
                    ui.pendingOnlineTrack=ui.activeExtPlaylist.tracks.get(value);
                    showSheet("onlineAction");
                }
                break;
            case "extPlayAll":
                if(ui.activeExtPlaylist!=null&&!ui.activeExtPlaylist.tracks.isEmpty()){
                    ArrayList<Integer> q=new ArrayList<>(ui.activeExtPlaylist.tracks.size());
                    for(OnlineTrack ot:ui.activeExtPlaylist.tracks){
                        int sIdx=lib.addOnline(ot);
                        if(sIdx>=0)q.add(sIdx);
                    }
                    if(!q.isEmpty()){
                        media.store();
                        lib.setQueue(q);media.play(q.get(0));showSheet("");ui.player=true;
                    }
                }else notice("歌单暂无可播放曲目");
                break;
            case "extDownload":
                if(ui.activeExtPlaylist!=null){
                    if(ui.activeExtPlaylist.platform==OnlineTrack.Platform.NETEASE){
                        pendingPlaylist=ui.activeExtPlaylist.shareUrl();
                        showSheet("");playlistPrompt();
                    }else notice("当前下载器仅支持网易云歌单直链");
                }
                break;
            case "oaPlay":
                if(ui.pendingOnlineTrack!=null){
                    int sIdx=lib.addOnline(ui.pendingOnlineTrack);
                    if(sIdx>=0){
                        media.store();lib.setQueue(Collections.singletonList(sIdx));
                        media.play(sIdx);showSheet("");ui.player=true;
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
                        lib.songs.get(sIdx).liked=true;media.store();showSheet("");
                        notice("已收藏「"+ui.pendingOnlineTrack.title+"」");
                    }
                }
                break;
            case "oaDownload":showSheet("");playlistPrompt();break;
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
            case "newPlaylist":showSheet("");createPlaylistPrompt();break;
            case "renamePlaylist":renamePlaylistPrompt();break;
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
            case "pl":ui.activePlaylistId=arg;showSheet("playlistView");break;
            case "plRow":
                Playlist cp=lib.findPlaylist(ui.activePlaylistId);
                openQueue(value,cp==null?ui.browseItems():cp.songIds);break;
            case "online":onlineActionPrompt(value);break;
            case "playlist":showSheet("");playlistPrompt();break;
            case "ncm":showSheet("");pick(7);break;
            case "cancelDownload":DownloadService.requestCancel(this);notice("正在取消任务…");break;
            case "clear":clearSearch();break;
            case "like":
                if(value>=0&&value<lib.songs.size()){Song s=lib.songs.get(value);s.liked=!s.liked;media.store();}break;
            case "queue":case "custom":case "import":case "quality":showSheet(key);break;
            case "tier":lib.prefer=value;media.store();showSheet("");notice("已保存，下次播放时优先使用");break;
            case "mode":
                lib.mode=(lib.mode+1)%3;media.store();
                notice(new String[]{"列表循环","单曲循环","随机播放"}[lib.mode]);break;
            case "source":ui.source=value;ui.scroll=0;break;
            case "filter":ui.filter=value;ui.scroll=0;break;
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
            case "row":openQueue(value,ui.browseItems());break;
            case "history":openQueue(value,lib.history);break;
            case "tile":openQueue(value,Arrays.asList(0,1,2,3));break;
            case "mix":
                lib.setQueue(lib.shown("",0));lib.mode=2;media.next(1);canvas.animateTrackSwitch(1);break;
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
                List<Integer> ids=lib.shown("",4);
                if(ui.selected.size()==ids.size())ui.selected.clear();else ui.selected.addAll(ids);break;
            case "transfer":
                if(transferring){notice("正在传输，请稍候");break;}
                if(ui.selected.isEmpty()){notice("请先勾选要复制的歌曲");break;}
                pendingCopies.clear();pendingCopies.addAll(ui.selected);pick(4);break;
        }
        if(canvas!=null)canvas.syncTargets();
        main.removeCallbacks(tick);tick.run();
    }
    void pick(int mode){
        try{
            boolean tree=mode==4||mode==6||mode==8;
            Intent i=new Intent(tree?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_OPEN_DOCUMENT);
            if(!tree)i.addCategory(Intent.CATEGORY_OPENABLE).setType((mode==1||mode==5)?"audio/*":"*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,mode==1||mode==5||mode==7);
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
        if(code==10){
            Uri dst=intent.getData();
            if(dst==null)return;
            final String json=Backup.exportJson(lib);
            Files.worker.execute(()->{
                String msg;
                try(java.io.OutputStream out=getContentResolver().openOutputStream(dst)){
                    if(out==null)throw new java.io.IOException("无法写入");
                    out.write(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    msg="已导出收藏与歌单备份（不含账号凭证）";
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
                            Backup.Summary s=Backup.mergeImport(lib,raw);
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
            boolean autoNcm=pendingAutoNcm;
            pendingPlaylist="";pendingCookie="";
            if(!DownloadService.startPlaylist(this,playlist,cookie,one,q,f,autoNcm)){notice("已有下载任务正在进行");return;}
            askNotify();main.removeCallbacks(downloadTick);downloadTick.run();return;
        }
        if(code==7){
            ArrayList<Uri> picked=collectUris(intent);
            if(picked.isEmpty())return;
            for(Uri u:picked)try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
            pendingNcm.clear();pendingNcm.addAll(picked);
            pick(8);return;
        }
        if(code==8){
            if(one==null||pendingNcm.isEmpty())return;
            keepTree(one);
            if(!DownloadService.startNcm(this,new ArrayList<>(pendingNcm),one)){notice("已有下载任务正在进行");return;}
            pendingNcm.clear();askNotify();main.removeCallbacks(downloadTick);downloadTick.run();return;
        }
        if(code==4){
            if(one==null||pendingCopies.isEmpty())return;
            ArrayList<Files.Copy> batch=new ArrayList<>();
            for(int i:pendingCopies)if(i>=0&&i<lib.songs.size()&&lib.songs.get(i).exportable()!=null)
                batch.add(new Files.Copy(lib.songs.get(i),batch.size()+1));
            pendingCopies.clear();
            new android.app.AlertDialog.Builder(this).setTitle("复制 "+batch.size()+" 首 MP3？")
                .setMessage("请确认目标是播放器的音乐文件夹。已有同名文件会跳过，请保持连接。")
                .setNegativeButton("取消",null).setPositiveButton("开始复制",(d,w)->{
                    transferring=true;notice("正在复制，请保持连接");
                    Files.worker.execute(()->{
                        String message;
                        try{message=Files.export(getContentResolver(),one,batch);}
                        catch(Exception e){message="无法写入，请检查设备与文件夹权限";}
                        final String done=message;
                        main.post(()->{transferring=false;if(!isDestroyed())notice(done);});
                    });
                }).show();return;
        }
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
                int start=lib.songs.size(),first=-1;
                for(Song s:results){
                    int j=lib.add(s);Song record=lib.songs.get(j);
                    if(!record.demo())record.art=-1-j;
                    if(code==5){
                        if(!lib.deck.contains(j))lib.deck.add(j);
                        if(first<0)first=lib.deck.indexOf(j);
                    }
                    Bitmap bm=Files.art.get(s);
                    if(bm!=null)Files.art.put(record,bm);
                }
                media.store();ui.scroll=0;
                if(code==5){ui.tab=0;ui.index=Math.max(0,first);}else if(ui.tab!=3){ui.tab=2;ui.filter=code==1?3:0;}
                canvas.syncTargets();
                notice("读取 "+results.size()+" 条，新增 "+(lib.songs.size()-start)+" 首"+(skipped>0?"，跳过 "+skipped+" 项":""));
            });
        });
    }
}
