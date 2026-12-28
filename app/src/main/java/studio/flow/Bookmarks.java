package studio.flow;

import java.util.ArrayList;
import studio.flow.provider.RemotePlaylist;

/** Device-local references, independent of remote subscription state. */
final class Bookmarks {
    final ArrayList<RemotePlaylist> items=new ArrayList<>();
    RemotePlaylist find(RemotePlaylist p){
        if(p==null||p.id<=0)return null;
        for(RemotePlaylist b:items)if(b.platform==p.platform&&b.id==p.id)return b;
        return null;
    }
    boolean toggle(RemotePlaylist p){
        RemotePlaylist old=find(p);
        if(old!=null){items.remove(old);return false;}
        if(p==null||p.id<=0)return false;
        RemotePlaylist b=new RemotePlaylist(p.platform,p.id,p.name,p.creator,p.coverUrl,p.trackCount,false);
        b.syncedAt=p.syncedAt;
        items.add(0,b);
        return true;
    }
    boolean update(RemotePlaylist p){
        RemotePlaylist b=find(p);
        if(b==null)return false;
        b.name=p.name;b.trackCount=p.trackCount;b.syncedAt=p.syncedAt;
        if(!p.coverUrl.isEmpty())b.coverUrl=p.coverUrl;
        return true;
    }
    void clearDetails(){for(RemotePlaylist b:items)b.tracks.clear();}
}
