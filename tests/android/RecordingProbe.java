package studio.flow.probe;

import android.app.*;
import android.content.Intent;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;

/** Runs on the disposable preview. No accounts, external audio or private files. */
public final class RecordingProbe extends Instrumentation {
    private boolean restart;
    private String phase;
    private Activity a;
    private Object lib,screen;
    @Override public void onCreate(Bundle b){super.onCreate(b);phase=b.getString("phase");restart="restore".equals(b.getString("phase"));start();}
    private static Field field(Object o,String key)throws Exception{
        Field f=o.getClass().getDeclaredField(key);f.setAccessible(true);return f;
    }
    private static Object get(Object o,String k)throws Exception{return field(o,k).get(o);}
    private <T>T ui(Callable<T> task)throws Exception{
        FutureTask<T> r=new FutureTask<>(task);runOnMainSync(r);return r.get();
    }
    private void waitFor(String step,Callable<Boolean> ok)throws Exception{
        for(int i=0;i<180;i++){if(ui(ok))return;SystemClock.sleep(90);}
        throw new AssertionError(step);
    }
    private void tap(int[] xy){
        long t=SystemClock.uptimeMillis();
        for(int action:new int[]{MotionEvent.ACTION_DOWN,MotionEvent.ACTION_UP}){
            MotionEvent e=MotionEvent.obtain(t,SystemClock.uptimeMillis(),action,xy[0],xy[1],0);
            try{sendPointerSync(e);}finally{e.recycle();}
            SystemClock.sleep(95);
        }
    }
    private void entry(String key)throws Exception{
        int[] xy=new int[2];
        waitFor(key,()->{
            View v=(View)get(a,"canvas");Object u=get(a,"ui");
            if(!v.hasWindowFocus()||key.equals("recordings")&&(float)get(u,"sheetOpen")<.999f)return false;
            for(Object h:(List<?>)get(u,"hits"))if(key.equals(get(h,"key"))&&(float)get(h,"h")>=44){
                v.getLocationOnScreen(xy);float scale=(float)get(v,"scale");
                xy[0]+=Math.round(scale*((float)get(h,"x")+(float)get(h,"w")/2));
                xy[1]+=Math.round(scale*((float)get(h,"y")+(float)get(h,"h")/2));return true;
            }
            return false;
        });
        tap(xy);
    }
    private void press(String label,Callable<View> target)throws Exception{
        int[] xy=new int[2];
        waitFor(label,()->{
            View v=target.call();
            if(v==null||!v.isShown()||!v.hasWindowFocus()||v.getHeight()<5)return false;
            v.getLocationOnScreen(xy);xy[0]+=v.getWidth()/2;xy[1]+=v.getHeight()/2;return true;
        });
        tap(xy);
    }
    private TextView find(View v,String label){
        if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return (TextView)v;
        if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){
            TextView t=find(((ViewGroup)v).getChildAt(i),label);if(t!=null)return t;
        }
        return null;
    }
    private void action(String label)throws Exception{
        press(label,()->{
            Dialog d=(Dialog)get(screen,"details");
            return d==null?null:find(d.getWindow().getDecorView(),label);
        });
    }
    private void tab(int n)throws Exception{press("tab "+n,()->((View[])get(screen,"tabs"))[n]);}
    private ListView list()throws Exception{return (ListView)get(screen,"list");}
    private void count(int n)throws Exception{
        waitFor("expected "+n+" rows",()->get(screen,"index")!=null&&list().getCount()==n);
    }
    private void shot(String name)throws Exception{
        SystemClock.sleep(450);
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(getUiAutomation().executeShellCommand(
            "screencap -p /data/local/tmp/recordings-"+name+".png"))){while(in.read()!=-1){}}
    }
    private void open()throws Exception{
        entry("recordings");waitFor("index",()->get(screen,"index")!=null);
    }
    private void query(String key)throws Exception{
        ui(()->{((EditText)get(screen,"query")).setText(key);return null;});
        SystemClock.sleep(240);
    }
    @SuppressWarnings("unchecked")
    private void seed()throws Exception{
        Class<?> song=Class.forName("studio.flow.Library$Song");
        Constructor<?> make=song.getDeclaredConstructor(String.class,String.class,String.class,int.class,int.class,int.class);
        make.setAccessible(true);
        ArrayList<Object> fixture=new ArrayList<>();
        for(int i=0;i<1504;i++){
            String title=i<3?"星海":i==3?"星海 (Live)":"合成曲目"+i;
            Object s=make.newInstance(title,"合成乐队","冬日",180000,-1,i==0?4:i==1?8:2);
            field(s,"uid").set(s,"synthetic-"+i);
            if(i<3){field(s,"year").set(s,"1998");field(s,"genre").set(s,"合成摇滚");}
            if(i==2){
                Constructor<?> file=Class.forName("studio.flow.Library$FileRef").getDeclaredConstructor(
                    String.class,String.class,int.class,int.class,int.class);
                file.setAccessible(true);
                ((List<Object>)get(s,"files")).add(file.newInstance(
                    "content://studio.flow.music.preview01811.probe.tones/signal","audio/wav",44100,16,0));
            }
            if(i<4)field(s,"isrc").set(s,"CNZ992600001");
            if(i==0){field(s,"liked").set(s,true);field(s,"neteaseId").setLong(s,178);}
            if(i==1)field(s,"qqMid").set(s,"fixture178");
            fixture.add(s);
        }
        ui(()->{
            List<Object> songs=(List<Object>)get(lib,"songs");
            Method mark=lib.getClass().getDeclaredMethod("mark",int.class);mark.setAccessible(true);
            Method create=lib.getClass().getDeclaredMethod("createPlaylist",String.class);create.setAccessible(true);
            Object p=create.invoke(lib,"验收旧歌单");
            ((List<Integer>)get(p,"songIds")).add(songs.size());
            for(Object s:fixture){songs.add(s);mark.invoke(lib,songs.size()-1);}
            Object media=get(a,"media");Method save=media.getClass().getDeclaredMethod("store");
            save.setAccessible(true);save.invoke(media);return true;
        });
    }
    private void original()throws Exception{
        ui(()->{
            for(Object p:(List<?>)get(lib,"playlists"))if("验收旧歌单".equals(get(p,"name"))){
                List<?> ids=(List<?>)get(p,"songIds");
                Object s=((List<?>)get(lib,"songs")).get((int)ids.get(0));
                if(ids.size()!=1||!(boolean)get(s,"liked")||!"synthetic-0".equals(get(s,"uid"))
                    ||!"CNZ992600001".equals(get(s,"isrc")))throw new AssertionError("source mutated");
                return true;
            }
            throw new AssertionError("playlist missing");
        });
    }
    private void privacy(String label)throws Exception{
        press("privacy",()->find(((Dialog)get(screen,"dialog")).getWindow().getDecorView(),"听歌记录"));
        action(label);
        waitFor("privacy closed",()->!((Dialog)get(screen,"details")).isShowing());
    }
    private long recorded()throws Exception{
        File f=getTargetContext().getDatabasePath("track-days.db");
        if(!f.exists())return 0;
        try(android.database.sqlite.SQLiteDatabase db=android.database.sqlite.SQLiteDatabase.openDatabase(
                f.getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY);
            android.database.Cursor c=db.rawQuery("SELECT k,ms,p,e,s,r FROM listens",null)){
            long ms=0;
            while(c.moveToNext()){
                if(c.getString(0).contains("synthetic")||c.getString(0).length()!=44)
                    throw new AssertionError("raw key");
                ms+=c.getLong(1);
            }
            return ms;
        }
    }
    private void virtual(Bundle out)throws Exception{
        Object journal=ui(()->get(get(a,"media"),"journal"));
        if(!(boolean)ui(()->get(journal,"enabled"))||recorded()!=0)throw new AssertionError("opt in/legacy history");

        query("");tab(3);
        for(int i=0;i<4;i++){
            final int n=i;
            press("axis "+i,()->((ViewGroup)get(screen,"axes")).getChildAt(n));
            String title=new String[]{"合成乐队","冬日 · 合成乐队","1990 年代","合成摇滚"}[i];
            query(title);
            waitFor(title,()->find(list(),title)!=null);
        }
        query("");
        waitFor("unknown",()->find(list(),"未知曲风")!=null);
        shot("folders");
        press("genre",()->find(list(),"合成摇滚"));
        count(1);
        query("星海");count(1);shot("virtual");
        press("play local",()->{
            TextView play=(TextView)get(screen,"play");
            return play.isEnabled()&&"播放本地 1".contentEquals(play.getText())?play:null;
        });
        waitFor("local-only virtual playback",()->{
            Object media=get(a,"media");
            int id=(int)get(lib,"current");
            if(!(boolean)get(media,"playing")||!(boolean)get(lib,"localQueue")||
                !((List<?>)get(lib,"queue")).equals(Arrays.asList(id)))return false;
            Object active=get(media,"player");
            return "synthetic-2".equals(get(((List<?>)get(lib,"songs")).get(id),"uid"))&&
                active instanceof android.media.MediaPlayer&&((android.media.MediaPlayer)active).isPlaying()
                &&((android.media.MediaPlayer)active).getCurrentPosition()>180;
        });
        // End the generated WAV through the media session before the next probe
        // replaces this instrumentation APK and its test-only content provider.
        android.media.session.MediaController.TransportControls controls=ui(()->
            ((android.media.session.MediaSession)get(get(a,"media"),"session")).getController().getTransportControls());
        SystemClock.sleep(1300);
        controls.pause();
        waitFor("virtual playback paused",()->{
            Object media=get(a,"media");
            android.media.MediaPlayer active=(android.media.MediaPlayer)get(media,"player");
            return !(boolean)get(media,"playing")&&!(boolean)get(media,"requested")&&
                (active==null||!active.isPlaying());
        });
        for(int i=0;i<80&&!getTargetContext().getDatabasePath("track-days.db").exists();i++)SystemClock.sleep(100);
        SystemClock.sleep(750);
        long first=recorded();
        if(first<900)throw new AssertionError("no real listening "+first);
        controls.seekTo(18000);
        SystemClock.sleep(750);
        if(recorded()!=first)throw new AssertionError("paused seek counted");
        controls.play();
        waitFor("resume after seek",()->(boolean)get(get(a,"media"),"playing"));
        SystemClock.sleep(1500);
        controls.pause();
        waitFor("pause after seek",()->!(boolean)get(get(a,"media"),"playing"));
        SystemClock.sleep(750);
        long second=recorded();
        if(second-first<650||second-first>=10000)throw new AssertionError("seek jump "+first+"/"+second);
        out.putString("journal","opt-in restored, before/after paused seek "+first+"/"+second+" ms, digest keys only");
        original();
        out.putString("virtual","4 axes, unknown genre, Chinese filter, original membership, generated tone playback and media-session pause");
    }
    private Object mix()throws Exception{return get(get(get(a,"ui"),"shelf"),"mix");}
    private Dialog menu()throws Exception{return (Dialog)get(get(a,"dailyChooser"),"menu");}
    private void choose(String title)throws Exception{
        entry("dailyOptions");
        waitFor("mix menu",()->menu()!=null&&menu().isShowing());
        if(title.equals("跨平台混听"))shot("options");
        press(title,()->find(menu().getWindow().getDecorView(),title));
        waitFor(title,()->title.equals(get(mix(),"title"))&&!((List<?>)get(mix(),"ids")).isEmpty());
    }
    private int[] counters(){
        try(android.database.sqlite.SQLiteDatabase db=android.database.sqlite.SQLiteDatabase.openDatabase(
                getTargetContext().getDatabasePath("track-days.db").getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READONLY);
            android.database.Cursor c=db.rawQuery("SELECT SUM(p),SUM(e),SUM(s),SUM(r) FROM listens",null)){
            if(!c.moveToFirst())throw new AssertionError("missing counters");
            return new int[]{c.getInt(0),c.getInt(1),c.getInt(2),c.getInt(3)};
        }
    }
    @SuppressWarnings("unchecked")
    private void smart(Bundle out)throws Exception{
        original();
        if(recorded()<=0)throw new AssertionError("missing durable progress");
        ui(()->{
            Constructor<?> file=Class.forName("studio.flow.Library$FileRef").getDeclaredConstructor(
                String.class,String.class,int.class,int.class,int.class);
            file.setAccessible(true);
            Method mark=lib.getClass().getDeclaredMethod("mark",int.class);mark.setAccessible(true);
            List<?> songs=(List<?>)get(lib,"songs");
            for(int i=0;i<songs.size();i++){
                Object s=songs.get(i);
                boolean first="synthetic-4".equals(get(s,"uid"));
                if(!first&&!"synthetic-5".equals(get(s,"uid")))continue;
                ((List<Object>)get(s,"files")).add(file.newInstance(
                    "content://studio.flow.music.preview01811.probe.tones/signal/short-"+(first?"a":"b"),"audio/wav",44100,16,0));
                field(s,"genre").set(s,"合成摇滚");field(s,"year").set(s,"1996");
                field(s,"time").setInt(s,8000);field(s,"liked").setBoolean(s,true);
                if(first)field(s,"neteaseId").setLong(s,444);else field(s,"qqMid").set(s,"qq555");
                mark.invoke(lib,i);
            }
            Object media=get(a,"media");Method save=media.getClass().getDeclaredMethod("store");
            save.setAccessible(true);save.invoke(media);return true;
        });
        // Synthetic old-listen fixture only, isolated preview and generated UID.
        // No backfill from the app's recent-history list or any real user data.
        String uid="synthetic-4";
        String digest=android.util.Base64.encodeToString(java.security.MessageDigest.getInstance("SHA-256")
            .digest(uid.getBytes("UTF-8")),android.util.Base64.NO_WRAP);
        long oldDay=java.time.LocalDate.now().toEpochDay()-45;
        try(android.database.sqlite.SQLiteDatabase db=android.database.sqlite.SQLiteDatabase.openDatabase(
                getTargetContext().getDatabasePath("track-days.db").getPath(),null,android.database.sqlite.SQLiteDatabase.OPEN_READWRITE)){
            db.execSQL("INSERT INTO listens VALUES(?,?,2500,0,0,0,0)",new Object[]{digest,oldDay});
        }
        entry("tab:1");entry("section:2");
        choose("久别的收藏");
        ui(()->{
            List<Integer> picked=(List<Integer>)get(mix(),"ids");
            Map<Integer,String> labels=(Map<Integer,String>)get(mix(),"sources");
            if(picked.size()!=1||!uid.equals(get(((List<?>)get(lib,"songs")).get(picked.get(0)),"uid"))
                ||!labels.get(picked.get(0)).startsWith("45 天没听"))throw new AssertionError("old favorites");
            return true;
        });
        shot("away");
        out.putString("away","45-day synthetic fixture selected by UID, no unknown history assumed");
        choose("同曲风收藏");choose("同年代收藏");choose("跨平台混听");
        List<Integer> ids=ui(()->new ArrayList<>((List<Integer>)get(mix(),"ids")));
        if(ids.size()!=2)throw new AssertionError("cross-platform "+ids.size());
        shot("blend");
        entry("dailyRefresh");
        waitFor("rotate",()->!ids.equals(get(mix(),"ids")));
        entry("dailyPlay");
        Object media=ui(()->get(a,"media"));
        android.media.session.MediaController.TransportControls controls=ui(()->
            ((android.media.session.MediaSession)get(media,"session")).getController().getTransportControls());
        waitFor("playing short track",()->(boolean)get(media,"playing")&&(boolean)get(lib,"localQueue")&&
            ((android.media.MediaPlayer)get(media,"player")).getCurrentPosition()>=1350);
        int first=ui(()->(int)get(lib,"current"));
        controls.skipToNext();
        waitFor("advance",()->(int)get(lib,"current")!=first&&(boolean)get(media,"playing"));
        // An existing 30 s fixture can also belong to the cross-source pool.
        // Explicitly select a short local row before testing the loop boundary.
        if(ui(()->((android.media.MediaPlayer)get(media,"player")).getDuration()>9000)){
            entry("dailySong:"+first);
            waitFor("short selected",()->(int)get(lib,"current")==first&&(boolean)get(media,"playing"));
        }
        if(ui(()->((android.media.MediaPlayer)get(media,"player")).getDuration()>9000))
            throw new AssertionError("expected short generated waveform");
        entry("full");
        waitFor("expand",()->(float)get(get(a,"ui"),"playerOpen")==1f);
        int before=ui(()->(int)get(lib,"mode"));
        while(before!=1){
            int next=(before+1)%3;entry("mode");waitFor("mode",()->(int)get(lib,"mode")==next);
            before=next;
        }
        try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(
                getUiAutomation().executeShellCommand("input keyevent 3"))){while(in.read()!=-1){}}
        waitFor("background",()->!(boolean)get(a,"resumed")&&(boolean)get(media,"playing"));
        SystemClock.sleep(14300);
        controls.pause();
        waitFor("system pause",()->!(boolean)get(media,"playing"));
        SystemClock.sleep(900);
        int[] counts=counters();
        if(counts[0]<2||counts[1]<1||counts[2]<1||counts[3]<1)
            throw new AssertionError("play,end,skip,loop "+Arrays.toString(counts));
        out.putString("smart","genre, decade, two origins, refresh, local playback, next, background single repeat p/e/s/r "+Arrays.toString(counts));
    }
    private void check(Bundle out)throws Exception{
        original();
        entry("tab:1");entry("section:2");choose("最近常听");
        if(((List<?>)ui(()->get(mix(),"ids"))).size()!=1)throw new AssertionError("frequent dedupe");
        shot("frequent");
        entry("dailyOptions");
        press("privacy",()->menu()==null?null:find(menu().getWindow().getDecorView(),"听歌记录"));
        waitFor("privacy shown",()->get(screen,"details")!=null);
        shot("privacy");action("关闭记录");
        Object journal=ui(()->get(get(a,"media"),"journal"));
        waitFor("off",()->!(boolean)get(journal,"enabled"));
        if(recorded()==0)throw new AssertionError("disable unexpectedly erased");
        entry("dailyOptions");
        press("privacy again",()->menu()==null?null:find(menu().getWindow().getDecorView(),"听歌记录"));
        action("清除记录");
        SystemClock.sleep(850);
        if(recorded()!=0)throw new AssertionError("clear");
        original();
        out.putString("smart","recent after restart, disabled retains history, one-tap erase");
    }
    @Override public void onStart(){
        Bundle out=new Bundle();
        try{
            String pkg=getTargetContext().getPackageName();
            if(!"studio.flow.music.preview01811".equals(pkg))throw new AssertionError("preview only");
            a=startActivitySync(new Intent().setClassName(pkg,"studio.flow.Main")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
            waitFor("ready",()->(lib=get(a,"lib"))!=null&&get(a,"canvas")!=null);
            screen=get(a,"recordings");
            if("smart".equals(phase)||"check".equals(phase)||"cleared".equals(phase)){
                if("smart".equals(phase))smart(out);
                else if("check".equals(phase))check(out);
                else{
                    original();
                    if(recorded()!=0||(boolean)ui(()->get(get(get(a,"media"),"journal"),"enabled")))
                        throw new AssertionError("cleared preferences");
                    out.putString("privacy","disabled and empty after restart, original favorite and playlist preserved");
                }
                out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);return;
            }
            entry("tab:2");entry("tools");open();
            if(!restart){
                query("不存在的合成曲目");count(0);shot("empty");
                press("back",()->find(((Dialog)get(screen,"dialog")).getWindow().getDecorView(),"返回"));
                waitFor("closed",()->get(screen,"dialog")==null);
                seed();open();
                if((int)get(screen,"changes")<1504)throw new AssertionError("initial insert");
                query("合成曲目1503");count(1);
                query("星海");count(2);shot("list");
                tab(1);count(1);
                press("duplicate",()->list().getChildAt(0));
                waitFor("detail",()->get(screen,"details")!=null);
                shot("sources");action("分开此来源");tab(2);count(1);original();
                if(recorded()!=0)throw new AssertionError("unexpected old data");
                privacy("开启记录");
                waitFor("opt in",()->(boolean)get(get(get(a,"media"),"journal"),"enabled"));
                SystemClock.sleep(500);
                out.putString("recordings","1504 new sources, empty search, Chinese, Live separate, split, playlist unchanged");
            }else{
                original();
                if((int)get(screen,"changes")!=0)throw new AssertionError("unchanged index rewritten");
                query("星海");count(3);tab(2);count(1);shot("restart");
                press("separated",()->list().getChildAt(0));
                action("恢复自动匹配");count(0);
                tab(0);count(2);tab(1);count(1);original();
                press("back",()->find(((Dialog)get(screen,"dialog")).getWindow().getDecorView(),"返回"));
                waitFor("closed",()->get(screen,"dialog")==null);
                ui(()->{
                    for(Object s:(List<?>)get(lib,"songs"))if("synthetic-1503".equals(get(s,"uid"))){
                        field(s,"name").set(s,"增量校验");
                        return true;
                    }
                    throw new AssertionError("missing fixture");
                });
                open();
                if((int)get(screen,"changes")!=1)throw new AssertionError("expected one token write");
                query("增量校验");count(1);
                virtual(out);
                out.putString("recordings","process restart, favorite and membership, restored duplicate, unchanged 0 writes, edited 1 write");
            }
            out.putString("probe","FLOW_PROBE_PASS");finish(Activity.RESULT_OK,out);
        }catch(Throwable e){out.putString("probe",android.util.Log.getStackTraceString(e));finish(Activity.RESULT_CANCELED,out);}
    }
}
