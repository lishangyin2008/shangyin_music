package studio.flow;

import java.util.*;
import studio.flow.Library.*;
import studio.flow.provider.MusicProvider;

/** One pass over admissible sources. A failed candidate never re-enters this plan. */
final class QualityPlan {
    static final String[] NAMES={"原档","HD","无损","Hi-Res"};
    static int tier(FileRef f){return f==null?0:"Hi-Res".equals(f.tier())?3:"无损".equals(f.tier())?2:"HD".equals(f.tier())?1:0;}
    static int tier(MusicProvider.StreamSource s){
        String fmt=s.ext.toLowerCase(Locale.ROOT);
        if(fmt.equals("flac")||fmt.equals("alac")||fmt.equals("wav"))return "hires".equalsIgnoreCase(s.level)?3:2;
        return s.br>=256000?1:0;
    }
    static int rank(int actual,int want){
        return actual>0&&actual<=want?want-actual:actual==0?7:3+actual-want;
    }
    static int policy(int global,int song){
        if(global==3)return 3;
        if(song==Library.LOCAL)return 0;
        if(song==Library.NETEASE)return 1;
        if(song==Library.QQ)return 2;
        return global;
    }
    static final class Choice {
        final int index,provider,quality;
        Choice(int i,int p,int q){index=i;provider=p;quality=q;}
    }
    static List<Choice> options(Library lib, Song song,int global){
        int policy=policy(global,song.preferredSource);
        ArrayList<Choice> choices=new ArrayList<>();
        for(int i:lib.candidates(song))choices.add(new Choice(i,0,tier(song.files.get(i))));
        if(policy==3||lib.localQueue)return choices;
        ArrayList<Choice> online=new ArrayList<>();
        for(int tier=lib.prefer;tier>=1;tier--){
            if(policy==2&&song.qqMid!=null&&!song.qqMid.isEmpty())online.add(new Choice(-1,2,tier));
            if(song.neteaseId>0)online.add(new Choice(-1,1,tier));
            if(policy!=2&&song.qqMid!=null&&!song.qqMid.isEmpty())online.add(new Choice(-1,2,tier));
        }
        if(policy>0)choices.addAll(0,online);else choices.addAll(online);
        if(song.preferredSource!=Library.LOCAL)
            choices.sort((a,b)->Integer.compare(rank(a.quality,lib.prefer),rank(b.quality,lib.prefer)));
        boolean qq=false;
        for(Iterator<Choice> it=choices.iterator();it.hasNext();){
            Choice c=it.next();
            if(c.provider==2){if(qq)it.remove();qq=true;}
        }
        return choices;
    }

    // Speculate only on an equally ranked platform. Never race down a quality ladder.
    static Choice peer(Choice first,Iterable<Choice> remaining){
        if(first.provider==0)return null;
        for(Choice c:remaining){
            if(c.provider==0||c.quality!=first.quality)return null;
            if(c.provider!=first.provider)return c;
        }
        return null;
    }
    static boolean mayWarm(boolean online,int mode,int queueSize,boolean enabled,int remainingMs){
        return online&&enabled&&mode==0&&queueSize>1&&remainingMs>0&&remainingMs<=18000;
    }
    static boolean complete(int actual,int expected){
        if(actual<=0)return false;
        if(expected<=0)return true;
        if(expected>=55000&&actual<=46000)return false;
        return actual>=expected-Math.max(6000,expected/20);
    }
}
