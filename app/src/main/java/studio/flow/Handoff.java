package studio.flow;

import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.net.Uri;
import java.util.*;
import java.util.concurrent.*;
import studio.flow.Library.*;
import studio.flow.provider.*;
import studio.flow.auth.AuthManager;

/** Single owner of the standby decoder. Only the main looper may adopt it. */
final class Handoff {
    private final Playback host;
    private final ExecutorService resolver=Executors.newFixedThreadPool(2);
    private Future<?> work;
    private MediaPlayer standby;
    private long generation;
    private int nextId=-1;
    private long nextQueue;
    private Runnable timeout;
    private boolean hot;
    private Song song;
    private ArrayDeque<QualityPlan.Choice> plan;
    private int desired;
    private boolean preloading;
    private long deadline;
    private final Map<Integer,MusicProvider.StreamSource> resolved=new HashMap<>();
    Handoff(Playback p){host=p;}
    void close(){cancel();resolver.shutdownNow();}
    void cancel(){
        generation++;
        if(timeout!=null){host.main.removeCallbacks(timeout);timeout=null;}
        if(work!=null){work.cancel(true);work=null;}
        if(nextId!=-1&&host.player!=null)try{host.player.setNextMediaPlayer(null);}catch(Exception ignored){}
        nextId=-1;preloading=false;
        if(standby!=null){standby.release();standby=null;}
        host.switching=false;
    }
    void begin(boolean swap){
        cancel();
        hot=swap;deadline=android.os.SystemClock.elapsedRealtime()+24000;resolved.clear();
        song=host.lib.now();desired=host.lib.prefer;
        plan=new ArrayDeque<>(QualityPlan.options(host.lib,song,Prefs.get(host).globalSourceOrder));
        host.switching=hot;
        advance();
    }
    private void advance(){
        final boolean swap=hot;
        cancel();
        host.switching=swap;
        if(host.lib.now()!=song){host.switching=false;return;}
        if(plan.isEmpty()){
            host.switching=false;
            if(swap&&host.ready){host.changedQuality(false);return;}
            host.unavailable();return;
        }
        QualityPlan.Choice c=plan.remove();
        final long g=generation;
        if(c.provider==0){
            if(swap&&!host.online&&host.lib.activeFile==c.index&&host.ready){
                host.switching=false;host.changedQuality(true);return;
            }
            FileRef f=song.fileAt(c.index);
            if(f==null){retry(g);return;}
            prepare(g,c,null,song.demo()?"内置试听":"本地",f.details(),QualityPlan.tier(f));
            return;
        }
        if(Prefs.get(host).globalSourceOrder==3){retry(g);return;}
        MusicProvider provider=c.provider==2?QqMusic.provider():Netease.provider();
        final String auth=AuthManager.get(host).cookie(provider.platform());
        final OnlineTrack track=new OnlineTrack();
        track.title=song.name;track.artist=song.artist;track.album=song.album;track.durationMs=song.time;
        track.neteaseId=song.neteaseId;track.qqMid=song.qqMid;
        if(!swap)host.activeSourceLabel="正在连接 "+provider.displayName();
        host.refresh();
        MusicProvider.StreamSource cached=resolved.get(c.provider*10+c.quality);
        if(cached!=null){accept(g,c,provider,cached);return;}
        if(android.os.SystemClock.elapsedRealtime()>=deadline){retry(g);return;}
        limit(g,6500);
        work=resolver.submit(()->{
            try{
                DownloadOptions.Quality q=DownloadOptions.Quality.values()[c.quality];
                MusicProvider.StreamSource s=provider.resolve(track,auth,q.apiLevel,c.quality>1?"flac":"mp3");
                host.main.post(()->{
                    if(g!=generation)return;
                    if(s==null||!s.url.startsWith("https://")||Prefs.get(host).globalSourceOrder==3){retry(g);return;}
                    accept(g,c,provider,s);
                });
            }catch(Exception ignored){retry(g);}
        });
    }
    private void accept(long g,QualityPlan.Choice c,MusicProvider provider,MusicProvider.StreamSource s){
        int actual=QualityPlan.tier(s);
        if(actual<c.quality&&actual>0){
            // A provider may already return its own fallback. Keep that response for its tier.
            resolved.put(c.provider*10+actual,s);retry(g);return;
        }
        if(actual==0&&c.quality>1){
            resolved.put(c.provider*10+1,s);retry(g);return;
        }
        if(actual==0){
            for(QualityPlan.Choice better:plan){
                if(better.provider==0&&better.quality>0){retry(g);return;}
            }
        }
        String description=s.ext.toUpperCase(Locale.ROOT)+(s.br>0?" · "+s.br/1000+" kbps":"");
        prepare(g,c,s,provider.displayName(),description,actual);
    }
    private void limit(long g,int ms){
        if(timeout!=null)host.main.removeCallbacks(timeout);
        timeout=()->{if(g==generation)advance();};
        host.main.postDelayed(timeout,ms);
    }
    private void retry(long g){host.main.post(()->{if(g==generation)advance();});}
    private void localData(MediaPlayer p,Song s,int index)throws Exception{
        String file=s.files.get(index).uri;
        if(s.demo()){
            try(AssetFileDescriptor afd=host.getAssets().openFd(file.substring(6))){
                p.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength());
            }
        }else if(file.startsWith("content://"))p.setDataSource(host,Uri.parse(file));
        else throw new java.io.IOException();
    }
    private void prepare(long g,QualityPlan.Choice c,MusicProvider.StreamSource source,String label,String details,int tier){
        if(g!=generation)return;
        limit(g,source==null?10000:16000);
        try{
            final MediaPlayer p=new MediaPlayer();
            standby=p;p.setAudioAttributes(host.attrs);
            p.setOnErrorListener((m,a,b)->{if(g==generation&&m==standby)retry(g);return true;});
            p.setOnPreparedListener(m->{
                if(g!=generation||standby!=m)return;
                try{
                    int duration=m.getDuration();
                    if(duration<=0){retry(g);return;}
                    if(source!=null&&song.time>=45000&&duration<song.time-4000){retry(g);return;}
                    if(hot&&host.duration()>0&&Math.abs(duration-host.duration())>2400){retry(g);return;}
                    for(MediaPlayer.TrackInfo info:m.getTrackInfo()){
                        if(info.getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO){
                            align(g,m,c,label,details,tier,0);return;
                        }
                    }
                    retry(g);
                }catch(RuntimeException e){retry(g);}
            });
            if(source==null)localData(p,song,c.index);
            else p.setDataSource(host,Uri.parse(source.url),Collections.emptyMap());
            p.prepareAsync();
        }catch(Exception e){retry(g);}
    }
    private void align(long g,MediaPlayer mp,QualityPlan.Choice c,String label,String details,int tier,int tries){
        if(g!=generation||standby!=mp)return;
        try{
            int target=Math.max(0,Math.min(mp.getDuration()-1,hot?host.pos():host.pendingSeek));
            if(tries>=3&&Math.abs(mp.getCurrentPosition()-target)>500){retry(g);return;}
            if(tries<3&&Math.abs(mp.getCurrentPosition()-target)>(tries==0?10:160)){
                mp.setOnSeekCompleteListener(m->align(g,m,c,label,details,tier,tries+1));
                mp.seekTo(target,MediaPlayer.SEEK_CLOSEST);return;
            }
            if(c.provider!=0&&Prefs.get(host).globalSourceOrder==3){retry(g);return;}
            mp.setOnSeekCompleteListener(null);
            standby=null;
            boolean wasHot=hot;
            cancel();
            host.adopt(mp,c,label,details,tier,wasHot,false);
        }catch(RuntimeException e){retry(g);}
    }
    void recover(){hot=false;deadline=android.os.SystemClock.elapsedRealtime()+20000;advance();}
    void preload(){
        Library l=host.lib;
        if(preloading||host.switching||!host.ready||!host.playing||!host.rack.profile.gapless||l.mode!=0||l.queue.size()<2)return;
        int id=l.adjacent(1);
        Song next=l.songs.get(id);
        List<QualityPlan.Choice> choices=QualityPlan.options(l,next,Prefs.get(host).globalSourceOrder);
        if(choices.isEmpty()||choices.get(0).provider!=0)return;
        cancel();long g=generation;
        nextId=id;preloading=true;nextQueue=l.queueVersion;
        int file=choices.get(0).index;
        try{
            final MediaPlayer p=new MediaPlayer();standby=p;
            p.setAudioSessionId(host.player.getAudioSessionId());
            p.setAudioAttributes(host.attrs);host.rack.volume(p,host.duck);
            p.setOnErrorListener((m,a,b)->{if(g==generation)cancel();return true;});
            p.setOnPreparedListener(m->{
                if(g!=generation||m!=standby)return;
                try{
                    if(!host.playing||l.mode!=0||l.queueVersion!=nextQueue){cancel();return;}
                    host.player.setNextMediaPlayer(m);
                    nextFile=file;
                }catch(Exception e){cancel();}
            });
            nextFile=-1;localData(p,next,file);p.prepareAsync();
        }catch(Exception ignored){cancel();}
    }
    private int nextFile=-1;
    boolean takeNext(){
        Library l=host.lib;
        if(nextId<0||standby==null||nextFile<0||l.queueVersion!=nextQueue||l.mode!=0||l.adjacent(1)!=nextId)return false;
        MediaPlayer p=standby;standby=null;
        int id=nextId;nextId=-1;generation++;preloading=false;resolved.clear();
        l.current=id;host.pendingSeek=0;host.trackMetadata(id);
        song=l.now();desired=l.prefer;plan=new ArrayDeque<>(QualityPlan.options(l,song,Prefs.get(host).globalSourceOrder));
        QualityPlan.Choice choice=plan.remove();
        FileRef f=l.now().files.get(nextFile);
        host.adopt(p,choice,l.now().demo()?"内置试听":"本地",f.details(),QualityPlan.tier(f),false,true);
        return true;
    }
}
