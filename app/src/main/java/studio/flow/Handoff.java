package studio.flow;

import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.net.Uri;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import studio.flow.Library.*;
import studio.flow.provider.*;
import studio.flow.auth.AuthManager;

/** Single owner of the standby decoder. Only the main looper may adopt it. */
final class Handoff {
    private static final String STREAM_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private final Playback host;
    private final ThreadPoolExecutor resolver=PlaybackResolver.workers("flow-source",2);
    private final ThreadPoolExecutor endpoints=PlaybackResolver.workers("flow-resolve",2);
    private final ThreadPoolExecutor passive=PlaybackResolver.workers("flow-lookahead",1);
    private final ThreadPoolExecutor buffering=PlaybackResolver.workers("flow-prebuffer",1);
    private final PlaybackResolver routing=new PlaybackResolver();
    private final Ahead ahead=new Ahead();
    private Future<?> work,alternate;
    private NetworkGate.Scope request,playingWindow;
    private final ExecutorService disposal=Executors.newSingleThreadExecutor();
    private final NextStream nextStream;
    private Runnable delayedPeer;
    private void dispose(MediaPlayer p){
        if(p==null)return;
        Runnable release=()->{try{p.release();}catch(RuntimeException ignored){}};
        try{disposal.execute(release);}catch(RejectedExecutionException stopped){release.run();}
    }
    void releaseActive(MediaPlayer player){
        if(playingWindow!=null){playingWindow.cancel();playingWindow=null;}
        if(player!=null)try{if(player.isPlaying())player.pause();}catch(RuntimeException ignored){}
        dispose(player);
    }
    private void stopRequests(){
        if(delayedPeer!=null){host.main.removeCallbacks(delayedPeer);delayedPeer=null;}
        if(request!=null){request.cancel();request=null;}
        if(work!=null){
            PlaybackResolver.stop(endpoints,work);
            if(work instanceof Runnable)resolver.remove((Runnable)work);
            work=null;
        }
        if(alternate!=null){PlaybackResolver.stop(endpoints,alternate);alternate=null;}
    }
    private AtomicBoolean activeCancel = new AtomicBoolean(false);
    private MediaPlayer standby;
    private volatile long generation;
    private int nextId = -1;
    private long nextQueue;
    private Runnable timeout;
    private boolean hot;
    private Song song;
    private ArrayDeque<QualityPlan.Choice> plan;
    private int desired;
    private boolean preloading;
    private long deadline;
    volatile String lastError = "";
    private final Map<Integer, MusicProvider.StreamSource> resolved = new HashMap<>();
    private PlaybackResolver.Key access;
    private long resolvedAt;

    private boolean sameAccess(){return access!=null&&current(access,song);}

    Handoff(Playback p) { host = p;nextStream=new NextStream(); }
    void close() { cancel(); resolver.shutdownNow();endpoints.shutdownNow();passive.shutdownNow();buffering.shutdownNow();disposal.shutdown(); }

    void cancel() {
        generation++;
        activeCancel.set(true);
        if (timeout != null) { host.main.removeCallbacks(timeout); timeout = null; }
        stopRequests();nextStream.clear();ahead.cancel();
        if (nextId != -1 && host.player != null) {
            try { host.player.setNextMediaPlayer(null); } catch (Exception ignored) {}
        }
        nextId = -1; preloading = false;
        if(standby!=null){dispose(standby);standby=null;}
        host.switching = false;
    }

    void begin(boolean swap) {
        cancel();
        hot = swap;
        lastError = "";
        deadline = android.os.SystemClock.elapsedRealtime() + 36000;
        resolved.clear();
        song = host.lib.now();
        desired = host.lib.prefer;
        ArrayList<QualityPlan.Choice> list = new ArrayList<>(QualityPlan.options(host.lib, song, Prefs.get(host).globalSourceOrder));
        // 若存在用户已主动缓存的离线完整音频，作为本地高优先级候选（即使处于仅本地离线模式也直接可播）
        if(song.neteaseId>0&&!host.offline())list.add(new QualityPlan.Choice(-1,1,0));
        StreamCache.Entry e=StreamCache.get(song);
        if(e!=null){
            QualityPlan.Choice cache=new QualityPlan.Choice(-100,0,e.tier);
            if(!swap||host.offline()||song.preferredSource==Library.LOCAL||e.tier==desired)list.add(0,cache);
            else list.add(cache);
        }
        plan = new ArrayDeque<>(list);
        host.switching = hot;
        advance();
    }

    private void advance() {
        final boolean swap = hot;
        cancel();
        host.switching = swap;
        if (host.lib.now() != song) { host.switching = false; return; }
        if (plan.isEmpty()) {
            host.switching = false;
            if (swap && host.ready) { host.changedQuality(false); return; }
            host.unavailable(); return;
        }
        QualityPlan.Choice c = plan.remove();
        final long g = generation;
        if (c.provider == 0) {
            if (c.index == -100) {
                StreamCache.Entry cached=StreamCache.get(song);
                if(cached==null){retry(g);return;}
                prepareLocalFile(g,c,cached.file,"本地缓存",cached.details,cached.tier);
                return;
            }
            if (swap && !host.usingCache && !host.online && host.lib.activeFile == c.index && host.ready) {
                host.switching = false; host.changedQuality(true); return;
            }
            FileRef f = song.fileAt(c.index);
            if (f == null) { retry(g); return; }
            prepare(g, c, null, song.demo() ? "内置试听" : "本地", f.details(), QualityPlan.tier(f), false);
            return;
        }
        if (Prefs.get(host).globalSourceOrder == 3) { retry(g); return; }
        if(!sameAccess()||now()-resolvedAt>=PlaybackResolver.TTL)resolved.clear();
        access=key(song,c);
        MusicProvider provider=provider(c);
        if(!swap)host.activeSourceLabel="正在连接 "+provider.displayName();
        host.refresh();
        MusicProvider.StreamSource cached=resolved.remove(c.provider*10+c.quality);
        if(cached!=null){accept(g,c,provider,cached);return;}
        MusicProvider.StreamSource hint=routing.get(key(song,c),now(),true);
        if(hint!=null){
            // A signed URL can expire before its local TTL. Retry this same tier once
            // with a freshly resolved link if the decoder rejects the hint.
            if(QualityPlan.tier(hint)>=c.quality||!hasBetterTierPending(QualityPlan.tier(hint)))plan.addFirst(c);
            accept(g,c,provider,hint);return;
        }
        if(android.os.SystemClock.elapsedRealtime()>=deadline){
            lastError="连接超时，请稍后重试";retry(g);return;
        }
        QualityPlan.Choice peer=QualityPlan.peer(c,plan);
        new Race(g,c,peer).start();
    }

    private MusicProvider provider(QualityPlan.Choice c){
        return c.provider==2?QqMusic.provider():Netease.provider();
    }
    private static long now(){return android.os.SystemClock.elapsedRealtime();}
    private PlaybackResolver.Key key(Song target,QualityPlan.Choice c){
        return new PlaybackResolver.Key(host.lib,target,c,Prefs.get(host).globalSourceOrder,AuthManager.get(host).accountRevision());
    }
    private boolean current(PlaybackResolver.Key key,Song target){
        return key.valid(host.lib,target,Prefs.get(host).globalSourceOrder,AuthManager.get(host).accountRevision());
    }
    private interface Result{void answer(MusicProvider.StreamSource value,String error);}
    private Future<?> resolve(ExecutorService pool,Song target,QualityPlan.Choice c,NetworkGate.Scope scope,Result result){
        MusicProvider api=provider(c);
        String auth=AuthManager.get(host).cookie(api.platform());
        OnlineTrack track=new OnlineTrack();
        track.title=target.name;track.artist=target.artist;track.album=target.album;track.durationMs=target.time;
        track.neteaseId=target.neteaseId;track.qqMid=target.qqMid;
        return pool.submit(scope.wrap(()->{
            try{
                NetworkGate.check();
                DownloadOptions.Quality q=DownloadOptions.Quality.values()[c.quality];
                final MusicProvider.StreamSource src;
                if(c.provider==1){
                    Netease.Source ns=Netease.single(track.neteaseId,auth,q);
                    if(ns==null)throw new java.io.IOException("没有可用音源");
                    src=new MusicProvider.StreamSource(ns.url,ns.level,ns.type,ns.br,ns.fellBack);
                }else src=api.resolve(track,auth,q.apiLevel,c.quality>1?"flac":"mp3");
                if(src==null||!src.url.startsWith("https://"))throw new java.io.IOException("没有可用音源");
                host.main.post(()->{if(!scope.cancelled)result.answer(src,"");});
            }catch(Exception e){
                String error=api.displayName()+" · "+NetworkGate.reason(e);
                host.main.post(()->{if(!scope.cancelled)result.answer(null,error);});
            }
        }));
    }

    // The preferred provider gets a head start. Never pick a downgraded reply
    // just because it arrived first, or race a lower requested tier.
    private final class Race {
        final long g;
        final QualityPlan.Choice first,peer;
        boolean launched,firstDone,peerDone;
        long firstStart,peerStart;
        final PlaybackResolver.Key origin;
        MusicProvider.StreamSource primary,secondary;
        Race(long g,QualityPlan.Choice first,QualityPlan.Choice peer){
            this.g=g;this.first=first;this.peer=peer;origin=key(song,first);
        }
        boolean active(){
            if(g!=generation)return false;
            if(host.dead||host.lib.now()!=song){cancel();return false;}
            if(!current(origin,song)){begin(hot);return false;}
            return true;
        }
        void start(){
            firstStart=now();
            request=new NetworkGate.Scope(5500);
            work=resolve(endpoints,song,first,request,(s,e)->answer(true,s,e));
            if(peer!=null){
                delayedPeer=this::launch;
                int policy=QualityPlan.policy(Prefs.get(host).globalSourceOrder,song.preferredSource);
                host.main.postDelayed(delayedPeer,routing.hedgeMs(first.provider,policy));
            }
            timeout=()->{if(g==generation)finish(true);};
            host.main.postDelayed(timeout,Math.max(1,Math.min(6000,deadline-android.os.SystemClock.elapsedRealtime())));
        }
        void launch(){
            if(launched||peer==null||!active()||host.offline())return;
            launched=true;peerStart=now();
            alternate=resolve(endpoints,song,peer,request,(s,e)->answer(false,s,e));
        }
        void answer(boolean isFirst,MusicProvider.StreamSource s,String error){
            if(!active())return;
            routing.observe(isFirst?first.provider:peer.provider,now()-(isFirst?firstStart:peerStart),s!=null);
            if(!error.isEmpty())lastError=error;
            if(isFirst){firstDone=true;primary=s;}else{peerDone=true;secondary=s;}
            if(PlaybackResolver.ready(first,s,peer==null||firstDone&&peerDone))finish(false);
            else launch();
        }
        void finish(boolean timedOut){
            if(!active())return;
            if(timedOut&&!firstDone)routing.observe(first.provider,now()-firstStart,false);
            if(timedOut&&launched&&!peerDone)routing.observe(peer.provider,now()-peerStart,false);
            host.main.removeCallbacks(timeout);timeout=null;
            stopRequests();
            if(host.offline()){retry(g);return;}
            if(primary==null&&secondary==null){
                if(launched)plan.remove(peer);
                if(lastError.isEmpty())lastError="音源连接超时";
                retry(g);return;
            }
            boolean second=PlaybackResolver.preferPeer(primary,secondary);
            if(resolved.isEmpty())resolvedAt=now();
            if(second){
                plan.remove(peer);
                if(primary!=null){resolved.put(first.provider*10+first.quality,primary);plan.addFirst(first);}
                else if(!firstDone&&!timedOut)plan.addFirst(first);
                accept(g,peer,provider(peer),secondary);
            }else{
                if(secondary!=null)resolved.put(peer.provider*10+peer.quality,secondary);
                else if(peerDone||timedOut&&launched)plan.remove(peer);
                accept(g,first,provider(first),primary);
            }
        }
    }

    private void accept(long g, QualityPlan.Choice c, MusicProvider provider, MusicProvider.StreamSource s) {
        int actual = QualityPlan.tier(s);
        // 仅当后续计划里确实还存在更匹配的更高档本地/他家候选时才暂存等待，绝不丢弃唯一可用的 128k 音源！
        if (actual < c.quality && hasBetterTierPending(actual)) {
            int slot = actual > 0 ? actual : 0;
            if(resolved.isEmpty())resolvedAt=now();
            resolved.put(c.provider * 10 + slot, s);
            boolean included=false;
            for(QualityPlan.Choice alt:plan)if(alt.provider==c.provider&&alt.quality==slot)included=true;
            if(!included)plan.addLast(new QualityPlan.Choice(-1,c.provider,slot));
            retry(g); return;
        }
        String description = s.ext.toUpperCase(Locale.ROOT) + (s.br > 0 ? " · " + s.br / 1000 + " kbps" : "");
        prepare(g, c, s, provider.displayName(), description, actual, false);
    }

    private boolean hasBetterTierPending(int actual) {
        for (QualityPlan.Choice other : plan) {
            if (other.quality > actual) return true;
        }
        return false;
    }

    private void limit(long g, int ms) {
        if (timeout != null) host.main.removeCallbacks(timeout);
        timeout = () -> {
            if (g == generation) {
                if (lastError.isEmpty()) lastError = "连接超时，请检查网络";
                advance();
            }
        };
        host.main.postDelayed(timeout, Math.max(1,Math.min(ms,deadline-android.os.SystemClock.elapsedRealtime())));
    }

    private void retry(long g) { host.main.post(() -> { if (g == generation) advance(); }); }

    private Map<String, String> streamHeaders(int providerId) {
        HashMap<String, String> headers = new HashMap<>();
        headers.put("User-Agent", STREAM_UA);
        headers.put("Referer", providerId == 2 ? "https://y.qq.com/" : "https://music.163.com/");
        // 绝不把账号 Cookie 发给第三方音频 CDN
        return headers;
    }

    private void localData(MediaPlayer p, Song s, int index) throws Exception {
        String file = s.files.get(index).uri;
        if (s.demo()) {
            try (AssetFileDescriptor afd = host.getAssets().openFd(file.substring(6))) {
                p.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            }
        } else if (file.startsWith("content://")) {
            p.setDataSource(host, Uri.parse(file));
        } else {
            throw new java.io.IOException();
        }
    }

    private void prepareLocalFile(long g, QualityPlan.Choice c, File file, String label, String details, int tier) {
        if (g != generation) return;
        limit(g, 12000);
        try {
            final MediaPlayer p = new MediaPlayer();
            standby = p;
            p.setAudioAttributes(host.attrs);
            p.setOnErrorListener((m, a, b) -> { if (g == generation && m == standby) retry(g); return true; });
            p.setOnPreparedListener(m -> onPrepared(g, m, c, null, label, details, tier, true));
            try(FileInputStream input=new FileInputStream(file)){p.setDataSource(input.getFD());}
            p.prepareAsync();
        } catch (Exception e) {
            retry(g);
        }
    }

    private void prepare(long g, QualityPlan.Choice c, MusicProvider.StreamSource source, String label, String details, int tier, boolean fromFallbackCache) {
        if (g != generation) return;
        if(source!=null){networkPrepare(g,c,source,label,details,tier,false);return;}
        limit(g,10000);
        try {
            final MediaPlayer p = new MediaPlayer();
            standby = p;
            p.setAudioAttributes(host.attrs);
            p.setOnErrorListener((m,a,b)->{if(g==generation&&standby==m)retry(g);return true;});
            p.setOnPreparedListener(m->onPrepared(g,m,c,null,label,details,tier,false));
            localData(p,song,c.index);p.prepareAsync();
        }catch(Exception e){retry(g);}
    }

    // Creating a network data source can block in native code. Hand only a
    // fully configured decoder back to the main looper; stale workers release it.
    private void networkPrepare(long g,QualityPlan.Choice c,MusicProvider.StreamSource src,
                                String label,String info,int tier,boolean segmented){
        if(g!=generation||host.offline()){retry(g);return;}
        final NetworkGate.Scope scope=request=new NetworkGate.Scope();
        Runnable fail=()->{
            if(g!=generation||scope.cancelled)return;
            stopRequests();dispose(standby);standby=null;
            if(timeout!=null)host.main.removeCallbacks(timeout);
            long token=++generation;
            if(host.offline()||android.os.SystemClock.elapsedRealtime()>=deadline){retry(token);return;}
            if(!segmented)networkPrepare(token,c,src,label,info,tier,true);
            else if(plan.isEmpty())fallbackCacheAndPlay(token,c,src,label,info,tier);
            else retry(token);
        };
        if(timeout!=null)host.main.removeCallbacks(timeout);
        timeout=fail;
        host.main.postDelayed(fail,Math.max(1,Math.min(segmented?7500:6500,deadline-android.os.SystemClock.elapsedRealtime())));
        if(!hot){host.activeSourceLabel=(segmented?"分段缓冲 ":"正在缓冲 ")+label;host.refresh();}
        work=resolver.submit(scope.wrap(()->{
            MediaPlayer p=null;
            try{
                NetworkGate.check();p=new MediaPlayer();p.setAudioAttributes(host.attrs);
                if(segmented)p.setDataSource(new SegmentSource(scope,src.url,streamHeaders(c.provider)));
                else p.setDataSource(host,Uri.parse(src.url),streamHeaders(c.provider));
                NetworkGate.check();
                final MediaPlayer ready=p;
                host.main.post(()->{
                    if(g!=generation||scope.cancelled||host.offline()){dispose(ready);return;}
                    standby=ready;
                    try{
                        ready.setOnErrorListener((m,a,b)->{if(m==standby)fail.run();return true;});
                        ready.setOnPreparedListener(m->onPrepared(g,m,c,src,label,info,tier,false));
                        ready.prepareAsync();
                    }catch(RuntimeException e){fail.run();}
                });
            }catch(Exception ex){dispose(p);host.main.post(fail);}
        }));
    }

    /** 直链流式 prepare 失败时，带 UA/Referer（零 Cookie）拉取到临时缓存文件后以本地 FD 播放。 */
    private void fallbackCacheAndPlay(long g, QualityPlan.Choice c, MusicProvider.StreamSource source,
                                      String label, String details, int tier) {
        if (g != generation || Prefs.get(host).globalSourceOrder == 3) { retry(g); return; }
        if(standby!=null){dispose(standby);standby=null;}
        if (!hot) { host.activeSourceLabel = "正在缓冲 " + label; host.refresh(); }
        limit(g, 24000);
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        activeCancel = cancelFlag;
        final int expected=song.time;
        request=new NetworkGate.Scope();
        work=resolver.submit(request.wrap(()->{
            File part=null;
            try{
                part=File.createTempFile("online_stream_",".part",host.getCacheDir());
                StreamCache.downloadToTemp(host,source.url,c.provider,part,cancelFlag);
                StreamCache.inspect(part,expected);
                if(cancelFlag.get()||g!=generation){part.delete();return;}
                final File temp=part;
                trimTempStreamCache(temp);
                host.main.post(()->{
                    if(g!=generation||cancelFlag.get()){temp.delete();return;}
                    prepareLocalFile(g,c,temp,label+" · 缓存流",details,tier);
                });
            }catch(Exception e){
                if(part!=null)part.delete();
                host.main.post(()->{
                    if(g!=generation||cancelFlag.get())return;
                    lastError=label+" · 流媒体缓冲失败";advance();
                });
            }
        }));
    }

    private void trimTempStreamCache(File keep) {
        File[] files = host.getCacheDir().listFiles();
        if (files == null) return;
        long total = 0;
        ArrayList<File> list = new ArrayList<>();
        for (File f : files) {
            if (f.isFile() && f.getName().startsWith("online_stream_")) {
                total += f.length();
                if (!f.equals(keep)) list.add(f);
            }
        }
        if (total <= 64L * 1024 * 1024) return;
        list.sort(Comparator.comparingLong(File::lastModified));
        for (File f : list) {
            if (total <= 40L * 1024 * 1024) break;
            long len = f.length();
            if (f.delete()) total -= len;
        }
    }

    private void onPrepared(long g, MediaPlayer m, QualityPlan.Choice c, MusicProvider.StreamSource source,
                            String label, String details, int tier, boolean fromCache) {
        if (g != generation || standby != m) return;
        try {
            int duration = m.getDuration();
            if (duration <= 0) { retry(g); return; }
            // 仅拦截真正的短试听片段（30s/45s 预览），允许正常版本间 4–6 秒元数据偏差
            if ((source!=null||fromCache)&&!QualityPlan.complete(duration,song.time)) {
                lastError = label + "：仅返回试听片段";
                retry(g); return;
            }
            if (hot && host.duration() > 0 && Math.abs(duration - host.duration()) > 4500) {
                retry(g); return;
            }
            for (MediaPlayer.TrackInfo info : m.getTrackInfo()) {
                if (info.getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) {
                    align(g, m, c, label, details, tier, 0); return;
                }
            }
            retry(g);
        } catch (RuntimeException e) {
            retry(g);
        }
    }

    private void align(long g, MediaPlayer mp, QualityPlan.Choice c, String label, String details, int tier, int tries) {
        if (g != generation || standby != mp) return;
        try {
            int target = Math.max(0, Math.min(mp.getDuration() - 1, hot ? host.pos() : host.pendingSeek));
            int curPos = mp.getCurrentPosition();
            if (target == 0 && curPos <= 350) {
                // 起播 0 点无需对网络流强制 seek，减少假失败
            } else if (tries >= 3 && Math.abs(curPos - target) > 650) {
                retry(g); return;
            } else if (tries < 3 && Math.abs(curPos - target) > (tries == 0 ? 15 : 180)) {
                mp.setOnSeekCompleteListener(m -> align(g, m, c, label, details, tier, tries + 1));
                mp.seekTo(target, MediaPlayer.SEEK_CLOSEST); return;
            }
            if (c.provider != 0 && Prefs.get(host).globalSourceOrder == 3) { retry(g); return; }
            mp.setOnSeekCompleteListener(null);
            standby = null;
            boolean wasHot = hot;
            NetworkGate.Scope transferred=request;request=null;
            cancel();
            host.adopt(mp,c,label,details,tier,wasHot,false);
            playingWindow=transferred;
        } catch (RuntimeException e) {
            retry(g);
        }
    }

    void recover() { hot = false; deadline = android.os.SystemClock.elapsedRealtime() + 24000; advance(); }

    /** At most one speculative request in flight. Only the immediate successor
     * may open a decoder, and only during the existing transition window. */
    private final class Ahead {
        NetworkGate.Scope scope;
        Future<?> job;
        PlaybackResolver.Key pending;
        final Runnable expire=()->routing.expire(now());
        final Runnable timedOut=()->complete(scope,null);
        void cancel(){
            host.main.removeCallbacks(timedOut);
            if(scope!=null)scope.cancel();
            PlaybackResolver.stop(passive,job);
            pending=null;scope=null;job=null;
        }
        boolean allowed(){
            Library lib=host.lib;
            return !host.dead&&host.playing&&host.ready&&!host.switching&&!host.usb.enabled&&
                host.rack.profile.gapless&&!host.offline()&&lib.mode==0&&lib.queue.size()>1;
        }
        PlaybackResolver.Key candidate(int steps){
            Library lib=host.lib;
            if(lib.queue.size()<=steps)return null;
            Song target=lib.songs.get(lib.adjacent(steps));
            if(target==lib.now()||!target.hasOnline()||StreamCache.get(target)!=null)return null;
            List<QualityPlan.Choice> options=QualityPlan.options(lib,target,Prefs.get(host).globalSourceOrder);
            if(options.isEmpty()||options.get(0).provider==0)return null;
            return key(target,options.get(0));
        }
        void refresh(){
            if(!allowed()){cancel();routing.retain(null,null);return;}
            int position=host.pos(),remaining=host.duration()-position;
            if(!PlaybackResolver.eligible(position,remaining))return;
            PlaybackResolver.Key first=candidate(1),second=candidate(2);
            routing.retain(first,second);
            if(pending!=null){
                if(pending.same(first)||pending.same(second))return;
                cancel();
            }
            long clock=now();
            if(first!=null&&routing.shouldResolve(first,clock,remaining))start(first);
            else if(second!=null&&routing.shouldResolve(second,clock,remaining))start(second);
        }
        void start(PlaybackResolver.Key target){
            pending=target;
            NetworkGate.Scope ticket=scope=new NetworkGate.Scope(4000);
            QualityPlan.Choice c=new QualityPlan.Choice(-1,target.provider,target.tier);
            job=resolve(passive,target.song,c,ticket,(src,error)->complete(ticket,src));
            host.main.postDelayed(timedOut,5000);
        }
        void complete(NetworkGate.Scope ticket,MusicProvider.StreamSource src){
            if(ticket==null||ticket!=scope)return;
            PlaybackResolver.Key target=pending;
            cancel();
            if(!allowed())return;
            boolean immediate=target.same(candidate(1));
            if(!immediate&&!target.same(candidate(2)))return;
            routing.remember(target,now(),src);
            if(src!=null)host.main.postDelayed(expire,PlaybackResolver.TTL);
            if(src!=null&&immediate&&!preloading){
                QualityPlan.Choice c=new QualityPlan.Choice(-1,target.provider,target.tier);
                nextStream.start(host.lib.adjacent(1),target.song,c);
            }
            refresh();
        }
    }

    // Unlike a local gapless link, an expiring remote URL must be rechecked
    // before adoption. It is never allowed to start on its own.
    private final class NextStream {
        private PlaybackResolver.Key origin;
        private NetworkGate.Scope scope;
        private MediaPlayer decoder;
        private Future<?> job;
        private QualityPlan.Choice choice;
        private int index,quality,order,preference,actual;
        private long account;
        private boolean prepared;
        private String info;
        private final Runnable expire=this::clear;
        void clear(){
            host.main.removeCallbacks(expire);
            if(scope!=null)scope.cancel();
            scope=null;
            if(job!=null)job.cancel(true);
            job=null;dispose(decoder);decoder=null;prepared=false;
        }
        boolean valid(){
            Library lib=host.lib;
            return scope!=null&&!host.dead&&host.ready&&host.playing&&!host.switching&&!host.usb.enabled
                &&host.rack.profile.gapless&&lib.mode==0&&lib.queue.size()>1&&lib.adjacent(1)==index
                &&origin!=null&&origin.queue==lib.queueVersion&&current(origin,lib.songs.get(index))
                &&lib.prefer==quality&&lib.songs.get(index).preferredSource==preference
                &&!host.offline()&&order==Prefs.get(host).globalSourceOrder
                &&account==AuthManager.get(host).accountRevision()&&StreamCache.get(lib.songs.get(index))==null;
        }
        void start(int id,Song next,QualityPlan.Choice c){
            if(valid())return;
            clear();
            if(host.offline()||StreamCache.get(next)!=null||next==host.lib.now())return;
            if(!QualityPlan.mayWarm(true,host.lib.mode,host.lib.queue.size(),host.rack.profile.gapless,host.duration()-host.pos()))return;
            choice=c;index=id;quality=host.lib.prefer;order=Prefs.get(host).globalSourceOrder;
            preference=next.preferredSource;account=AuthManager.get(host).accountRevision();
            origin=key(next,c);
            MusicProvider.StreamSource src=routing.get(origin,now(),false);
            if(!PlaybackResolver.canPrepare(c,src,QualityPlan.options(host.lib,next,order)))return;
            NetworkGate.Scope ticket=scope=new NetworkGate.Scope();
            host.main.postDelayed(expire,30000);
            actual=QualityPlan.tier(src);
            info=src.ext.toUpperCase(Locale.ROOT)+(src.br>0?" · "+src.br/1000+" kbps":"");
            job=buffering.submit(ticket.wrap(()->{
                    MediaPlayer p=null;
                    try{
                        NetworkGate.check();p=new MediaPlayer();p.setAudioAttributes(host.attrs);
                        p.setDataSource(host,Uri.parse(src.url),streamHeaders(c.provider));
                        NetworkGate.check();
                        final MediaPlayer m=p;
                        host.main.post(()->{
                            if(scope!=ticket||!valid()){dispose(m);return;}
                            decoder=m;
                            try{
                                m.setOnErrorListener((player,a,b)->{if(player==decoder)clear();return true;});
                                m.setOnPreparedListener(player->{
                                    if(player!=decoder)return;
                                    try{
                                        if(valid()&&QualityPlan.complete(player.getDuration(),next.time)){
                                            for(MediaPlayer.TrackInfo track:player.getTrackInfo())
                                                if(track.getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO){prepared=true;return;}
                                        }
                                    }catch(RuntimeException ignored){}
                                    clear();
                                });
                                m.prepareAsync();
                            }catch(Exception e){clear();}
                        });
                    }catch(Exception e){dispose(p);host.main.post(()->{if(scope==ticket)clear();});}
            }));
        }
        boolean take(){
            if(!prepared||!valid()){clear();return false;}
            MediaPlayer p=decoder;decoder=null;
            QualityPlan.Choice c=choice;
            clear();cancel();resolved.clear();
            host.lib.current=index;host.pendingSeek=0;host.trackMetadata(index);
            song=host.lib.now();desired=host.lib.prefer;
            plan=new ArrayDeque<>(QualityPlan.options(host.lib,song,order));
            plan.removeIf(other->other.provider==c.provider&&other.quality==c.quality);
            if(song.neteaseId>0)plan.add(new QualityPlan.Choice(-1,1,0));
            host.adopt(p,c,provider(c).displayName(),info,actual,false,false);
            return true;
        }
    }

    void preload() {
        ahead.refresh();
        Library l = host.lib;
        if (host.usb.enabled || preloading || host.switching || !host.ready || !host.playing || !host.rack.profile.gapless || l.mode != 0 || l.queue.size() < 2) return;
        int id = l.adjacent(1);
        Song next = l.songs.get(id);
        List<QualityPlan.Choice> choices = QualityPlan.options(l, next, Prefs.get(host).globalSourceOrder);
        if(nextStream.scope!=null&&!nextStream.valid())nextStream.clear();
        if(choices.isEmpty())return;
        if(choices.get(0).provider!=0){nextStream.start(id,next,choices.get(0));return;}
        cancel(); long g = generation;
        nextId = id; preloading = true; nextQueue = l.queueVersion;
        int file = choices.get(0).index;
        try {
            final MediaPlayer p = new MediaPlayer(); standby = p;
            p.setAudioSessionId(host.player.getAudioSessionId());
            p.setAudioAttributes(host.attrs); host.rack.volume(p, host.duck);
            p.setOnErrorListener((m, a, b) -> { if (g == generation) cancel(); return true; });
            p.setOnPreparedListener(m -> {
                if (g != generation || m != standby) return;
                try {
                    if (!host.playing || l.mode != 0 || l.queueVersion != nextQueue) { cancel(); return; }
                    host.player.setNextMediaPlayer(m);
                    nextFile = file;
                } catch (Exception e) { cancel(); }
            });
            nextFile = -1; localData(p, next, file); p.prepareAsync();
        } catch (Exception ignored) { cancel(); }
    }

    private int nextFile = -1;
    boolean takeOnline(){return nextStream.take();}
    boolean takeNext() {
        if(takeOnline())return true;
        Library l = host.lib;
        if (nextId < 0 || standby == null || nextFile < 0 || l.queueVersion != nextQueue || l.mode != 0 || l.adjacent(1) != nextId) return false;
        MediaPlayer p = standby; standby = null;
        int id = nextId; nextId = -1; generation++; preloading = false; resolved.clear();
        l.current = id; host.pendingSeek = 0; host.trackMetadata(id);
        song = l.now(); desired = l.prefer; plan = new ArrayDeque<>(QualityPlan.options(l, song, Prefs.get(host).globalSourceOrder));
        QualityPlan.Choice choice = plan.remove();
        FileRef f = l.now().files.get(nextFile);
        host.adopt(p, choice, l.now().demo() ? "内置试听" : "本地", f.details(), QualityPlan.tier(f), false, true);
        return true;
    }
}
