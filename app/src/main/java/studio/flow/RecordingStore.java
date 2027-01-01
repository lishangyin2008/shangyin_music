package studio.flow;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.*;
import java.util.*;
import static studio.flow.RecordingIndex.*;

/** Device-only derived keys. The catalogue, not this cache, owns titles and memberships. */
final class RecordingStore extends SQLiteOpenHelper {
    int changed;
    RecordingStore(Context c){super(c.getApplicationContext(),"recordings.db",null,1);}
    @Override public void onCreate(SQLiteDatabase db){
        db.execSQL("CREATE TABLE tokens(id TEXT PRIMARY KEY, raw TEXT NOT NULL, bucket TEXT NOT NULL, search TEXT NOT NULL)");
        db.execSQL("CREATE TABLE isolated(id TEXT PRIMARY KEY)");
    }
    @Override public void onUpgrade(SQLiteDatabase db,int from,int to){throw new IllegalStateException("unknown recording schema");}

    // Never cache transient account playlists or their names. Only current source
    // identities can produce results. Removing a row also drops its search keys.
    RecordingIndex load(Snapshot snapshot,String toggle){
        SQLiteDatabase db=getWritableDatabase();
        db.beginTransaction();
        try{
            HashSet<String> separate=new HashSet<>(),cached=new HashSet<>();
            try(Cursor c=db.rawQuery("SELECT id FROM isolated",null)){
                while(c.moveToNext())separate.add(c.getString(0));
            }
            if(toggle!=null&&snapshot.rows.containsKey(toggle)){
                if(separate.remove(toggle))db.delete("isolated","id=?",new String[]{toggle});
                else{
                    db.execSQL("INSERT INTO isolated VALUES(?)",new Object[]{toggle});
                    separate.add(toggle);
                }
            }
            try(Cursor c=db.rawQuery("SELECT id,raw,bucket,search FROM tokens",null)){
                while(c.moveToNext()){
                    String key=c.getString(0);
                    Source s=snapshot.rows.get(key);
                    if(s==null||!s.saved){cached.add(key);continue;}
                    if(!raw(s).equals(c.getString(1)))continue;
                    s.bucket=c.getString(2);s.search=c.getString(3);
                }
            }
            for(String id:cached)db.delete("tokens","id=?",new String[]{id});
            changed=cached.size();
            try(SQLiteStatement write=db.compileStatement("INSERT OR REPLACE INTO tokens VALUES(?,?,?,?)")){
                for(Source s:snapshot.rows.values()){
                    if(!s.saved||s.bucket!=null)continue;
                    s.normalize();
                    write.bindString(1,s.id);write.bindString(2,raw(s));
                    write.bindString(3,s.bucket);write.bindString(4,s.search);
                    write.executeInsert();changed++;
                }
            }
            RecordingIndex result=new RecordingIndex(snapshot,separate);
            db.setTransactionSuccessful();
            return result;
        }finally{db.endTransaction();}
    }
    private static String raw(Source s){
        return s.ms+":"+s.title.length()+":"+s.title+s.artist.length()+":"+s.artist+s.album.length()+":"+s.album+s.isrc;
    }
}
