package studio.flow;

import java.util.*;
import studio.flow.Library.Song;
import studio.flow.provider.OnlineTrack;

/** Search owns ephemeral results. Opening it never adds tracks to the library. */
final class SearchPage {
    static final int HISTORY_LIMIT=6;
    static void remember(List<String> history,String input){
        String term=input.trim(),key=Library.norm(term);
        if(key.isEmpty())return;
        history.removeIf(previous->Library.norm(previous).equals(key));
        history.add(0,term);
        while(history.size()>HISTORY_LIMIT)history.remove(history.size()-1);
    }

    // browseItems replaces the list on every library revision, term or source change.
    // Only suppress exact provider IDs already visible in this result, never similar titles.
    private List<Integer> indexed;
    private final Set<Long> netease=new HashSet<>();
    private final Set<String> qq=new HashSet<>();

    ArrayList<OnlineTrack> online(Studio u){
        ArrayList<OnlineTrack> result=new ArrayList<>();
        if(u.tab!=Navigation.SEARCH||u.query.trim().isEmpty()||u.source==Library.LOCAL
            ||u.globalSourceOrder==3||u.onlineResults.isEmpty())return result;
        List<Integer> rows=u.browseItems();
        if(rows!=indexed){
            indexed=rows;
            netease.clear();qq.clear();
            for(int id:rows){
                Song song=u.lib.songs.get(id);
                if(song.neteaseId>0)netease.add(song.neteaseId);
                if(song.qqMid!=null&&!song.qqMid.isEmpty())qq.add(song.qqMid);
            }
        }
        for(OnlineTrack track:u.onlineResults){
            if(u.source!=0&&(track.origins&u.source)==0)continue;
            if(netease.contains(track.neteaseId)||qq.contains(track.qqMid))continue;
            result.add(track);
        }
        return result;
    }
}
