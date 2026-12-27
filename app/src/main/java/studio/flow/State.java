package studio.flow;
import android.content.Context;
import org.json.*;
import java.util.*;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;

final class State {
    private static final String PREFS="library-v1";
    static void save(Context app,Library db){
        try{
            JSONObject doc=new JSONObject();
            doc.put("current",db.current).put("mode",db.mode).put("prefer",db.prefer);
            doc.put("deck",new JSONArray(db.deck)).put("history",new JSONArray(db.history)).put("queue",new JSONArray(db.queue));
            JSONArray songs=new JSONArray();
            for(Song s:db.songs){
                JSONObject o=new JSONObject().put("liked",s.liked);
                if(!s.demo()){
                    o.put("name",s.name).put("artist",s.artist).put("album",s.album).put("duration",s.time).put("origins",s.origins);
                    JSONArray files=new JSONArray();
                    for(FileRef f:s.files)files.put(new JSONArray().put(f.uri).put(f.codec).put(f.rate).put(f.bits).put(f.kbps));
                    o.put("files",files);
                }
                songs.put(o);
            }
            doc.put("songs",songs);app.getSharedPreferences(PREFS,0).edit().putString("snapshot",doc.toString()).apply();
        }catch(JSONException e){android.util.Log.w("Flow","Cannot save local changes");}
    }
    static void indices(Library lib,JSONArray input,List<Integer> dest)throws JSONException{
        dest.clear();
        for(int i=0;i<input.length();i++){
            int id=input.getInt(i);
            if(lib.songs.get(id).playable())dest.add(id);
        }
    }
    static Library load(Context app){
        Library db=new Library();
        try{
            String raw=app.getSharedPreferences(PREFS,0).getString("snapshot",null);if(raw==null)return db;
            JSONObject doc=new JSONObject(raw);
            JSONArray data=doc.getJSONArray("songs");
            for(int i=0;i<data.length();i++){
                JSONObject o=data.getJSONObject(i);
                if(i>=4){
                    Song s=new Song(o.getString("name"),o.getString("artist"),o.getString("album"),o.getInt("duration"),-1-i,o.getInt("origins"));
                    JSONArray arr=o.getJSONArray("files");
                    for(int j=0;j<arr.length();j++){
                        JSONArray f=arr.getJSONArray(j);
                        if(f.getString(0).startsWith("content://"))s.files.add(new FileRef(f.getString(0),f.getString(1),f.getInt(2),f.getInt(3),f.getInt(4)));
                    }
                    db.songs.add(s);
                }
                db.songs.get(i).liked=o.getBoolean("liked");
            }
            indices(db,doc.getJSONArray("deck"),db.deck);indices(db,doc.getJSONArray("history"),db.history);
            indices(db,doc.getJSONArray("queue"),db.queue);
            db.current=doc.getInt("current");db.mode=doc.getInt("mode");db.prefer=doc.getInt("prefer");
            if(db.deck.isEmpty()||!db.queue.contains(db.current)||db.mode<0||db.mode>2||db.prefer<1||db.prefer>3)throw new JSONException("Invalid state");
            return db;
        }catch(Exception e){android.util.Log.w("Flow","Cannot restore prior snapshot");return new Library();}
    }
}
