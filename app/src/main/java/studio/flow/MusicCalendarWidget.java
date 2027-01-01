package studio.flow;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.util.SizeF;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;

/** All artwork uses launcher-inflated XML. No wallpaper, track data, playback service or bitmap IPC. */
public final class MusicCalendarWidget extends AppWidgetProvider {
    static final String OPEN="studio.flow.OPEN_MUSIC_CALENDAR";
    private static final Map<Integer,String> rendered=new ConcurrentHashMap<>();
    private static long nextCheck;
    private static volatile Boolean installed;
    // Playback only queues a coalesced refresh. Never send widget IPC on its timing path.
    private static final ThreadPoolExecutor updates=new ThreadPoolExecutor(0,1,15,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(1),new ThreadPoolExecutor.DiscardPolicy());
    private static int[] instances(Context c){
        int[] ids=AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,MusicCalendarWidget.class));
        installed=ids.length>0;
        return ids;
    }
    private static int res(Context c,String type,String name){
        return c.getResources().getIdentifier(name,type,c.getPackageName());
    }
    private static int id(Context c,String name){return res(c,"id",name);}
    private static RemoteViews card(Context c,CalendarMonth m,int shape){
        RemoteViews v=new RemoteViews(c.getPackageName(),res(c,"layout",
            shape==0?"calendar_small":shape==1?"calendar_wide":"calendar_large"));
        Intent open=new Intent(c,Main.class).setAction(OPEN)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
        v.setOnClickPendingIntent(id(c,"calendar_card"),PendingIntent.getActivity(c,41,open,PendingIntent.FLAG_IMMUTABLE));
        String caption=m.today.getMonthValue()+" 月听歌";
        v.setTextViewText(id(c,"month_caption"),caption);
        SpannableString time=new SpannableString(m.number+" "+m.unit);
        time.setSpan(new RelativeSizeSpan(.43f),m.number.length(),time.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        v.setTextViewText(id(c,"month_value"),time);
        v.setTextViewText(id(c,"month_days"),m.summary);
        v.setContentDescription(id(c,"calendar_card"),caption+" "+time+"，"+m.summary+"，打开听歌日历");
        if(shape==0)return v;
        int[] levels=new int[7];
        for(int i=0;i<levels.length;i++)levels[i]=res(c,"drawable","calendar_level_"+i);
        for(int i=4;i<6;i++)v.setViewVisibility(id(c,"week_"+i),i<m.rows?View.VISIBLE:View.GONE);
        for(int cell=0;cell<42;cell++){
            int view=id(c,"date_"+cell),day=cell-m.offset+1;
            if(day<1||day>m.days){v.setViewVisibility(view,View.INVISIBLE);continue;}
            v.setViewVisibility(view,View.VISIBLE);
            int shade=m.shades[day-1];
            boolean today=day==m.today.getDayOfMonth();
            v.setInt(view,"setBackgroundResource",levels[today?6:shade]);
            v.setTextViewText(view,Integer.toString(day));
            v.setTextColor(view,day>m.today.getDayOfMonth()?0xa1ffffff:
                !today&&shade>=3?0xff112034:0xfffbfcff);
        }
        if(shape==2){
            v.setTextViewText(id(c,"day_total"),"今日 "+CalendarMonth.value(m.current)+" "+CalendarMonth.unit(m.current));
            for(int i=0;i<7;i++)v.setProgressBar(id(c,"bar_"+i),100,m.week[i],false);
        }
        return v;
    }
    private static RemoteViews layout(Context c,CalendarMonth m,Bundle options){
        if(Build.VERSION.SDK_INT>=31){
            // Let the host choose on every resize, including changes with no options broadcast.
            Map<SizeF,RemoteViews> choices=new LinkedHashMap<>();
            choices.put(new SizeF(100,86),card(c,m,0));
            choices.put(new SizeF(CalendarMonth.WIDE,CalendarMonth.SHORT),card(c,m,1));
            choices.put(new SizeF(CalendarMonth.LARGE,CalendarMonth.TALL),card(c,m,2));
            return new RemoteViews(choices);
        }
        int w=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH,250);
        int h=options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT,110);
        int portrait=CalendarMonth.layout(w,options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT,h));
        int landscape=CalendarMonth.layout(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH,w),h);
        RemoteViews upright=card(c,m,portrait);
        return portrait==landscape?upright:new RemoteViews(card(c,m,landscape),upright);
    }
    private static synchronized void render(Context c,int[] ids,boolean force){
        if(ids.length==0)return;
        installed=true;
        SharedPreferences source=c.getSharedPreferences("listening-days",Context.MODE_PRIVATE);
        CalendarMonth m=new CalendarMonth(LocalDate.now(),day->{
            try{return source.getLong(Long.toString(day),0);}
            catch(ClassCastException invalid){return 0;}
        });
        AppWidgetManager manager=AppWidgetManager.getInstance(c);
        RemoteViews responsive=null;
        for(int widget:ids){
            if(!force&&m.key.equals(rendered.get(widget)))continue;
            try{
                if(responsive==null)responsive=layout(c,m,manager.getAppWidgetOptions(widget));
                manager.updateAppWidget(widget,responsive);
                rendered.put(widget,m.key);
            }catch(RuntimeException unavailable){
                // A host may have removed the ID, or rejected this update. Retry on its next callback.
                rendered.remove(widget);
            }
            if(Build.VERSION.SDK_INT<31)responsive=null;
        }
    }
    static void totalsChanged(Context c,boolean stopped){
        if(Boolean.FALSE.equals(installed))return;
        long now=SystemClock.elapsedRealtime();
        if(!stopped&&now<nextCheck)return;
        nextCheck=now+300000;
        updates.execute(()->{
            try{render(c,instances(c),false);}
            catch(RuntimeException unavailable){installed=null;}
        });
    }
    @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){render(c,ids,true);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager manager,int widget,Bundle options){
        if(Build.VERSION.SDK_INT<31||!rendered.containsKey(widget))render(c,new int[]{widget},true);
    }
    @Override public void onDeleted(Context c,int[] ids){for(int widget:ids)rendered.remove(widget);}
    @Override public void onDisabled(Context c){installed=false;rendered.clear();}
    @Override public void onReceive(Context c,Intent intent){
        String action=intent.getAction();
        if(Intent.ACTION_TIME_CHANGED.equals(action)||Intent.ACTION_TIMEZONE_CHANGED.equals(action)||
                Intent.ACTION_DATE_CHANGED.equals(action))render(c,instances(c),false);
        else super.onReceive(c,intent);
    }
}
