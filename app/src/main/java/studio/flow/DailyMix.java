package studio.flow;

import java.util.*;
import studio.flow.Library.Song;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** A dated, read-only sample of playlist membership. Never populates a playlist or calls a provider. */
final class DailyMix {
    private static final int LIMIT=15;
    final ArrayList<Integer> ids=new ArrayList<>();
    private final List<Integer> order=new ArrayList<>();
    private Map<Integer,String> sources=Collections.emptyMap();
    long day=Long.MIN_VALUE;
    int round;
    private boolean stale=true;
    String source(int id){return sources.getOrDefault(id,"");}
    String title="每日精选";
    private boolean smart;
    private int turn;
    void invalidate(){stale=true;smart=false;title="每日精选";}
    boolean choose(Studio u,SmartMix.Plan plan,long today){
        Map<Integer,String> selected=new LinkedHashMap<>();
        Set<String> files=new HashSet<>();
        for(Map.Entry<String,String> e:plan.reasons.entrySet()){
            int id=u.lib.findByUid(e.getKey());
            if(id<0||id>=u.lib.songs.size())continue;
            Song song=u.lib.songs.get(id);
            Library.FileRef f=ExportPlan.localFile(song);
            if(f!=null&&song.uid.equals(e.getKey())&&files.add(f.uri))selected.put(id,e.getValue());
        }
        if(selected.isEmpty())return false;
        day=today;turn=0;stale=false;smart=true;title=plan.name;
        sources=selected;order.clear();order.addAll(selected.keySet());
        window(0);
        return true;
    }

    private static final class Pool {
        final Library library;
        final List<List<Integer>> groups=Arrays.asList(new ArrayList<>(),new ArrayList<>(),new ArrayList<>());
        final Map<Integer,String> labels=new LinkedHashMap<>();
        final Set<String> files=new HashSet<>();
        private Map<Long,Integer> netease;
        private Map<String,Integer> qq;
        private Map<String,List<Integer>> titles;
        Pool(Library lib){library=lib;}
        private void index(){
            netease=new HashMap<>();qq=new HashMap<>();
            for(int i=0;i<library.songs.size();i++){
                Song s=library.songs.get(i);
                if(ExportPlan.localFile(s)==null)continue;
                if(s.neteaseId>0)netease.putIfAbsent(s.neteaseId,i);
                if(!s.qqMid.isEmpty())qq.putIfAbsent(s.qqMid,i);
            }
        }
        private int resolve(OnlineTrack t){
            if(netease==null)index();
            Integer a=netease.get(t.neteaseId),b=qq.get(t.qqMid);
            if(a!=null&&b!=null&&!a.equals(b))return -1;
            if(a!=null)return a;
            if(b!=null)return b;
            if(t.durationMs<=0||t.artist.trim().isEmpty()||t.title.trim().isEmpty())return -1;
            if(titles==null){
                titles=new HashMap<>();
                for(int i=0;i<library.songs.size();i++){
                    Song s=library.songs.get(i);
                    if(ExportPlan.localFile(s)!=null)
                        titles.computeIfAbsent(Library.norm(s.name),key->new ArrayList<>()).add(i);
                }
            }
            if(titles.isEmpty())return -1;
            int result=-1;
            for(int i:titles.getOrDefault(Library.norm(t.title),Collections.emptyList())){
                Song s=library.songs.get(i);
                if(s.time<=0||Math.abs(s.time-t.durationMs)>2000||ExportPlan.localFile(s)==null)continue;
                if(s.neteaseId>0&&t.neteaseId>0&&s.neteaseId!=t.neteaseId)continue;
                if(!s.qqMid.isEmpty()&&!t.qqMid.isEmpty()&&!s.qqMid.equals(t.qqMid))continue;
                if(!Library.norm(s.artist).equals(Library.norm(t.artist)))continue;
                if(result!=-1)return -1;
                result=i;
            }
            return result;
        }
        void add(int id,int group,String source){
            if(id<0||id>=library.songs.size())return;
            Song song=library.songs.get(id);
            Library.FileRef file=song.demo()&&group==0?song.fileAt(0):ExportPlan.localFile(song);
            if(file==null)return;
            String previous=labels.get(id);
            if(previous!=null){
                if(!previous.equals(source)&&!previous.endsWith(" 等"))labels.put(id,previous+" 等");
                return;
            }
            if(!files.add(file.uri))return;
            labels.put(id,source);groups.get(group).add(id);
        }
        void include(RemotePlaylist p){
            int group=p.platform==OnlineTrack.Platform.QQ?2:1;
            String label=(group==2?"QQ 音乐":"网易云")+" · "+p.name;
            for(OnlineTrack track:p.tracks)add(resolve(track),group,label);
        }
    }
    void update(Studio u,long today,boolean change){
        if(day!=today){day=today;round=0;invalidate();}
        if(smart){
            if(change){turn=turn==Integer.MAX_VALUE?0:turn+1;window(turn);}
            return;
        }
        if(!stale&&!change)return;
        if(change)round=round==Integer.MAX_VALUE?0:round+1;
        if(stale)rebuild(u,today);
        window(round);
    }
    private void window(int page){
        ids.clear();
        int size=order.size(),take=Math.min(size,LIMIT);
        if(size==0)return;
        int step=size>take?Math.min(take,size-take):Math.max(1,size/2);
        int start=(int)(((long)page*step)%size);
        for(int i=0;i<take;i++)ids.add(order.get((start+i)%size));
    }
    private void rebuild(Studio u,long today){
        stale=false;
        Pool pool=new Pool(u.lib);
        for(Library.Playlist p:u.lib.playlists){
            String label="本机 · "+p.name;
            for(int id:p.songIds)pool.add(id,0,label);
        }
        for(int group=1;group<=5;group++){
            if(u.groupCount(group)==0)continue;
            for(RemotePlaylist p:u.groupLists(group))pool.include(p);
        }
        for(int i=0;i<u.lib.songs.size();i++){
            Song song=u.lib.songs.get(i);
            if(song.liked&&!song.demo()&&!pool.labels.containsKey(i))pool.add(i,0,"我喜欢的音乐");
        }
        // Interleave platforms so that one very large collection doesn't crowd out small ones.
        Random rng=new Random(today);
        for(List<Integer> group:pool.groups)Collections.shuffle(group,rng);
        Collections.shuffle(pool.groups,rng);
        order.clear();sources=pool.labels;
        for(int row=0;order.size()<pool.labels.size();row++){
            for(List<Integer> group:pool.groups)if(row<group.size())order.add(group.get(row));
        }
    }
}
