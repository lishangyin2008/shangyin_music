package studio.flow;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import android.util.Log;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Append-stable song slots. One transaction publishes metadata and its referenced rows together. */
final class CatalogDb extends SQLiteOpenHelper {
    private static final ExecutorService writer=Executors.newSingleThreadExecutor();
    private static CatalogDb instance;
    static synchronized CatalogDb get(Context app){
        if(instance==null)instance=new CatalogDb(app.getApplicationContext());
        return instance;
    }
    private CatalogDb(Context c){super(c,"collection.db",null,1);setWriteAheadLoggingEnabled(true);}
    public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE tracks(slot INTEGER PRIMARY KEY, data TEXT NOT NULL)");
        db.execSQL("CREATE TABLE sections(k TEXT PRIMARY KEY, data TEXT NOT NULL)");
    }
    public void onUpgrade(SQLiteDatabase d,int a,int b){throw new IllegalStateException("unknown collection version");}
    private final AtomicBoolean retryAll=new AtomicBoolean();
    private boolean readOnly;
    boolean isReadOnly(){return readOnly;}
    private long savedQueue=-1, savedShuffle=-1;
    private Library read()throws Exception{
        SQLiteDatabase db=getReadableDatabase();
        JSONObject doc=new JSONObject();
        try(Cursor c=db.rawQuery("SELECT k,data FROM sections",null)){
            while(c.moveToNext()){
                String k=c.getString(0);
                if(k.equals("session"))doc=new JSONObject(c.getString(1));
            }
        }
        if(!doc.has("count"))return null;
        try(Cursor c=db.rawQuery("SELECT k,data FROM sections WHERE k!='session'",null)){
            while(c.moveToNext())doc.put(c.getString(0),new JSONArray(c.getString(1)));
        }
        JSONArray songs=new JSONArray();
        try(Cursor c=db.rawQuery("SELECT slot,data FROM tracks ORDER BY slot",null)){
            while(c.moveToNext()){
                if(c.getInt(0)!=songs.length())throw new JSONException("non-contiguous track IDs");
                songs.put(new JSONObject(c.getString(1)));
            }
        }
        if(songs.length()!=doc.getInt("count")||songs.length()<4)throw new JSONException("incomplete catalogue");
        return State.decode(doc.put("songs",songs));
    }
    Library open(Context app){
        try{
            Library l=writer.submit(this::read).get();
            if(l!=null){savedQueue=l.queueVersion;return l;}
            Library migrated=State.load(app);
            retryAll.set(true);save(migrated,true);
            return migrated;
        }catch(Exception e){
            readOnly=true;Library fallback=State.load(app);
            State.lastLoadMessage="资料库读取失败，已保留原库。当前为只读模式";
            Log.e("Flow","collection unavailable",e);
            return fallback;
        }
    }
    void save(Library l,boolean structure){save(l,structure,null);}
    void save(Library l,boolean structure,Runnable committed){
        if(readOnly)return;
        boolean all=retryAll.getAndSet(false);
        try{
            Map<Integer,String> rows=new LinkedHashMap<>();
            if(all)for(int i=0;i<l.songs.size();i++)l.dirty.add(i);
            for(int id:l.dirty)rows.put(id,State.songJson(l.songs.get(id)).toString());
            Map<String,String> parts=new LinkedHashMap<>();
            parts.put("session",new JSONObject().put("current",l.current).put("resumeMs",l.resumeMs)
                .put("count",l.songs.size()).put("mode",l.mode).put("prefer",l.prefer)
                .put("localQueue",l.localQueue)
                .put("shuffleCursor",l.shuffle.position()).toString());
            // Store the permutation atomically with its cursor, but avoid serializing it on each heartbeat.
            if (all || savedShuffle != l.shuffle.revision)
                parts.put("shuffle",new JSONArray(l.shuffle.snapshot()).toString());
            parts.put("history",new JSONArray(l.history).toString());
            if(savedQueue!=l.queueVersion||all)parts.put("queue",new JSONArray(l.queue).toString());
            if(structure||all){
                parts.put("deck",new JSONArray(l.deck).toString());
                JSONArray lists=new JSONArray();
                for(Library.Playlist p:l.playlists)lists.put(new JSONObject().put("id",p.id)
                    .put("name",p.name).put("createdAt",p.createdAt).put("songIds",new JSONArray(p.songIds)));
                parts.put("playlists",lists.toString());
            }
            l.dirty.clear();savedQueue=l.queueVersion;savedShuffle=l.shuffle.revision;
            writer.execute(()->{
                try{
                    SQLiteDatabase d=getWritableDatabase();
                    d.beginTransaction();
                    try{
                        for(Map.Entry<Integer,String> e:rows.entrySet())
                            d.execSQL("INSERT OR REPLACE INTO tracks VALUES(?,?)",new Object[]{e.getKey(),e.getValue()});
                        for(Map.Entry<String,String> e:parts.entrySet())
                            d.execSQL("INSERT OR REPLACE INTO sections VALUES(?,?)",new Object[]{e.getKey(),e.getValue()});
                        d.setTransactionSuccessful();
                    }finally{d.endTransaction();}
                    if(committed!=null)committed.run();
                }catch(Exception e){retryAll.set(true);Log.e("Flow","Will retry collection write",e);}
            });
        }catch(Exception e){retryAll.set(true);Log.e("Flow","Invalid collection state",e);}
    }
}
