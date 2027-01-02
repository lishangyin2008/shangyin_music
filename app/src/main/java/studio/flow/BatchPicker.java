package studio.flow;

import android.app.AlertDialog;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import studio.flow.provider.*;

final class BatchPicker {
    private final Main host;
    private final Uri tree;
    private final String cookie;
    private final DownloadOptions.Quality quality;
    private final DownloadOptions.Format format;
    private final LinkedHashMap<Long,Row> rows=new LinkedHashMap<>();
    private final Set<Long> local=new HashSet<>(), sources=new LinkedHashSet<>();
    private final ArrayList<Row> visible=new ArrayList<>();
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final EditText search;
    private final TextView info;
    private final AlertDialog dialog;
    private final BaseAdapter adapter=new BaseAdapter(){
        public int getCount(){return visible.size();}
        public Row getItem(int i){return visible.get(i);}
        public long getItemId(int i){return getItem(i).track.id;}
        public View getView(int i,View old,ViewGroup parent){
            CheckBox c=old==null?new CheckBox(host):(CheckBox)old;
            Row r=getItem(i);
            c.setText(r.track.name+" · "+r.track.artist+"\n"+r.label);
            c.setEnabled(r.allowed);c.setChecked(r.selected);
            c.setOnClickListener(v->{r.selected=c.isChecked();summary();});
            return c;
        }
    };
    static final class Row {
        final Netease.Track track;
        boolean allowed,selected;
        String label="正在核验下载授权";
        Row(Netease.Track t){track=t;}
    }
    private int pending;
    BatchPicker(Main h,Uri folder,String link,String token){
        host=h;tree=folder;cookie=token;quality=h.pendingQuality;format=h.pendingFormat;
        for(Library.Song s:h.lib.songs)if(s.neteaseId>0&&!s.files.isEmpty())local.add(s.neteaseId);
        LinearLayout body=new LinearLayout(h);body.setOrientation(LinearLayout.VERTICAL);
        info=new TextView(h);search=new EditText(h);search.setSingleLine();search.setHint("搜索歌名或歌手");
        body.setPadding(32,12,32,8);body.addView(info);body.addView(search);
        LinearLayout actions=new LinearLayout(h);body.addView(actions);
        for(String label:new String[]{"全选","全不选","添加歌单"}){
            Button b=new Button(h);b.setText(label);actions.addView(b,new LinearLayout.LayoutParams(0,-2,1));
            b.setOnClickListener(v->{
                if(label.equals("添加歌单")){
                    EditText field=new EditText(h);field.setHint("网易云歌单链接或 ID");
                    new AlertDialog.Builder(h).setView(field).setPositiveButton("添加",(d,i)->load(field.getText().toString())).show();
                }else{
                    for(Row r:visible)r.selected=r.allowed&&label.equals("全选");
                    refresh();
                }
            });
        }
        ListView list=new ListView(h);list.setAdapter(adapter);
        body.addView(list,new LinearLayout.LayoutParams(-1,(int)(h.getResources().getDisplayMetrics().heightPixels*.42),1));
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence t,int a,int b,int c){}
            public void onTextChanged(CharSequence t,int a,int b,int c){refresh();}
            public void afterTextChanged(android.text.Editable t){}
        });
        dialog=new AlertDialog.Builder(h).setTitle("选择下载曲目").setView(body)
            .setNegativeButton("取消",null).setPositiveButton("开始下载",null).create();
        dialog.setOnDismissListener(d->worker.shutdownNow());
        dialog.show();dialog.getButton(-1).setOnClickListener(v->start());load(link);
    }
    private void start(){
        ArrayList<Long> selected=new ArrayList<>();
        for(Row r:rows.values())if(r.allowed&&r.selected)selected.add(r.track.id);
        if(selected.isEmpty()||pending>0)return;
        long[] ids=new long[selected.size()];
        for(int i=0;i<ids.length;i++)ids[i]=selected.get(i);
        if(DownloadService.startPlaylist(host,android.text.TextUtils.join(",",sources),cookie,tree,quality,format,ids)){
            dialog.dismiss();host.watchBatch();
        }else host.notice("请检查网络模式或等待当前任务完成");
    }
    private void summary(){
        int n=0;for(Row r:rows.values())if(r.selected)n++;
        info.setText(android.provider.DocumentsContract.getTreeDocumentId(tree)+"\n已选 "+n+" / "+rows.size()+(pending>0?" · 核验中":""));
        dialog.getButton(-1).setEnabled(n>0&&pending==0);
    }
    private void refresh(){
        String q=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        visible.clear();
        for(Row r:rows.values())if((r.track.name+" "+r.track.artist).toLowerCase(Locale.ROOT).contains(q))visible.add(r);
        adapter.notifyDataSetChanged();summary();
    }
    private void post(Runnable f){host.main.post(()->{if(!host.isDestroyed()&&dialog.isShowing())f.run();});}
    private final Set<Long> checked=new HashSet<>();
    private void load(String link){
        long id=PlaylistLink.playlistId(link);
        if(id<=0||!sources.add(id)){host.notice("链接无效或已添加");return;}
        pending++;summary();
        worker.execute(NetworkGate.scoped(()->{
            try{
                Netease.Playlist p=Netease.playlist(""+id,cookie);
                post(()->{
                    for(Netease.Track t:p.tracks)rows.putIfAbsent(t.id,new Row(t));
                    refresh();
                });
                for(Netease.Track t:p.tracks){
                    if(worker.isShutdown())return;
                    if(!checked.add(t.id))continue;
                    String label;boolean grant=false;
                    if(local.contains(t.id))label="已有本地音频";
                    else try{
                        grant=Netease.downloadGrant(t.id,cookie,quality)!=null;
                        label=grant?"已获下载授权":"仅歌单信息 · 无下载授权";
                    }catch(Exception e){label="授权核验失败，请检查网络后重试";}
                    final boolean ok=grant;final String text=label;
                    post(()->{Row r=rows.get(t.id);r.allowed=r.selected=ok;r.label=text;adapter.notifyDataSetChanged();summary();});
                }
            }catch(Exception e){post(()->{sources.remove(id);host.notice("读取歌单失败，请检查网络与账号");});}
            finally{post(()->{pending--;summary();});}
        }));
    }
}
