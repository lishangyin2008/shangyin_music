package studio.flow;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.Gravity;
import android.widget.*;
import java.util.Locale;

/** Edits a draft. A back gesture or cancel never changes the stored settings. */
final class MotionEditor {
    private final Main host;
    private final MotionStyle[] draft=new MotionStyle[3];
    private final TextView[] modules=new TextView[4],presets=new TextView[4];
    private final TextView[] labels=new TextView[5];
    private final SeekBar[] bars=new SeekBar[5];
    private final LinearLayout body;
    private int scope;
    private final int accent;

    static void load(Studio u,SharedPreferences sp){
        for(int i=0;i<u.motionStyles.length;i++)u.motionStyles[i].decode(sp.getString("motion."+i,""));
    }
    MotionEditor(Main main){
        host=main;accent=host.ui.accent();
        for(int i=0;i<3;i++){
            draft[i]=new MotionStyle();
            draft[i].decode(host.ui.motionStyles[i].encode());
        }
        body=new LinearLayout(host);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16),dp(8),dp(16),dp(6));
        section("应用范围");
        tabs(modules,new String[]{"全部","首页","播放器","弹窗"},true);
        section("预设");
        tabs(presets,MotionStyle.NAMES,false);
        for(int i=0;i<bars.length;i++)slider(i);
        section((host.ui.sound.reduceMotion?"已开启减少动态效果，部分动画会跳过。\n":"")
            +(Build.VERSION.SDK_INT>=31?"首页和弹窗调节玻璃模糊，播放器调节背景柔光。":"当前系统使用半透明玻璃，播放器可调背景柔光。"));
        refresh();
    }
    private int dp(int value){return Math.round(value*host.getResources().getDisplayMetrics().density);}
    private TextView section(String name){
        TextView text=new TextView(host);text.setTextSize(13);text.setTextColor(Theme.TEXT_SECONDARY);
        text.setText(name);text.setPadding(dp(4),dp(9),dp(4),dp(4));body.addView(text);
        return text;
    }
    private void tabs(TextView[] chips,String[] names,boolean module){
        LinearLayout row=new LinearLayout(host);body.addView(row);
        for(int i=0;i<chips.length;i++){
            final int key=i;
            TextView chip=new TextView(host);chips[i]=chip;
            chip.setTextSize(13);chip.setGravity(Gravity.CENTER);chip.setText(names[i]);chip.setSingleLine();
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(0,dp(42),1);
            params.setMargins(dp(2),0,dp(2),0);row.addView(chip,params);
            chip.setOnClickListener(v->{
                if(module)scope=key;
                else for(int j=0;j<3;j++)if(applies(j))draft[j].preset(key);
                refresh();
            });
        }
    }
    private boolean applies(int module){return scope==0||scope==module+1;}
    private void slider(int index){
        labels[index]=section("");
        SeekBar bar=bars[index]=new SeekBar(host);
        bar.setMax(100);bar.setContentDescription(MotionStyle.LABELS[index]);
        android.content.res.ColorStateList tint=android.content.res.ColorStateList.valueOf(accent);
        bar.setProgressTintList(tint);bar.setThumbTintList(tint);
        body.addView(bar,-1,dp(36));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int v,boolean user){
                if(!user)return;
                for(int j=0;j<3;j++)if(applies(j))draft[j].values[index]=v;
                refresh();
            }
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
    }
    private void highlight(TextView[] views,int index){
        for(int i=0;i<views.length;i++){
            TextView v=views[i];boolean active=i==index;
            if(v.getBackground()!=null&&v.isSelected()==active)continue;
            v.setSelected(active);
            v.setTextColor(active?Theme.onAccent(accent):Theme.TEXT_PRIMARY);
            v.setBackground(host.pillBg(active?accent:0x12ffffff,0x18ffffff,14));
        }
    }
    private void refresh(){
        MotionStyle current=draft[Math.max(0,scope-1)];
        int preset=current.selected();
        for(int i=0;i<5;i++){
            int v=current.values[i];
            boolean mixed=scope==0&&(draft[1].values[i]!=v||draft[2].values[i]!=v);
            if(mixed)preset=-1;
            String val=mixed?"各模块不同":i==0?String.format(Locale.ROOT,"%.2f×",current.speed()):v+"%";
            labels[i].setText(MotionStyle.LABELS[i]+"     "+val);
            bars[i].setProgress(v);
            bars[i].setEnabled(i!=3||Build.VERSION.SDK_INT>=31||scope==0||scope==2);
        }
        highlight(modules,scope);highlight(presets,preset);
    }
    void show(){
        ScrollView scroll=new ScrollView(host);scroll.addView(body);
        host.styleGlassDialog(new AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("动效与玻璃").setView(scroll).setNegativeButton("取消",null)
            .setPositiveButton("应用",(dialog,which)->{
                if(host.media==null)return;
                SharedPreferences.Editor editor=host.media.rack.sp.edit();
                for(int i=0;i<3;i++){
                    String value=draft[i].encode();
                    host.ui.motionStyles[i].decode(value);editor.putString("motion."+i,value);
                }
                editor.apply();if(host.canvas!=null)host.canvas.syncTargets();
            }).create());
    }
}
