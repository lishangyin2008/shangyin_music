package studio.flow;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import studio.flow.Library.Song;
import studio.flow.PlaybackResolver.Key;
import studio.flow.QualityPlan.Choice;
import studio.flow.provider.MusicProvider.StreamSource;

/** Synthetic identities only. No API calls, media, or credentials. */
public final class ResolverTest {
    static int assertions;
    private static void check(boolean condition,String message){
        assertions++;
        if(!condition)throw new AssertionError(message);
    }
    private static Song song(int id){
        Song s=new Song("track "+id,"","",150_000,0,Library.NETEASE);
        s.neteaseId=id;
        return s;
    }
    public static void main(String[] args)throws Exception{
        PlaybackResolver router=new PlaybackResolver();
        Library lib=new Library();
        Song a=song(1),b=song(2),c=song(3);
        lib.prefer=2;
        Choice desired=new Choice(-1,1,2),peer=new Choice(-1,2,2),lower=new Choice(-1,1,1);
        StreamSource hd=new StreamSource("","exhigh","mp3",320_000,false);
        StreamSource lossless=new StreamSource("","lossless","flac",0,false);
        check(!PlaybackResolver.ready(desired,hd,false),"downgrade cannot win by speed");
        check(PlaybackResolver.ready(desired,lossless,false),"requested tier wins");
        check(PlaybackResolver.ready(desired,hd,true),"last source remains usable");
        check(PlaybackResolver.preferPeer(hd,lossless),"prefer better actual tier");
        check(!PlaybackResolver.preferPeer(lossless,lossless),"stable tie");
        check(!PlaybackResolver.canPrepare(desired,hd,Arrays.asList(desired,peer,lower)),"never preempt a better tier");
        check(PlaybackResolver.canPrepare(desired,lossless,Arrays.asList(desired,peer,lower)),"prepare requested tier");
        check(!PlaybackResolver.canPrepare(desired,lossless,Arrays.asList(peer,desired)),"obey changed order");
        check(PlaybackResolver.qqSource("file.m4a?fake=.flac",320).br==0,"do not invent bitrate units");
        check(QualityPlan.tier(PlaybackResolver.qqSource("file.m4a?fake=.flac",0))==0,"ignore query");
        check(QualityPlan.tier(PlaybackResolver.qqSource("file.FLAC?key",0))==2,"lossless format");
        check(!PlaybackResolver.eligible(800,150000)&&PlaybackResolver.eligible(1800,150000),"skip burst suppression");
        check(PlaybackResolver.eligible(500,12000)&&!PlaybackResolver.eligible(5800,0),"short track and completion");
        int delay=router.hedgeMs(1,0);
        check(delay>0&&delay<300&&router.hedgeMs(1,1)>delay,"respect explicit preference");
        router.observe(1,4000,false);
        check(router.hedgeMs(1,0)<delay,"faster after failure");
        router.observe(1,4000,false);
        check(router.hedgeMs(1,1)==0,"parallel after repeated stalls");
        router.observe(1,40,true);
        check(router.hedgeMs(1,1)>0&&router.hedgeMs(2,0)==delay,"separate endpoint history");

        Key x=new Key(lib,a,desired,0,1),y=new Key(lib,b,desired,0,1),z=new Key(lib,c,desired,0,1);
        router.remember(x,0,lossless);router.remember(y,600,hd);
        check(router.get(x,1_000,false)==lossless&&router.get(y,1_000,false)==hd,"two links, no decoder needed");
        check(!router.shouldResolve(x,89_000,80_000)&&router.shouldResolve(x,89_000,22_000),"only refresh near end");
        check(router.get(x,60_000,false)==null&&router.get(y,60_000,false)==hd,"individual expiry");
        router.remember(x,61000,lossless);router.retain(y,z);
        check(router.get(x,61_001,false)==null,"rotating queue");
        router.remember(z,62000,hd);
        check(router.get(z,62_001,true)==hd&&router.get(z,62_002,true)==null,"manual skip consumes once");
        check(!x.valid(lib,a,3,1)&&!x.valid(lib,a,0,2),"offline or account change");
        check(!x.same(new Key(lib,a,peer,0,1)),"provider change");
        a.preferredSource=Library.QQ;check(!x.valid(lib,a,0,1),"track preference");a.preferredSource=0;
        a.qqMid="added";check(!x.valid(lib,a,0,1),"new identity");a.qqMid="";
        lib.prefer=1;check(!x.valid(lib,a,0,1),"quality change");lib.prefer=2;
        lib.queueVersion++;check(!x.same(new Key(lib,a,desired,0,1)),"queue change");
        NetworkGate.Scope capped=new NetworkGate.Scope(4100);
        check(capped.io(()->NetworkGate.timeout(9000))==4100&&NetworkGate.timeout(9000)==9000,"per-scope timeouts");
        NetworkGate.offline(true);
        try{capped.io(()->1);throw new AssertionError("offline started");}catch(IOException expected){}
        NetworkGate.offline(false);
        check(!x.valid(lib,a,0,1),"reconnection invalidates old links");
        try{capped.io(()->1);throw new AssertionError("obsolete task resumed");}catch(IOException expected){}
        rapidCancel();
        System.out.println("ResolverTest passed "+assertions+" checks including 200 rapid cancellations");
    }

    private static void rapidCancel()throws Exception{
        ThreadPoolExecutor active=PlaybackResolver.workers("resolver-test",1);
        ThreadPoolExecutor passive=PlaybackResolver.workers("probe-test",1);
        CountDownLatch block=new CountDownLatch(1),warm=new CountDownLatch(1);
        AtomicInteger seen=new AtomicInteger();
        try{
            passive.submit(()->{warm.await();return null;});
            active.submit(()->{block.await();return null;});
            for(int i=0;i<200;i++){
                Future<?> f=active.submit(()->seen.incrementAndGet());
                PlaybackResolver.stop(active,f);
            }
            Future<Integer> last=active.submit(()->seen.addAndGet(1000));
            check(active.getQueue().size()==1,"no cancelled backlog");
            block.countDown();
            check(last.get(3,TimeUnit.SECONDS)==1000,"only final task ran independently of prefetch");
        }finally{
            block.countDown();warm.countDown();active.shutdownNow();passive.shutdownNow();
        }
    }
}
