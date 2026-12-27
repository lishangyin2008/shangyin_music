package studio.flow;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import studio.flow.provider.RemotePlaylist;
import static studio.flow.FlowTest.check;

/** No account data or network is needed. Ordering is tested with barriers, not timing limits. */
final class FastPathTest {
    static void run() throws Exception {
        pages();cancellation();drawer();
    }
    static void pages()throws Exception{
        CountDownLatch firstWindow=new CountDownLatch(3);
        List<Integer> sent=new ArrayList<>();
        AtomicInteger completed=new AtomicInteger(),busy=new AtomicInteger(),maximum=new AtomicInteger();
        Thread owner=Thread.currentThread();
        PageWindow.run(64,2181,120,3,(start,end)->{
            int n=busy.incrementAndGet();
            maximum.accumulateAndGet(n,Math::max);
            firstWindow.countDown();
            try{
                if(!firstWindow.await(8,TimeUnit.SECONDS))throw new IOException("window failed to overlap");
            }catch(InterruptedException e){throw new IOException(e);}
            finally{busy.decrementAndGet();}
            return new int[]{start,end};
        },(range,last)->{
            check(Thread.currentThread()==owner,"single publisher");
            check(range[0]==sent.size()+64,"ordered batch");
            for(int i=range[0];i<range[1];i++)sent.add(i);
            if(last)completed.incrementAndGet();
        });
        check(maximum.get()==3,"three simultaneous page reads");
        check(completed.get()==1&&sent.size()==2117&&sent.get(2116)==2180,"partial tail emitted once");
        ArrayList<Integer> order=new ArrayList<>();
        CountDownLatch secondReady=new CountDownLatch(1);
        PageWindow.run(0,6,2,2,(start,end)->{
            if(start==2)secondReady.countDown();
            if(start==0)try{
                if(!secondReady.await(8,TimeUnit.SECONDS))throw new IOException("blocked");
            }catch(InterruptedException e){throw new IOException(e);}
            return start;
        },(start,end)->order.add(start));
        check(order.equals(Arrays.asList(0,2,4)),"completion order cannot shuffle songs");
        order.clear();
        try{
            PageWindow.run(0,500,100,3,(start,end)->{
                if(start==100)throw new IOException("test gap");
                return start;
            },(start,end)->order.add(start));
            check(false,"page failure must propagate");
        }catch(IOException expected){check(order.equals(Collections.singletonList(0)),"never jump over missing page");}
        PageWindow.run(4,4,120,3,(a,b)->a,(a,last)->check(false,"no duplicate empty page"));
        order.clear();
        PageWindow.run(0,9,4,1,(a,b)->b,(b,last)->order.add(b));
        check(order.equals(Arrays.asList(4,8,9)),"sequential download path");
    }
    static final class Fake extends HttpURLConnection {
        final CountDownLatch stopped=new CountDownLatch(1);
        Fake(String url)throws Exception{super(new URL(url));}
        public void connect(){throw new AssertionError("no real network");}
        public boolean usingProxy(){return false;}
        public void disconnect(){stopped.countDown();}
    }
    static void register(Fake f){
        try{NetworkGate.register(f);}catch(IOException e){throw new AssertionError(e);}
    }
    static boolean blocked(){
        try{NetworkGate.check();return false;}catch(IOException expected){return true;}
    }
    static void cancellation()throws Exception{
        Fake old=new Fake("https://example.invalid/one"),live=new Fake("https://example.invalid/two");
        NetworkGate.Scope request=new NetworkGate.Scope();
        request.wrap(()->register(old)).run();
        NetworkGate.scoped(()->register(live)).run();
        request.cancel();
        check(old.stopped.await(5,TimeUnit.SECONDS)&&live.stopped.getCount()==1,"cancel obsolete request only");
        request.wrap(()->check(blocked(),"cancelled request stays blocked")).run();
        Runnable stale=NetworkGate.scoped(()->check(blocked(),"reconnect must not restart stale work"));
        NetworkGate.offline(true);
        try{check(blocked()&&live.stopped.await(5,TimeUnit.SECONDS),"offline closes remaining network");}
        finally{NetworkGate.offline(false);}
        stale.run();check(!blocked(),"fresh work may resume");
        for(String u:new String[]{"http://example.invalid/","https://name@example.invalid/"}){
            try{NetworkGate.register(new Fake(u));check(false,"invalid redirect must fail");}
            catch(IOException expected){check(true,"unsafe URL refused");}
        }
        NetworkGate.Scope parent=new NetworkGate.Scope();
        parent.wrap(()->{
            try{
                PageWindow.run(0,9,3,3,(a,b)->a,(a,last)->{check(a==0,"stop at cancellation");parent.cancel();});
                check(false,"cancelled window should stop");
            }catch(IOException expected){check(blocked(),"page group cancelled");}
        }).run();
    }
    static void drawer(){
        Library lib=new Library();Studio u=new Studio(lib);
        Preview b=new Preview(new java.awt.image.BufferedImage(460,1050,1).createGraphics());
        try{
            u.sleeves.add(0);
            for(int[] s:new int[][]{{350,650},{360,800},{384,854},{412,892},{448,998}}){
                int w=s[0],h=s[1];
                u.tab=2;u.sheet="records";u.sheetScroll=0;u.draw(b,w,h,24,48);
                check(u.hits.stream().anyMatch(v->v.key.equals("sleeve:0")),"closed record can be opened");
                u.collection.openSleeve(u,0);
                for(int i=0;i<120;i++)u.collection.stepDrawer(.016f,false);
                check(u.collection.tracks.equals(Arrays.asList(0,1,2,3)),"same album songs");
                u.draw(b,w,h,24,48);
                Studio.Hit play=u.hits.stream().filter(v->v.key.equals("album:0")).findFirst().get();
                check(play.w>=44&&u.at(play.x+play.w/2,play.y+play.h/2).equals("album:0"),"album play hit target");
                u.sheetScroll=u.sheetMax;u.draw(b,w,h,24,48);
                check(u.hits.stream().anyMatch(v->v.key.equals("albumSong:3")),"last song accessible");
                u.collection.openSleeve(u,0);u.collection.stepDrawer(.016f,true);
                check(u.collection.tracks.isEmpty(),"reduced motion collapses immediately");
                u.sheet="extPlaylist";u.activeExtPlaylist=new RemotePlaylist();u.extRetry=true;
                u.draw(b,w,h,24,48);
                check(u.hits.stream().anyMatch(v->v.key.equals("retryTracks")),"retry incomplete list");
            }
            u.sheet="";u.player=true;u.lyricsOpen=true;u.lyricMix=1;u.lyricsSheet=Lyrics.EMPTY;
            lib.now().neteaseId=55;u.draw(b,412,892,24,48);
            check(u.hits.stream().anyMatch(v->v.key.equals("retryLyrics")),"lyrics retry available");
            u.globalSourceOrder=3;u.draw(b,412,892,24,48);
            check(u.hits.stream().noneMatch(v->v.key.equals("retryLyrics")),"no online retry in offline mode");
        }finally{b.g.dispose();}
    }
}
