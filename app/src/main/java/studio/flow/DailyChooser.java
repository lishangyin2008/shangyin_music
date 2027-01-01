package studio.flow;

import android.app.AlertDialog;
import android.view.Gravity;
import android.widget.*;
import java.time.LocalDate;

/** Replaces only the current day's sample. Never touches the original playlists. */
final class DailyChooser {
    private final Main host;
    private int generation;
    private AlertDialog menu;
    DailyChooser(Main host){this.host=host;}
    void dismiss(){
        generation++;
        if(menu!=null)menu.dismiss();
        menu=null;
    }
    void open(){
        dismiss();
        int token=generation;
        Studio ui=host.ui;
        Playback playback=host.media;
        if(playback==null)return;
        long day=LocalDate.now().toEpochDay();
        playback.journal.suggest(RecordingIndex.capture(ui,host.recordingSessionCurrent()),day,result->{
            if(generation!=token||host.isDestroyed()||host.isFinishing()||host.media!=playback||
                host.ui!=ui||ui.tab!=Navigation.SHELF||ui.shelf.category!=2||ui.player)return;
            if(result==null){host.notice("暂时无法整理，仍可播放每日精选");return;}
            LinearLayout rows=new LinearLayout(host);
            rows.setOrientation(LinearLayout.VERTICAL);
            ScrollView scroll=new ScrollView(host);scroll.addView(rows);
            menu=new AlertDialog.Builder(host,android.R.style.Theme_Material_Dialog_Alert)
                .setTitle("今天听点啥").setView(scroll).setNegativeButton("取消",null)
                .setNeutralButton("听歌记录",(d,i)->host.recordings.privacy()).create();
            option(rows,"每日精选","从已有歌单和喜欢的本地曲目中换一组",()->{
                ui.shelf.mix.invalidate();ui.scroll=0;host.canvas.invalidate();
            });
            for(SmartMix.Plan plan:result.plans){
                boolean needs=plan==result.recent||plan==result.old;
                String hint=plan.reasons.isEmpty()?
                    (needs&&!playback.journal.active()?"听歌记录已关闭，开启后可使用":plan.empty):
                    plan.reasons.size()+" 首  ·  "+plan.reasons.values().iterator().next();
                option(rows,plan.name,hint,plan.reasons.isEmpty()?null:()->{
                    if(day!=LocalDate.now().toEpochDay()||!ui.shelf.mix.choose(ui,plan,day)){
                        host.notice("本机曲目已变化，请重新选择");return;
                    }
                    ui.scroll=0;host.canvas.invalidate();
                });
            }
            host.styleGlassDialog(menu);
        });
    }
    private void option(LinearLayout rows,String title,String note,Runnable action){
        float scale=host.getResources().getDisplayMetrics().density;
        LinearLayout row=new LinearLayout(host);row.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(scale*22);
        row.setPadding(pad,(int)(scale*7),pad,(int)(scale*7));
        row.setMinimumHeight((int)(scale*58));row.setGravity(Gravity.CENTER_VERTICAL);
        TextView label=new TextView(host);label.setText(title);label.setTextSize(16);
        label.setTextColor(action==null?Theme.TEXT_SECONDARY:Theme.TEXT_PRIMARY);
        TextView hint=new TextView(host);hint.setText(note);hint.setTextSize(12);
        hint.setTextColor(Theme.TEXT_SECONDARY);
        row.addView(label);row.addView(hint);
        if(action!=null){
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setFocusable(true);
            row.setOnClickListener(v->{dismiss();action.run();});
        }
        rows.addView(row);
    }
}
