package studio.flow.probe;

import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.time.LocalDate;
import java.util.concurrent.*;

/** Disposable preview only. Exercise real provider bind, system delivery and host resizing. */
public final class CalendarProbe extends Instrumentation {
    private Activity a;
    private AppWidgetManager manager;
    private AppWidgetHost host;
    private FrameLayout board;
    private final AppWidgetHostView[] cards=new AppWidgetHostView[3];
    private final int[] widths={156,348,348}, heights={134,150,316}, top={49,209,385};
    private boolean restart;
    @Override public void onCreate(Bundle args){super.onCreate(args);restart="restore".equals(args.getString("phase"));start();}
    private <T>T ui(Callable<T> r)throws Exception{
        FutureTask<T> t=new FutureTask<>(r);runOnMainSync(t);return t.get();
    }
    private void waitFor(String name,Callable<Boolean> check)throws Exception{
        long limit=SystemClock.elapsedRealtime()+9000;
        while(SystemClock.elapsedRealtime()<limit){
            if(ui(check))return;
            SystemClock.sleep(75);
        }
        throw new AssertionError(name);
    }
    private Object get(Object target,String name)throws Exception{
        Field f=target.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(target);
    }
    private int dp(int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private int id(String key){return a.getResources().getIdentifier(key,"id",a.getPackageName());}
    private void wallpaper(boolean light){
        board.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,light?
            new int[]{0xfff9dfc0,0xffca9ba5,0xff99b7da,0xffb4d9c4}:
            new int[]{0xff0b2040,0xff416998,0xff183754,0xff422b61}));
    }
    private void resize(int i,int w,int h){
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(w),dp(h));
        p.leftMargin=dp(32);p.topMargin=dp(top[i]);
        cards[i].setLayoutParams(p);
        cards[i].updateAppWidgetSize(new Bundle(),w,h,w,h);
    }
    private boolean fits(int index,int type){
        View card=cards[index].findViewById(id("calendar_card"));
        return card!=null && card.getWidth()>0 && card.getHeight()>0 &&
            (card.findViewById(id("week_0"))!=null)==(type>=1)&&
            (card.findViewById(id("bar_6"))!=null)==(type==2);
    }
    private boolean label(int i,String key,String value){
        TextView t=cards[i].findViewById(id(key));
        return t!=null&&value.contentEquals(t.getText());
    }
    private void check(View v){
        if(v.getVisibility()!=View.VISIBLE)return;
        if(v instanceof TextView){
            TextView t=(TextView)v;
            if(t.getText().length()>0&&(t.getLineCount()!=1||t.getLayout().getEllipsisCount(0)>0||
                t.getLayout().getLineEnd(0)<t.length()||t.getLayout().getHeight()>t.getHeight()+2||
                t.getLayout().getLineWidth(0)>t.getWidth()+2))
                throw new AssertionError("clipped "+t.getText()+" at "+t.getWidth()+"x"+t.getHeight()+
                    " text "+t.getLayout().getLineWidth(0)+"x"+t.getLayout().getHeight());
        }
        if(v instanceof ViewGroup){
            ViewGroup group=(ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)check(group.getChildAt(i));
        }
    }
    private void frame(String name)throws Exception{
        SystemClock.sleep(850);
        try(java.io.InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand("screencap -p /data/local/tmp/calendar-"+name+".png"))){
            while(in.read()!=-1){}
        }
    }
    private void fixture()throws Exception{
        // A six-row month even on a runner booted on the first of the month. No OS clock change.
        Class<?> month=Class.forName("studio.flow.CalendarMonth"),days=Class.forName("studio.flow.CalendarMonth$Days");
        Constructor<?> ctor=month.getDeclaredConstructor(LocalDate.class,days);ctor.setAccessible(true);
        LocalDate now=LocalDate.of(2026,11,29);
        Object sample=ctor.newInstance(now,Proxy.newProxyInstance(days.getClassLoader(),new Class[]{days},(p,m,args)->{
            int d=LocalDate.ofEpochDay((Long)args[0]).getDayOfMonth();
            return new long[]{0,84,31,15,120,0,48,9,73,0,36,145,17}[d*7%13]*60000;
        }));
        Method card=Class.forName("studio.flow.MusicCalendarWidget").getDeclaredMethod("card",Context.class,month,int.class);
        card.setAccessible(true);
        for(int i=0;i<3;i++)manager.updateAppWidget(cards[i].getAppWidgetId(),(RemoteViews)card.invoke(null,a,sample,i));
        waitFor("fixture delivery",()->label(0,"month_caption","11 月听歌")&&label(1,"date_35","30")&&label(2,"date_35","30"));
        frame("night");
        ui(()->{for(View c:cards)check(c);wallpaper(true);return null;});
        frame("day");
    }
    private void run(Bundle result)throws Exception{
        Context ctx=getTargetContext();
        if(!"studio.flow.music.preview01811".equals(ctx.getPackageName()))throw new AssertionError("preview only");
        String key=Long.toString(LocalDate.now().toEpochDay());
        SharedPreferences data=ctx.getSharedPreferences("listening-days",0);
        if(!restart){
            ctx.getSharedPreferences("calendar-test",0).edit().putLong("prior",data.getLong(key,-1)).commit();
            data.edit().remove(key).commit();
        }
        if(restart&&!data.edit().putLong(key,5400000).commit())throw new AssertionError("seed");
        a=startActivitySync(new Intent().setClassName(ctx.getPackageName(),"studio.flow.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitFor("bound",()->get(a,"media")!=null);
        manager=AppWidgetManager.getInstance(a);
        ComponentName provider=new ComponentName(a,"studio.flow.MusicCalendarWidget");
        SharedPreferences fixture=ctx.getSharedPreferences("calendar-test",0);
        ui(()->{
            host=new AppWidgetHost(a,881);
            board=new FrameLayout(a);wallpaper(false);
            a.addContentView(board,new FrameLayout.LayoutParams(-1,-1));
            host.startListening();
            for(int i=0;i<3;i++){
                int widget=restart?fixture.getInt("id"+i,-1):host.allocateAppWidgetId();
                if(!restart){
                    if(!manager.bindAppWidgetIdIfAllowed(widget,provider))throw new AssertionError("emulator bind grant missing");
                    fixture.edit().putInt("id"+i,widget).commit();
                }
                AppWidgetProviderInfo info=manager.getAppWidgetInfo(widget);
                if(info==null||!provider.equals(info.provider))throw new AssertionError("provider");
                cards[i]=host.createView(a,widget,info);
                cards[i].setPadding(0,0,0,0);
                board.addView(cards[i]);resize(i,widths[i],heights[i]);
            }
            return null;
        });
        if(restart)ctx.sendBroadcast(new Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS,manager.getAppWidgetIds(provider)));
        for(int n=0;n<3;n++){
            final int i=n;
            waitFor("size and totals "+i,()->fits(i,i)&&label(i,"month_value",restart?"1.5 小时":"0 分钟")&&
                label(i,"month_days",restart?"已听 1 天":"已听 0 天"));
        }
        if(!restart){
            frame("empty");
            ui(()->{for(View v:cards)check(v);resize(1,126,104);return null;});
            waitFor("compact resize",()->fits(1,0));
            ui(()->{check(cards[1]);resize(1,widths[1],heights[1]);return null;});
            waitFor("wide resize",()->fits(1,1));
            result.putString("calendar","3 bound widgets, empty, resize 348x150 -> 126x104 -> 348x150");
        }else{
            frame("restored");
            fixture();
            int[] xy=ui(()->{int[] pt=new int[2];cards[1].getLocationOnScreen(pt);return pt;});
            long t=SystemClock.uptimeMillis();
            for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
                MotionEvent ev=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,xy[0]+dp(100),xy[1]+dp(72),0);
                ev.setSource(InputDevice.SOURCE_TOUCHSCREEN);sendPointerSync(ev);ev.recycle();SystemClock.sleep(65);
            }
            waitFor("whole card opens statistics",()->"calendar".equals(get(get(a,"ui"),"sheet")));
            ui(()->{board.setVisibility(View.GONE);return null;});frame("statistics");
            result.putString("calendar","3 restored IDs, 90min read, six rows, dark/light, checked text bounds, touch -> calendar");
        }
    }
    @Override public void onStart(){
        Bundle result=new Bundle();int code=Activity.RESULT_CANCELED;
        try{run(result);result.putString("probe","FLOW_PROBE_PASS");code=Activity.RESULT_OK;}
        catch(Throwable e){result.putString("error",android.util.Log.getStackTraceString(e));}
        finally{
            if(host!=null){host.stopListening();if(restart||code!=Activity.RESULT_OK)host.deleteHost();}
            if(restart||code!=Activity.RESULT_OK){
                long prior=getTargetContext().getSharedPreferences("calendar-test",0).getLong("prior",-1);
                SharedPreferences.Editor edit=getTargetContext().getSharedPreferences("listening-days",0).edit();
                String key=Long.toString(LocalDate.now().toEpochDay());
                if(prior<0)edit.remove(key);else edit.putLong(key,prior);
                edit.commit();
            }
            finish(code,result);
        }
    }
}
