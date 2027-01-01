package studio.flow;

import java.util.*;
import static studio.flow.RecordingIndex.*;

public final class SmartMixTest {
    public static void main(String[] args){
        long day=21010;
        Studio u=new Studio(new Library());
        Snapshot snapshot=new Snapshot();
        Map<String,SmartMix.Stats> history=new HashMap<>();
        for(int i=0;i<1800;i++){
            Library.Song s=new Library.Song(i==1?"声波 (Live)":i<3?"声波":"合成 "+i,"合成乐队","专辑",90000,-1,Library.LOCAL);
            s.uid="s"+i;
            s.files.add(new Library.FileRef("content://fixture/"+i,"audio/wav",44100,16,0));
            s.liked=i!=8;
            if(i==0||i==2)s.isrc="CNZ992600001";
            if(i!=3){s.genre="摇滚";s.year="1998";}
            if(i%3==0)s.neteaseId=100+i;else if(i%3==1)s.qqMid="mid"+i;
            u.lib.songs.add(s);snapshot.song(s,Collections.emptySet());
            SmartMix.Stats h=new SmartMix.Stats();
            if(i==0||i==2)h.add(day,day-29,31000,1,i==2?1:0);
            if(i==1||i==8)h.add(day,day-30,92000,2,0);
            if(i==3){h.add(day,day-365,20000,7,0);h.add(day,day+2,45000,3,0);}
            if(i==4){h.add(day,day-90,42000,1,0);h.add(day,day,10000,0,0);}
            history.put(s.uid,h);
        }
        RecordingIndex index=new RecordingIndex(snapshot,Collections.emptySet());
        SmartMix cold=new SmartMix(index,Collections.emptyMap(),day);
        assert cold.recent.reasons.isEmpty()&&cold.old.reasons.isEmpty();
        assert cold.genre.reasons.size()==1797&&!cold.era.reasons.containsKey("s3");
        assert cold.genre.reasons.containsKey("s1")&&!cold.genre.reasons.containsKey("s2");
        assert cold.blend.reasons.size()>1700;
        SmartMix ready=new SmartMix(index,history,day);
        assert ready.old.reasons.keySet().equals(Collections.singleton("s1"));
        assert ready.recent.reasons.size()==1&&ready.recent.reasons.get("s0").contains("含循环 1");
        assert ready.era.reasons.equals(cold.era.reasons);
        SmartMix fixed=new SmartMix(new RecordingIndex(snapshot,Collections.singleton("2:s2:1")),history,day);
        assert fixed.genre.reasons.size()==1798&&fixed.recent.reasons.isEmpty();
        DailyMix mix=u.shelf.mix;
        List<Integer> queue=new ArrayList<>(u.lib.queue);
        assert mix.choose(u,cold.era,day);
        List<Integer> first=new ArrayList<>(mix.ids);
        assert first.size()==15&&mix.source(first.get(0)).contains("1990 年代");
        mix.update(u,day,true);
        assert Collections.disjoint(first,mix.ids)&&queue.equals(u.lib.queue);
        assert mix.choose(u,ready.recent,day)&&mix.ids.size()==1;
        mix.invalidate();mix.update(u,day,false);
        assert mix.title.equals("每日精选")&&mix.ids.size()==15;
        System.out.println("PASS 1800 local tracks, cold start, 30/365 days, repeats, corrections, versions, missing tags, 3 origins");
    }
}
