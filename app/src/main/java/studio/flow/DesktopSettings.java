package studio.flow;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.provider.Settings;
import android.widget.*;

final class DesktopSettings {
    private final Main host;
    private final SharedPreferences sp;
    private final LinearLayout body;
    private final DesktopLyrics.Caption preview;
    private Switch enabled,locked;
    private boolean updating;
    void request(){enabled.setChecked(true);}
    private boolean waiting;
    DesktopSettings(Main h){
        host=h;sp=h.getSharedPreferences("desktopLyrics",0);
        LinearLayout frame=new LinearLayout(h);frame.setOrientation(LinearLayout.VERTICAL);
        frame.setPadding(36,18,36,8);
        preview=new DesktopLyrics.Caption(h,sp);
        preview.show("风把晚霞吹进耳机","我在街角听见了海",false);
        frame.addView(preview,-1,-2);
        ScrollView scroll=new ScrollView(h);frame.addView(scroll);
        body=new LinearLayout(h);body.setOrientation(LinearLayout.VERTICAL);scroll.addView(body);
        populate();
        AlertDialog dialog=new AlertDialog.Builder(h).setTitle("桌面歌词").setView(frame)
            .setNegativeButton("恢复默认",null).setPositiveButton("完成",null).create();
        sp.registerOnSharedPreferenceChangeListener(listener);
        dialog.setOnDismissListener(d->{sp.unregisterOnSharedPreferenceChangeListener(listener);h.desktopSettings=null;});
        h.styleGlassDialog(dialog);
        dialog.getButton(-2).setOnClickListener(v->{
            boolean on=sp.getBoolean("enabled",false);
            sp.edit().clear().putBoolean("enabled",on).apply();populate();redraw();
        });
    }
    private final SharedPreferences.OnSharedPreferenceChangeListener listener=(p,k)->{
        updating=true;
        boolean on=p.getBoolean("enabled",false);
        enabled.setChecked(on);locked.setEnabled(on);locked.setChecked(on&&p.getBoolean("locked",false));
        updating=false;
    };
    void resume(){
        if(!waiting)return;
        waiting=false;
        boolean ok=Settings.canDrawOverlays(host);
        enabled.setChecked(ok);
        if(!ok)Toast.makeText(host,"尚未允许悬浮窗，桌面歌词保持关闭",Toast.LENGTH_SHORT).show();
    }
    private void redraw(){preview.requestLayout();preview.invalidate();}
    private void populate(){
        body.removeAllViews();
        enabled=toggle("启用桌面歌词","enabled",false);
        slider("字号","size",13,34,20,1);
        slider("字重","weight",300,900,600,100);
        toggle("双行显示","two",true);toggle("渐变色","gradient",false);
        colors("主色","color",Color.WHITE);colors("渐变末色","end",0xff99cafa);
        toggle("细描边","stroke",false);toggle("文字阴影","shadow",true);
        slider("背景不透明度 %","background",0,100,4,1);
        locked=toggle("锁定位置并穿透触摸","locked",false);locked.setEnabled(enabled.isChecked());
    }
    private Switch toggle(String title,String key,boolean initial){
        Switch s=new Switch(host);s.setText(title);s.setMinHeight((int)(48*host.getResources().getDisplayMetrics().density));
        s.setChecked(sp.getBoolean(key,initial));body.addView(s,-1,-2);
        s.setOnCheckedChangeListener((v,on)->{
            if(updating)return;
            if(on&&key.equals("enabled")&&!Settings.canDrawOverlays(host)){
                v.setChecked(false);
                new AlertDialog.Builder(host).setTitle("允许显示在其他应用上层")
                    .setMessage("用于离开商隐音乐后显示歌词。请在系统列表选择商隐音乐并允许悬浮窗。")
                    .setNegativeButton("取消",null).setPositiveButton("前往设置",(d,i)->{
                        try{
                            waiting=true;
                            host.startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+host.getPackageName())));
                        }catch(RuntimeException e){waiting=false;host.notice("请在系统设置中手动允许悬浮窗");}
                    }).show();
                return;
            }
            SharedPreferences.Editor edit=sp.edit().putBoolean(key,on);
            if(key.equals("enabled"))edit.putBoolean("locked",false);
            edit.apply();redraw();
        });return s;
    }
    private void slider(String name,String key,int min,int max,int initial,int step){
        TextView label=new TextView(host);body.addView(label);
        SeekBar bar=new SeekBar(host);body.addView(bar,-1,-2);
        int value=sp.getInt(key,initial);label.setText(name+"   "+value);
        bar.setMax((max-min)/step);bar.setProgress((value-min)/step);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int n,boolean user){
                if(!user)return;
                int x=min+n*step;label.setText(name+"   "+x);sp.edit().putInt(key,x).apply();redraw();
            }
        });
    }
    private void colors(String label,String key,int initial){
        LinearLayout row=new LinearLayout(host);body.addView(row);
        TextView name=new TextView(host);name.setText(label);row.addView(name);
        for(int color:new int[]{Color.WHITE,0xff99cafa,0xff95f7da,0xffffb0d6,0xffffcf80,0xff252735}){
            Button b=new Button(host);b.setText("●");b.setTextSize(21);b.setTextColor(color);
            b.setContentDescription(label+String.format(" #%06X",color&0xffffff));
            b.setBackgroundColor(0);row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
            b.setOnClickListener(v->{sp.edit().putInt(key,color).apply();redraw();});
        }
    }
}
