package studio.flow.probe;

import android.app.*;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Disposable emulator only. A read-only test provider exposes one generated waveform, never app files. */
public final class TogetherProbe extends Instrumentation {
    private static final String TONE = "content://studio.flow.music.preview01811.probe.tones/signal";
    private static final int RATE = 44100, FRAMES = 30 * RATE;
    private static final short[][] SIGNAL = new short[2][RATE];
    static {
        for (int i=0; i<RATE; i++) {
            SIGNAL[0][i] = (short)(12000 * Math.sin(2*Math.PI*431*i/RATE));
            SIGNAL[1][i] = (short)(8000 * Math.sin(2*Math.PI*967*i/RATE));
        }
    }
    private static int sample(int i, boolean left) {
        if (i % RATE == 0) return left ? 30000 : 0;
        if (i % RATE == 1) return left ? 0 : -31000;
        return SIGNAL[left ? 0 : 1][i % RATE];
    }

    public static final class Tones extends ContentProvider {
        @Override public boolean onCreate() { return true; }
        @Override public String getType(Uri uri) { return "audio/wav"; }
        @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
        @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
        @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
        @Override public Uri insert(Uri u, ContentValues v){throw new UnsupportedOperationException();}
        @Override public synchronized ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
            boolean shortTone=(TONE+"/short-a").equals(uri.toString())||(TONE+"/short-b").equals(uri.toString());
            if ((!shortTone&&!TONE.equals(uri.toString())) || !"r".equals(mode)) throw new FileNotFoundException();
            int frames=shortTone?8*RATE:FRAMES;
            File f = new File(getContext().getCacheDir(), shortTone?"short.wav":"stereo.wav");
            if (f.length() != 44+frames*4) {
                try (FileOutputStream output = new FileOutputStream(f)) {
                    ByteBuffer data = ByteBuffer.allocate(44+frames*4).order(ByteOrder.LITTLE_ENDIAN);
                    data.put("RIFF".getBytes("US-ASCII")).putInt(36+frames*4);
                    data.put("WAVEfmt ".getBytes("US-ASCII")).putInt(16).putShort((short)1).putShort((short)2);
                    data.putInt(RATE).putInt(RATE*4).putShort((short)4).putShort((short)16);
                    data.put("data".getBytes("US-ASCII")).putInt(frames*4);
                    for (int i=0; i<frames; i++) {
                        data.putShort((short)sample(i,true)).putShort((short)sample(i,false));
                    }
                    output.write(data.array());
                } catch (IOException e) { throw new FileNotFoundException("tone"); }
            }
            return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
        }
    }

    private static void verify(FileDescriptor fd, long length, boolean mixed) throws Exception {
        MediaExtractor ex = new MediaExtractor();
        try {
            ex.setDataSource(fd,0,length);
            ex.selectTrack(0);
            if (ex.getTrackFormat(0).getInteger(MediaFormat.KEY_CHANNEL_COUNT)!=2) throw new AssertionError("channels");
            ByteBuffer pcm = ByteBuffer.allocate(65536).order(ByteOrder.LITTLE_ENDIAN);
            int frames = 0;
            do {
                pcm.clear();
                int n = ex.readSampleData(pcm,0);
                if (n < 0) break;
                for (int j=0; j<n; j+=4, frames++) {
                    int left=sample(frames,true), right=sample(frames,false);
                    if (mixed) left=right=(left+right)/2;
                    if (pcm.getShort(j)!=left || pcm.getShort(j+2)!=right)
                        throw new AssertionError("PCM mismatch " + frames + " mono=" + mixed);
                }
            } while (ex.advance());
            if (frames!=FRAMES) throw new AssertionError("truncated " + frames);
        } finally { ex.release(); }
    }

    private Activity activity;
    private Object player, library, ui;
    private Class<?> monoClass;
    private String step = "launch";
    private static Field field(Object obj,String key)throws Exception{
        Field f=obj.getClass().getDeclaredField(key);f.setAccessible(true);return f;
    }
    private static Object get(Object obj,String key)throws Exception{return field(obj,key).get(obj);}
    private static Method method(Class<?> type,String name,Class<?>... args)throws Exception{
        Method m=type.getDeclaredMethod(name,args);m.setAccessible(true);return m;
    }
    private <T>T main(Callable<T> job)throws Exception{
        FutureTask<T> t=new FutureTask<>(job);runOnMainSync(t);return t.get();
    }
    private void await(String name,Callable<Boolean> check)throws Exception{
        step=name;
        for(int n=0;n<220;n++){
            if(main(check))return;
            SystemClock.sleep(60);
        }
        String status = main(() -> {
            if (player == null) return "unbound";
            Object handoff = get(player, "handoff");
            return "phase=" + get(handoff,"switchPhase") + " alignmentMs=" + get(handoff,"alignmentErrorMs")
                + " trials=" + get(handoff,"alignmentTrials")
                + " deltas=" + Arrays.toString((int[])get(handoff,"alignmentDeltas"))
                + " playing=" + get(player,"playing") + " focus=" + get(player,"hasFocus")
                + " switching=" + get(player,"switching") + " current=" + get(library,"current")
                + " mono=" + monoClass.isInstance(active());
        });
        throw new AssertionError("timeout " + step + " " + status);
    }
    private void tap(String key)throws Exception{
        int[] at=new int[2];
        await("tap "+key,()->{
            View v=(View)get(activity,"canvas");
            if(!v.hasWindowFocus())return false;
            float scale=(float)get(v,"scale");
            for(Object h:(List<?>)get(ui,"hits")){
                if(!key.equals(get(h,"key"))||(float)get(h,"h")<44)continue;
                v.getLocationOnScreen(at);
                at[0]+=Math.round(((float)get(h,"x")+(float)get(h,"w")/2)*scale);
                at[1]+=Math.round(((float)get(h,"y")+(float)get(h,"h")/2)*scale);
                return true;
            }
            return false;
        });
        long t=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,at[0],at[1],0);
            try{sendPointerSync(e);}finally{e.recycle();}
            SystemClock.sleep(85);
        }
    }

    private MediaPlayer active()throws Exception{return (MediaPlayer)get(player,"player");}
    private void state(int song,boolean mono,boolean running)throws Exception{
        await("track="+song+" mono="+mono+" playing="+running,()->(int)get(library,"current")==song &&
            (boolean)get(player,"ready") && !(boolean)get(player,"switching") &&
            monoClass.isInstance(active())==mono && active().isPlaying()==running);
    }
    private void compressed(Context context) throws Exception {
        step="MP3 stereo decoder";
        File temp=File.createTempFile("test-tones-", ".mp3",context.getCacheDir());
        try {
            Class<?> type=Class.forName("studio.flow.Mp3Encoder");
            Constructor<?> ctor=type.getDeclaredConstructor(OutputStream.class,int.class,int.class,int.class,
                    String.class,String.class,String.class);
            ctor.setAccessible(true);
            ByteBuffer pcm=ByteBuffer.allocate(RATE*4).order(ByteOrder.LITTLE_ENDIAN);
            for(int i=0;i<RATE;i++)pcm.putShort((short)sample(i,true)).putShort((short)sample(i,false));
            try(OutputStream stream=new FileOutputStream(temp);
                Closeable encoder=(Closeable)ctor.newInstance(stream,RATE,2,192,"","","")){
                for(int second=0;second<3;second++)
                    method(type,"writePcm16",byte[].class,int.class,int.class).invoke(encoder,pcm.array(),0,pcm.capacity());
                method(type,"finish").invoke(encoder);
            }
            Method render=method(monoClass,"render",Context.class,AssetFileDescriptor.class,AtomicBoolean.class);
            try(AssetFileDescriptor source=new AssetFileDescriptor(
                    ParcelFileDescriptor.open(temp,ParcelFileDescriptor.MODE_READ_ONLY),0,temp.length());
                RandomAccessFile wave=(RandomAccessFile)render.invoke(null,context,source,new AtomicBoolean())){
                wave.seek(44+RATE*4);
                wave.readFully(pcm.array());
                for(int hz:new int[]{431,967}){
                    double sin=0,cos=0;
                    for(int i=0;i<RATE;i++){
                        short left=pcm.getShort(4*i);
                        if(left!=pcm.getShort(4*i+2))throw new AssertionError("asymmetric");
                        double angle=2*Math.PI*i*hz/RATE;
                        sin+=left*Math.sin(angle);
                        cos+=left*Math.cos(angle);
                    }
                    if(2*Math.hypot(sin,cos)/RATE<1500)throw new AssertionError("missing tone "+hz);
                }
            }
        } finally { temp.delete(); }
    }

    private void fixture()throws Exception{
        step="generated audio";
        Context c=getTargetContext();
        monoClass=Class.forName("studio.flow.TogetherPlayer");
        compressed(c);
        step="WAV samples";
        try(AssetFileDescriptor input=c.getContentResolver().openAssetFileDescriptor(Uri.parse(TONE),"r")){
            verify(input.getFileDescriptor(),input.getLength(),false);
            Method m=method(monoClass,"render",Context.class,AssetFileDescriptor.class,AtomicBoolean.class);
            try(RandomAccessFile wave=(RandomAccessFile)m.invoke(null,c,input,new AtomicBoolean())){
                verify(wave.getFD(),wave.length(),true);
            }
        }
    }

    private void powerKey(String key) throws IOException {
        try (InputStream stream = new ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand("input keyevent "+key))) {
            while (stream.read()!=-1) {}
        }
    }

    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            String pkg=getTargetContext().getPackageName();
            if(!"studio.flow.music.preview01811".equals(pkg)) throw new AssertionError("preview only");
            fixture();
            activity=startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            await("binding",()->(player=get(activity,"media"))!=null && (ui=get(activity,"ui"))!=null);
            main(()->{
                method(Class.forName("studio.flow.NetworkGate"),"offline",boolean.class).invoke(null,true);
                library=get(player,"lib");
                field(library,"mode").setInt(library,0);
                for(int index=0;index<2;index++){
                    Object song=((List<?>)get(library,"songs")).get(index);
                    field(song,"origins").setInt(song,2);
                    field(song,"time").setInt(song,30000);
                    Object file=((List<?>)get(song,"files")).get(0);
                    field(file,"uri").set(file,TONE);
                    field(file,"codec").set(file,"audio/wav");
                }
                method(library.getClass(),"setQueue",List.class).invoke(library,Arrays.asList(0,1));
                method(player.getClass(),"play",int.class).invoke(player,0);
                return null;
            });
            state(0,false,true);
            tap("full");
            await("expanded",()->(float)get(ui,"playerOpen")==1);
            tap("quality");
            await("options",()->(float)get(ui,"sheetOpen")>.995f && "quality".equals(get(ui,"sheet")));
            int before=main(()->active().getCurrentPosition());
            tap("together");
            state(0,true,true);
            result.putString("alignmentMs", main(()->String.valueOf(get(get(player,"handoff"),"alignmentErrorMs"))));
            int after=main(()->active().getCurrentPosition());
            if(after<before-120)throw new AssertionError("position reset");
            MediaController.TransportControls controls=main(()->((MediaSession)get(player,"session")).getController().getTransportControls());
            controls.pause();state(0,true,false);
            controls.play();state(0,true,true);
            controls.skipToNext();state(1,true,true);
            main(()->{
                ((BroadcastReceiver)get(player,"unplug")).onReceive(getTargetContext(),
                    new Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY));
                return null;
            });
            state(1,true,false);
            tap("together");
            state(1,false,false);
            result.putString("restoreMs", main(()->String.valueOf(get(get(player,"handoff"),"alignmentErrorMs"))));
            try(AssetFileDescriptor original=getTargetContext().getContentResolver().openAssetFileDescriptor(Uri.parse(TONE),"r")){
                verify(original.getFileDescriptor(),original.getLength(),false);
            }
            controls.play();state(1,false,true);
            tap("together");state(1,true,true);
            result.putString("repeatDeltas", main(()->Arrays.toString((int[])get(get(player,"handoff"),"alignmentDeltas"))));
            result.putString("repeatMs", main(()->String.valueOf(get(get(player,"handoff"),"alignmentErrorMs"))));
            main(()->activity.moveTaskToBack(true));
            await("background",()->!activity.hasWindowFocus());
            int start=main(()->active().getCurrentPosition());
            await("continued audio",()->active().getCurrentPosition()>start+200);
            PowerManager power = getTargetContext().getSystemService(PowerManager.class);
            KeyguardManager guard = getTargetContext().getSystemService(KeyguardManager.class);
            if (guard.isDeviceSecure()) throw new AssertionError("disposable emulator only");
            try {
                powerKey("KEYCODE_SLEEP");
                await("screen off",()->!power.isInteractive());
                long until=SystemClock.elapsedRealtime()+6000;
                while(!guard.isKeyguardLocked() && SystemClock.elapsedRealtime()<until) SystemClock.sleep(150);
                result.putString("screen","off, keyguard="+guard.isKeyguardLocked());
                controls.pause();state(1,true,false);
                controls.play();state(1,true,true);
                controls.skipToPrevious();state(0,true,true);
                int at = main(()->active().getCurrentPosition());
                await("screen off progress",()->!power.isInteractive() && active().getCurrentPosition()>at+200);
                controls.pause();state(0,true,false);
            } finally {
                powerKey("KEYCODE_WAKEUP");
            }
            result.putString("together","MP3 both tones and WAV 44100Hz 431+967Hz impulses "+FRAMES+
                " frames x stereo/mono/stereo, UI, unplug receiver, background transport, next/previous");
            result.putString("probe","FLOW_PROBE_PASS");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){
            result.putString("probe","FAIL "+step+" "+android.util.Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
