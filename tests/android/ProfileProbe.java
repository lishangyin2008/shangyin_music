package studio.flow.probe;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import java.io.*;
import java.lang.reflect.*;
import java.util.concurrent.*;

/** Disposable preview only. Exercise the photo result path without a gallery or permissions. */
public final class ProfileProbe extends Instrumentation {
    private String phase;
    @Override public void onCreate(Bundle args){
        super.onCreate(args);
        phase=args.getString("phase");
        start();
    }
    private Object get(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(o);
    }
    private <T>T ui(Callable<T> job)throws Exception{
        FutureTask<T> t=new FutureTask<>(job);
        runOnMainSync(t);return t.get();
    }
    private void waitFor(Callable<Boolean> job,String name)throws Exception{
        for(int i=0;i<160;i++){
            if(ui(job))return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(name);
    }
    private static TextView find(View root,String title){
        if(root instanceof TextView&&title.contentEquals(((TextView)root).getText()))return (TextView)root;
        if(root instanceof ViewGroup){
            ViewGroup group=(ViewGroup)root;
            for(int i=0;i<group.getChildCount();i++){
                TextView result=find(group.getChildAt(i),title);
                if(result!=null)return result;
            }
        }
        return null;
    }
    private static TextView visible(String title){
        for(View root:WindowInspector.getGlobalWindowViews()){
            TextView result=find(root,title);
            if(result!=null&&result.isShown())return result;
        }
        return null;
    }
    private void tap(Activity a,String key)throws Exception{
        int[] point=new int[2];
        waitFor(()->{
            View canvas=(View)get(a,"canvas");
            if(!canvas.hasWindowFocus())return false;
            Object u=get(a,"ui");
            if(key.startsWith("profile")&&!"profile".equals(key)&&(float)get(u,"sheetOpen")<.995f)return false;
            float scale=(float)get(canvas,"scale");
            for(Object hit:(java.util.List<?>)get(u,"hits")){
                if(!key.equals(get(hit,"key"))||(float)get(hit,"h")<45)continue;
                canvas.getLocationOnScreen(point);
                point[0]+=Math.round(scale*((float)get(hit,"x")+(float)get(hit,"w")/2));
                point[1]+=Math.round(scale*((float)get(hit,"y")+(float)get(hit,"h")/2));
                return true;
            }
            return false;
        },"missing target "+key);
        long t=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,point[0],point[1],0);
            try{sendPointerSync(e);}finally{e.recycle();}
            SystemClock.sleep(90);
        }
    }
    private void openProfile(Activity a)throws Exception{
        tap(a,"tab:2");
        waitFor(()->(int)get(get(a,"ui"),"tab")==2,"open Mine");
        tap(a,"profile");
        waitFor(()->"profile".equals(get(get(a,"ui"),"sheet"))
            &&(float)get(get(a,"ui"),"sheetOpen")>.995f,"open profile");
    }
    private void platformRows(Activity a,boolean local)throws Exception{
        waitFor(()->"profile".equals(get(get(a,"ui"),"sheet")),"profile after editing");
        if(local)ui(()->{
            Object studio=get(a,"ui");
            Field order=studio.getClass().getDeclaredField("globalSourceOrder");order.setAccessible(true);
            order.setInt(studio,3);((View)get(a,"canvas")).invalidate();return true;
        });
        for(boolean n:new boolean[]{true,false}){
            String title=n?"管理网易云音乐":"管理 QQ 音乐";
            String action=n?"验证并保存":"保存绑定";
            tap(a,n?"profileNetease":"profileQq");
            waitFor(()->visible(title)!=null&&visible("完成")!=null,title);
            ui(()->{
                TextView save=visible(action),clear=visible("解绑");
                if(save==null||save.isEnabled()==local||clear==null||!clear.isEnabled()
                    ||visible(n?"保存绑定":"验证并保存")!=null)throw new AssertionError("provider isolation");
                visible("完成").performClick();return true;
            });
            waitFor(()->visible(title)==null&&((View)get(a,"canvas")).hasWindowFocus(),"dismiss");
            ui(()->{
                Object u=get(a,"ui");
                if(!"profile".equals(get(u,"sheet"))||(boolean)get(u,"neteaseBound")
                    ||(boolean)get(u,"qqBound")||!"听海的人".equals(get(get(u,"profile"),"nickname")))
                    throw new AssertionError("profile changed");
                return true;
            });
        }
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            String pkg=getTargetContext().getPackageName();
            boolean p1=pkg.equals("studio.flow.music.preview01431");
            if(!p1&&!pkg.equals("studio.flow.music.preview0143"))throw new AssertionError(pkg);
            Activity a=startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
            waitFor(()->get(a,"canvas")!=null,"binding");
            // Photo selection returns to the profile sheet, which covers the tabs.
            if(p1)openProfile(a);
            Object brush=ui(()->get(get(a,"canvas"),"brush"));
            if("write".equals(phase)){
                File src=new File(a.getCacheDir(),"fixture.png");
                Bitmap photo=Bitmap.createBitmap(1600,900,Bitmap.Config.ARGB_8888);
                Canvas cv=new Canvas(photo);cv.drawColor(0xff24314d);
                Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
                paint.setColor(0xffffd199);cv.drawCircle(800,375,220,paint);
                for(int n=0;n<4;n++){
                    paint.setColor(new int[]{0xff725067,0xff50405e,0xff342f50,0xff182541}[n]);
                    cv.drawCircle(n%2==0?410:1200,1650+n*100,1280,paint);
                }
                try(FileOutputStream f=new FileOutputStream(src)){photo.compress(Bitmap.CompressFormat.PNG,100,f);}
                ui(()->{
                    Object editor=get(a,"profileEditor");
                    Method save=editor.getClass().getDeclaredMethod("saveName",String.class);
                    save.setAccessible(true);save.invoke(editor,"听海的人");
                    Method m=a.getClass().getDeclaredMethod("receive",int.class,Intent.class);
                    m.setAccessible(true);
                    for(int code=16;code<=17;code++)m.invoke(a,code,new Intent().setData(Uri.fromFile(src)));
                    return true;
                });
                waitFor(()->get(brush,"backgroundPhoto")!=null,"decode");
                if(!src.delete())throw new AssertionError("source cleanup");
            }
            waitFor(()->get(brush,"avatarPhoto")!=null&&get(brush,"backgroundPhoto")!=null,"load both photos");
            ui(()->{
                if(!"听海的人".equals(get(get(get(a,"ui"),"profile"),"nickname")))throw new AssertionError("name");
                if(((Bitmap)get(brush,"avatarPhoto")).getWidth()!=512||
                    ((Bitmap)get(brush,"backgroundPhoto")).getWidth()!=1280)throw new AssertionError("size");
                return true;
            });
            if(p1){
                boolean local="read".equals(phase);
                platformRows(a,local);
                out.putString("profile","Mine, profile, Netease and QQ dialogs, close, identity intact; localOnly="+local);
            }
            out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            out.putString("probe",android.util.Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,out);
        }
    }
}
