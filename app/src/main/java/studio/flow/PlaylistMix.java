package studio.flow;

import java.util.*;
import studio.flow.Library.Playlist;
import studio.flow.Library.Song;
import studio.flow.match.TrackMatcher;
import studio.flow.provider.OnlineTrack;

/** Selections survive sheet changes, never an account change. No playback URLs. */
final class PlaylistMix {
    private final LinkedHashMap<String,OnlineTrack> picks=new LinkedHashMap<>();
    long revision;
    boolean selecting;
    int size(){return picks.size();}
    static final class AddSummary {
        final int added,alreadyPicked,skippedNoId;
        AddSummary(int added,int alreadyPicked,int skippedNoId){
            this.added=added;this.alreadyPicked=alreadyPicked;this.skippedNoId=skippedNoId;
        }
    }
    static String key(OnlineTrack t){
        if(t==null)return "";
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
    AddSummary addAll(List<OnlineTrack> list){
        if(list==null||list.isEmpty())return new AddSummary(0,0,0);
        int added=0,already=0,skipped=0;
        for(OnlineTrack t:list){
            String id=key(t);
            if(id.isEmpty()||t.title==null||t.title.trim().isEmpty()){skipped++;continue;}
            if(picks.containsKey(id)){already++;continue;}
            picks.put(id,t.copy());added++;
        }
        if(added>0)revision++;
        return new AddSummary(added,already,skipped);
    }
    void toggle(OnlineTrack t){if(picks.remove(key(t))!=null)revision++;else add(t);}
    void clear(){picks.clear();selecting=false;revision++;}
    Plan snapshot(Library lib,Playlist destination,String name){
        return new Plan(lib,destination,name,new ArrayList<>(picks.values()),revision);
    }
    static Plan snapshotTracks(Library lib,Playlist destination,String name,List<OnlineTrack> tracks){
        return new Plan(lib,destination,name,new ArrayList<>(tracks),0);
    }
    static ArrayList<OnlineTrack> fromSongs(Library lib,List<Integer> songIds){
        ArrayList<OnlineTrack> out=new ArrayList<>();
        if(lib==null||songIds==null)return out;
        for(int idx:songIds){
            if(idx<0||idx>=lib.songs.size())continue;
            Song s=lib.songs.get(idx);
            OnlineTrack t=new OnlineTrack();
            t.isrc=s.isrc;t.year=s.year;t.genre=s.genre;
            t.title=s.name;t.artist=s.artist;t.album=s.album;t.durationMs=s.time;
            t.neteaseId=s.neteaseId;t.qqMid=s.qqMid==null?"":s.qqMid;
            t.coverUrl=s.coverUrl==null?"":s.coverUrl;
            t.origins=s.origins&(Library.NETEASE|Library.QQ);
            out.add(t);
        }
        return out;
    }
    static String exportCsv(List<OnlineTrack> list){
        StringBuilder sb=new StringBuilder("\ufeff歌名,歌手,专辑,时长毫秒,网易云ID,QQ_MID,来源,会员标记\n");
        if(list!=null)for(OnlineTrack t:list){
            sb.append(csv(t.title)).append(',')
              .append(csv(t.artist)).append(',')
              .append(csv(t.album)).append(',')
              .append(t.durationMs).append(',')
              .append(t.neteaseId>0?t.neteaseId:"").append(',')
              .append(csv(t.qqMid)).append(',')
              .append(csv(t.sourceLabel())).append(',')
              .append(t.vipOnly?"是":"否").append('\n');
        }
        return sb.toString();
    }
    private static String csv(String s){
        String v=s==null?"":s;
        if(v.indexOf(',')>=0||v.indexOf('"')>=0||v.indexOf('\n')>=0||v.indexOf('\r')>=0){
            return "\""+v.replace("\"","\"\"")+"\"";
        }
        return v;
    }

    // Run the same identity rules against a detached metadata copy on a worker.
    static final class Plan {
        final Library scratch=new Library();
        final ArrayList<OnlineTrack> input;
        final ArrayList<Integer> original=new ArrayList<>(),added=new ArrayList<>();
        final ArrayList<OnlineTrack> orderedUnique=new ArrayList<>();
        final ArrayList<String> lines=new ArrayList<>();
        final String targetId,name;
        final long libraryRevision,selectionRevision;
        final int base;
        int duplicates,restricted,invalid,crossMerged,likelyCount,missingNeteaseId;
        boolean ready;
        Plan(Library lib,Playlist target,String name,ArrayList<OnlineTrack> input,long revision){
            this.input=input;selectionRevision=revision;libraryRevision=lib.revision;
            targetId=target==null?null:target.id;this.name=target==null?name:target.name;
            if(target!=null)original.addAll(target.songIds);
            base=lib.songs.size();
            for(int i=4;i<base;i++){
                Song s=lib.songs.get(i);
                Song copy=new Song(s.name,s.artist,s.album,s.time,s.art,s.origins);
                copy.uid=s.uid;copy.isrc=s.isrc;copy.genre=s.genre;copy.year=s.year;
                copy.neteaseId=s.neteaseId;copy.qqMid=s.qqMid==null?"":s.qqMid;
                copy.coverUrl=s.coverUrl==null?"":s.coverUrl;
                scratch.songs.add(copy);
            }
        }
        void prepare(){
            if(ready)return;
            HashSet<Integer> seen=new HashSet<>(original);
            HashMap<Integer,Integer> originSeen=new HashMap<>();
            for(OnlineTrack t:input){
                if(Thread.currentThread().isInterrupted())return;
                if(key(t).isEmpty()||t.title==null||t.title.trim().isEmpty()){invalid++;continue;}
                boolean hasNe=t.neteaseId>0,hasQq=t.qqMid!=null&&!t.qqMid.trim().isEmpty();
                // O(1) 同核心标题桶检测疑似同曲（保留未误合并，如时长微差或版本信息不全）
                boolean likely=false;
                TrackMatcher.Candidate cand=t.asCandidate();
                for(int ci:scratch.candidatesByTitle(t.title)){
                    Song other=scratch.songs.get(ci);
                    if((hasNe&&other.neteaseId==t.neteaseId)||(hasQq&&t.qqMid.equals(other.qqMid)))continue;
                    TrackMatcher.Result res=TrackMatcher.match(other.asCandidate(),cand);
                    if(res.level==TrackMatcher.Level.LIKELY){likely=true;break;}
                }
                int id=scratch.addOnline(t);
                int prevOrigin=originSeen.getOrDefault(id,0);
                int curBit=hasNe&&hasQq?(Library.NETEASE|Library.QQ):hasNe?Library.NETEASE:Library.QQ;
                if(prevOrigin!=0&&(prevOrigin|curBit)==(Library.NETEASE|Library.QQ)&&prevOrigin!=(Library.NETEASE|Library.QQ)){
                    crossMerged++;
                }
                originSeen.put(id,prevOrigin|curBit);
                boolean fresh=seen.add(id);
                if(fresh){
                    added.add(id);
                    orderedUnique.add(t.copy());
                    if(t.neteaseId<=0)missingNeteaseId++;
                    if(likely)likelyCount++;
                }else duplicates++;
                if(t.vipOnly)restricted++;
                String tag=fresh?added.size()+". ":"重复 · ";
                String note=t.sourceLabel()+(t.vipOnly?" · 会员标记":"")+(fresh&&likely?" · 疑似同曲已保留":"");
                lines.add(tag+t.title+" · "+t.artist+"\n"+note);
            }
            ready=true;
        }
        String summaryLine(){
            StringBuilder sb=new StringBuilder();
            sb.append("新增 ").append(added.size()).append(" · 重复 ").append(duplicates);
            if(crossMerged>0)sb.append(" · 双源合并 ").append(crossMerged);
            if(likelyCount>0)sb.append(" · 疑似同曲 ").append(likelyCount);
            if(invalid>0)sb.append(" · 跳过 ").append(invalid);
            if(restricted>0)sb.append(" · 会员 ").append(restricted);
            return sb.toString();
        }
        List<Long> neteaseIds(){
            LinkedHashSet<Long> ids=new LinkedHashSet<>();
            for(int idx:added){
                Song s=scratch.songs.get(idx);
                if(s.neteaseId>0)ids.add(s.neteaseId);
            }
            return new ArrayList<>(ids);
        }
        String exportCsv(){
            return PlaylistMix.exportCsv(orderedUnique);
        }
        Playlist apply(Library lib,PlaylistMix mix){
            if(!ready||added.isEmpty()||lib.revision!=libraryRevision||lib.songs.size()!=base||(mix!=null&&mix.revision!=selectionRevision))return null;
            Playlist dst=targetId==null?null:lib.findPlaylist(targetId);
            if(targetId!=null&&(dst==null||!dst.songIds.equals(original)||!dst.name.equals(name)))return null;
            if(dst==null)dst=lib.createPlaylist(name);
            lib.applyPlannedSongs(scratch,base);
            dst.songIds.addAll(added);
            if(mix!=null)mix.clear();
            ready=false;
            return dst;
        }
    }
}
