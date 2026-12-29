package studio.flow;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import studio.flow.auth.AuthManager;
import studio.flow.provider.OnlineTrack;
import studio.flow.Library.Song;

/** Only the main thread owns tickets and publishes their progress. */
final class AudioDownloads {
    private final Playback host;
    private final Prefs prefs;
    private final DownloadQueue queue;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final Map<String,Ticket> running=new HashMap<>();
    private static final class Ticket {
        final AtomicBoolean cancelled=new AtomicBoolean();
        String id;
        Future<?> job;
        volatile File temp;
        volatile long expected;
        volatile boolean ready;
    }
    AudioDownloads(Playback p){host=p;prefs=Prefs.get(p);queue=prefs.downloadQueue;}
    boolean busy(Song s){return running.containsKey(s.uid);}
    void stopAll(){for(String id:new ArrayList<>(running.keySet()))stop(id);}
    void close(){stopAll();worker.shutdownNow();}
    private void stop(String uid){
        Ticket ticket=running.remove(uid);if(ticket==null)return;
        ticket.cancelled.set(true);ticket.job.cancel(true);
        queue.update(ticket.id,ticket.ready?DownloadQueue.DONE:DownloadQueue.PAUSED,ticket.ready?100:0,ticket.ready?"已缓存":"已暂停，点按重新下载");
        prefs.saveQueue();host.refresh();
    }
    void action(DownloadQueue.Task task){
        for(Song s:host.lib.songs){
            String key=(s.neteaseId>0?"ne:"+s.neteaseId:"qq:"+s.qqMid)+":cache:";
            if(!task.uid.equals(s.uid)&&!task.id.startsWith(key))continue;
            if(busy(s))stop(s.uid);
            else start(s,DownloadOptions.Quality.fromKey(task.qualityKey));
            return;
        }
        host.tip("歌曲已不在资料库中");
    }
    void start(Song s,DownloadOptions.Quality quality){
        if(s==null||s.demo()||!s.files.isEmpty()){host.tip("已在本地");return;}
        if(host.offline()){host.tip("仅本地模式下，已暂停网络任务");return;}
        if(!s.hasOnline()){host.tip("未找到可保存的来源");return;}
        if(busy(s)){host.tip("歌曲已在缓存队列");return;}
        StreamCache.Entry old=StreamCache.get(s);
        if(old!=null&&old.tier>=quality.ordinal()){host.tip("已缓存此音质");return;}
        String id=(s.neteaseId>0?"ne:"+s.neteaseId:"qq:"+s.qqMid)+":cache:"+quality.apiLevel;
        DownloadQueue.Task t=new DownloadQueue.Task(id);
        t.uid=s.uid;t.trackId=s.neteaseId;t.title=s.name;t.artist=s.artist;t.qualityKey=quality.apiLevel;
        t.state=DownloadQueue.QUEUED;t.message="准备离线音频";
        if(!queue.enqueueCache(t)){host.tip("请先清理已完成的任务");return;}
        Ticket ticket=new Ticket();ticket.id=id;running.put(s.uid,ticket);prefs.saveQueue();
        int preference=QualityPlan.policy(prefs.globalSourceOrder,s.preferredSource);
        long limit=host.rack.sp.getLong("storageLimit",0L);
        ticket.job=worker.submit(NetworkGate.scoped(()->{
            File tmp=null;String error="没有可保存的完整音频";
            try{
                NetworkGate.check();
                ticket.temp=tmp=File.createTempFile("audio-",".part",host.getCacheDir());
                host.main.post(()->report(s,ticket));
                for(int platform:preference==2?new int[]{2,1}:new int[]{1,2}){
                    if(platform==1?s.neteaseId<=0:s.qqMid.isEmpty())continue;
                    NetworkGate.check();
                    try{
                        AuthManager auth=AuthManager.get(host);
                        String url;ticket.expected=0;
                        if(platform==1){
                            Netease.Track tr=new Netease.Track();tr.id=s.neteaseId;tr.name=s.name;
                            Netease.Source src=Netease.resolveForPlayback(tr,auth.cookie(OnlineTrack.Platform.NETEASE),quality);
                            url=src.url;ticket.expected=src.size;
                        }else url=QqMusic.resolveUrl(s.qqMid,auth.cookie(OnlineTrack.Platform.QQ));
                        long count=StreamCache.downloadToTemp(host,url,platform,tmp,ticket.cancelled);
                        if(ticket.expected>0&&ticket.expected!=count)throw new IOException("音频长度不匹配");
                        StreamCache.saveFrom(host,s,tmp,ticket.cancelled,limit);
                        ticket.ready=true;break;
                    }catch(Exception e){error=NetworkGate.reason(e);}
                }
            }catch(Exception e){error=NetworkGate.reason(e);}
            finally{
                if(tmp!=null)tmp.delete();
                String result=error;
                host.main.post(()->{
                    if(running.get(s.uid)!=ticket)return;
                    running.remove(s.uid);
                    boolean ok=ticket.ready;
                    queue.update(id,ok?DownloadQueue.DONE:DownloadQueue.FAILED,ok?100:0,ok?"已缓存":result);
                    if(ok){CoverLoader.requestSongCover(s);host.prefetchLyrics(s);host.queueChanged();}
                    prefs.saveQueue();host.refresh();
                    host.tip(ok?"已缓存「"+s.name+"」":result);
                });
            }
        }));
        host.refresh();
    }
    private void report(Song s,Ticket t){
        if(running.get(s.uid)!=t||t.ready)return;
        long n=t.temp.length(),expected=t.expected;
        queue.update(t.id,DownloadQueue.RUNNING,expected>0?(int)Math.min(99,n*100/expected):0,
            n==0?"检查可用版本":String.format(Locale.ROOT,"%.1f MB",n/1048576.0));
        host.refresh();host.main.postDelayed(()->report(s,t),800);
    }
}
