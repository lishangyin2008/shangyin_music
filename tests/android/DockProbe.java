package studio.flow.probe;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/** Disposable emulator. Compare in-memory samples of built-in artwork under the same controls. */
public final class DockProbe extends Instrumentation {
    private Object studio;
    private View canvas;
    private float scale,mini,nav;
    private final int[] origin=new int[2],windowOrigin=new int[2];
    private boolean hasRow(int art,float top)throws Exception{
        for(Object hit:(List<?>)get(studio,"hits"))
            if(("history:"+art).equals(get(hit,"key"))&&Math.abs((float)get(hit,"y")-top)<1)return true;
        return false;
    }

    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private static Field field(Object o,String name)throws Exception{
        Field f=o.getClass().getDeclaredField(name);f.setAccessible(true);return f;
    }
    private static Object get(Object o,String name)throws Exception{return field(o,name).get(o);}
    private <T>T ui(Callable<T> job)throws Exception{
        FutureTask<T> task=new FutureTask<>(job);runOnMainSync(task);return task.get();
    }
    private void await(String step,Callable<Boolean> ready)throws Exception{
        for(int i=0;i<150;i++){
            if(ui(ready))return;
            SystemClock.sleep(100);
        }
        throw new AssertionError(step);
    }
    @SuppressWarnings("unchecked")
    private void history(int art)throws Exception{
        ui(()->{
            List<Integer> history=(List<Integer>)get(get(studio,"lib"),"history");
            history.clear();history.addAll(Collections.nCopies(9,art));
            canvas.invalidate();return true;
        });
        // Wait for the history layout rather than a previous frame's scroll range.
        await("scrollable home",()->(float)get(studio,"maxScroll")>200
            &&(float)get(studio,"mini")>0&&((List<?>)get(get(studio,"lib"),"history")).size()==9);
        ui(()->{
            field(studio,"scroll").setFloat(studio,(float)get(studio,"maxScroll")-186);
            canvas.getLocationOnScreen(origin);
            canvas.getLocationInWindow(windowOrigin);
            scale=(float)get(canvas,"scale");mini=(float)get(studio,"mini");nav=(float)get(studio,"nav");
            canvas.invalidate();return true;
        });
        await("position history "+art,()->{
            if(hasRow(art,mini-24))return true;
            field(studio,"scroll").setFloat(studio,(float)get(studio,"maxScroll")-186);
            canvas.invalidate();return false;
        });
        SystemClock.sleep(350);
    }
    // PixelCopy uses the app's window coordinates even on a resized AVD display.
    private Bitmap sample(Activity a)throws Exception{
        CompletableFuture<Integer> result=new CompletableFuture<>();
        Bitmap image=ui(()->{
            View decor=a.getWindow().getDecorView();
            Bitmap b=Bitmap.createBitmap(decor.getWidth(),decor.getHeight(),Bitmap.Config.ARGB_8888);
            PixelCopy.request(a.getWindow(),b,result::complete,new Handler(Looper.getMainLooper()));
            return b;
        });
        int status=result.get(10,TimeUnit.SECONDS);
        if(status!=PixelCopy.SUCCESS)throw new AssertionError("window copy "+status);
        return image;
    }
    private int delta(Bitmap a,Bitmap b,float y,int height){
        int total=0;
        for(int i=36;i<60;i++)for(int j=0;j<height;j++){
            int x=windowOrigin[0]+Math.round(i*scale),row=windowOrigin[1]+Math.round((y+j)*scale);
            int p=a.getPixel(x,row),q=b.getPixel(x,row);
            for(int k=0;k<24;k+=8)total+=Math.abs(((p>>k)&255)-((q>>k)&255));
        }
        return total/(24*height);
    }
    private void tap(float x,float y){
        long t=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,
                origin[0]+scale*x,origin[1]+scale*y,0);
            try{sendPointerSync(e);}finally{e.recycle();}
            SystemClock.sleep(85);
        }
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            String pkg=getTargetContext().getPackageName();
            if(!pkg.equals("studio.flow.music.preview01432"))throw new AssertionError("preview only");
            Activity a=startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK));
            await("ready",()->(canvas=(View)get(a,"canvas"))!=null&&canvas.hasWindowFocus()
                &&(studio=get(a,"ui"))!=null&&(float)get(studio,"mini")>0);
            history(1);
            Bitmap first=sample(a);
            history(2);
            Bitmap second=sample(a);
            int edge=delta(first,second,mini-6,5),player=delta(first,second,mini+3,5);
            int gap=delta(first,second,mini+62,6),tabs=delta(first,second,nav+11,15);
            out.putString("window",first.getWidth()+"x"+first.getHeight()+" scale="+scale+" mini="+mini+" nav="+nav);
            first.recycle();second.recycle();
            out.putString("delta","edge="+edge+" mini="+player+" gap="+gap+" nav="+tabs);
            if(edge<24||player<5||gap<24||tabs<5)throw new AssertionError("missing history under dock");
            ui(()->{
                field(studio,"scroll").setFloat(studio,(float)get(studio,"maxScroll"));
                canvas.invalidate();return true;
            });
            await("complete last item",()->{
                for(Object hit:(List<?>)get(studio,"hits"))
                    if("history:2".equals(get(hit,"key"))&&(float)get(hit,"h")>65.9f
                        &&Math.abs((float)get(hit,"y")+78-mini)<1)return true;
                return false;
            });
            tap((float)ui(()->get(studio,"w"))-85,nav+31);
            await("tap Mine",()->(int)get(studio,"tab")==2);
            tap(105,mini+29);
            await("tap mini player",()->(boolean)get(studio,"player"));
            out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);
        }catch(Throwable t){
            out.putString("probe",android.util.Log.getStackTraceString(t));finish(Activity.RESULT_CANCELED,out);
        }
    }
}
