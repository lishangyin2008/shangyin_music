package studio.flow;

import android.app.Dialog;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import studio.flow.provider.RemotePlaylist;
import studio.flow.ExportPlan.Row;
import studio.flow.ExportPlan.Source;

import static android.view.ViewGroup.LayoutParams.*;
import static studio.flow.Theme.*;

/** Native input, list recycling and keyboard resizing inside the existing device/download routes. */
final class ExportDialog {
    private static final String[] FORMATS={"mp3","m4a","wav"};
    private static final int[] PLATFORMS={Library.LOCAL, Library.NETEASE, Library.QQ};
    private final Main host;
    private Dialog dialog;
    private LinearLayout body;
    private ExportPlan plan;
    private ExportBatch job;
    private Uri folder;
    private int format, quality, platform, group;
    private String listQuery="";
    private RemotePlaylist initial, waiting;
    private Runnable back;
    private SharedPreferences prefs() { return host.getSharedPreferences("local-export",0); }
    ExportDialog(Main host) { this.host=host; }

    void open(Collection<Integer> ids, RemotePlaylist remote) {
        if (dialog!=null && dialog.isShowing()) return;
        plan=new ExportPlan();
        if (ids!=null) plan.addLocal(host.lib,ids);
        initial=remote;
        platform=0; group=ExportPlan.CREATED; listQuery="";
        format=Math.max(0,Math.min(2,prefs().getInt("format",0)));
        quality=prefs().getInt("quality",0)==1?1:0;
        folder=null;
        String last=prefs().getString("folder","");
        for (UriPermission permission:host.getContentResolver().getPersistedUriPermissions()) {
            if (permission.isReadPermission() && permission.isWritePermission() && permission.getUri().toString().equals(last))
                folder=permission.getUri();
        }
        dialog=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
        dialog.setCanceledOnTouchOutside(false);
        dialog.setOnCancelListener(d->waiting=null);
        dialog.setOnKeyListener((d,key,event)->{
            if (key!=KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction()==KeyEvent.ACTION_UP && back!=null) back.run();
            return true;
        });
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        settings();
        dialog.show();
    }

    private void close() {
        waiting=null;
        if (dialog!=null) dialog.dismiss();
    }

    void destroy() {
        if (job!=null) job.cancelled.set(true);
        close();
    }

    private int dp(int v) { return Math.round(v*host.getResources().getDisplayMetrics().density); }
    private int accent() { return host.ui.accent(); }
    private LinearLayout box(boolean vertical) {
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(vertical?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        return box;
    }

    private TextView text(String label, int size, int color) {
        TextView t=new TextView(host);
        t.setText(label);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(5),dp(6),dp(5),dp(6));
        return t;
    }

    private void style(TextView button, boolean active) {
        GradientDrawable shape=new GradientDrawable();
        shape.setCornerRadius(dp(18));
        shape.setColor(active?accent():SURFACE_CARD);
        button.setBackground(shape);
        button.setTextColor(active?Theme.onAccent(accent()):TEXT_PRIMARY);
    }

    private TextView action(LinearLayout parent, String label, boolean active, Runnable click) {
        TextView button=text(label,14,TEXT_PRIMARY);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        style(button,active);
        button.setFocusable(true);
        button.setOnClickListener(v->click.run());
        boolean row=parent.getOrientation()==LinearLayout.HORIZONTAL;
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(row?0:MATCH_PARENT,WRAP_CONTENT,row?1:0);
        lp.setMargins(dp(3),dp(4),dp(3),dp(4));
        parent.addView(button,lp);
        return button;
    }

    private void page(String title, Runnable back) {
        this.back=back;
        dialog.setCancelable(false);
        body=box(true);
        body.setGravity(Gravity.TOP);
        body.setBackgroundColor(0xff10141c);
        body.setPadding(dp(14),dp(12),dp(14),dp(12));
        body.setFitsSystemWindows(true);
        LinearLayout header=box(false);
        TextView heading=text(title,22,TEXT_PRIMARY);
        heading.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(heading,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
        if (back!=null) {
            TextView up=text("返回",15,accent());
            up.setMinHeight(dp(48)); up.setMinWidth(dp(64)); up.setGravity(Gravity.CENTER);
            up.setOnClickListener(v->back.run());
            header.addView(up);
        }
        body.addView(header);
        dialog.setContentView(body);
    }

    private LinearLayout scrolling() {
        ScrollView scroll=new ScrollView(host);
        LinearLayout inside=box(true);
        scroll.addView(inside);
        body.addView(scroll,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        return inside;
    }

    private void options(LinearLayout parent, String[] labels, int active, java.util.function.IntConsumer change) {
        LinearLayout row=box(false);
        parent.addView(row);
        for (int i=0;i<labels.length;i++) {
            int index=i;
            TextView button=action(row,labels[i],i==active,()->change.accept(index));
            button.setSelected(i==active);
        }
    }

    void folderChosen(Uri uri) {
        if (uri==null || !DocumentsContract.isTreeUri(uri)) return;
        host.keepTree(uri);
        prefs().edit().putString("folder",uri.toString()).apply();
        if (dialog!=null && dialog.isShowing()) { folder=uri; settings(); }
    }

    private String folderLabel() {
        return folder==null?"选择目标目录":DocumentsContract.getTreeDocumentId(folder);
    }

    private void settings() {
        waiting=null;
        page("导出本地音频",this::close);
        LinearLayout content=scrolling();
        content.addView(text("随身听导出   /   1  设置",14,accent()));
        content.addView(text("仅复制或转换你有权使用的本地音频。平台歌单只用来选曲。",14,TEXT_SECONDARY));
        content.addView(text("目标目录",16,TEXT_PRIMARY));
        action(content,folderLabel()+(folder==null?"":"  ·  更换"),false,()->host.pick(4));
        content.addView(text("输出格式",16,TEXT_PRIMARY));
        options(content,new String[]{"MP3","M4A","WAV"},format,i->{format=i;settings();});
        content.addView(text("音质",16,TEXT_PRIMARY));
        if (format==2) content.addView(text("PCM 16 bit · 不提升源音质",14,TEXT_SECONDARY));
        else {
            options(content,new String[]{"320 kbps","128 kbps"},quality,i->{quality=i;settings();});
            content.addView(text(format==0?"已有 MP3 在目标码率以内直接复制，其他音频按目标码率转换。":"使用 AAC 编码，实际码率由设备决定。",13,TEXT_SECONDARY));
        }
        content.addView(text("同名同内容跳过，内容不同保留两份。请保持设备连接。",13,TEXT_SECONDARY));
        String next=initial!=null?"选择歌单  ·  "+initial.name:plan.rows.isEmpty()?"选择歌单":"确认曲目";
        action(body,next,true,()->{
            if (folder==null) { host.pick(4); return; }
            prefs().edit().putInt("format",format).putInt("quality",quality).apply();
            if (initial!=null) { RemotePlaylist p=initial; initial=null; remote(p); }
            else if (plan.rows.isEmpty()) sources();
            else confirm();
        });
    }

    private EditText search(String hint, String initial, java.util.function.Consumer<String> update) {
        EditText field=new EditText(host);
        field.setSingleLine(true); field.setHint(hint); field.setText(initial);
        field.setTextSize(15); field.setTextColor(TEXT_PRIMARY); field.setHintTextColor(TEXT_TERTIARY);
        field.setMinHeight(dp(48)); field.setSelection(initial.length());
        field.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
            public void onTextChanged(CharSequence s,int start,int before,int count) { update.accept(s.toString()); }
            public void afterTextChanged(Editable s) {}
        });
        body.addView(field);
        return field;
    }

    private final class Entry extends LinearLayout {
        final ImageView cover=new ImageView(host);
        final TextView name=text("",16,TEXT_PRIMARY), detail=text("",13,TEXT_SECONDARY), check=text("",20,accent());
        Entry() {
            super(host);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(68));
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(cover,dp(44),dp(44));
            LinearLayout lines=box(true);
            for (TextView view:new TextView[]{name,detail}) {
                view.setPadding(dp(10),dp(2),dp(4),dp(2));
                view.setMaxLines(2); view.setEllipsize(TextUtils.TruncateAt.END);
                lines.addView(view);
            }
            addView(lines,new LinearLayout.LayoutParams(0,WRAP_CONTENT,1));
            addView(check);
        }
    }

    private abstract class Rows<T> extends BaseAdapter {
        final List<T> entries=new ArrayList<>();
        final ListView view=new ListView(host);
        public int getCount() { return entries.size(); }
        public T getItem(int pos) { return entries.get(pos); }
        public long getItemId(int pos) { return pos; }
        public View getView(int pos, View old, ViewGroup parent) {
            Entry item=old instanceof Entry?(Entry)old:new Entry();
            bind(item,entries.get(pos));
            return item;
        }
        void attach(String empty) {
            view.setAdapter(this);
            view.setOnItemClickListener((p,v,pos,id)->click(entries.get(pos)));
            TextView hint=text(empty,14,TEXT_SECONDARY);
            body.addView(hint);
            view.setEmptyView(hint);
            body.addView(view,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        }
        abstract void bind(Entry item,T value);
        abstract void click(T value);
        abstract void refresh(String term);
    }

    private void sources() {
        waiting=null;
        page("选择歌单",plan.rows.isEmpty()?this::settings:this::confirm);
        List<Source> lists=ExportPlan.sources(host.ui);
        options(body,new String[]{"本机","网易云","QQ 音乐"},platform,i->{
            platform=i; group=i==0?ExportPlan.CREATED:ExportPlan.LIKED;
            listQuery=""; sources();
        });
        options(body,ExportPlan.GROUPS,group,i->{group=i;listQuery="";sources();});
        Rows<Source> rows=new Rows<Source>() {
            void bind(Entry e, Source s) {
                Bitmap bitmap=null;
                if (s.remote!=null) bitmap=CoverLoader.peek(s.remote.coverUrl);
                else if (!s.local.isEmpty()) {
                    int slot=s.local.get(0);
                    if (slot>=0 && slot<host.lib.songs.size()) bitmap=Files.art.get(host.lib.songs.get(slot));
                }
                if (bitmap==null) e.cover.setImageResource(android.R.drawable.ic_media_play);
                else e.cover.setImageBitmap(bitmap);
                e.cover.setBackgroundColor(SURFACE_CARD_HI);
                e.name.setText(s.title);
                e.detail.setText((s.remote==null?"本机":s.remote.platform.label)+"  ·  "+s.count()+" 首");
                e.check.setText("›");
            }
            void click(Source s) {
                if (s.remote!=null) remote(s.remote);
                else if (s.local.isEmpty()) toast("这个歌单还没有曲目");
                else { plan.addLocal(host.lib,s.local); confirm(); }
            }
            void refresh(String term) {
                listQuery=term; entries.clear();
                for (Source s:lists) if (s.matches(PLATFORMS[platform],group,term)) entries.add(s);
                notifyDataSetChanged();
            }
        };
        search("搜索歌单",listQuery,rows::refresh);
        rows.attach("没有匹配的歌单。可以切换分组或添加本地音频。");
        rows.refresh(listQuery);
        LinearLayout footer=box(false);
        body.addView(footer);
        action(footer,"本地曲库",false,()->{
            List<Integer> ids=host.lib.shown("",3);
            if (ids.isEmpty()) toast("先添加本地音频");
            else { plan.addLocal(host.lib,ids); confirm(); }
        });
        action(footer,"继续添加",true,()->host.pick(1));
    }

    private void toast(String msg) { Toast.makeText(host,msg,Toast.LENGTH_SHORT).show(); }

    private void remote(RemotePlaylist p) {
        if (!p.tracks.isEmpty()) {
            plan.addRemote(host.lib,p.tracks);
            if (p.trackCount>p.tracks.size()) toast("仅加入已载入的 "+p.tracks.size()+" / "+p.trackCount+" 首");
            confirm();
        } else if (host.media==null || host.media.offline()) {
            toast("离线且没有已保存的曲目，请选择本机歌单");
            sources();
        } else {
            waiting=p;
            page("读取歌单",this::sources);
            body.addView(text(p.name+"\n仅读取曲目信息…",16,TEXT_SECONDARY));
            host.loadTracks(p);
        }
    }

    void loaded(RemotePlaylist p, String error) {
        if (waiting!=p) return;
        waiting=null;
        if (!error.isEmpty() || p.tracks.isEmpty()) {
            toast(error.isEmpty()?"歌单为空或已失效":"无法读取歌单，请检查连接及账号权限");
            sources();
        } else remote(p);
    }

    boolean acceptsAudio() { return dialog!=null && dialog.isShowing() && job==null; }

    void added(List<Integer> ids) {
        if (dialog==null || !dialog.isShowing()) return;
        plan.addLocal(host.lib,ids);
        confirm();
    }

    private void confirm() {
        page("确认曲目",this::settings);
        TextView count=text("",14,accent());
        Rows<Row> rows=new Rows<Row>() {
            void bind(Entry e, Row r) {
                e.cover.setVisibility(View.GONE);
                e.name.setText(r.title);
                e.name.setTextColor(r.eligible()?TEXT_PRIMARY:TEXT_TERTIARY);
                e.detail.setText(r.eligible()?(r.artist.isEmpty()?"本地音频":r.artist):r.reason);
                e.check.setText(!r.eligible()?"—":plan.selected.contains(r.key)?"✓":"○");
                e.check.setContentDescription(!r.eligible()?r.reason:plan.selected.contains(r.key)?"已选":"未选");
            }
            void click(Row r) {
                if (!r.eligible()) { toast(r.reason); return; }
                if (!plan.selected.add(r.key)) plan.selected.remove(r.key);
                notifyDataSetChanged();
            }
            @Override public void notifyDataSetChanged() {
                count.setText("已选 "+plan.selected.size()+" / "+plan.rows.size()+" 首");
                super.notifyDataSetChanged();
            }
            void refresh(String term) {
                entries.clear(); entries.addAll(plan.filter(term)); notifyDataSetChanged();
            }
        };
        search("搜索曲名、歌手或专辑","",rows::refresh);
        LinearLayout select=box(false);
        body.addView(select);
        action(select,"全选",false,()->{plan.select(rows.entries,true);rows.notifyDataSetChanged();});
        action(select,"全不选",false,()->{plan.select(rows.entries,false);rows.notifyDataSetChanged();});
        action(select,"追加歌单",false,this::sources);
        rows.attach("未找到曲目");
        rows.refresh("");
        body.addView(count);
        LinearLayout footer=box(false);
        body.addView(footer);
        action(footer,"继续添加",false,()->host.pick(1));
        action(footer,"开始",true,()->start(plan.batch()));
    }

    private void start(List<Row> items) {
        if (items.isEmpty()) { toast("请选择有本地音频的曲目"); return; }
        if (folder==null) { settings(); return; }
        page("正在导出",null);
        ExportBatch task=job=new ExportBatch(items,FORMATS[format],quality==0?320:128);
        DeviceExport writer=new DeviceExport(host,folder);
        TextView song=text("",18,TEXT_PRIMARY), state=text("",14,TEXT_SECONDARY);
        TextView label=text("",16,accent()), counts=text("",14,TEXT_PRIMARY);
        LinearLayout content=scrolling();
        content.addView(label);
        ProgressBar bar=new ProgressBar(host,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(items.size());
        content.addView(bar,MATCH_PARENT,dp(12));
        content.addView(counts);
        content.addView(song);
        content.addView(state);
        content.addView(text("写入后逐字节校验，请保持设备连接。",13,TEXT_TERTIARY));
        TextView cancel=action(body,"取消",false,()->task.cancelled.set(true));
        Files.worker.execute(()->task.run(writer));
        host.main.post(new Runnable() {
            @Override public void run() {
                if (host.isDestroyed() || task!=job) return;
                ExportBatch.Snapshot s=task.snapshot();
                if (s.ended) { finish(task,s); return; }
                if (task.cancelled.get()) cancel.setText("正在取消…");
                label.setText("总进度   "+s.processed+" / "+items.size()+" 首");
                bar.setProgress(s.processed);
                counts.setText(s.summary());
                song.setText(s.song);
                state.setText(s.current());
                host.main.postDelayed(this,180);
            }
        });
    }

    private void finish(ExportBatch task, ExportBatch.Snapshot s) {
        host.ui.selected.clear();
        host.ui.scroll=0;
        host.canvas.invalidate();
        job=null;
        List<Row> remaining=task.retry();
        plan.selected.clear();
        plan.select(remaining,true);
        page(task.cancelled.get()?"已取消":s.failed>0?"导出中断或失败":"导出完成",this::close);
        LinearLayout content=scrolling();
        content.addView(text(folderLabel(),14,TEXT_SECONDARY));
        content.addView(text(s.processed+" / "+task.items.size()+" 首",20,accent()));
        content.addView(text(s.summary(),15,TEXT_PRIMARY));
        if (s.speed>0) content.addView(text(String.format(Locale.ROOT,"平均写入 %.2f MB/s",s.speed),14,TEXT_SECONDARY));
        if (!s.problems.isEmpty()) content.addView(text(s.problems,14,TEXT_SECONDARY));
        if (!remaining.isEmpty()) {
            action(content,"重试未完成  ·  "+remaining.size()+" 首",true,()->start(remaining));
            action(content,"更换目录或调整设置",false,this::settings);
        }
        action(body,"继续添加",true,()->{
            if (remaining.isEmpty()) plan=new ExportPlan();
            sources();
        });
        action(body,"完成",false,this::close);
    }
}
