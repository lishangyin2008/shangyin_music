package studio.flow;

import java.util.*;
import java.util.function.IntSupplier;
import studio.flow.provider.OnlineTrack;

/** Compare the same methods and synthetic catalogue on both versions on the same machine. */
final class Bench {
    static volatile int sink;
    static void time(String name,int batch,IntSupplier query){
        long[] ns=new long[15];
        for(int i=-6;i<ns.length;i++){
            long start=System.nanoTime();
            for(int j=0;j<batch;j++)sink+=query.getAsInt();
            if(i>=0)ns[i]=(System.nanoTime()-start)/batch;
        }
        Arrays.sort(ns);
        System.out.printf(Locale.ROOT,"%s median %d ns, p90 %d ns%n",name,ns[7],ns[13]);
    }
    public static void main(String[] args){
        Library l=new Library();Studio u=new Studio(l);u.tab=1;
        int n=10000;
        for(int i=0;i<n;i++){
            Library.Song s=new Library.Song("测试曲目 "+i,"作者 "+i%53,"专辑 "+i%97,180000,-1,Library.NETEASE);
            s.neteaseId=i+1;l.songs.add(s);
        }
        OnlineTrack t=OnlineTrack.netease(n,"测试曲目 9999","作者 35","专辑 8",180000,"",false);
        u.query="曲目 9";
        if(u.browseItems().size()!=1111||l.addOnline(t)!=10003)throw new AssertionError();
        time("repeat-filter",4,()->u.browseItems().size());
        int[] counter={0};
        time("changed-filter",4,()->{u.query="曲目 "+(++counter[0]%10);return u.browseItems().size();});
        time("existing-id",1000,()->l.addOnline(t));
        System.out.println("result checksum "+sink);
    }
}
