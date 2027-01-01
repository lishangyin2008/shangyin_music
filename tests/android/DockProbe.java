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

    private boolean lighting,launch,reduced;
    @Override public void onCreate(Bundle args){super.onCreate(args);
        launch="launch".equals(args.getString("phase"));
        reduced="reduced".equals(args.getString("phase"));
        lighting="light".equals(args.getString("phase"));start();}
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
    private void toggleLyrics(boolean open)throws Exception{
        Object hit=ui(()->{
            for(Object h:(List<?>)get(studio,"hits"))if("toggleLyrics".equals(get(h,"key")))return h;
            throw new AssertionError("artwork hit");
        });
        tap((float)get(hit,"x")+(float)get(hit,"w")*.5f,(float)get(hit,"y")+(float)get(hit,"h")*.5f);
        await("tap lyrics "+open,()->(boolean)get(studio,"lyricsOpen")==open
            && Math.abs((float)get(studio,"lyricMix")-(open?1:0))<.002f);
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
    // Repaint a settled window without gestures or currently playing audio. Count
    // shader slot replacements independently of emulator GPU/host scheduling.
    private void frames(Activity activity, Bundle result, String page) throws Exception {
        android.os.HandlerThread thread=new android.os.HandlerThread("light-frame-metrics");
        thread.start();
        Handler worker=new Handler(thread.getLooper());
        Object brush=get(canvas,"brush");
        Object[] ramps=(Object[])get(brush,"ramps"), halos=(Object[])get(brush,"halos");
        Object[] prior=new Object[ramps.length+halos.length];
        int[] counters={0,0};
        android.view.ViewTreeObserver.OnDrawListener observer=()->{
            int n=0;
            for(int i=0;i<prior.length;i++){
                Object shader=i<ramps.length?ramps[i]:halos[i-ramps.length];
                if(shader!=prior[i])n++;
                prior[i]=shader;
            }
            if(++counters[0]>6)counters[1]+=n;
        };
        java.util.concurrent.ArrayBlockingQueue<Long> samples=new java.util.concurrent.ArrayBlockingQueue<>(80);
        android.view.Window.OnFrameMetricsAvailableListener listener=(window,frame,skipped)->{
            long ns=frame.getMetric(android.view.FrameMetrics.DRAW_DURATION);
            if(ns>0)samples.offer(ns);
        };
        ui(()->{
            canvas.getViewTreeObserver().addOnDrawListener(observer);
            activity.getWindow().addOnFrameMetricsAvailableListener(listener,worker);
            return true;
        });
        try{
            long[] costs=new long[36];
            for(int i=-6;i<costs.length;i++){
                canvas.postInvalidateOnAnimation();
                Long ns=samples.poll(4,TimeUnit.SECONDS);
                if(ns==null)throw new AssertionError("missing frame "+page);
                if(i>=0)costs[i]=ns;
            }
            java.util.Arrays.sort(costs);
            result.putString(page, "DRAW_DURATION n=36 medianUs="+costs[17]/1000+
                " p95Us="+costs[34]/1000+" shaderSlotChanges="+counters[1]+" draws="+counters[0]);
        }finally{
            ui(()->{
                activity.getWindow().removeOnFrameMetricsAvailableListener(listener);
                canvas.getViewTreeObserver().removeOnDrawListener(observer);
                return true;
            });
            thread.quitSafely();
        }
    }
    // The view clamps dt, so elapsed wall time on a slow emulator is not
    // sufficient to guarantee that the frame shows the requested cover.
    private void capture(String name, Bitmap cover, Bundle result)throws Exception{
        Field colors=Class.forName("studio.flow.CoverLoader").getDeclaredField("COLORS");
        colors.setAccessible(true);
        Object sample=((java.util.Map<?,?>)colors.get(null)).get(cover);
        int sky=(int)get(sample,"ambient"), glow=(int)get(sample,"glow");
        Object light=ui(()->get(studio,"light"));
        java.lang.reflect.Method moving=light.getClass().getDeclaredMethod("moving");
        moving.setAccessible(true);
        await("settled light "+name,()->!(boolean)moving.invoke(light)
            && (int)get(light,"sky")==sky && (int)get(light,"glow")==glow);
        if(!"home".equals(name)){
            Object mist=get(get(canvas,"brush"),"mist"),fade=get(mist,"fade");
            java.lang.reflect.Method active=fade.getClass().getDeclaredMethod("moving");
            active.setAccessible(true);
            await("mist "+name,()->{
                Object wanted=get(mist,"wanted");
                return wanted!=null&&((java.lang.ref.Reference<?>)wanted).get()==cover
                    &&get(wanted,"texture")!=null&&!(boolean)active.invoke(fade);
            });
        }
        result.putString("settled_"+name,Integer.toHexString(sky)+"/"+Integer.toHexString(glow));
        captureWindow(name);
    }
    private void captureWindow(String name)throws Exception{
        // Allow SurfaceFlinger to present the verified frame before screencap.
        SystemClock.sleep(200);
        String file="/data/local/tmp/light-"+name+".png";
        try(java.io.InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand("screencap -p "+file))){
            while(in.read()!=-1){}
        }
    }
    @SuppressWarnings("unchecked")
    private void light(Activity activity,Bundle result)throws Exception{
        // Keep synthetic art in this disposable process. Exercise the real sampling
        // and cache lookup without loading any network image or writing a library.
        java.lang.reflect.Method sample=Class.forName("studio.flow.CoverLoader").getDeclaredMethod("sample",Bitmap.class);
        sample.setAccessible(true);
        Field cache=Class.forName("studio.flow.Files").getDeclaredField("art");cache.setAccessible(true);
        android.util.LruCache<Object,Bitmap> art=(android.util.LruCache<Object,Bitmap>)cache.get(null);
        java.lang.reflect.Method sync=canvas.getClass().getDeclaredMethod("syncTargets");
        sync.setAccessible(true);
        Bitmap[] covers=new Bitmap[4];
        for(int i=0;i<4;i++){
            covers[i]=Bitmap.createBitmap(CoverFixtures.image(i),400,400,Bitmap.Config.ARGB_8888);
            sample.invoke(null,covers[i]);
        }
        Object lib=get(studio,"lib");
        ui(()->{
            List<?> songs=(List<?>)get(lib,"songs");
            field(lib,"current").setInt(lib,0);
            field(studio,"index").setInt(studio,0);
            for(int i=0;i<4;i++){
                Object song=songs.get(i);
                field(song,"art").setInt(song,-1-i);
                field(song,"name").set(song,new String[]{"潮汐以北","日落之后","午夜航线","雾中山谷"}[i]);
                field(song,"artist").set(song,"商隐工作室");
                art.put(song,covers[i]);
            }
            canvas.getLocationOnScreen(origin);
            scale=(float)get(canvas,"scale");mini=(float)get(studio,"mini");
            sync.invoke(canvas);return true;
        });
        capture("home",covers[0],result);
        frames(activity,result,"homeLight");
        frames(activity,result,"homeLightRepeat");
        Field openness=field(studio,"playerOpen");
        long[] time=new long[3];
        android.view.ViewTreeObserver.OnDrawListener clock=()->{
            try{
                float p=openness.getFloat(studio);
                if(p>0&&time[0]==0)time[0]=SystemClock.elapsedRealtimeNanos();
                if(p>0&&time[1]==0)time[2]++;
                if(p==1&&time[1]==0)time[1]=SystemClock.elapsedRealtimeNanos();
            }catch(IllegalAccessException impossible){throw new AssertionError(impossible);}
        };
        ui(()->{canvas.getViewTreeObserver().addOnDrawListener(clock);return true;});
        try{
            tap(105,mini+29);
            await("mini to player",()->time[1]!=0);
            result.putString("opening","first changing draw to fully open us="+(time[1]-time[0])/1000+" draws="+time[2]);
        }finally{
            ui(()->{canvas.getViewTreeObserver().removeOnDrawListener(clock);return true;});
        }
        capture("player",covers[0],result);
        frames(activity,result,"playerLight");
        frames(activity,result,"playerLightRepeat");
        int idx=ui(()->(int)get(lib,"current"));
        java.lang.reflect.Method parse=Class.forName("studio.flow.Lyrics").getDeclaredMethod("parse",String.class);
        parse.setAccessible(true);
        Object demo=parse.invoke(null,"[00:00.00]当前行 · 文字对比测试\n[00:10.00]第二行 · 近景\n[00:16.00]第三行 · 中景\n[00:22.00]第四行 · 远景\n[00:30.00]第五行 · 结束");
        // FlowView rebinds from the service on every draw. Only modify this
        // disposable service, never persist lyrics or contact a provider.
        ui(()->{
            Object media=get(activity,"media");
            field(media,"activeLyrics").set(media,demo);
            field(media,"guide").setBoolean(media,false);
            return true;
        });
        toggleLyrics(true);
        await("synthetic lyric sheet",()->get(studio,"lyricsSheet")==demo && !(boolean)get(studio,"guide"));
        capture("lyrics",covers[0],result);
        for(int i=1;i<=3;i++){
            Bitmap b=covers[i];
            ui(()->{art.put(((List<?>)get(lib,"songs")).get(idx),b);sync.invoke(canvas);return true;});
            capture("cover"+i,b,result);
        }
        int[] patches=new int[400*400];
        for(int y=0;y<400;y++)for(int x=0;x<400;x++)
            patches[y*400+x]=x+0.42*y<192?0xffe17849:y-.28*x<118?0xff5941cc:
                x+.48*y<414?0xff157d9d:0xffd24372;
        Bitmap collage=Bitmap.createBitmap(patches,400,400,Bitmap.Config.ARGB_8888);
        sample.invoke(null,collage);
        Object song=ui(()->((List<?>)get(lib,"songs")).get(idx));
        ui(()->{art.put(song,collage);sync.invoke(canvas);return true;});
        capture("patches",collage,result);
        ui(()->{art.remove(song);sync.invoke(canvas);return true;});
        Object mist=get(get(canvas,"brush"),"mist"),fade=get(mist,"fade");
        java.lang.reflect.Method active=fade.getClass().getDeclaredMethod("moving");
        active.setAccessible(true);
        await("missing cover fade",()->get(mist,"wanted")==null&&!(boolean)active.invoke(fade));
        captureWindow("missing");
        result.putString("lyrics","active synthetic sheet, spatial patches and missing art passed");
        toggleLyrics(false);
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        await("return to dock",()->!(boolean)get(studio,"player")&&(float)get(studio,"playerOpen")<.005f);
        result.putString("light","five synthetic covers, tap mini, lyrics, return");
    }
    // Deterministic render samples use the production draw path. Actual draw
    // count and elapsed time are collected independently from the live overlay.
    private static int png(Bundle out,String name,Bitmap bitmap)throws Exception{
        java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes);
        out.putString("png_"+name,android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP));
        int lit=0;
        for(int y=0;y<bitmap.getHeight();y++)for(int x=0;x<bitmap.getWidth();x++)
            if(android.graphics.Color.green(bitmap.getPixel(x,y))>160)lit++;
        return lit;
    }
    private void pointer(long down,int action,float y){
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,
            origin[0]+105*scale,origin[1]+y*scale,0);
        try{sendPointerSync(event);}finally{event.recycle();}
    }
    private void reverseDrag(Bundle out)throws Exception{
        float y=mini+29;
        long down=SystemClock.uptimeMillis();
        pointer(down,MotionEvent.ACTION_DOWN,y);
        pointer(down,MotionEvent.ACTION_MOVE,y-235);
        await("mini drag",()->(float)get(studio,"playerOpen")>.3f);
        float peak=(float)ui(()->get(studio,"playerOpen"));
        pointer(down,MotionEvent.ACTION_MOVE,y-22);
        await("reverse drag",()->(float)get(studio,"playerOpen")<.09f);
        float back=(float)ui(()->get(studio,"playerOpen"));
        pointer(down,MotionEvent.ACTION_UP,y-22);
        await("return to mini",()->!(boolean)get(studio,"player")&&(float)get(studio,"playerOpen")==0);
        out.putString("reversal","mini -> "+peak+" -> "+back+" -> dock");
    }
    private void experience(Activity a,Intent intent,Bundle out)throws Exception{
        View mark=(View)ui(()->get(a,"intro"));
        if(mark==null)throw new AssertionError("launcher intro missing, enabled="+android.animation.ValueAnimator.areAnimatorsEnabled());
        await("intro exited",()->get(mark,"done").equals(true)&&mark.getParent()==null);
        int draws=(int)get(mark,"draws");
        long elapsed=(long)get(mark,"elapsed");
        if(draws<2||elapsed<460||elapsed>5000)throw new AssertionError("draws="+draws+" elapsed="+elapsed);
        out.putString("launch","draws="+draws+" elapsedMs="+elapsed+" Hz="+canvas.getDisplay().getRefreshRate());
        java.lang.reflect.Method render=mark.getClass().getDeclaredMethod("render",android.graphics.Canvas.class,
            int.class,int.class,float.class,long.class);
        render.setAccessible(true);
        Bitmap b=Bitmap.createBitmap(320,320,Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c=new android.graphics.Canvas(b);
        android.graphics.drawable.Drawable icon=a.getPackageManager().getApplicationIcon(a.getPackageName());
        if(!(icon instanceof android.graphics.drawable.AdaptiveIconDrawable))throw new AssertionError("adaptive icon");
        icon.setBounds(0,0,320,320);icon.draw(c);
        if(png(out,"icon",b)<800)throw new AssertionError("missing launcher foreground");
        int[] count=new int[6];int k=0;
        for(long t:new long[]{60,150,230,288,345,460}){
            b.eraseColor(0xff09121c);
            render.invoke(mark,c,320,320,2f,t);
            count[k++]=png(out,"t"+t,b);
        }
        b.recycle();
        out.putString("markPixels",java.util.Arrays.toString(count));
        if(!(count[0]>0&&count[0]<count[1]&&count[1]<count[2]&&count[2]>count[3]
            &&count[4]>count[3]&&count[5]==0))throw new AssertionError("path or blink");
        ui(()->{canvas.getLocationOnScreen(origin);scale=(float)get(canvas,"scale");
            mini=(float)get(studio,"mini");nav=(float)get(studio,"nav");return true;});
        float w=(float)get(studio,"w");
        tap(w/2,nav+31);
        await("shelf",()->(int)get(studio,"tab")==4);
        long pulse=(long)get(canvas,"lastPulse");
        out.putString("haptic","foreground request="+(pulse>0));
        ui(()->{canvas.setHapticFeedbackEnabled(false);return true;});
        tap(w-82,nav+31);tap(82,nav+31);
        await("rapid tabs",()->(int)get(studio,"tab")==0);
        if(pulse!=(long)get(canvas,"lastPulse"))throw new AssertionError("view haptics disabled");
        ui(()->{canvas.setHapticFeedbackEnabled(true);return true;});
        reverseDrag(out);
        tap(105,mini+29);
        await("full player",()->(float)get(studio,"playerOpen")>=.9999f&&
            a.getRequestedOrientation()==android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER);
        try{
            getUiAutomation().setRotation(android.app.UiAutomation.ROTATION_FREEZE_90);
            await("rotate landscape",()->canvas.getWidth()>canvas.getHeight()&&(float)get(studio,"w")>(float)get(studio,"h"));
            captureWindow("landscape");
            getUiAutomation().setRotation(android.app.UiAutomation.ROTATION_FREEZE_0);
            await("rotate portrait",()->canvas.getWidth()<canvas.getHeight()&&(float)get(studio,"w")<(float)get(studio,"h"));
        }finally{getUiAutomation().setRotation(android.app.UiAutomation.ROTATION_UNFREEZE);}
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        await("collapsed",()->!(boolean)get(studio,"player")&&(float)get(studio,"playerOpen")<.005f);
        ui(()->{a.finish();return true;});
        await("finish",a::isDestroyed);
        Activity warm=startActivitySync(intent);
        await("return",()->get(warm,"canvas")!=null&&warm.hasWindowFocus());
        if(get(warm,"intro")!=null)throw new AssertionError("repeated intro");
        out.putString("return","rapid tabs, mini, landscape, portrait, back, warm relaunch");
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            String pkg=getTargetContext().getPackageName();
            if(!pkg.equals("studio.flow.music.preview01811"))throw new AssertionError("preview only");
            Intent intent=new Intent().setClassName(pkg,"studio.flow.Main")
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK|Intent.FLAG_ACTIVITY_NEW_TASK);
            if(launch||reduced)intent.setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            android.content.SharedPreferences sp=getTargetContext().getSharedPreferences("sound-v1",0);
            if(reduced&&!sp.edit().putBoolean("reduce",true).commit())throw new AssertionError("reduce preference");
            long start=SystemClock.uptimeMillis();
            Activity a=startActivitySync(intent);
            await("ready",()->(canvas=(View)get(a,"canvas"))!=null&&canvas.hasWindowFocus()
                &&(studio=get(a,"ui"))!=null&&(float)get(studio,"mini")>0);
            if(launch||reduced){
                out.putLong("launcherToReadyMs",SystemClock.uptimeMillis()-start);
                if(reduced){
                    if(get(a,"intro")!=null||!(boolean)get(get(studio,"sound"),"reduceMotion"))
                        throw new AssertionError("unexpected reduced intro");
                    if(!sp.edit().putBoolean("reduce",false).commit())throw new AssertionError("reset fixture");
                    out.putString("launch","reduced cold start skipped");
                }else experience(a,intent,out);
                out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);return;
            }
            if(lighting){
                light(a,out);out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);return;
            }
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
