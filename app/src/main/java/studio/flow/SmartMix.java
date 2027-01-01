package studio.flow;

import java.util.*;
import static studio.flow.RecordingIndex.*;

/** Read-only, deterministic views over the same corrected recordings as the library. */
final class SmartMix {
    static final class Stats {
        int plays,loops;
        long last=-1;
        void add(long today,long day,long ms,int count,int repeats){
            if(ms<=0||day>today||day<=today-365)return;
            last=Math.max(last,day);
            if(day>today-30){plays+=count;loops+=repeats;}
        }
    }
    static final class Plan {
        final String name,empty;
        final LinkedHashMap<String,String> reasons=new LinkedHashMap<>();
        Plan(String name,String empty){this.name=name;this.empty=empty;}
        void add(Item item,String reason){reasons.putIfAbsent(item.uid,reason+" · "+item.source);}
    }
    private static final class Item {
        String uid="",source="本地",genre,decade;
        boolean saved;
        final Stats stats=new Stats();
        Item(Group group,Map<String,Stats> history){
            Set<String> found=new HashSet<>();
            for(Source s:group.members){
                if(s.conflict)continue;
                if(uid.isEmpty()&&!s.localUid.isEmpty())uid=s.localUid;
                if(s.liked||!s.lists.isEmpty())saved=true;
                if(s.kind!=Library.LOCAL&&source.equals("本地"))source=s.label();
                if(!found.add(s.owner))continue;
                Stats part=history.get(s.owner);
                if(part==null)continue;
                stats.last=Math.max(stats.last,part.last);
                stats.plays+=part.plays;stats.loops+=part.loops;
            }
            genre=group.field(3);
            String year=group.field(2);
            decade=year.isEmpty()?"":year.substring(0,3)+"0 年代";
        }
    }
    final Plan recent=new Plan("最近常听","近 30 天内至少有效收听两次的本地曲目会出现在这里");
    final Plan old=new Plan("久别的收藏","需要有收听记录、最近至少 30 天没听过的本地收藏");
    final Plan genre=new Plan("同曲风收藏","至少需要两首标有相同曲风的本地收藏");
    final Plan era=new Plan("同年代收藏","至少需要两首有明确同年代年份的本地收藏");
    final Plan blend=new Plan("跨平台混听","需要不同来源的收藏，且各有对应的本地音频");
    final List<Plan> plans=Arrays.asList(recent,old,genre,era,blend);

    SmartMix(RecordingIndex index,Map<String,Stats> history,long today){
        List<Item> frequent=new ArrayList<>(),away=new ArrayList<>();
        Map<String,List<Item>> genres=new LinkedHashMap<>(),eras=new LinkedHashMap<>(),origins=new LinkedHashMap<>();
        Set<String> seen=new HashSet<>();
        for(Group group:index.groups){
            Item item=new Item(group,history);
            if(item.uid.isEmpty()||!seen.add(item.uid))continue;
            if(item.stats.plays>=2)frequent.add(item);
            if(!item.saved)continue;
            if(item.stats.last>=0&&item.stats.last<=today-30)away.add(item);
            collect(genres,item.genre,item);collect(eras,item.decade,item);collect(origins,item.source,item);
        }
        frequent.sort(Comparator.<Item>comparingInt(i->i.stats.plays).reversed()
            .thenComparingLong(i->-i.stats.last));
        for(Item i:frequent)recent.add(i,"近30天 "+i.stats.plays+" 次"+(i.stats.loops>0?"，含循环 "+i.stats.loops+" 次":""));
        away.sort(Comparator.comparingLong(i->i.stats.last));
        for(Item i:away)old.add(i,(today-i.stats.last)+" 天没听");
        Random random=new Random(today);
        similar(genre,genres,random,true);
        similar(era,eras,random,false);
        if(origins.size()>1){
            List<List<Item>> streams=new ArrayList<>(origins.values());
            for(List<Item> stream:streams)Collections.shuffle(stream,random);
            // Keep two or more origins even in later pages of a very uneven library.
            for(int row=0;;row++){
                int available=0;
                for(List<Item> stream:streams)if(stream.size()>row)available++;
                if(available<2)break;
                for(List<Item> stream:streams)if(stream.size()>row)blend.add(stream.get(row),"跨来源收藏");
            }
        }
    }
    private static void collect(Map<String,List<Item>> map,String tag,Item item){
        if(!tag.isEmpty())map.computeIfAbsent(Library.norm(tag),k->new ArrayList<>()).add(item);
    }
    private static void similar(Plan target,Map<String,List<Item>> tags,Random random,boolean genre){
        List<List<Item>> buckets=new ArrayList<>();
        for(List<Item> items:tags.values())if(items.size()>1)buckets.add(items);
        Collections.shuffle(buckets,random);
        for(List<Item> items:buckets){
            Collections.shuffle(items,random);
            for(Item i:items)target.add(i,(genre?i.genre:i.decade)+" · 同类收藏");
        }
    }
}
