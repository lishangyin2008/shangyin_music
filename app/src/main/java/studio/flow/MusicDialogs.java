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

/** The account, playlist and import editors share the activity lifecycle. */
final class MusicDialogs {
    private final Main host;
    MusicDialogs(Main host){this.host=host;}
    private String readClipboard(){
        ClipboardManager cm=host.getSystemService(ClipboardManager.class);
        if(cm!=null&&cm.hasPrimaryClip()&&cm.getPrimaryClip().getItemCount()>0){
            CharSequence clip=cm.getPrimaryClip().getItemAt(0).coerceToText(host);
            if(clip!=null)return clip.toString().trim();
        }
        return "";
    }

    void findShelfPlaylist(){
        Studio u=host.ui;
        ShelfPage shelf=u.shelf;
        int pad=Math.round(20*host.getResources().getDisplayMetrics().density);
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad,0,pad,0);
        EditText input=new EditText(host);
        input.setSingleLine(true);input.setHint("在当前分组按名称查找");
        input.setTextColor(Theme.TEXT_PRIMARY);input.setHintTextColor(Theme.TEXT_SECONDARY);
        box.addView(input);
        ListView list=new ListView(host);
        TextView empty=new TextView(host);empty.setText("当前分组没有匹配的歌单");
        empty.setPadding(0,pad,0,pad);empty.setTextColor(Theme.TEXT_SECONDARY);
        box.addView(empty);list.setEmptyView(empty);
        box.addView(list,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,0,1));
        ArrayAdapter<ShelfPage.Match> adapter=new ArrayAdapter<ShelfPage.Match>(host,android.R.layout.simple_list_item_1){
            @Override public View getView(int pos,View reused,ViewGroup parent){
                TextView row=(TextView)super.getView(pos,reused,parent);
                row.setTextColor(Theme.TEXT_PRIMARY);row.setTextSize(15);row.setMaxLines(2);
                row.setEllipsize(android.text.TextUtils.TruncateAt.END);return row;
            }
        };
        list.setAdapter(adapter);
        adapter.addAll(shelf.find(u,""));
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(android.text.Editable s){
                adapter.setNotifyOnChange(false);adapter.clear();
                adapter.addAll(shelf.find(u,s.toString()));adapter.notifyDataSetChanged();
                list.setSelection(0);
            }
        });
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(host)
            .setTitle("定位歌单").setView(box).setNegativeButton("取消",null).create();
        list.setOnItemClickListener((parent,row,pos,id)->{
            if(!shelf.focusMatch(u,adapter.getItem(pos)))host.notice("歌单列表已更新，请重新查找");
            dialog.dismiss();host.canvas.invalidate();
        });
        host.styleGlassDialog(dialog);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    /** 账号与音源绑定管理弹窗（网易云 / QQ 音乐独立配置 + 验证 + 加密存储开关）。 */
    void accountsPrompt(){accountsPrompt(null);}
    void accountsPrompt(OnlineTrack.Platform only){
        boolean showN=only!=OnlineTrack.Platform.QQ,showQ=only!=OnlineTrack.Platform.NETEASE;
        boolean localOnly=only!=null&&host.ui.globalSourceOrder==3;
        float d=host.getResources().getDisplayMetrics().density;
        AuthManager am=AuthManager.get(host);
        AuthManager.Session ns=am.session(OnlineTrack.Platform.NETEASE);
        AuthManager.Session qs=am.session(OnlineTrack.Platform.QQ);

        ScrollView scroll=new ScrollView(host);
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        scroll.addView(box);

        // 网易云区块
        TextView nTitle=new TextView(host);
        nTitle.setText("网易云音乐  ·  "+am.badge(OnlineTrack.Platform.NETEASE));
        nTitle.setTextSize(15);nTitle.setTextColor(Studio.WHITE);
        nTitle.setTypeface(Typeface.DEFAULT_BOLD);
        if(showN)box.addView(nTitle);

        Button nWeb=new Button(host);
        nWeb.setText("扫码 / 手机号登录（推荐）");nWeb.setAllCaps(false);
        nWeb.setTextColor(0xff0f1a2e);nWeb.setBackground(host.pillBg(0xff9cc7ff,0x66ffffff,16f));
        nWeb.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams nwlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)(44*d));
        nwlp.topMargin=(int)(8*d);nwlp.bottomMargin=(int)(8*d);
        if(showN)box.addView(nWeb,nwlp);

        TextView nHint=new TextView(host);
        nHint.setText("或手动粘贴 Cookie（备用）：");nHint.setTextSize(11.5f);nHint.setTextColor(Studio.SECOND);
        if(showN)box.addView(nHint);

        LinearLayout nRow=new LinearLayout(host);nRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText nInput=new EditText(host);nInput.setSingleLine(true);
        nInput.setHint(ns.cookie.isEmpty()?"填入 MUSIC_U=… 或完整 Cookie":"已绑定："+AuthManager.mask(ns.cookie)+"（留空保持不变）");
        nInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        nInput.setSaveEnabled(false);nInput.setTextColor(Studio.WHITE);nInput.setHintTextColor(Studio.SECOND);
        nRow.addView(nInput,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        Button nPaste=new Button(host);nPaste.setText("粘贴");nPaste.setAllCaps(false);nPaste.setTextColor(Studio.BLUE);nPaste.setBackgroundColor(0);
        nPaste.setOnClickListener(v->nInput.setText(readClipboard()));
        nRow.addView(nPaste);
        if(showN)box.addView(nRow);

        LinearLayout nActions=new LinearLayout(host);nActions.setOrientation(LinearLayout.HORIZONTAL);
        Button nVerify=new Button(host);nVerify.setText("验证并保存");nVerify.setAllCaps(false);nVerify.setTextColor(Studio.BLUE);nVerify.setBackgroundColor(0);
        Button nClear=new Button(host);nClear.setText("解绑");nClear.setAllCaps(false);nClear.setTextColor(Studio.ROSE);nClear.setBackgroundColor(0);
        nActions.addView(nVerify);nActions.addView(nClear);
        if(showN)box.addView(nActions);

        // 分隔线
        View div=new View(host);div.setBackgroundColor(0x28ffffff);
        LinearLayout.LayoutParams dlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)Math.max(1,d));
        dlp.topMargin=(int)(10*d);dlp.bottomMargin=(int)(12*d);
        if(only==null)box.addView(div,dlp);

        // QQ 音乐区块
        TextView qTitle=new TextView(host);
        qTitle.setText("QQ 音乐  ·  "+am.badge(OnlineTrack.Platform.QQ));
        qTitle.setTextSize(15);qTitle.setTextColor(Studio.WHITE);
        qTitle.setTypeface(Typeface.DEFAULT_BOLD);
        if(showQ)box.addView(qTitle);

        Button qWeb=new Button(host);
        qWeb.setText("QQ / 微信扫码登录（推荐）");qWeb.setAllCaps(false);
        qWeb.setTextColor(0xff0f1a2e);qWeb.setBackground(host.pillBg(0xff9cc7ff,0x66ffffff,16f));
        qWeb.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams qwlp=new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,(int)(44*d));
        qwlp.topMargin=(int)(8*d);qwlp.bottomMargin=(int)(8*d);
        if(showQ)box.addView(qWeb,qwlp);

        TextView qHint=new TextView(host);
        qHint.setText("或手动粘贴 Cookie（备用）：");qHint.setTextSize(11.5f);qHint.setTextColor(Studio.SECOND);
        if(showQ)box.addView(qHint);

        LinearLayout qRow=new LinearLayout(host);qRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText qInput=new EditText(host);qInput.setSingleLine(true);
        qInput.setHint(qs.cookie.isEmpty()?"填入 uin=…; qqmusic_key=… Cookie":"已绑定："+AuthManager.mask(qs.cookie)+"（留空保持不变）");
        qInput.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        qInput.setSaveEnabled(false);qInput.setTextColor(Studio.WHITE);qInput.setHintTextColor(Studio.SECOND);
        qRow.addView(qInput,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));
        Button qPaste=new Button(host);qPaste.setText("粘贴");qPaste.setAllCaps(false);qPaste.setTextColor(Studio.BLUE);qPaste.setBackgroundColor(0);
        qPaste.setOnClickListener(v->qInput.setText(readClipboard()));
        qRow.addView(qPaste);
        if(showQ)box.addView(qRow);

        LinearLayout qActions=new LinearLayout(host);qActions.setOrientation(LinearLayout.HORIZONTAL);
        Button qSave=new Button(host);qSave.setText("保存绑定");qSave.setAllCaps(false);qSave.setTextColor(Studio.BLUE);qSave.setBackgroundColor(0);
        Button qClear=new Button(host);qClear.setText("解绑");qClear.setAllCaps(false);qClear.setTextColor(Studio.ROSE);qClear.setBackgroundColor(0);
        qActions.addView(qSave);qActions.addView(qClear);
        if(showQ)box.addView(qActions);

        CheckBox remember=new CheckBox(host);
        remember.setText("使用系统 Keystore 加密记住本机（不勾选则仅存本次内存）");
        remember.setTextColor(Studio.WHITE);remember.setTextSize(12.5f);
        remember.setChecked((showN&&ns.persisted)||(showQ&&qs.persisted));
        remember.setPadding(0,(int)(8*d),0,0);
        box.addView(remember);

        TextView note=new TextView(host);
        note.setText("说明：扫码 / 手机号登录通过应用内官方网页完成，本机仅读取对应官方域名的登录 Cookie，绝不传给音频 CDN 或写入日志。QQ 音乐受平台授权限制，在线播放无直链时将自动切换至已匹配的网易云或本地音源。");
        if(only!=null)note.setText("平台授权与本机头像、昵称、主页背景相互独立。");
        if(localOnly){
            note.setText("仅本地模式下可查看或解除绑定。要登录，请先在设置中更改音源顺序。");
            for(View v:new View[]{nWeb,nInput,nPaste,nVerify,qWeb,qInput,qPaste,qSave,remember}){
                v.setEnabled(false);v.setAlpha(.5f);
            }
        }
        note.setTextSize(11.5f);note.setTextColor(Studio.SECOND);note.setPadding(0,(int)(8*d),0,(int)(4*d));
        box.addView(note);

        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(host)
            .setTitle(only==null?"账号与音源绑定":showN?"管理网易云音乐":"管理 QQ 音乐").setView(scroll).setPositiveButton("完成",null).create();

        nWeb.setOnClickListener(v->{
            dialog.dismiss();
            host.startActivityForResult(new Intent(host,LoginActivity.class)
                .putExtra(LoginActivity.EXTRA_PLATFORM,"NETEASE")
                .putExtra(LoginActivity.EXTRA_PERSIST,remember.isChecked()),9);
        });
        qWeb.setOnClickListener(v->{
            dialog.dismiss();
            host.startActivityForResult(new Intent(host,LoginActivity.class)
                .putExtra(LoginActivity.EXTRA_PLATFORM,"QQ")
                .putExtra(LoginActivity.EXTRA_PERSIST,remember.isChecked()),9);
        });

        nVerify.setOnClickListener(v->{
            String raw=nInput.getText().toString().trim();
            if(raw.isEmpty())raw=ns.cookie;
            if(raw.isEmpty()){Toast.makeText(host,"请先粘贴网易云 Cookie",Toast.LENGTH_SHORT).show();return;}
            final String cookie=PlaylistLink.cookie(raw);
            final boolean persist=remember.isChecked();
            nTitle.setText("网易云音乐  ·  正在验证…");
            Files.worker.execute(()->{
                String nick=null;String err="";
                try{nick=Netease.verifyAccount(cookie);}catch(Exception e){err=e.getMessage()==null?"验证失败":e.getMessage();}
                final String fNick=nick;final String fErr=err;
                host.main.post(()->{
                    if(host.isDestroyed())return;
                    if(fNick!=null){
                        am.save(OnlineTrack.Platform.NETEASE,cookie,fNick,true,persist);
                        nTitle.setText("网易云音乐  ·  "+am.badge(OnlineTrack.Platform.NETEASE));
                        nInput.setText("");
                        Toast.makeText(host,"已绑定网易云："+fNick,Toast.LENGTH_SHORT).show();
                    }else{
                        am.save(OnlineTrack.Platform.NETEASE,cookie,"",false,persist);
                        nTitle.setText("网易云音乐  ·  "+am.badge(OnlineTrack.Platform.NETEASE));
                        Toast.makeText(host,fErr.isEmpty()?"已保存凭证（未读到昵称，可能需检查 Cookie）":"已保存凭证："+fErr,Toast.LENGTH_LONG).show();
                    }
                    host.syncAccountFlag();if(host.canvas!=null)host.canvas.invalidate();
                });
            });
        });
        nClear.setOnClickListener(v->{
            am.clear(OnlineTrack.Platform.NETEASE);
            nInput.setText("");
            nTitle.setText("网易云音乐  ·  未绑定");
            host.syncAccountFlag();if(host.canvas!=null)host.canvas.invalidate();
        });
        qSave.setOnClickListener(v->{
            String raw=qInput.getText().toString().trim();
            if(raw.isEmpty())raw=qs.cookie;
            if(raw.isEmpty()){Toast.makeText(host,"请先粘贴 QQ 音乐 Cookie",Toast.LENGTH_SHORT).show();return;}
            String cookie=QqMusic.normalizeCookie(raw);
            String uin=QqMusic.extractUin(cookie);
            String nick="0".equals(uin)?"":"QQ "+uin;
            am.save(OnlineTrack.Platform.QQ,cookie,nick,!"0".equals(uin),remember.isChecked());
            qInput.setText("");
            qTitle.setText("QQ 音乐  ·  "+am.badge(OnlineTrack.Platform.QQ));
            host.syncAccountFlag();if(host.canvas!=null)host.canvas.invalidate();
            Toast.makeText(host,"已保存 QQ 音乐绑定",Toast.LENGTH_SHORT).show();
        });
        qClear.setOnClickListener(v->{
            am.clear(OnlineTrack.Platform.QQ);
            qInput.setText("");
            qTitle.setText("QQ 音乐  ·  未绑定");
            host.syncAccountFlag();if(host.canvas!=null)host.canvas.invalidate();
        });
        host.styleGlassDialog(dialog);
    }

    /** 自建歌单新建/重命名对话框（暗色液态玻璃样式）。 */
    void createPlaylistPrompt(){
        float d=host.getResources().getDisplayMetrics().density;
        LinearLayout wrap=new LinearLayout(host);wrap.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        EditText name=new EditText(host);name.setSingleLine(true);name.setHint("例如：通勤精选 / 深夜循环");
        name.setTextColor(Studio.WHITE);name.setHintTextColor(Studio.SECOND);
        name.setPadding((int)(14*d),(int)(10*d),(int)(14*d),(int)(10*d));
        name.setBackground(host.pillBg(0x22ffffff,0x33ffffff,14f));
        wrap.addView(name,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(host).setTitle("新建歌单").setView(wrap)
            .setNegativeButton("取消",null).setPositiveButton("创建",(di,w)->{
                String t=name.getText().toString().trim();
                if(t.isEmpty()){host.notice("歌单名称不能为空");return;}
                Playlist p=host.lib.createPlaylist(t);
                host.media.store();
                if(host.ui.pendingPickSongIdx>=0&&host.ui.pendingPickSongIdx<host.lib.songs.size()){
                    host.lib.toggleInPlaylist(p.id,host.ui.pendingPickSongIdx);
                    host.ui.pendingPickSongIdx=-1;
                    host.media.store();
                    host.notice("已创建「"+p.name+"」并加入歌曲");
                }else{
                    host.ui.navigation.filter(host.ui,2,true);host.ui.activePlaylistId=p.id;
                    host.notice("已创建歌单「"+p.name+"」");
                }
                host.canvas.syncTargets();
            }).create();
        host.styleGlassDialog(dialog);
    }

    void renamePlaylistPrompt(){
        Playlist p=host.lib.findPlaylist(host.ui.activePlaylistId);
        if(p==null)return;
        float d=host.getResources().getDisplayMetrics().density;
        LinearLayout wrap=new LinearLayout(host);wrap.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        EditText name=new EditText(host);name.setSingleLine(true);name.setText(p.name);name.setSelection(p.name.length());
        name.setTextColor(Studio.WHITE);
        name.setPadding((int)(14*d),(int)(10*d),(int)(14*d),(int)(10*d));
        name.setBackground(host.pillBg(0x22ffffff,0x33ffffff,14f));
        wrap.addView(name,new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(host).setTitle("重命名歌单").setView(wrap)
            .setNegativeButton("取消",null).setPositiveButton("保存",(di,w)->{
                if(host.lib.renamePlaylist(p.id,name.getText().toString())){
                    host.media.store();host.canvas.invalidate();host.notice("已重命名为「"+p.name+"」");
                }
            }).create();
        host.styleGlassDialog(dialog);
    }

    /** 将指定歌曲加入任意自建歌单（液态玻璃底部面板）。 */
    private static final String[] DOWNLOAD_TIERS={"HD · 320 kbps","无损","Hi-Res"};
    void downloadDefault(boolean quality){
        Prefs p=Prefs.get(host);
        int checked=quality?Math.min(2,Math.max(0,DownloadOptions.Quality.fromKey(p.defaultQualityKey).ordinal()-1))
            :DownloadOptions.Format.fromKey(p.defaultFormatKey).ordinal();
        host.styleGlassDialog(new android.app.AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(quality?"默认下载音质":"默认输出格式")
            .setSingleChoiceItems(quality?DOWNLOAD_TIERS:DownloadOptions.Format.labels(),checked,(dialog,index)->{
                if(quality){
                    host.pendingQuality=DownloadOptions.Quality.values()[index+1];
                    p.defaultQualityKey=host.pendingQuality.apiLevel;
                }else{
                    host.pendingFormat=DownloadOptions.Format.values()[index];
                    p.defaultFormatKey=host.pendingFormat.key;
                }
                p.save();host.syncPrefsToUi();host.canvas.invalidate();dialog.dismiss();
            }).setNegativeButton("取消",null).create());
    }
    void playlistPrompt(){
        if(host.media.offline()){host.notice("仅本地模式已开启");return;}
        float d=host.getResources().getDisplayMetrics().density;
        AuthManager am=AuthManager.get(host);
        ScrollView scroll=new ScrollView(host);
        LinearLayout box=new LinearLayout(host);box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int)(20*d),(int)(8*d),(int)(20*d),(int)(4*d));
        scroll.addView(box);

        TextView tip=new TextView(host);
        tip.setText("粘贴网易云歌单下载，或打开 QQ 音乐歌单");
        tip.setTextSize(13);tip.setTextColor(Studio.SECOND);
        box.addView(tip);

        LinearLayout linkRow=new LinearLayout(host);linkRow.setOrientation(LinearLayout.HORIZONTAL);
        EditText link=new EditText(host);link.setSingleLine(true);link.setHint("https://music.163.com/playlist?id=…");
        link.setTextColor(Studio.WHITE);link.setHintTextColor(Studio.SECOND);
        link.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI);
        if(!host.pendingPlaylist.isEmpty())link.setText(host.pendingPlaylist);
        linkRow.addView(link,new LinearLayout.LayoutParams(0,ViewGroup.LayoutParams.WRAP_CONTENT,1f));

        Button pasteBtn=new Button(host);pasteBtn.setText("粘贴");pasteBtn.setAllCaps(false);pasteBtn.setTextColor(Studio.BLUE);
        pasteBtn.setBackgroundColor(0);
        pasteBtn.setOnClickListener(v->link.setText(readClipboard()));
        linkRow.addView(pasteBtn);
        box.addView(linkRow);

        String boundCookie=am.cookie(OnlineTrack.Platform.NETEASE);
        EditText cookie=new EditText(host);cookie.setSingleLine(true);
        cookie.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        cookie.setSaveEnabled(false);
        cookie.setHint(boundCookie.isEmpty()?"登录 Cookie（可选，MUSIC_U=…）":"将使用已绑定网易云账号（可在此临时覆盖）");
        cookie.setTextColor(Studio.WHITE);cookie.setHintTextColor(Studio.SECOND);
        box.addView(cookie);

        TextView qLabel=new TextView(host);qLabel.setText("下载音质（最高可用档，无权限自动向下回退）");
        qLabel.setTextSize(13);qLabel.setTextColor(Studio.SECOND);qLabel.setPadding(0,(int)(12*d),0,(int)(2*d));
        box.addView(qLabel);
        Spinner qualitySpinner=new Spinner(host);
        qualitySpinner.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,DOWNLOAD_TIERS));
        qualitySpinner.setSelection(Math.max(0,Math.min(2,host.pendingQuality.ordinal()-1)));
        box.addView(qualitySpinner);

        TextView fLabel=new TextView(host);fLabel.setText("输出格式（不匹配时自动转码，无损不伪升）");
        fLabel.setTextSize(13);fLabel.setTextColor(Studio.SECOND);fLabel.setPadding(0,(int)(10*d),0,(int)(2*d));
        box.addView(fLabel);
        Spinner formatSpinner=new Spinner(host);
        formatSpinner.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,DownloadOptions.Format.labels()));
        formatSpinner.setSelection(host.pendingFormat.ordinal());
        box.addView(formatSpinner);


        TextView hint=new TextView(host);
        hint.setText("请选择有下载权限的曲目。QQ 音乐仅预览或存入资料库。");
        hint.setTextSize(11.5f);hint.setTextColor(Studio.SECOND);hint.setPadding(0,(int)(6*d),0,(int)(4*d));
        box.addView(hint);

        link.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void afterTextChanged(android.text.Editable e){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                boolean qq=s.toString().toLowerCase(Locale.ROOT).contains("y.qq.com/");
                for(View option:new View[]{cookie,qLabel,qualitySpinner,fLabel,formatSpinner})
                    option.setVisibility(qq?View.GONE:View.VISIBLE);
                hint.setText(qq?"预览公开曲目并存入资料库，音频权限由平台决定。":"请选择有下载权限的曲目。输出格式可选择 MP3。");
            }
        });
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(host).setTitle("打开歌单").setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton("下一步",null).create();
        dialog.setOnShowListener(x->dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String text=link.getText().toString().trim();
            if(text.toLowerCase(Locale.ROOT).contains("y.qq.com/")){
                long qq=QqMusic.playlistId(text);
                if(qq<=0){host.notice("请粘贴含歌单 ID 的 QQ 音乐链接");return;}
                dialog.dismiss();
                int i=0;while(i<host.ui.qqPlaylists.size()&&host.ui.qqPlaylists.get(i).id!=qq)i++;
                if(i>=host.ui.qqPlaylists.size())host.ui.qqPlaylists.add(new RemotePlaylist(OnlineTrack.Platform.QQ,qq,"QQ 音乐歌单","","",0,false));
                host.openExternalPlaylist("qq:"+i);return;
            }
            if(PlaylistLink.playlistId(text)<0){Toast.makeText(host,"请粘贴有效的网易云歌单链接",Toast.LENGTH_SHORT).show();return;}
            host.pendingPlaylist="https://music.163.com/playlist?id="+PlaylistLink.playlistId(text);
            String customCookie=cookie.getText().toString().trim();
            host.pendingCookie=customCookie.isEmpty()?boundCookie:customCookie;
            host.pendingQuality=DownloadOptions.Quality.values()[1+qualitySpinner.getSelectedItemPosition()];
            host.pendingFormat=DownloadOptions.Format.values()[formatSpinner.getSelectedItemPosition()];
            Prefs p=Prefs.get(host);
            p.defaultQualityKey=host.pendingQuality.apiLevel;
            p.defaultFormatKey=host.pendingFormat.key;
            p.save();host.syncPrefsToUi();
            dialog.dismiss();host.pick(6);
        }));
        host.styleGlassDialog(dialog);
    }

}
