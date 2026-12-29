package studio.flow;

import java.util.*;
import java.util.concurrent.*;
import studio.flow.Library.Song;
import studio.flow.QualityPlan.Choice;
import studio.flow.provider.MusicProvider.StreamSource;

/** Main-looper policy. Links are never serialized or shared with the offline cache. */
final class PlaybackResolver {
    static final int TTL = 60_000;
    private static final int TAIL = 24_000;
    private final int[] latency = new int[3];
    private final int[] failures = new int[3];
    private final ArrayDeque<Hint> hints = new ArrayDeque<>(2);

    // A running native call may ignore interruption. Keep its executor separate from a
    // newly selected song, and physically unlink cancelled tasks from each queue.
    static ThreadPoolExecutor workers(String name,int threads) {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(threads,threads,30,TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), r -> new Thread(r,name));
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }
    static void stop(ThreadPoolExecutor pool,Future<?> task) {
        if(task==null)return;
        task.cancel(true);
        if(task instanceof Runnable)pool.remove((Runnable)task);
    }

    // Use a shorter head start if recent requests for this provider have stalled.
    int hedgeMs(int provider,int policy) {
        if(failures[provider]>=2)return 0;
        int usual=latency[provider];
        int delay=usual==0?150:Math.min(240,Math.max(40,260-usual/3));
        if(policy!=0)delay+=300;
        return failures[provider]==1?delay/2:delay;
    }
    void observe(int provider,long elapsed,boolean success) {
        if(!success){failures[provider]=Math.min(2,failures[provider]+1);return;}
        failures[provider]=0;
        int ms=(int)Math.max(1,Math.min(6000,elapsed));
        latency[provider]=latency[provider]==0?ms:(3*latency[provider]+ms)/4;
    }

    /** Immutable lookup identity includes the actual account/network epochs, never cookies. */
    static final class Key {
        final Song song;
        final long account,queue,network,ne;
        final String qq;
        final int order,preference,desired,provider,tier;
        Key(Library lib,Song song,Choice c,int order,long account) {
            this.song=song;this.order=order;this.account=account;
            queue=lib.queueVersion;network=NetworkGate.revision();
            preference=song.preferredSource;desired=lib.prefer;
            ne=song.neteaseId;qq=song.qqMid;provider=c.provider;tier=c.quality;
        }
        boolean valid(Library lib,Song target,int source,long auth) {
            return order!=3 && order==source && account==auth && song==target &&
                preference==target.preferredSource && desired==lib.prefer &&
                network==NetworkGate.revision() && ne==target.neteaseId && Objects.equals(qq,target.qqMid);
        }
        boolean same(Key other) {
            return other!=null && song==other.song && account==other.account && order==other.order &&
                network==other.network && queue==other.queue && ne==other.ne && Objects.equals(qq,other.qq) &&
                desired==other.desired && preference==other.preference && provider==other.provider && tier==other.tier;
        }
    }
    static boolean eligible(int position,int remaining) {
        // A rapid series of taps must not issue two background requests per selection.
        return remaining>0&&(position>=1500||remaining<=TAIL);
    }
    static StreamSource qqSource(String url,int bitsPerSecond) {
        int query=url.indexOf('?');
        String path=(query<0?url:url.substring(0,query)).toLowerCase(Locale.ROOT);
        String ext=path.substring(path.lastIndexOf('.')+1);
        switch(ext){
            case "m4a":case "mp3":case "flac":case "alac":case "wav":case "aac":case "ogg":break;
            default:ext="";
        }
        int br=bitsPerSecond>=8000&&bitsPerSecond<=50_000_000?bitsPerSecond:0;
        return new StreamSource(url,"",ext,br,false);
    }

    static boolean ready(Choice request,StreamSource reply,boolean exhausted) {
        return exhausted||reply!=null&&QualityPlan.tier(reply)>=request.quality;
    }
    static boolean preferPeer(StreamSource first,StreamSource second) {
        return second!=null&&(first==null||QualityPlan.tier(second)>QualityPlan.tier(first));
    }
    static boolean canPrepare(Choice c,StreamSource src,List<Choice> options) {
        if(src==null||options.isEmpty())return false;
        Choice first=options.get(0);
        if(first.provider!=c.provider||first.quality!=c.quality)return false;
        int actual=QualityPlan.tier(src);
        for(int i=1;i<options.size();i++)if(options.get(i).quality>actual)return false;
        return true;
    }

    private static final class Hint {
        final Key key;
        final long created;
        StreamSource source;
        Hint(Key k,long now,StreamSource src){key=k;created=now;source=src;}
    }
    void retain(Key one,Key two) {
        hints.removeIf(h -> !h.key.same(one)&&!h.key.same(two));
    }
    void remember(Key key,long now,StreamSource source) {
        hints.removeIf(h -> h.key.same(key));
        if(hints.size()==2)hints.removeFirst();
        hints.addLast(new Hint(key,now,source));
    }
    private Hint find(Key key) {
        for(Hint hint:hints)if(hint.key.same(key))return hint;
        return null;
    }
    boolean shouldResolve(Key key,long now,int remaining) {
        Hint hint=find(key);
        if(hint==null)return true;
        // Resolve once for an early skip, then refresh only near the transition.
        // Keep a negative marker to avoid polling a denied track every heartbeat.
        boolean refresh=remaining<=TAIL&&now-hint.created>=TTL-TAIL;
        return refresh;
    }
    void expire(long now) {
        for(Hint hint:hints)if(now-hint.created>=TTL)hint.source=null;
    }
    StreamSource get(Key key,long now,boolean consume) {
        expire(now);
        Hint hint=find(key);
        if(hint==null)return null;
        if(consume)hints.remove(hint);
        return hint.source;
    }
}
