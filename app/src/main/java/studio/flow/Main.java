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
import studio.flow.Library.Song;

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
    private final Runnable clearStatus=()->{if(ui!=null&&canvas!=null){ui.status="";canvas.syncTargets();}};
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
        if(media.isPlaying()&&(ui.player||ui.playerOpen>0.01f))main.postDelayed(this,250);
    }};
    final ServiceConnection connection=new ServiceConnection(){
        public void onServiceConnected(ComponentName n,IBinder binder){
            media=((Playback.Local)binder).host();lib=media.lib;
            ui=new Studio(lib);canvas=new FlowView(Main.this,ui);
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
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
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
        // 仅保存歌单链接、下载偏好与文档 URI；敏感 Cookie 绝不写入 Bundle 或磁盘。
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
        else if(ui.tab==1&&!ui.query.isEmpty()){ui.query="";ui.scroll=0;}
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
    private void input(){
        if(field!=null){field.requestFocus();keyboard(true);return;}
        field=new EditText(this);field.setSingleLine();field.setHint("歌曲、歌手、专辑或平台");
        field.setTextColor(Color.WHITE);field.setHintTextColor(Studio.SECOND);field.setBackgroundColor(0);
        field.setPadding(0,0,0,0);field.setImeOptions(EditorInfo.IME_ACTION_SEARCH);field.setText(ui.query);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,15*canvas.scale);field.setSelection(field.length());
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        float scale=canvas.scale;
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams((int)((ui.w-116)*scale),(int)(48*scale));
        p.leftMargin=(int)(65*scale);p.topMargin=(int)((ui.top+67)*scale);
        field.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable e){}
            public void onTextChanged(CharSequence s,int a,int b,int c){ui.query=s.toString();ui.scroll=0;canvas.invalidate();}
        });
        field.setOnEditorActionListener((v,action,e)->{endInput();return true;});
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
    void playlistPrompt(){
        float d=getResources().getDisplayMetrics().density;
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
        LinearLayout.LayoutParams linkLp=new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f);
        linkRow.addView(link,linkLp);

        Button pasteBtn=new Button(this);pasteBtn.setText("粘贴");pasteBtn.setAllCaps(false);pasteBtn.setTextColor(Studio.BLUE);
        pasteBtn.setBackgroundColor(0);
        pasteBtn.setOnClickListener(v->{
            ClipboardManager cm=getSystemService(ClipboardManager.class);
            if(cm!=null&&cm.hasPrimaryClip()&&cm.getPrimaryClip().getItemCount()>0){
                CharSequence clip=cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if(clip!=null)link.setText(clip.toString().trim());
            }
        });
        linkRow.addView(pasteBtn);
        box.addView(linkRow);

        EditText cookie=new EditText(this);cookie.setSingleLine(true);cookie.setHint("登录 Cookie（可选，MUSIC_U=…，仅存内存）");
        cookie.setTextColor(Studio.WHITE);cookie.setHintTextColor(Studio.SECOND);
        box.addView(cookie);

        TextView qLabel=new TextView(this);qLabel.setText("下载音质（最高可用档，无权限自动向下回退）");
        qLabel.setTextSize(13);qLabel.setTextColor(Studio.SECOND);qLabel.setPadding(0,(int)(12*d),0,(int)(2*d));
        box.addView(qLabel);
        Spinner qualitySpinner=new Spinner(this);
        ArrayAdapter<String> qAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,DownloadOptions.Quality.labels());
        qualitySpinner.setAdapter(qAdapter);
        qualitySpinner.setSelection(pendingQuality.ordinal());
        box.addView(qualitySpinner);

        TextView fLabel=new TextView(this);fLabel.setText("输出格式（不匹配时自动转码，无损不伪升）");
        fLabel.setTextSize(13);fLabel.setTextColor(Studio.SECOND);fLabel.setPadding(0,(int)(10*d),0,(int)(2*d));
        box.addView(fLabel);
        Spinner formatSpinner=new Spinner(this);
        ArrayAdapter<String> fAdapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,DownloadOptions.Format.labels());
        formatSpinner.setAdapter(fAdapter);
        formatSpinner.setSelection(pendingFormat.ordinal());
        box.addView(formatSpinner);

        CheckBox autoNcm=new CheckBox(this);
        autoNcm.setText("下载到 NCM 时自动解密并输出所选格式");
        autoNcm.setTextColor(Studio.WHITE);autoNcm.setTextSize(13);
        autoNcm.setChecked(pendingAutoNcm);
        autoNcm.setPadding(0,(int)(10*d),0,0);
        box.addView(autoNcm);

        TextView hint=new TextView(this);
        hint.setText("提示：无损 / Hi-Res / 臻音 / 超清母带通常需要填写会员 Cookie。输出 MP3 时会写入 UTF-16 中文标签。");
        hint.setTextSize(11.5f);hint.setTextColor(Studio.SECOND);hint.setPadding(0,(int)(6*d),0,(int)(4*d));
        box.addView(hint);

        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("下载网易云歌单").setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton("下一步：选择文件夹",null).create();
        dialog.setOnShowListener(x->dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String text=link.getText().toString().trim();
            if(PlaylistLink.playlistId(text)<0){Toast.makeText(this,"请粘贴有效的网易云歌单链接",Toast.LENGTH_SHORT).show();return;}
            pendingPlaylist=text;
            pendingCookie=cookie.getText().toString();
            pendingQuality=DownloadOptions.Quality.values()[qualitySpinner.getSelectedItemPosition()];
            pendingFormat=DownloadOptions.Format.values()[formatSpinner.getSelectedItemPosition()];
            pendingAutoNcm=autoNcm.isChecked();
            dialog.dismiss();pick(6);
        }));
        dialog.show();
    }
    private void openQueue(int id,List<Integer> from){
        if(id<0||id>=lib.songs.size()||!lib.songs.get(id).playable()){notice("清单记录还没有匹配的本地音频");return;}
        lib.setQueue(from);media.play(id);showSheet("");
    }
    void act(String code){
        if(media==null||code==null||code.isEmpty())return;
        String[] fields=code.split(":");String key=fields[0];
        int value=fields.length>1?Integer.parseInt(fields[1]):0;
        if(!key.equals("input"))endInput();
        switch(key){
            case "dismiss": showSheet("");break;
            case "tab": ui.tab=value;ui.scroll=0;break;
            case "full":ui.player=true;break;
            case "back":handleBack();break;
            case "all":ui.tab=2;ui.filter=0;ui.scroll=0;break;
            case "input":input();break;
            case "playlist":showSheet("");playlistPrompt();break;
            case "ncm":showSheet("");pick(7);break;
            case "cancelDownload":DownloadService.requestCancel(this);notice("正在取消任务…");break;
            case "clear":ui.query="";ui.scroll=0;break;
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
                lib.setQueue(lib.shown("",0));lib.mode=2;media.next(1);break;
            case "toggle":media.toggle();break;
            case "next":media.next(1);break;
            case "prev":media.next(-1);break;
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
