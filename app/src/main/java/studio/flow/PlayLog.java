package studio.flow;
import android.content.*;
import android.os.SystemClock;
import java.time.*;
import java.util.*;

final class PlayLog {
    final Listening data=new Listening();
    private final SharedPreferences sp;
    private final Context app;
    private long last=-1;
    private int position;
    PlayLog(Context context){
        app=context.getApplicationContext();
        sp=context.getSharedPreferences("listening-days",0);
        for(Map.Entry<String,?> e:sp.getAll().entrySet())try{data.days.put(Long.parseLong(e.getKey()),(Long)e.getValue());}catch(Exception ignored){}
    }
    void start(int pos){position=pos;last=SystemClock.elapsedRealtime();}
    void sample(int pos,boolean stop){
        long now=SystemClock.elapsedRealtime(),elapsed=now-last;
        if(last>=0&&pos>position&&elapsed>0){
            long wall=System.currentTimeMillis(),ms=Math.min(elapsed,(long)pos-position);
            ZoneId zone=ZoneId.systemDefault();
            data.add(wall,ms,zone);
            long first=Instant.ofEpochMilli(wall-ms).atZone(zone).toLocalDate().toEpochDay();
            long end=Instant.ofEpochMilli(wall).atZone(zone).toLocalDate().toEpochDay();
            SharedPreferences.Editor edit=sp.edit();
            for(long d=first;d<=end;d++)edit.putLong(Long.toString(d),data.days.getOrDefault(d,0L));
            edit.apply();
            MusicCalendarWidget.totalsChanged(app,stop);
        }
        if(last>=0)last=stop?-1:now;
        position=pos;
    }
}
