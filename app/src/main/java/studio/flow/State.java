package studio.flow;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.*;
import java.util.*;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;
import studio.flow.Library.Playlist;

/**
 * 资料库快照持久化：
 * - 写入前保留上一份通过校验的 snapshot_backup，防止单次异常清空用户数据；
 * - 持久化自建歌单（playlists）与在线平台关联 ID（neteaseId / qqMid / coverUrl）；
 * - 100% 兼容读取历史 library-v1 / 0.2.x 快照。
 */
final class State {
    private static final String PREFS="library-v1";
    private static final String KEY_MAIN="snapshot";
    private static final String KEY_BACKUP="snapshot_backup";
    private static final String KEY_DOWNLOADED="downloaded_track_ids";
    static volatile String lastLoadMessage="";

    static void save(Context app,Library db){
        try{
            JSONObject doc=new JSONObject();
            doc.put("version",4);
            doc.put("current",db.current).put("mode",db.mode).put("prefer",db.prefer);
            doc.put("deck",new JSONArray(db.deck)).put("history",new JSONArray(db.history)).put("queue",new JSONArray(db.queue));
            JSONArray songs=new JSONArray();
            for(Song s:db.songs){
                JSONObject o=new JSONObject().put("liked",s.liked);
                if(s.uid!=null&&!s.uid.isEmpty())o.put("uid",s.uid);
                if(!s.demo()){
                    o.put("name",s.name).put("artist",s.artist).put("album",s.album).put("duration",s.time).put("origins",s.origins);
                    if(s.neteaseId>0)o.put("neteaseId",s.neteaseId);
                    if(s.qqMid!=null&&!s.qqMid.isEmpty())o.put("qqMid",s.qqMid);
                    if(s.coverUrl!=null&&!s.coverUrl.isEmpty())o.put("coverUrl",s.coverUrl);
                    if(s.preferredSource!=0)o.put("preferredSource",s.preferredSource);
                    JSONArray files=new JSONArray();
                    for(FileRef f:s.files)files.put(new JSONArray().put(f.uri).put(f.codec).put(f.rate).put(f.bits).put(f.kbps));
                    o.put("files",files);
                }
                songs.put(o);
            }
            doc.put("songs",songs);
            JSONArray pls=new JSONArray();
            for(Playlist p:db.playlists){
                pls.put(new JSONObject()
                    .put("id",p.id)
                    .put("name",p.name)
                    .put("createdAt",p.createdAt)
                    .put("songIds",new JSONArray(p.songIds)));
            }
            doc.put("playlists",pls);
            SharedPreferences sp=app.getSharedPreferences(PREFS,0);
            String previous=sp.getString(KEY_MAIN,null);
            SharedPreferences.Editor ed=sp.edit();
            if(previous!=null&&!previous.isEmpty()&&validJson(previous))ed.putString(KEY_BACKUP,previous);
            ed.putString(KEY_MAIN,doc.toString()).apply();
        }catch(JSONException e){android.util.Log.w("Flow","Cannot save local changes",e);}
    }

    private static boolean validJson(String raw){
        try{new JSONObject(raw);return true;}catch(Exception e){return false;}
    }

    static void indices(Library lib,JSONArray input,List<Integer> dest)throws JSONException{
        dest.clear();
        for(int i=0;i<input.length();i++){
            int id=input.getInt(i);
            if(id>=0&&id<lib.songs.size()&&lib.songs.get(id).playable()&&!dest.contains(id))dest.add(id);
        }
    }

    private static Library parseSnapshot(String raw)throws Exception{
        Library db=new Library();
        JSONObject doc=new JSONObject(raw);
        JSONArray data=doc.getJSONArray("songs");
        for(int i=0;i<data.length();i++){
            JSONObject o=data.getJSONObject(i);
            if(i>=4){
                Song s=new Song(o.optString("name",""),o.optString("artist",""),o.optString("album",""),
                    o.optInt("duration",0),-1-i,o.optInt("origins",0));
                String uid=o.optString("uid","");
                if(!uid.isEmpty())s.uid=uid;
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
            if(i<db.songs.size())db.songs.get(i).liked=o.optBoolean("liked",false);
        }
        JSONArray pls=doc.optJSONArray("playlists");
        if(pls!=null){
            for(int i=0;i<pls.length();i++){
                JSONObject po=pls.optJSONObject(i);
                if(po==null)continue;
                Playlist p=new Playlist(po.optString("id",""),po.optString("name","新建歌单"),po.optLong("createdAt",0));
                JSONArray ids=po.optJSONArray("songIds");
                if(ids!=null){
                    for(int j=0;j<ids.length();j++){
                        int sid=ids.optInt(j,-1);
                        if(sid>=0&&sid<db.songs.size()&&!p.songIds.contains(sid))p.songIds.add(sid);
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
        int mode=doc.optInt("mode",0),prefer=doc.optInt("prefer",1);
        db.mode=mode>=0&&mode<=2?mode:0;
        db.prefer=prefer>=1&&prefer<=3?prefer:1;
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

    static Set<String> loadDownloadedIds(Context app){
        Set<String> stored=app.getSharedPreferences(PREFS,0).getStringSet(KEY_DOWNLOADED,null);
        return stored==null?new HashSet<String>():new HashSet<String>(stored);
    }

    static void recordDownloadedId(Context app,String key){
        if(key==null||key.isEmpty())return;
        SharedPreferences sp=app.getSharedPreferences(PREFS,0);
        Set<String> next=loadDownloadedIds(app);
        if(next.add(key)){
            if(next.size()>10000){
                Iterator<String> it=next.iterator();
                if(it.hasNext()){it.next();it.remove();}
            }
            sp.edit().putStringSet(KEY_DOWNLOADED,next).apply();
        }
    }
}
