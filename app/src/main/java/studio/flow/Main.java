package studio.flow;

import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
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
    private void syncAccountFlag(){
        if(ui==null)return;
        AuthManager am=AuthManager.get(this);
        ui.accountActive=am.hasAccount(OnlineTrack.Platform.NETEASE)||am.hasAccount(OnlineTrack.Platform.QQ);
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
        nWeb.setTextColor(0xff0f1a2e);nWeb.setBackgroundColor(0xff9cc7ff);
        nWeb.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams nwlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)(42*d));
        nwlp.topMargin=(int)(8*d);nwlp.bottomMargin=(int)(6*d);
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
        qWeb.setTextColor(0xff0f1a2e);qWeb.setBackgroundColor(0xff9cc7ff);
        qWeb.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams qwlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)(42*d));
        qwlp.topMargin=(int)(8*d);qwlp.bottomMargin=(int)(6*d);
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
        dialog.show();
    }

    /** 自建歌单新建/重命名对话框。 */
    void createPlaylistPrompt(){
        EditText name=new EditText(this);name.setSingleLine(true);name.setHint("例如：通勤精选 / 深夜循环");
        name.setTextColor(Studio.WHITE);name.setHintTextColor(Studio.SECOND);
        new android.app.AlertDialog.Builder(this).setTitle("新建歌单").setView(name)
            .setNegativeButton("取消",null).setPositiveButton("创建",(d,w)->{
                String t=name.getText().toString().trim();
                if(t.isEmpty()){notice("歌单名称不能为空");return;}
                Playlist p=lib.createPlaylist(t);
                media.store();
                ui.tab=2;ui.filter=2;ui.scroll=0;ui.activePlaylistId=p.id;
                canvas.syncTargets();
                notice("已创建歌单「"+p.name+"」");
            }).show();
    }

    void renamePlaylistPrompt(){
        Playlist p=lib.findPlaylist(ui.activePlaylistId);
        if(p==null)return;
        EditText name=new EditText(this);name.setSingleLine(true);name.setText(p.name);name.setSelection(p.name.length());
        name.setTextColor(Studio.WHITE);
        new android.app.AlertDialog.Builder(this).setTitle("重命名歌单").setView(name)
            .setNegativeButton("取消",null).setPositiveButton("保存",(d,w)->{
                if(lib.renamePlaylist(p.id,name.getText().toString())){
                    media.store();canvas.invalidate();notice("已重命名为「"+p.name+"」");
                }
            }).show();
    }

    /** 将指定歌曲加入任意自建歌单（含快速新建）。 */
    void pickPlaylistForSong(final int songIdx){
        if(songIdx<0||songIdx>=lib.songs.size())return;
        if(lib.playlists.isEmpty()){
            createPlaylistPrompt();
            notice("请先创建歌单，再添加歌曲");
            return;
        }
        String[] labels=new String[lib.playlists.size()];
        for(int i=0;i<lib.playlists.size();i++){
            Playlist p=lib.playlists.get(i);
            boolean has=p.songIds.contains(songIdx);
            labels[i]=(has?"✓ ":"")+p.name+"（"+p.songIds.size()+" 首）";
        }
        new android.app.AlertDialog.Builder(this).setTitle("添加到自建歌单")
            .setItems(labels,(d,which)->{
                Playlist p=lib.playlists.get(which);
                boolean added=lib.toggleInPlaylist(p.id,songIdx);
                media.store();canvas.invalidate();
                notice(added?"已加入「"+p.name+"」":"已从「"+p.name+"」移除");
            })
            .setNeutralButton("＋ 新建歌单",(d,w)->createPlaylistPrompt())
            .setNegativeButton("取消",null).show();
    }

    /** 在线搜索结果操作菜单：播放（自动换源）/ 加歌单 / 收藏 / 下载。 */
    void onlineActionPrompt(int idx){
        ArrayList<OnlineTrack> shown=new ArrayList<>();
        for(OnlineTrack t:ui.onlineResults){
            if(ui.source==Library.LOCAL)continue;
            if(ui.source!=0&&(t.origins&ui.source)==0)continue;
            shown.add(t);
        }
        if(idx<0||idx>=shown.size())return;
        final OnlineTrack track=shown.get(idx);
        String[] actions={"立即播放（自动切换可用音源）","添加到自建歌单","收藏到喜欢","复制歌名搜索/去歌单下载"};
        new android.app.AlertDialog.Builder(this)
            .setTitle(track.title+"  ·  "+track.artist)
            .setItems(actions,(d,which)->{
                int songIdx=lib.addOnline(track);
                if(songIdx<0)return;
                media.store();
                if(which==0){
                    lib.setQueue(Collections.singletonList(songIdx));
                    media.play(songIdx);
                    ui.player=true;
                    canvas.syncTargets();
                }else if(which==1){
                    pickPlaylistForSong(songIdx);
                }else if(which==2){
                    lib.songs.get(songIdx).liked=true;
                    media.store();
                    notice("已收藏「"+track.title+"」");
                }else{
                    playlistPrompt();
                }
            }).setNegativeButton("取消",null).show();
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
            dialog.dismiss();pick(6);
        }));
        dialog.show();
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
        if(!arg.isEmpty()&&!key.equals("pl"))try{value=Integer.parseInt(arg);}catch(NumberFormatException ignored){}
        if(!key.equals("input"))endInput();
        switch(key){
            case "dismiss": showSheet("");break;
            case "tab": ui.tab=value;ui.scroll=0;break;
            case "full":ui.player=true;break;
            case "back":handleBack();break;
            case "all":ui.tab=2;ui.filter=0;ui.scroll=0;break;
            case "input":input();break;
            case "accounts":showSheet("");accountsPrompt();break;
            case "newPlaylist":showSheet("");createPlaylistPrompt();break;
            case "renamePlaylist":renamePlaylistPrompt();break;
            case "deletePlaylist":
                Playlist dp=lib.findPlaylist(ui.activePlaylistId);
                if(dp!=null)new android.app.AlertDialog.Builder(this).setTitle("删除歌单「"+dp.name+"」？")
                    .setMessage("不会删除资料库里的歌曲文件。")
                    .setNegativeButton("取消",null).setPositiveButton("删除",(d,w)->{
                        lib.deletePlaylist(dp.id);media.store();ui.activePlaylistId="";showSheet("");notice("已删除歌单");
                    }).show();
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
