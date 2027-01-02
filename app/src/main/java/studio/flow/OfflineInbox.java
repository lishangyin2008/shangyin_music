package studio.flow;

import android.content.*;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.util.*;
import org.json.*;
import studio.flow.Library.*;

/** Replayable receipts until the catalogue transaction commits. */
final class OfflineInbox {
    static SharedPreferences receipts(Context c){return c.getSharedPreferences("offline-inbox",0);}
    static void save(Context c,Uri doc,Uri tree,Netease.Track t,String ext,JSONObject lists)throws Exception{
        JSONObject o=new JSONObject().put("track",t.id).put("name",t.name).put("artist",t.artist)
            .put("album",t.album).put("ms",t.durationMs).put("ext",ext).put("lists",lists);
        if(!receipts(c).edit().putString(doc.toString(),o.toString()).putString("folder",tree.toString()).commit())
            throw new java.io.IOException("离线索引保存失败");
    }
    static void drain(Main h){
        SharedPreferences sp=receipts(h);
        Set<String> keys=new HashSet<>();
        for(Map.Entry<String,?> entry:sp.getAll().entrySet()){
            String uri=entry.getKey();if(uri.equals("folder"))continue;
            try{
                JSONObject o=new JSONObject((String)entry.getValue());
                Song s=new Song(o.getString("name"),o.getString("artist"),o.optString("album"),o.optInt("ms"),-1,Library.LOCAL|Library.NETEASE);
                s.neteaseId=o.getLong("track");
                s.files.add(new FileRef(uri,MediaKind.mime(o.getString("ext")),0,0,0));
                int index=h.lib.attachOffline(s);
                JSONObject lists=o.getJSONObject("lists");
                for(Iterator<String> it=lists.keys();it.hasNext();){
                    String id=it.next();h.lib.includeOffline(index,id,lists.getString(id));
                }
                keys.add(uri);
            }catch(Exception e){h.notice("离线记录读取失败，请在下载目录检查文件");}
        }
        if(!keys.isEmpty())CatalogDb.get(h).save(h.lib,true,()->{
            SharedPreferences.Editor edit=sp.edit();
            for(String key:keys)edit.remove(key);
            edit.apply();
        });
    }
    static void open(Main h,Uri tree){
        try{
            Uri root=DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree));
            h.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(root,DocumentsContract.Document.MIME_TYPE_DIR)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        }catch(Exception e){h.notice("无法打开目录，请检查文件管理器与目录权限");}
    }
}
