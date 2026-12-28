package studio.flow;

import java.util.*;
import studio.flow.Library.Playlist;
import studio.flow.Library.Song;
import studio.flow.provider.OnlineTrack;

/** Selections survive sheet changes, never an account change. No playback URLs. */
final class PlaylistMix {
    private final LinkedHashMap<String,OnlineTrack> picks=new LinkedHashMap<>();
    long revision;
    boolean selecting;
    int size(){return picks.size();}
    static String key(OnlineTrack t){
        if(t.neteaseId>0)return "n:"+t.neteaseId;
        if(t.qqMid!=null&&!t.qqMid.trim().isEmpty())return "q:"+t.qqMid;
        return "";
    }
    boolean contains(OnlineTrack t){return picks.containsKey(key(t));}
    boolean add(OnlineTrack t){
        String id=key(t);
        if(id.isEmpty()||picks.containsKey(id))return false;
        picks.put(id,t.copy());revision++;return true;
    }
    void toggle(OnlineTrack t){if(picks.remove(key(t))!=null)revision++;else add(t);}
    void clear(){picks.clear();selecting=false;revision++;}
    Plan snapshot(Library lib,Playlist destination,String name){
        return new Plan(lib,destination,name,new ArrayList<>(picks.values()),revision);
    }

    // Run the same identity rules against a detached metadata copy on a worker.
    static final class Plan {
        final Library scratch=new Library();
        final ArrayList<OnlineTrack> input;
        final ArrayList<Integer> original=new ArrayList<>(),added=new ArrayList<>();
        final ArrayList<String> lines=new ArrayList<>();
        final String targetId,name;
        final long libraryRevision,selectionRevision;
        final int base;
        int duplicates,restricted,invalid;
        boolean ready;
        Plan(Library lib,Playlist target,String name,ArrayList<OnlineTrack> input,long revision){
            this.input=input;selectionRevision=revision;libraryRevision=lib.revision;
            targetId=target==null?null:target.id;this.name=target==null?name:target.name;
            if(target!=null)original.addAll(target.songIds);
            base=lib.songs.size();
            for(int i=4;i<base;i++){
                Song s=lib.songs.get(i);
                Song copy=new Song(s.name,s.artist,s.album,s.time,s.art,s.origins);
                copy.neteaseId=s.neteaseId;copy.qqMid=s.qqMid;copy.coverUrl=s.coverUrl;
                scratch.songs.add(copy);
            }
        }
        void prepare(){
            if(ready)return;
            HashSet<Integer> seen=new HashSet<>(original);
            for(OnlineTrack t:input){
                if(Thread.currentThread().isInterrupted())return;
                if(key(t).isEmpty()||t.title.trim().isEmpty()){invalid++;continue;}
                int id=scratch.addOnline(t);
                boolean fresh=seen.add(id);
                if(fresh)added.add(id);else duplicates++;
                if(t.vipOnly)restricted++;
                lines.add((fresh?added.size()+". ":"重复 · ")+t.title+" · "+t.artist+"\n"+t.sourceLabel()+(t.vipOnly?" · 会员标记":""));
            }
            ready=true;
        }
        Playlist apply(Library lib,PlaylistMix mix){
            if(!ready||added.isEmpty()||lib.revision!=libraryRevision||lib.songs.size()!=base||mix.revision!=selectionRevision)return null;
            Playlist dst=targetId==null?null:lib.findPlaylist(targetId);
            if(targetId!=null&&(dst==null||!dst.songIds.equals(original)||!dst.name.equals(name)))return null;
            if(dst==null)dst=lib.createPlaylist(name);
            lib.applyPlannedSongs(scratch,base);
            dst.songIds.addAll(added);
            mix.clear();ready=false;
            return dst;
        }
    }
}
