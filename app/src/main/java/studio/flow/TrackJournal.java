package studio.flow;

import android.content.*;
import android.database.Cursor;
import android.database.sqlite.*;
import android.os.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Device only. One serial writer across service recreation. UI/decoder never waits for SQLite. */
final class TrackJournal {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private static final class Store extends SQLiteOpenHelper {
        Store(Context c){super(c.getApplicationContext(),"track-days.db",null,1);}
        public void onCreate(SQLiteDatabase db){
            db.execSQL("CREATE TABLE listens(k TEXT,d INTEGER,ms INTEGER,p INTEGER,e INTEGER,s INTEGER,r INTEGER,PRIMARY KEY(k,d))");
            db.execSQL("CREATE INDEX by_day ON listens(d)");
        }
        public void onUpgrade(SQLiteDatabase db,int before,int after){throw new IllegalStateException();}
    }
    private static String key(String uid){
        try{
            byte[] data=MessageDigest.getInstance("SHA-256").digest(uid.getBytes(StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(data,android.util.Base64.NO_WRAP);
        }catch(java.security.NoSuchAlgorithmException e){throw new AssertionError(e);}
    }
    private static final class Row {
        final String uid;
        final long day;
        long ms,plays,ends,skips,repeats;
        Row(String uid,long day){this.uid=uid;this.day=day;}
    }
    private final ArrayList<Row> pending=new ArrayList<>();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable write=this::flush;
    private final Store store;
    private final SharedPreferences prefs;
    final ListenMeter meter=new ListenMeter(this::add);
    boolean enabled;
    private boolean clearing;
    private int generation;
    volatile boolean failed;
    TrackJournal(Context c){
        prefs=c.getSharedPreferences("track-privacy",0);
        store=new Store(c);
        enabled=prefs.getBoolean("enabled",false);
        if(prefs.getBoolean("clearing",false))clear(ok->{});
    }
    void enable(boolean value){
        if(clearing)return;
        enabled=value;
        meter.reset();generation++;
        prefs.edit().putBoolean("enabled",value).apply();
        flush();
    }
    void clear(Consumer<Boolean> done){
        if(clearing){done.accept(false);return;}
        clearing=true;generation++;meter.reset();
        main.removeCallbacks(write);pending.clear();
        prefs.edit().putBoolean("clearing",true).apply();
        IO.execute(()->{
            boolean success=false;
            try{
                SQLiteDatabase db=store.getWritableDatabase();
                db.delete("listens",null,null);
                prefs.edit().remove("clearing").commit();
                success=true;
            }catch(RuntimeException ignored){}
            final boolean ok=success;
            main.post(()->{
                clearing=false;failed=!ok;meter.reset();
                if(!ok)enable(false);
                done.accept(ok);
            });
        });
    }
    boolean active(){return enabled&&!clearing&&!prefs.getBoolean("clearing",false);}
    private void add(String uid,long ms,int p,int e,int s,int r){
        if(!active())return;
        long day=LocalDate.now().toEpochDay();
        Row row=pending.isEmpty()?null:pending.get(pending.size()-1);
        if(row==null||!row.uid.equals(uid)||row.day!=day){
            if(pending.isEmpty())main.postDelayed(write,20000);
            pending.add(row=new Row(uid,day));
        }
        row.ms+=ms;row.plays+=p;row.ends+=e;row.skips+=s;row.repeats+=r;
        if(pending.size()>=32)flush();
    }
    void flush(){
        if(pending.isEmpty())return;
        main.removeCallbacks(write);
        List<Row> batch=new ArrayList<>(pending);pending.clear();
        IO.execute(()->{
            try{
                SQLiteDatabase db=store.getWritableDatabase();
                db.beginTransaction();
                try{
                    db.delete("listens","d<?",new String[]{Long.toString(LocalDate.now().toEpochDay()-364)});
                    for(Row row:batch){
                        String k=key(row.uid);
                        db.execSQL("INSERT OR IGNORE INTO listens VALUES(?,?,0,0,0,0,0)",new Object[]{k,row.day});
                        db.execSQL("UPDATE listens SET ms=ms+?,p=p+?,e=e+?,s=s+?,r=r+? WHERE k=? AND d=?",
                            new Object[]{row.ms,row.plays,row.ends,row.skips,row.repeats,k,row.day});
                    }
                    db.setTransactionSuccessful();
                }finally{db.endTransaction();}
            }catch(RuntimeException ignored){failed=true;}
        });
    }
    void close(){flush();IO.execute(store::close);}
}
