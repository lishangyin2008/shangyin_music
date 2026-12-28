package studio.flow;

import android.content.SharedPreferences;
import org.json.*;
import studio.flow.provider.*;

final class BookmarkStore {
    private static final String KEY="playlistBookmarks1";
    static void load(SharedPreferences sp,Bookmarks dest){
        try{
            JSONArray array=new JSONArray(sp.getString(KEY,"[]"));
            for(int i=array.length()-1;i>=0;i--){
                JSONObject obj=array.optJSONObject(i);
                if(obj==null)continue;
                try{
                    RemotePlaylist b=new RemotePlaylist(OnlineTrack.Platform.valueOf(obj.getString("platform")),
                        obj.getLong("id"),obj.getString("name"),obj.optString("creator"),obj.optString("cover"),obj.optInt("count"),false);
                    b.syncedAt=obj.optLong("sync");
                    if(dest.find(b)==null)dest.toggle(b);
                }catch(IllegalArgumentException|JSONException ignored){}
            }
        }catch(JSONException ignored){}
    }
    static void save(SharedPreferences sp,Bookmarks src){
        JSONArray array=new JSONArray();
        for(RemotePlaylist b:src.items){
            JSONObject obj=new JSONObject();
            try{
                obj.put("platform",b.platform.name()).put("id",b.id).put("name",b.name).put("creator",b.creator)
                   .put("cover",b.coverUrl).put("count",b.trackCount).put("sync",b.syncedAt);
            }catch(JSONException e){throw new IllegalStateException(e);}
            array.put(obj);
        }
        sp.edit().putString(KEY,array.toString()).apply();
    }
}
