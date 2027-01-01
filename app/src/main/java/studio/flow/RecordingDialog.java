package studio.flow;

import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Typeface;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import static android.view.ViewGroup.LayoutParams.*;
import static studio.flow.RecordingIndex.*;

/** A disposable view of the catalogue. No provider clients, media requests or writes to Library. */
final class RecordingDialog {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Main host;
    private Dialog dialog;
    private AlertDialog details;
    private EditText query;
    private TextView summary;
    private final TextView[] tabs=new TextView[3];
    private ListView list;
    private Rows rows;
    private RecordingIndex index;
    private int mode,version,changes;
    private final Runnable filter=()->showRows(true);
    RecordingDialog(Main host){this.host=host;}
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private TextView text(String label,int size,int color){
        TextView v=new TextView(host);
        v.setText(label);v.setTextSize(size);v.setTextColor(color);
        v.setGravity(Gravity.CENTER_VERTICAL);v.setMinHeight(dp(44));
        return v;
    }
    private LinearLayout column(){
        LinearLayout v=new LinearLayout(host);v.setOrientation(LinearLayout.VERTICAL);return v;
    }
    void dismiss(){
        if(details!=null)details.dismiss();
        if(dialog!=null)dialog.dismiss();
        release();
    }
    private void release(){
        version++;host.main.removeCallbacks(filter);
        dialog=null;index=null;details=null;rows=null;list=null;query=null;summary=null;
        Arrays.fill(tabs,null);
    }
    void open(){
        dismiss();
        mode=0;
        Dialog window=new Dialog(host,android.R.style.Theme_Material_NoActionBar);
        dialog=window;
        LinearLayout body=column();body.setBackgroundColor(0xff0b1120);
        body.setPadding(dp(20),dp(8),dp(20),dp(10));
        LinearLayout header=new LinearLayout(host);
        TextView title=text("智能音乐库",22,Theme.TEXT_PRIMARY);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,dp(52),1));
        TextView close=text("返回",15,Theme.TEXT_PRIMARY);
        close.setMinWidth(dp(52));close.setGravity(Gravity.CENTER);
        close.setOnClickListener(v->window.dismiss());header.addView(close);
        body.addView(header);
        query=new EditText(host);query.setHint("搜索歌名、歌手、专辑或来源");
        query.setSingleLine(true);query.setTextSize(15);query.setTextColor(Theme.TEXT_PRIMARY);
        query.setHintTextColor(Theme.TEXT_SECONDARY);query.setMinHeight(dp(46));
        query.setBackground(host.pillBg(0x12ffffff,0x22ffffff,14));
        query.setPadding(dp(14),0,dp(14),0);
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int i,int n,int m){}
            public void onTextChanged(CharSequence s,int i,int n,int m){}
            public void afterTextChanged(Editable s){
                host.main.removeCallbacks(filter);host.main.postDelayed(filter,100);
            }
        });
        body.addView(query,MATCH_PARENT,WRAP_CONTENT);
        LinearLayout strip=new LinearLayout(host);
        String[] labels={"全部","重复项","已分开"};
        for(int i=0;i<labels.length;i++){
            final int slot=i;
            TextView tab=tabs[i]=text(labels[i],15,Theme.TEXT_PRIMARY);
            tab.setGravity(Gravity.CENTER);
            tab.setOnClickListener(v->{mode=slot;showRows(true);});
            strip.addView(tab,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        body.addView(strip);
        summary=text("正在整理本机记录…",13,Theme.TEXT_SECONDARY);body.addView(summary);
        list=new ListView(host);list.setDividerHeight(0);list.setAdapter(rows=new Rows());
        list.setOnItemClickListener((parent,v,i,id)->{if(index!=null&&i<rows.data.size())detail(rows.data.get(i));});
        body.addView(list,new LinearLayout.LayoutParams(MATCH_PARENT,0,1));
        body.addView(text("仅在本机整理 · 不改原歌单与收藏",12,Theme.TEXT_SECONDARY));
        window.setContentView(body);
        window.setOnDismissListener(d->{if(dialog==d)release();});
        Window w=window.getWindow();
        w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        window.show();w.setLayout(MATCH_PARENT,MATCH_PARENT);
        refresh(null);
    }
    private void refresh(String toggle){
        int token=++version;
        Snapshot snap=capture(host.ui,host.recordingSessionCurrent());
        index=null;
        summary.setText("正在整理本机记录…");
        IO.execute(()->{
            try(RecordingStore store=new RecordingStore(host)){
                RecordingIndex loaded=store.load(snap,toggle);
                host.main.post(()->{
                    if(token!=version||host.isDestroyed())return;
                    index=loaded;changes=store.changed;
                    showRows(toggle==null);
                });
            }catch(RuntimeException failure){
                host.main.post(()->{
                    if(token==version)summary.setText("整理失败，原曲目未改动。请重新打开。");
                });
            }
        });
    }
    private void showRows(boolean top){
        if(index==null)return;
        for(int i=0;i<tabs.length;i++){
            tabs[i].setTextColor(i==mode?Theme.TEXT_PRIMARY:Theme.TEXT_SECONDARY);
            tabs[i].setTypeface(i==mode?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
            tabs[i].setSelected(i==mode);
        }
        String q=Library.norm(query.getText().toString());
        rows.data.clear();
        for(Group g:index.groups){
            if(mode==1&&g.members.size()<2||mode==2&&!index.separate.contains(g.first().id))continue;
            if(g.matches(q))rows.data.add(g);
        }
        rows.notifyDataSetChanged();
        if(top)list.setSelection(0);
        String empty=!q.isEmpty()?"没有匹配的曲目":mode==1?"没有可确认的重复项":mode==2?"还没有手动分开的来源":"暂无曲目，请先添加歌曲或打开已收藏歌单";
        summary.setText(rows.data.isEmpty()?empty:rows.data.size()+" 条 · 共 "+index.groups.size()+" 首 · "+index.duplicates+" 组重复");
    }
    private void detail(Group g){
        LinearLayout body=column();body.setPadding(dp(22),0,dp(22),0);
        boolean split=g.members.size()>1;
        body.addView(text(split?(g.first().isrc.isEmpty()?"歌名、歌手、专辑及相近时长":"录音编码与曲目信息一致"):
            "来源记录",14,Theme.TEXT_SECONDARY));
        for(Source s:g.members){
            body.addView(text(s.identity()+(s.liked?" · 已喜欢":""),16,Theme.TEXT_PRIMARY));
            body.addView(text(s.artist+" · "+(s.album.isEmpty()?"未知专辑":s.album)+" · "+
                (s.ms>0?Library.clock(s.ms):"未知时长")+(s.isrc.isEmpty()?"":"\nISRC "+s.isrc)+
                (s.lists.isEmpty()?"":"\n"+TextUtils.join(" · ",s.lists)),14,Theme.TEXT_SECONDARY));
            if(split||index.separate.contains(s.id)){
                TextView action=text(split?"分开此来源":"恢复自动匹配",15,Theme.TEXT_PRIMARY);
                action.setOnClickListener(v->{if(index!=null){details.dismiss();refresh(s.id);}});
                body.addView(action);
            }
        }
        ScrollView scroll=new ScrollView(host);scroll.addView(body);
        details=new AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle(g.first().title).setView(scroll).setNegativeButton("关闭",null).create();
        host.styleGlassDialog(details);
    }
    private final class Rows extends BaseAdapter {
        final ArrayList<Group> data=new ArrayList<>();
        public int getCount(){return data.size();}
        public Group getItem(int i){return data.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View convert,ViewGroup parent){
            LinearLayout row=(LinearLayout)convert;
            if(row==null){
                row=column();row.setPadding(0,dp(9),0,dp(9));
                for(int j=0;j<2;j++){
                    TextView v=text("",j==0?16:13,j==0?Theme.TEXT_PRIMARY:Theme.TEXT_SECONDARY);
                    v.setMinHeight(dp(24));v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);
                    row.addView(v,MATCH_PARENT,WRAP_CONTENT);
                }
            }
            Group g=getItem(i);
            Source s=g.first();
            Set<String> names=new LinkedHashSet<>();
            for(Source src:g.members)names.add(src.label());
            ((TextView)row.getChildAt(0)).setText(s.title.isEmpty()?"未知曲目":s.title);
            ((TextView)row.getChildAt(1)).setText((s.artist.isEmpty()?"未知歌手":s.artist)+" · "+TextUtils.join(" / ",names)+
                (g.members.size()>1?" · "+g.members.size()+" 个来源":""));
            return row;
        }
    }
}
