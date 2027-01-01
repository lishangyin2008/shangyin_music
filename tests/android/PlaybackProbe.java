package studio.flow.probe;

import android.app.Activity;
import android.app.Notification;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.app.Instrumentation;
import android.content.Intent;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;

/** Test APK only. All service and decoder inspection happens on the target's main looper. */
public final class PlaybackProbe extends Instrumentation {
    private Object playback, handoff, library, profile;
    private MediaPlayer successor;
    private String step = "launch";

    private boolean restart, fixed, system;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        system=args!=null && "system".equals(args.getString("phase"));
        fixed=args!=null && "fixed".equals(args.getString("phase"));
        restart=args!=null && "restart".equals(args.getString("phase"));
        start();
    }

    private static Field field(Object target, String name) throws Exception {
        Field f = target.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static Object get(Object target, String name) throws Exception {
        return field(target, name).get(target);
    }

    private static void invoke(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        method.invoke(target, args);
    }

    private static void command(Object target, String name, int arg) throws Exception {
        invoke(target, name, new Class<?>[]{int.class}, arg);
    }

    private <T> T main(Callable<T> job) throws Exception {
        FutureTask<T> task = new FutureTask<>(job);
        runOnMainSync(task);
        return task.get();
    }

    private void await(String label, Callable<Boolean> check) throws Exception {
        step = label;
        long end = SystemClock.elapsedRealtime() + 15000;
        while (SystemClock.elapsedRealtime() < end) {
            if (main(check)) {
                Bundle status = new Bundle();
                status.putString("probe", label);
                sendStatus(1, status);
                return;
            }
            SystemClock.sleep(55);
        }
        throw new AssertionError("Timeout at " + label);
    }

    private MediaPlayer active() throws Exception { return (MediaPlayer)get(playback,"player"); }
    private MediaPlayer armed() throws Exception { return (MediaPlayer)get(handoff,"armed"); }

    private boolean state(int track, boolean playing) throws Exception {
        if ((int)get(library,"current") != track || !(boolean)get(playback,"ready")
                || (boolean)get(playback,"playing") != playing || active() == null
                || active().isPlaying() != playing) return false;
        PlaybackState session = ((MediaSession)get(playback,"session")).getController().getPlaybackState();
        return session != null && session.getState() == (playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED);
    }

    private void tail(int seconds) throws Exception {
        main(() -> {
            field(profile,"crossfade").setInt(profile, seconds);
            int duration = active().getDuration();
            if (duration < 10000) throw new AssertionError("Unexpected demo duration");
            command(playback,"seek",duration - 4200);
            return null;
        });
    }

    private boolean overlap(int track) throws Exception {
        if (!state(track,true) || !(boolean)get(handoff,"mixing")) return false;
        MediaPlayer next = armed();
        if (next == null || next == active() || !next.isPlaying() || next.getCurrentPosition() < 100) return false;
        successor = next;
        return true;
    }

    private void tap(Activity a,String key) throws Exception {
        int[] at=new int[2];
        await("tap " + key, () -> {
            android.view.View v=(android.view.View)get(a,"canvas");
            Object ui=get(a,"ui");
            if (!v.hasWindowFocus()) return false;
            if (key.startsWith("queued:") && (float)get(ui,"sheetOpen") < .995f) return false;
            float scale=(float)get(v,"scale");
            for (Object hit:(List<?>)get(ui,"hits")) {
                if (!key.equals(get(hit,"key")) || (float)get(hit,"h") < 44) continue;
                v.getLocationOnScreen(at);
                at[0]+=Math.round(((float)get(hit,"x")+(float)get(hit,"w")/2)*scale);
                at[1]+=Math.round(((float)get(hit,"y")+(float)get(hit,"h")/2)*scale);
                return true;
            }
            return false;
        });
        long t=SystemClock.uptimeMillis();
        for (int action:new int[]{0,1}) {
            android.view.MotionEvent e=android.view.MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,at[0],at[1],0);
            try { sendPointerSync(e); } finally { e.recycle(); }
            SystemClock.sleep(90);
        }
    }

    private void headset(android.media.session.MediaController controller,int key) {
        for (int action:new int[]{0,1}) {
            if (!controller.dispatchMediaButtonEvent(new android.view.KeyEvent(action,key)))
                throw new AssertionError("headset dispatch");
        }
    }

    private void fixedOrder(Activity activity,int b,int c) throws Exception {
        int d=6-b-c;
        android.media.session.MediaController controller=main(()->((MediaSession)get(playback,"session")).getController());
        android.media.session.MediaController.TransportControls controls=controller.getTransportControls();
        controls.skipToNext();
        await("all four before repeat",()->state(d,true));
        for (int id : new int[]{c,b,0}) {
            headset(controller,android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS);
            await("headset previous "+id,()->state(id,true));
        }
        for (int id : new int[]{b,c,d,0}) {
            headset(controller,android.view.KeyEvent.KEYCODE_MEDIA_NEXT);
            await("headset next including wrap "+id,()->state(id,true));
        }
        tap(activity,"full");
        await("player expanded",()->(float)get(get(activity,"ui"),"playerOpen")==1f);
        tap(activity,"queue");
        tap(activity,"queued:"+c);
        await("manual jump in same order",()->state(c,true));
        await("queue closed",()->(float)get(get(activity,"ui"),"sheetOpen")<.01f);
        tap(activity,"prev");
        await("manual previous",()->state(b,true));
        tap(activity,"next");
        await("manual next",()->state(c,true));
        main(()->{command(playback,"seek",active().getDuration()-1500);return null;});
        await("natural completion to fixed successor",()->state(d,true));
        controls.skipToNext();
        await("wrap returns to first",()->state(0,true));
        // Only the disposable preview's in-memory fixture loses its file.
        Object file=main(()->get(((List<?>)get(library,"songs")).get(b),"files"));
        Object ref=((List<?>)file).get(0);
        String original=main(()->(String)get(ref,"uri"));
        Object shuffle=main(()->get(library,"shuffle"));
        List<?> order=main(()->new java.util.ArrayList<>((List<?>)get(shuffle,"order")));
        String committed=main(()->(String)get(shuffle,"current"));
        try {
            main(()->{
                Object sound=get(get(playback,"rack"),"profile");
                field(sound,"skip").setBoolean(sound,false);
                field(ref,"uri").set(ref,"asset:missing-fixture.mp3");
                return null;
            });
            controls.skipToNext();
            await("decoder failure leaves committed position and order", () ->
                (int)get(library,"current")==b && active()==null && !(boolean)get(playback,"requested")
                && committed.equals(get(shuffle,"current")) && order.equals(get(shuffle,"order")));
        } finally {
            main(()->{field(ref,"uri").set(ref,original);return null;});
        }
        controls.skipToNext();
        await("retry same successor",()->state(b,true));
        main(()->{
            invoke(library,"setQueue",new Class<?>[]{List.class},Arrays.asList(d,b,0));
            invoke(playback,"queueChanged",new Class<?>[0]);
            return null;
        });
        controls.skipToNext();
        await("deleted successor bypassed",()->state(d,true));
        main(()->{
            invoke(library,"setQueue",new Class<?>[]{List.class},Arrays.asList(d,b,0,c));
            invoke(playback,"queueChanged",new Class<?>[0]);
            return null;
        });
        controls.skipToNext();
        await("added track appended",()->state(c,true));
        android.os.PowerManager power=getTargetContext().getSystemService(android.os.PowerManager.class);
        android.app.KeyguardManager guard=getTargetContext().getSystemService(android.app.KeyguardManager.class);
        if (guard.isDeviceSecure()) throw new AssertionError("disposable emulator only");
        try {
            powerKey("KEYCODE_SLEEP");
            await("screen off",()->!power.isInteractive());
            controls.skipToNext();
            await("screen off next after queue edit",()->!power.isInteractive() && state(0,true));
            controls.skipToPrevious();
            await("screen off previous",()->!power.isInteractive() && state(c,true));
            controls.pause();
            await("fixed order paused keyguard="+guard.isKeyguardLocked(),()->state(c,false));
        } finally {
            powerKey("KEYCODE_WAKEUP");
        }
    }

    private void powerKey(String key)throws Exception {
        try(java.io.InputStream stream=new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand("input keyevent "+key))){
            while(stream.read()!=-1) {}
        }
    }

    private void shell(String command)throws Exception{
        try(java.io.InputStream in=new android.os.ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand(command))){while(in.read()!=-1){}}
    }
    private Notification posted(){
        for(android.service.notification.StatusBarNotification status:
            getTargetContext().getSystemService(android.app.NotificationManager.class).getActiveNotifications())
            if(status.getId()==10&&getTargetContext().getPackageName().equals(status.getPackageName()))
                return status.getNotification();
        return null;
    }
    private boolean matches(MediaController controller,int track,boolean play)throws Exception{
        if(!state(track,play))return false;
        Notification n=posted();
        if(n==null||n.actions==null||n.actions.length!=3)return false;
        MediaMetadata meta=controller.getMetadata();
        PlaybackState transport=controller.getPlaybackState();
        Object song=((List<?>)get(library,"songs")).get(track);
        String title=(String)get(song,"name"),artist=(String)get(song,"artist");
        if(meta==null||transport==null||!title.equals(meta.getString(MediaMetadata.METADATA_KEY_TITLE))
            ||!title.equals(meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
            ||!artist.equals(meta.getString(MediaMetadata.METADATA_KEY_ARTIST))
            ||!get(song,"album").equals(meta.getString(MediaMetadata.METADATA_KEY_ALBUM))
            ||!title.equals(n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
            ||!artist.equals(n.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
            ||!controller.getSessionToken().equals(n.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION))
            ||!Notification.CATEGORY_TRANSPORT.equals(n.category)
            ||!(play?"暂停":"播放").contentEquals(n.actions[1].title))return false;
        long mask=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|
            PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP|PlaybackState.ACTION_SKIP_TO_NEXT|
            PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        if((transport.getActions()&mask)!=mask||transport.getPlaybackSpeed()!=(play?1f:0f)
            ||meta.getLong(MediaMetadata.METADATA_KEY_DURATION)!=active().getDuration())return false;
        for(Notification.Action action:n.actions){
            if(!getTargetContext().getPackageName().equals(action.actionIntent.getCreatorPackage())
                ||android.os.Build.VERSION.SDK_INT>=31&&!action.actionIntent.isImmutable())throw new AssertionError("unsafe action");
        }
        android.graphics.Bitmap art=meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        return art!=null&&art.getWidth()<=320&&art.getHeight()<=320;
    }
    private void capture(String suffix)throws Exception{
        // Android 15 first inflates an uncoloured media card before applying album art.
        SystemClock.sleep("playing".equals(suffix)?2800:1200);
        shell("screencap -p /data/local/tmp/system-"+suffix+".png");
    }
    private boolean tapSystemPause(){
        android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
        if(root==null||!"com.android.systemui".contentEquals(String.valueOf(root.getPackageName())))return false;
        if(root.findAccessibilityNodeInfosByText("海风来信").isEmpty())return false;
        for(String label:new String[]{"Pause","暂停"})for(android.view.accessibility.AccessibilityNodeInfo n:
                root.findAccessibilityNodeInfosByText(label)){
            if(!n.isVisibleToUser()||!n.isClickable()||!label.equalsIgnoreCase(String.valueOf(n.getContentDescription())))continue;
            if(n.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK))return true;
        }
        return false;
    }
    private void systemMedia(Activity a,Bundle result)throws Exception{
        if(!"studio.flow.music.preview01811".equals(getTargetContext().getPackageName()))throw new AssertionError("preview only");
        android.app.KeyguardManager guard=a.getSystemService(android.app.KeyguardManager.class);
        android.os.PowerManager power=a.getSystemService(android.os.PowerManager.class);
        if(guard.isDeviceSecure())throw new AssertionError("disposable emulator only");
        library=main(()->get(playback,"lib"));
        await("idle without player notification",()->posted()==null&&!((MediaSession)get(playback,"session")).isActive());
        tap(a,"deckPlay");
        await("user playback notification",()->state(0,true)&&posted()!=null);
        Notification first=posted();
        if(first.contentIntent==null)throw new AssertionError("no notification open intent");
        if(first.deleteIntent==null)throw new AssertionError("no notification dismiss intent");
        // NotificationManager can return the app's original flags rather than the system-added FGS bit.
        // Check the actual service record in ActivityManager, independent of notification decoration.
        await("OS reports foreground Playback",()->{
            for(android.app.ActivityManager.RunningServiceInfo info:
                    a.getSystemService(android.app.ActivityManager.class).getRunningServices(100)){
                if(info.foreground&&a.getPackageName().equals(info.service.getPackageName())
                        &&"studio.flow.Playback".equals(info.service.getClassName()))return true;
            }
            return false;
        });
        result.putString("systemForeground","ActivityManager confirmed, posted flags="+first.flags);
        MediaSession.Token token=first.extras.getParcelable(Notification.EXTRA_MEDIA_SESSION);
        MediaController controller=new MediaController(a,token);
        MediaController.TransportControls keys=controller.getTransportControls();
        await("linked controller and artwork",()->matches(controller,0,true));
        android.graphics.Bitmap cover=controller.getMetadata().getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        android.app.PendingIntent pause=first.actions[1].actionIntent;
        boolean tapped;
        try{
            shell("cmd statusbar expand-notifications");
            capture("playing");
            tapped=tapSystemPause();
            if(!tapped)pause.send();
            await("panel pause",()->matches(controller,0,false));
            capture("paused");
        }finally{shell("cmd statusbar collapse");}
        pause.send();
        SystemClock.sleep(550);
        if(!main(()->state(0,false)))throw new AssertionError("old pause toggled playback");
        keys.seekTo(11000);
        await("decoder and session seek",()->state(0,false)&&!(boolean)get(playback,"seeking")
            &&Math.abs(active().getCurrentPosition()-11000)<500
            &&Math.abs(controller.getPlaybackState().getPosition()-active().getCurrentPosition())<150);
        long position=controller.getPlaybackState().getPosition();
        SystemClock.sleep(650);
        if(position!=controller.getPlaybackState().getPosition())throw new AssertionError("paused clock moved");
        android.app.PendingIntent play=posted().actions[1].actionIntent;
        if(play.equals(pause))throw new AssertionError("shared toggle");
        play.send();
        await("panel resume",()->matches(controller,0,true)&&active().getCurrentPosition()>position+250);
        play.send();
        SystemClock.sleep(550);
        if(!main(()->state(0,true)))throw new AssertionError("old play toggled playback");
        boolean locked;
        try{
            powerKey("KEYCODE_SLEEP");
            await("screen off",()->!power.isInteractive());
            locked=guard.isKeyguardLocked();
            powerKey("KEYCODE_MEDIA_NEXT");
            await("screen off media next",()->!power.isInteractive()&&matches(controller,1,true));
            if(cover.sameAs(controller.getMetadata().getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)))
                throw new AssertionError("stale cover after next");
            headset(controller,android.view.KeyEvent.KEYCODE_MEDIA_PAUSE);
            await("screen off headset pause",()->matches(controller,1,false));
            headset(controller,android.view.KeyEvent.KEYCODE_MEDIA_PLAY);
            await("screen off headset play",()->matches(controller,1,true));
        }finally{powerKey("KEYCODE_WAKEUP");}
        capture("wake");
        powerKey("KEYCODE_MENU");
        try{
            shell("cmd statusbar expand-notifications");
            capture("next");
        }finally{shell("cmd statusbar collapse");}
        posted().actions[0].actionIntent.send();
        await("notification previous",()->matches(controller,0,true));
        posted().actions[2].actionIntent.send();
        await("notification next",()->matches(controller,1,true));
        keys.skipToPrevious();
        await("controller previous",()->matches(controller,0,true));
        keys.stop();
        await("session stopped",()->!((MediaSession)get(playback,"session")).isActive());
        await("notification removed",()->posted()==null);
        result.putString("systemMedia","home tap, token, title, artist, album, art swap, duration, flags, actions, panelTap="+tapped+
            ", pausedSeekMs="+position+", POST_NOTIFICATIONS="+a.checkSelfPermission("android.permission.POST_NOTIFICATIONS"));
        result.putString("systemControls","screen off next, headset pause/play, keyguard="+locked+
            ", notification previous/next, controller previous/stop, stale play/pause idempotent");
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            String pkg = getTargetContext().getPackageName();
            if (!pkg.matches("studio[.]flow[.]music[.]preview[0-9]+")) throw new AssertionError("Preview only");
            Activity activity = startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("service bound", () -> (playback = get(activity,"media")) != null);
            if(system){
                systemMedia(activity,result);
                result.putString("probe","FLOW_PROBE_PASS");
                finish(Activity.RESULT_OK,result);return;
            }
            android.content.SharedPreferences expected=getTargetContext().getSharedPreferences("probe-expected",0);
            if (restart) {
                int b=expected.getInt("b",-1), c=expected.getInt("c",-1);
                library=main(()->get(playback,"lib"));
                await("restart retains C and shuffle", () ->
                        (int)get(library,"mode")==2 && (int)get(library,"current")==c);
                main(()->{invoke(activity,"act",new Class<?>[]{String.class},"prev");return null;});
                await("restart previous to B", () -> state(b,true));
                main(()->{invoke(activity,"act",new Class<?>[]{String.class},"next");return null;});
                await("restart forward to C", () -> state(c,true));
                fixedOrder(activity,b,c);
                result.putString("probe","FLOW_PROBE_PASS");
                finish(Activity.RESULT_OK,result);
                return;
            }
            main(() -> {
                library = get(playback,"lib");
                handoff = get(playback,"handoff");
                profile = get(get(playback,"rack"),"profile");
                field(profile,"crossfade").setInt(profile,0);
                field(profile,"gapless").setBoolean(profile,true);
                field(library,"mode").setInt(library,0);
                invoke(library,"setQueue",new Class<?>[]{List.class},Arrays.asList(0,1,2,3));
                command(playback,"play",0);
                return null;
            });
            if (!fixed) exerciseOverlap();
            else await("initial fixed queue", () -> state(0,true));
            // Enter through the same action as the player button. MediaSession
            // transport controls drive both lock-screen and headset navigation.
            main(() -> {
                invoke(activity,"act",new Class<?>[]{String.class},"mode");
                invoke(activity,"act",new Class<?>[]{String.class},"mode");
                invoke(activity,"act",new Class<?>[]{String.class},"next");
                return null;
            });
            await("shuffle from player", () -> (int)get(library,"mode")==2
                    && (int)get(library,"current")!=0 && state((int)get(library,"current"),true));
            int b = main(() -> (int)get(library,"current"));
            android.media.session.MediaController.TransportControls controls =
                    main(() -> ((MediaSession)get(playback,"session")).getController().getTransportControls());
            controls.skipToNext();
            await("session next", () -> (int)get(library,"current")!=b && state((int)get(library,"current"),true));
            int c = main(() -> (int)get(library,"current"));
            controls.skipToPrevious();
            await("session previous to B", () -> state(b,true));
            controls.skipToPrevious();
            await("session previous to A", () -> state(0,true));
            controls.skipToNext();
            await("session forward to B", () -> state(b,true));
            controls.skipToNext();
            await("session forward to C", () -> state(c,true));
            controls.pause();
            await("shuffle pause", () -> state(c,false));
            if (!expected.edit().putInt("b",b).putInt("c",c).commit()) throw new AssertionError("fixture");
            // Wait for the same serial writer used by the playback checkpoints.
            Field queue=library.getClass().getClassLoader().loadClass("studio.flow.CatalogDb").getDeclaredField("writer");
            queue.setAccessible(true);
            ((java.util.concurrent.ExecutorService)queue.get(null)).submit(()->{}).get();
            result.putString("probe","FLOW_PROBE_PASS");
            finish(Activity.RESULT_OK,result);
        } catch (Throwable failure) {
            result.putString("probe","FAIL during " + step + "\n" + Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,result);
        }
    }

    private void exerciseOverlap() throws Exception {
        await("initial playback with a separate prepared decoder", () ->
            state(0,true) && armed()!=null && active()!=armed() && !armed().isPlaying());

        tail(5);
        await("two decoders playing during overlap", () -> overlap(0));
        main(() -> { invoke(playback,"pause",new Class<?>[0]); return null; });
        await("pause disarms overlap and pauses session", () ->
            state(0,false) && armed()==null && !(boolean)get(handoff,"mixing"));
        main(() -> { invoke(playback,"toggle",new Class<?>[0]); return null; });
        await("session resumed", () -> state(0,true));
        tail(5);
        await("overlap restarted after seek", () -> overlap(0));
        await("natural completion adopts the running overlap decoder", () ->
            state(1,true) && active()==successor && active().getCurrentPosition()>100);

        tail(0);
        await("zero fade links distinct same-session decoders", () -> {
            if (!state(1,true) || !(boolean)get(handoff,"linked")) return false;
            successor=armed();
            return successor!=null && successor!=active()
                && active().getAudioSessionId()==successor.getAudioSessionId();
        });
        await("natural completion reuses linked decoder", () ->
            state(2,true) && active()==successor && active().getCurrentPosition()>100);

        tail(5);
        await("overlap before skip burst", () -> overlap(2));
        main(() -> {
            for(int i=0;i<20;i++)command(playback,"play",(i+1)%4);
            return null;
        });
        await("20 selections finish on the last requested decoder", () ->
            state(0,true) && active()!=successor && !((boolean)get(handoff,"mixing")));
        SystemClock.sleep(1100);
        await("no stale callback replaced the final selection", () ->
            state(0,true) && active()!=successor && active().getCurrentPosition()>200);
        main(() -> { invoke(playback,"pause",new Class<?>[0]); return null; });
        await("final pause", () -> state(0,false) && armed()==null);
    }
}
