package studio.flow.probe;

import android.app.Activity;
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

    private boolean restart;
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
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

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            String pkg = getTargetContext().getPackageName();
            if (!pkg.matches("studio[.]flow[.]music[.]preview[0-9]+")) throw new AssertionError("Preview only");
            Activity activity = startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("service bound", () -> (playback = get(activity,"media")) != null);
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
}
