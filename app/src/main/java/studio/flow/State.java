package studio.flow;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;
import studio.flow.Library.Playlist;

/** Backwards-compatible decoder for the legacy JSON backup and normalized SQLite rows. */
final class State {
    private static final String PREFS="library-v1";
    private static final String KEY_MAIN="snapshot";
    private static final String KEY_BACKUP="snapshot_backup";
    static volatile String lastLoadMessage="";

    // Pre-0.8 snapshots remain intact as a migration fallback.
    static JSONObject songJson(Song s)throws JSONException{
        JSONObject o=new JSONObject().put("liked",s.liked).put("uid",s.uid)
            .put("lyricUri",s.lyricUri).put("preferredSource",s.preferredSource);
        if(!s.demo()){
            o.put("year",s.year).put("genre",s.genre).put("isrc",s.isrc).put("name",s.name).put("artist",s.artist).put("album",s.album).put("duration",s.time)
                .put("origins",s.origins).put("neteaseId",s.neteaseId).put("qqMid",s.qqMid).put("coverUrl",s.coverUrl);
            JSONArray files=new JSONArray();
            for(FileRef f:s.files)files.put(new JSONArray().put(f.uri).put(f.codec).put(f.rate).put(f.bits).put(f.kbps));
            o.put("files",files);
        }
        return o;
    }
    static void indices(Library lib,JSONArray input,List<Integer> dest)throws JSONException{
        dest.clear(); HashSet<Integer> seen=new HashSet<>();
        for(int i=0;i<input.length();i++){
            int id=input.getInt(i);
            if(id>=0&&id<lib.songs.size()&&lib.songs.get(id).playable()&&seen.add(id))dest.add(id);
        }
    }

    private static Library parseSnapshot(String raw)throws Exception{return decode(new JSONObject(raw));}
    static Library decode(JSONObject doc)throws Exception{
        Library db=new Library();

        JSONArray data=doc.getJSONArray("songs");
        for(int i=0;i<data.length();i++){
            JSONObject o=data.getJSONObject(i);
            if(i>=4){
                Song s=new Song(o.optString("name",""),o.optString("artist",""),o.optString("album",""),
                    o.optInt("duration",0),-1-i,o.optInt("origins",0));
                String uid=o.optString("uid","");
                if(!uid.isEmpty())s.uid=uid;
                s.year=o.optString("year","");s.genre=o.optString("genre","");
                s.isrc=o.optString("isrc","");
                s.neteaseId=o.optLong("neteaseId",0);
                s.qqMid=o.optString("qqMid","");
                s.coverUrl=o.optString("coverUrl","");
                s.preferredSource=o.optInt("preferredSource",0);
                JSONArray arr=o.optJSONArray("files");
                if(arr!=null){
                    for(int j=0;j<arr.length();j++){
                        JSONArray f=arr.optJSONArray(j);
                        if(f!=null&&f.length()>=5&&f.getString(0).startsWith("content://"))
                            s.files.add(new FileRef(f.getString(0),f.getString(1),f.getInt(2),f.getInt(3),f.getInt(4)));
                    }
                }
                db.songs.add(s);
            }
            if(i<db.songs.size()){
                Song song=db.songs.get(i);song.liked=o.optBoolean("liked",false);
                song.preferredSource=o.optInt("preferredSource",0);
                String uri=o.optString("lyricUri","");
                if(uri.startsWith("content://"))song.lyricUri=uri;
            }
        }
        JSONArray pls=doc.optJSONArray("playlists");
        if(pls!=null){
            for(int i=0;i<pls.length();i++){
                JSONObject po=pls.optJSONObject(i);
                if(po==null)continue;
                Playlist p=new Playlist(po.optString("id",""),po.optString("name","新建歌单"),po.optLong("createdAt",0));
                HashSet<Integer> seen=new HashSet<>();JSONArray ids=po.optJSONArray("songIds");
                if(ids!=null){
                    for(int j=0;j<ids.length();j++){
                        int sid=ids.optInt(j,-1);
                        if(sid>=0&&sid<db.songs.size()&&seen.add(sid))p.songIds.add(sid);
                    }
                }
                db.playlists.add(p);
            }
        }
        indices(db,doc.getJSONArray("deck"),db.deck);
        indices(db,doc.getJSONArray("history"),db.history);
        indices(db,doc.getJSONArray("queue"),db.queue);
        if(db.deck.isEmpty())for(int i=0;i<4;i++)db.deck.add(i);
        if(db.queue.isEmpty())for(int i=0;i<db.songs.size();i++)if(db.songs.get(i).playable())db.queue.add(i);
        db.current=doc.optInt("current",0);
        if(db.current<0||db.current>=db.songs.size()||!db.queue.contains(db.current))db.current=db.queue.get(0);
        db.resumeMs=Math.max(0,doc.optInt("resumeMs",0));
        int mode=doc.optInt("mode",0),prefer=doc.optInt("prefer",1);
        db.mode=mode>=0&&mode<=2?mode:0;
        db.prefer=prefer>=1&&prefer<=3?prefer:1;
        db.localQueue=doc.optBoolean("localQueue",false);
        JSONArray trail=doc.optJSONArray("shuffle");
        if (db.mode == 2) {
            List<String> uids = new ArrayList<>();
            if (trail != null && trail.length() <= Math.max(512, db.songs.size()))
                for (int i=0; i<trail.length(); i++) uids.add(trail.optString(i,""));
            db.shuffle.restore(db,uids,doc.optInt("shuffleCursor",-1));
            int confirmed = db.shuffle.committedSlot(db.current);
            if (confirmed != db.current) {
                db.current = confirmed;
                db.resumeMs = 0;
            }
        }
        return db;
    }

    static Library load(Context app){
        lastLoadMessage="";
        SharedPreferences sp=app.getSharedPreferences(PREFS,0);
        String raw=sp.getString(KEY_MAIN,null);
        if(raw==null)return new Library();
        try{
            return parseSnapshot(raw);
        }catch(Exception e){
            android.util.Log.w("Flow","Primary snapshot invalid, trying backup",e);
            String backup=sp.getString(KEY_BACKUP,null);
            if(backup!=null){
                try{
                    Library restored=parseSnapshot(backup);
                    lastLoadMessage="主资料库异常，已从最近备份恢复";
                    return restored;
                }catch(Exception ex){
                    android.util.Log.w("Flow","Backup snapshot also invalid",ex);
                }
            }
            lastLoadMessage="资料库读取异常，已保留原记录并加载默认曲库";
            return new Library();
        }
    }

}
