package studio.flow.probe;

import android.app.*;
import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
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
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            String pkg=getTargetContext().getPackageName();
            if(!pkg.equals("studio.flow.music.preview0143"))throw new AssertionError(pkg);
            Activity a=startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
            waitFor(()->get(a,"canvas")!=null,"binding");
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
            out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            out.putString("probe",android.util.Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,out);
        }
    }
}
