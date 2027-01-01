package studio.flow;

import android.app.*;
import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.graphics.*;
import android.media.*;
import android.media.session.*;
import android.net.Uri;
import android.os.*;
import android.widget.Toast;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;
import studio.flow.auth.AuthManager;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.OnlineTrack;

/**
 * 统一播放服务（本地文档 + 内置试听 + 双平台自动音源切换在线播放）。
 * 每次切歌分配递增 playToken，过期异步解析/准备回调绝不覆盖新曲。
 */
public final class Playback extends Service {
    static final String CHANNEL="flow-playback";
    static final int NOTE=10;
    private final ExecutorService lyricWork=Executors.newFixedThreadPool(2);
    final ExecutorService maintenance=Executors.newSingleThreadExecutor();
    private Future<?> lyricJob,warmJob;
    private NetworkGate.Scope lyricRequest,warmRequest;
    private Song warming;
    private final Runnable lookAhead=this::warmNext;
    private Bitmap publishedArt;
    private final Runnable coverNotify=this::coverAvailable;
    private void coverAvailable(){
        if(dead)return;
        if(session!=null&&session.isActive()&&image()!=publishedArt)publish();
        else refresh();
    }
    void queueChanged(){
        if (lib.mode == 2) lib.shuffle.queueChanged(lib);
        if(!switching&&playing)handoff.preload();
    }
    boolean usingCache,lyricsLoading,dead,scanning=true;
    AudioDownloads downloads;
    UsbOutput usb;
    PlayLog log;
    TrackJournal journal;
    private boolean seeking;
    private int decodedPosition(){
        try{return player==null||!ready?-1:player.getCurrentPosition();}
        catch(RuntimeException unavailable){return -1;}
    }
    void anchorListen(){
        if(!journal.active()||!playing||buffering||seeking||!ready||player==null)return;
        int length=-1;
        try{length=player.getDuration();}catch(RuntimeException ignored){}
        journal.meter.start(lib.now().uid,decodedPosition(),length,SystemClock.elapsedRealtime());
    }
    private void listen(boolean suspend){
        if(journal.active())journal.meter.sample(decodedPosition(),SystemClock.elapsedRealtime(),suspend);
    }
    private void depart(boolean manual){
        listen(true);journal.meter.leave(manual);
    }
    volatile long tempBytes;
    Library lib;
    Runnable changed;
    volatile String activeSourceLabel="";
    volatile Lyrics.Sheet activeLyrics=Lyrics.EMPTY;
    volatile long activeLyricsSongId=-1;
    private volatile int playToken;
    private MediaSession session;
    MediaPlayer player;
    final PlaybackMetrics metrics=new PlaybackMetrics();
    long requestId;
    int recoveries;
    private long playbackAccount;
    private int lastPosition;
    final Handoff handoff=new Handoff(this);
    private final CompletionEvidence completion = Diagnostics.PROCESS.completion;

    // Read the decoder, never the UI fallback duration or a pending seek.
    private void observeEnd(MediaPlayer source, boolean failed) {
        int position = -1, length = -1;
        try { position = source.getCurrentPosition(); } catch (IllegalStateException unavailable) {}
        try { length = source.getDuration(); } catch (IllegalStateException unavailable) {}
        if (failed) completion.error(lib.mode == 1, position, length);
        else completion.completed(lib.mode == 1, position, length);
    }

    void beginRequest(){
        completion.begin();
        handoff.sampleTraffic();
        requestId=metrics.begin(lib.prefer);recoveries=0;lastPosition=0;
    }
    @Override protected void dump(FileDescriptor fd,PrintWriter out,String[] args){
        handoff.sampleTraffic();
        metrics.dump(out);
        Diagnostics.PROCESS.dump(out);
    }
    AudioRack rack;
    boolean online,switching,guide,together;
    float duck=1;
    int actualTier,failed;
    private long seekUntil;
    String actualDetails="";
    private AudioManager manager;
    private AudioFocusRequest focus;
    AudioAttributes attrs;
    boolean ready,requested,playing,interrupted,hasFocus,focusRegistered,buffering,foreground;
    int pendingSeek;
    private final Bitmap[] album=new Bitmap[4];
    final Handler main=new Handler(Looper.getMainLooper());
    private final BroadcastReceiver unplug=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){pause();}
    };
    public final class Local extends Binder { Playback host(){return Playback.this;} }
    @Override public IBinder onBind(Intent i){return new Local();}
    @Override public int onStartCommand(Intent i,int flags,int startId){
        if(i!=null&&i.getAction()!=null){
            switch(i.getAction()){
                case "toggle":toggle();break;
                case "next":next(1);break;
                case "prev":next(-1);break;
                case "stop":finishPlayback();break;
            }
        }
        return START_NOT_STICKY;
    }
    @Override public void onCreate(){
        super.onCreate();
        playbackAccount=AuthManager.get(this).accountRevision();
        rack=new AudioRack(this);
        lib=CatalogDb.get(this).open(this);
        pendingSeek=lib.resumeMs;
        try(InputStream input=getAssets().open("covers.png")){
            BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=2;
            Bitmap all=BitmapFactory.decodeStream(input,null,options);
            int n=all.getWidth()/2;
            for(int i=0;i<4;i++)album[i]=Bitmap.createBitmap(all,i%2*n+2,i/2*n+2,n-4,n-4);
        }catch(Exception ignored){}
        manager=getSystemService(AudioManager.class);
        attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener(change->{
                if(!focusRegistered)return;
                if(change==AudioManager.AUDIOFOCUS_GAIN){
                    hasFocus=true;
                    duck=1;handoff.volume();
                    if(interrupted){interrupted=false;resume();}
                }else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){
                    duck=.22f;handoff.volume();
                }else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){
                    boolean active=isPlaying()||interrupted;hasFocus=false;pauseInternal(false);interrupted=active;
                }else if(change==AudioManager.AUDIOFOCUS_LOSS)pause();
            },main).build();
        session=new MediaSession(this,"ShangyinMusic");
        session.setCallback(new MediaSession.Callback(){
            @Override public void onPlay(){resume();}
            @Override public void onPause(){pause();}
            @Override public void onSkipToNext(){next(1);}
            @Override public void onSkipToPrevious(){next(-1);}
            @Override public void onSeekTo(long ms){seek((int)ms);}
            @Override public void onStop(){finishPlayback();}
        },main);
        session.setSessionActivity(openApp());
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel(CHANNEL,"音乐播放",NotificationManager.IMPORTANCE_LOW));
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(unplug,filter,RECEIVER_NOT_EXPORTED);
        else registerReceiver(unplug,filter);
        Prefs.get(this);
        CoverLoader.init(this,coverNotify);usb=new UsbOutput(this);log=new PlayLog(this);journal=new TrackJournal(this);
        downloads=new AudioDownloads(this);
        maintenance.execute(()->{
            StreamCache.scan(this);tempBytes=cacheSizeBytes();
            main.post(()->{
                scanning=false;
                if(dead)return;
                if(requested&&player==null&&offline()&&lib.now().files.isEmpty())handoff.begin(false);
                refresh();
            });
        });
        for(int i:lib.deck)if(i!=lib.current)fetchArt(i);
        trackMetadata(lib.current);
    }
    private void updateDefaultSourceLabel(){
        Song s=lib.now();
        activeSourceLabel=s.demo()?"内置试听":s.files.isEmpty()?(s.hasOnline()?"在线音源":"仅清单"):"本地播放";
    }
    void fetchArt(int id){if(id>=0&&id<lib.songs.size())CoverLoader.requestSongCover(lib.songs.get(id));}
    void tip(String msg){Toast.makeText(this,msg,Toast.LENGTH_SHORT).show();}
    boolean offline(){return Prefs.get(this).globalSourceOrder==3;}
    void refresh(){if(changed!=null)changed.run();}
    void store(){checkpoint(true);}
    private void checkpoint(boolean structure){
        lib.resumeMs=Math.max(0,pos());
        CatalogDb.get(this).save(lib,structure);
    }
    private final Runnable heartbeat=new Runnable(){
        public void run(){if(playing){if(!switching)handoff.preload();handoff.sampleTraffic();lastPosition=pos();log.sample(lastPosition,false);listen(false);checkpoint(false);refresh();main.postDelayed(this,5000);}}
    };
    boolean isPlaying(){return playing||requested;}
    int duration(){
        if(ready&&player!=null)try{return Math.max(1,player.getDuration());}catch(Exception ignored){}
        return Math.max(1,lib.now().time);
    }
    int pos(){
        if(ready&&SystemClock.uptimeMillis()<seekUntil)return pendingSeek;
        if(ready&&player!=null)try{int p=player.getCurrentPosition();if(p>0)lastPosition=p;return p;}catch(Exception ignored){}
        return pendingSeek;
    }
    void seek(int ms){
        completion.seek();
        seekInternal(ms);
    }
    private void seekInternal(int ms){
        if (handoff.togetherPending()) handoff.cancel();
        if(ready&&!switching)handoff.cancel();
        if(playing)log.sample(pos(),true);
        listen(true);
        pendingSeek=Math.min(Math.max(ms,0),duration());
        if(ready&&player!=null)try{seeking=true;seekUntil=SystemClock.uptimeMillis()+350;player.seekTo(pendingSeek,MediaPlayer.SEEK_CLOSEST);}catch(IllegalStateException ignored){seeking=false;anchorListen();}
        lastPosition=pendingSeek;lib.resumeMs=pendingSeek;CatalogDb.get(this).save(lib,false);
        if(session.isActive())publish();else refresh();
    }
    void next(int by){
        if (lib.queue.isEmpty()) return;
        depart(true);
        if(by==1&&handoff.takeNext())return;
        failed=0;
        startTrack(lib.adjacent(by),0);
    }
    void toggle(){if(isPlaying())pause();else resume();}
    private void resume(){
        interrupted=false;
        if(player==null){play(lib.current,pendingSeek);return;}
        requested=true;promote();
        if(!getFocus()){metrics.fail(requestId,PlaybackMetrics.Failure.FOCUS);pause();return;}
        if(ready)startReady();else publish();
    }
    private boolean getFocus(){
        if(!hasFocus){
            hasFocus=manager.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            if(hasFocus){focusRegistered=true;duck=1;}
        }
        if(!hasFocus)Toast.makeText(this,"音频被占用，请稍后再试",Toast.LENGTH_SHORT).show();
        return hasFocus;
    }
    void play(int id){
        if(id>=0&&id<lib.songs.size()&&lib.songs.get(id).playable())depart(true);
        lib.shuffle.cancelMove();play(id,0);
    }
    void play(int id,int startPos){
        failed=0;startTrack(id,startPos);
    }
    void startTrack(int id,int startPos){
        if(id<0||id>=lib.songs.size()||!lib.songs.get(id).playable())return;
        depart(false);beginRequest();handoff.cancel();releasePlayer();lastPosition=Math.max(0,startPos);requested=true;interrupted=false;
        pendingSeek=Math.max(0,startPos);lib.current=id;lib.activeFile=0;
        if(!lib.queue.contains(id)){lib.queue.add(id);lib.queueVersion++;if(lib.mode==2)lib.shuffle.queueChanged(lib);}
        trackMetadata(id);
        promote();
        if(!getFocus()){metrics.fail(requestId,PlaybackMetrics.Failure.FOCUS);pause();return;}
        publish();if(!(scanning&&offline()&&lib.now().files.isEmpty()))handoff.begin(false);
    }
    void trackMetadata(int id){
        updateDefaultSourceLabel();
        actualTier=0;actualDetails="";
        fetchArt(id);reloadLyrics();
    }
    void changeQuality(int tier){
        if(ready&&!switching)handoff.cancel();
        lib.prefer=Math.max(1,Math.min(3,tier));checkpoint(false);
        if(!lib.now().playable())return;
        if(offline()&&online){pendingSeek=pos();requested=isPlaying();handoff.cancel();releasePlayer();}
        if(!ready&&!requested&&StreamCache.get(lib.now())==null&&QualityPlan.options(lib,lib.now(),Prefs.get(this).globalSourceOrder).isEmpty()){
            handoff.cancel();activeSourceLabel="未找到可用的本地文件";actualDetails="";refresh();return;
        }
        handoff.begin(ready&&player!=null);refresh();
    }
    private Toast qualityToast;
    void changedQuality(boolean ok){
        switching=false;
        String text=!ok?"切换失败，已保留当前音源":actualTier==lib.prefer?"已使用 "+QualityPlan.NAMES[actualTier]:
            QualityPlan.NAMES[lib.prefer]+" 暂不可用，使用 "+QualityPlan.NAMES[actualTier];
        if(qualityToast!=null)qualityToast.cancel();
        qualityToast=Toast.makeText(this,text,Toast.LENGTH_SHORT);qualityToast.show();refresh();
        if(playing)handoff.preload();
    }
    void accountChanged(long revision){
        if(playbackAccount==revision)return;
        playbackAccount=revision;
        handoff.cancel();stopWarm();reloadLyrics();
        if(online||requested){
            int keep=pos();boolean run=isPlaying();releasePlayer();pendingSeek=keep;
            if(run)play(lib.current,keep);else refresh();
        }else if(playing)handoff.preload();
    }
    void soundChanged(){
        rack.save();rack.bind(player);rack.volume(player,duck);
        if(!switching&&ready){handoff.cancel();handoff.preload();}
        refresh();
    }
    void unavailable(){
        completion.unavailable();
        lib.shuffle.cancelMove();
        metrics.fail(requestId,handoff.lastError.contains("超时")?PlaybackMetrics.Failure.TIMEOUT:PlaybackMetrics.Failure.SOURCE);
        final long failedRequest=requestId;
        boolean skip=requested&&rack.profile.skip&&++failed<lib.queue.size();
        if (skip && lib.mode == 2) {
            int id = lib.shuffle.afterFailure(lib, next ->
                !offline() || !next.files.isEmpty() || StreamCache.get(next) != null);
            if (id >= 0) {
                main.post(() -> {
                    if (requestId == failedRequest && requested && !dead && player == null && lib.queue.contains(id))
                        startTrack(id, 0);
                });
                return;
            }
        } else if(skip){
            int i=lib.queue.indexOf(lib.current);
            for(int j=1;j<lib.queue.size();j++){
                int id=lib.queue.get((i+j)%lib.queue.size());
                Song next=lib.songs.get(id);
                if(next.playable()&&(!offline()||!next.files.isEmpty()||StreamCache.get(next)!=null)){
                    main.post(()->{if(requestId==failedRequest&&requested&&!dead&&player==null)startTrack(id,0);});
                    return;
                }
            }
        }
        actualDetails="";actualTier=0;
        String detail=handoff.lastError;
        activeSourceLabel=offline()?"未找到可用的本地文件":(detail==null||detail.isEmpty()?"暂无可用音源":detail);
        pause();Toast.makeText(this,activeSourceLabel,Toast.LENGTH_LONG).show();refresh();
    }
    void adopt(MediaPlayer mp,QualityPlan.Choice c,String label,String details,int tier,boolean hot,boolean gapless){
        adopt(mp,c,label,details,tier,hot,gapless,false);
    }
    void adopt(MediaPlayer mp, QualityPlan.Choice c, String label, String details, int tier,
               boolean hot, boolean gapless, boolean toggled) {
        MediaPlayer old=player;
        boolean run=isPlaying();
        boolean wasTogether = together;
        together = mp instanceof TogetherPlayer;
        if (wasTogether && !together && !toggled)
            Toast.makeText(this, "当前音源不支持一起听，已恢复原声", Toast.LENGTH_SHORT).show();
        usb.reset();
        seeking=false;
        if(old!=null){listen(true);if(playing)log.sample(pos(),true);old.setOnCompletionListener(null);handoff.releaseActive(old);}
        player=mp;seekUntil=0;ready=true;playing=false;requested=run;failed=0;
        usb.observe(mp);usingCache=c.index==-100;
        online=c.provider!=0;lib.activeFile=Math.max(0,c.index);
        actualTier=tier;actualDetails=details;activeSourceLabel=label;
        try{
            for(MediaPlayer.TrackInfo t:mp.getTrackInfo()){
                if(t.getTrackType()!=MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO||t.getFormat()==null)continue;
                FileRef report=StreamCache.describe(t.getFormat(),"",0,0);
                if(report.rate>0)actualDetails=report.details();
                break;
            }
        }catch(RuntimeException ignored){}
        final long id=requestId;
        mp.setOnInfoListener((m,what,extra)->{
            if(player!=m||requestId!=id||!playing)return false;
            if(what==MediaPlayer.MEDIA_INFO_BUFFERING_START||what==MediaPlayer.MEDIA_INFO_BUFFERING_END){
                buffering=what==MediaPlayer.MEDIA_INFO_BUFFERING_START;
                if(buffering)listen(true);else anchorListen();
                metrics.buffering(id,buffering);
                if(buffering&&!switching)handoff.cancel();
                if(!buffering&&playing&&!switching)handoff.preload();
                if(session.isActive())publish();
                return true;
            }
            return false;
        });
        mp.setOnErrorListener((m,a,b)->{
            if(player==m){
                journal.meter.sample(-1,SystemClock.elapsedRealtime(),true);
                observeEnd(m, true);
                Diagnostics.Reason reason;
                switch (b) {
                    case MediaPlayer.MEDIA_ERROR_TIMED_OUT: reason = Diagnostics.Reason.TIMEOUT; break;
                    case MediaPlayer.MEDIA_ERROR_IO: reason = Diagnostics.Reason.IO; break;
                    case MediaPlayer.MEDIA_ERROR_MALFORMED:
                    case MediaPlayer.MEDIA_ERROR_UNSUPPORTED: reason = Diagnostics.Reason.DECODE; break;
                    default: reason = Diagnostics.Reason.OTHER;
                }
                Diagnostics.PROCESS.record(Diagnostics.Site.PLAYER, reason);
                int resumeFrom=lastPosition;
                requested=isPlaying();
                boolean reconnect=online&&!offline()&&recoveries++==0;
                metrics.buffering(id,true);
                handoff.cancel();releasePlayer();pendingSeek=resumeFrom;
                if(!requested){metrics.end(id);refresh();return true;}
                publish();
                if(reconnect)handoff.begin(false);else handoff.recover();
            }
            return true;
        });
        mp.setOnSeekCompleteListener(m->{if(m==player){seekUntil=0;seeking=false;anchorListen();if(playing){log.start(pos());if(!switching)handoff.preload();}refresh();}});
        mp.setOnCompletionListener(m->{
            if(m!=player||!playing)return;
            observeEnd(m, false);
            if(journal.active())journal.meter.end(decodedPosition(),SystemClock.elapsedRealtime(),lib.mode==1);
            log.sample(duration(),true);
            if(lib.mode==1){seekInternal(0);if(playing)startReady();return;}
            next(1);
        });
        if(!gapless && !toggled)rack.bind(mp);
        buffering=false;metrics.buffering(requestId,false);
        if(run)startReady(!hot&&!gapless&&rack.profile.fade);else{rack.volume(mp,duck);if(session.isActive())publish();else refresh();}
        if (toggled) refresh();
        else if(hot)changedQuality(true);
        else if(!gapless&&run&&rack.profile.fade)fadeIn(mp,0);
    }
    private void fadeIn(MediaPlayer mp,int step){
        if(mp!=player||!playing||rack.direct||handoff.togetherPending())return;
        rack.volume(mp,duck*(step/12f));
        if(step<12)main.postDelayed(()->fadeIn(mp,step+1),16);
    }
    // The library canonicalizes a song by its platform ID. Unrelated titles never share
    // a network lock, even when their cache keys have the same hash suffix.
    private void stopWarm(){
        main.removeCallbacks(lookAhead);
        if(warmRequest!=null)warmRequest.cancel();
        if(warmJob!=null)warmJob.cancel(true);
        warmJob=null;warmRequest=null;warming=null;
    }
    private void stopLyric(){
        if(lyricRequest!=null)lyricRequest.cancel();
        if(lyricJob!=null)lyricJob.cancel(true);
        lyricRequest=null;lyricJob=null;lyricsLoading=false;
    }
    private void warmNext(){
        if(dead||!playing||buffering||offline()||lib.mode!=0||lib.queue.size()<2)return;
        if(!switching)handoff.preload();
        Song next=lib.songs.get(lib.adjacent(1));
        if(next==lib.now()||next.demo())return;
        CoverLoader.requestSongCover(next);
        if(!next.lyricUri.isEmpty()||!next.hasOnline()||Lyrics.getCached(StreamCache.key(next))!=null)return;
        if(next==warming&&warmJob!=null&&!warmJob.isDone())return;
        if(warming==lib.now()&&lyricsLoading)return;
        stopWarm();
        warming=next;
        warmRequest=new NetworkGate.Scope();
        warmJob=lyricWork.submit(warmRequest.wrap(()->lyricSheet(next)));
    }
    private Lyrics.Sheet lyricSheet(Song song){
        String key=StreamCache.key(song);
        if(key.isEmpty())return Lyrics.EMPTY;
        synchronized(song){
            Lyrics.Sheet result=Lyrics.getCached(key);
            if(result!=null&&!result.isEmpty())return result;
            File folder=StreamCache.get(song)==null?getCacheDir():getFilesDir();
            android.util.AtomicFile file=new android.util.AtomicFile(new File(folder,"text_"+key+".lrcbin"));
            try(DataInputStream in=new DataInputStream(file.openRead())){
                result=Lyrics.readCache(in);Lyrics.putCached(key,result);return result;
            }catch(Exception ignored){}
            if(offline()||Thread.currentThread().isInterrupted())return Lyrics.EMPTY;
            AuthManager auth=AuthManager.get(this);
            result=song.neteaseId>0?Netease.fetchLyrics(song.neteaseId,auth.cookie(OnlineTrack.Platform.NETEASE)):Lyrics.EMPTY;
            if(result.isEmpty()&&!song.qqMid.isEmpty()&&!offline()&&!Thread.currentThread().isInterrupted())
                result=QqMusic.lyrics(song.qqMid,auth.cookie(OnlineTrack.Platform.QQ));
            if(!result.isEmpty()){
                Lyrics.putCached(key,result);
                FileOutputStream raw=null;
                try{
                    raw=file.startWrite();
                    DataOutputStream out=new DataOutputStream(new BufferedOutputStream(raw));
                    Lyrics.writeCache(out,result);
                    out.flush();file.finishWrite(raw);
                }catch(Exception e){if(raw!=null)file.failWrite(raw);}
            }
            return result;
        }
    }
    void prefetchLyrics(Song song){
        if(dead||!song.lyricUri.isEmpty())return;
        maintenance.execute(NetworkGate.scoped(()->{
            synchronized(song){
                String name="text_"+StreamCache.key(song)+".lrcbin";
                File from=new File(getCacheDir(),name),to=new File(getFilesDir(),name);
                if(!to.exists())from.renameTo(to);
                if(!to.exists())lyricSheet(song);
            }
        }));
    }
    void reloadLyrics(){
        stopLyric();
        final int token=++playToken;final Song s=lib.now();
        main.removeCallbacks(lookAhead);
        if(s!=warming||offline())stopWarm();
        activeLyrics=Lyrics.EMPTY;activeLyricsSongId=s.neteaseId;guide=false;
        final String uri=s.lyricUri;
        if(uri.isEmpty()&&s.demo()){
            activeLyrics=Lyrics.guide(s.art);guide=true;refresh();return;
        }
        if(uri.isEmpty()&&!s.hasOnline()){refresh();return;}
        if(uri.isEmpty()){
            Lyrics.Sheet hit=Lyrics.getCached(StreamCache.key(s));
            if(hit!=null&&!hit.isEmpty()){activeLyrics=hit;refresh();return;}
        }
        lyricsLoading=true;refresh();
        lyricRequest=new NetworkGate.Scope();
        lyricJob=lyricWork.submit(lyricRequest.wrap(()->{
            Lyrics.Sheet result=Lyrics.EMPTY;
            if(!uri.isEmpty()){
                try(InputStream in=getContentResolver().openInputStream(Uri.parse(uri));ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    int n;byte[] b=new byte[8192];
                    while((n=in.read(b))>0){if(Thread.currentThread().isInterrupted())return;if(out.size()+n>1048576)throw new IOException();out.write(b,0,n);}
                    result=Lyrics.parse(out.toString("UTF-8").replace("\ufeff",""));
                }catch(Exception ignored){}
            }else try{result=lyricSheet(s);}catch(Exception ignored){}
            Lyrics.Sheet sheet=result;
            main.post(()->{
                if(token!=playToken||lib.now()!=s||dead)return;
                lyricsLoading=false;
                activeLyrics=sheet==null?Lyrics.EMPTY:sheet;
                if(activeLyrics.isEmpty()&&!uri.isEmpty())Toast.makeText(this,"歌词未读到，请重新选择 UTF-8 文件",Toast.LENGTH_SHORT).show();
                refresh();
            });
        }));
    }
    long cacheSizeBytes(){
        long sum=SegmentSource.diskBytes(getCacheDir());
        File[] files=getCacheDir().listFiles();
        if(files!=null)for(File f:files)if(f.isFile()&&f.getName().startsWith("online_stream_"))sum+=f.length();
        File covers=new File(getCacheDir(),"covers");
        File[] cfiles=covers.listFiles();
        if(cfiles!=null)for(File f:cfiles)if(f.isFile())sum+=f.length();
        return sum;
    }
    long offlineAudioBytes(){
        return StreamCache.totalBytes(this);
    }
    int clearStreamCache(){
        int count=SegmentSource.clearDisk(getCacheDir());
        File[] files=getCacheDir().listFiles();
        if(files!=null){
            for(File f:files){
                if(f.isFile()&&f.getName().startsWith("online_stream_")&&f.delete())count++;
            }
        }
        File covers=new File(getCacheDir(),"covers");
        File[] cfiles=covers.listFiles();
        if(cfiles!=null)for(File f:cfiles)if(f.isFile()&&f.delete())count++;
        CoverLoader.clearFailed();
        return count;
    }
    void cacheSong(Song s){downloads.start(s,DownloadOptions.Quality.values()[lib.prefer]);}
    private void promote(){
        session.setActive(true);
        if(!foreground){
            try{
                Intent svc=new Intent(this,Playback.class);
                if(Build.VERSION.SDK_INT>=26)startForegroundService(svc);else startService(svc);
            }catch(RuntimeException ignored){}
            try{startForeground(NOTE,notification());foreground=true;}catch(RuntimeException ignored){}
        }
    }
    private void startReady(){startReady(false);}
    private void startReady(boolean fade){
        if(player==null)return;
        try{
            rack.volume(player,fade?0:duck);
            if(!player.isPlaying())player.start();
            metrics.started(requestId);
            if(manager!=null&&manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
                Toast.makeText(this,"提示：当前媒体音量为 0，请按音量 + 键调大",Toast.LENGTH_SHORT).show();
            }
        }catch(RuntimeException e){metrics.fail(requestId,PlaybackMetrics.Failure.START);pause();return;}
        playing=true;requested=false;lastPosition=pos();log.start(lastPosition);anchorListen();usb.apply(player);
        main.removeCallbacks(lookAhead);main.postDelayed(lookAhead,1800);
        if(lib.mode==2)lib.shuffle.started(lib);
        if(lib.history.isEmpty()||lib.history.get(0)!=lib.current)lib.remember(lib.current);
        main.removeCallbacks(heartbeat);main.postDelayed(heartbeat,5000);
        checkpoint(false);publish();if(!switching)handoff.preload();
    }
    private void pauseInternal(boolean abandon){
        lib.shuffle.cancelMove();
        stopWarm();buffering=false;metrics.buffering(requestId,false);
        requested=false;interrupted=false;
        if(playing&&ready&&player!=null)try{player.pause();}catch(Exception ignored){}
        listen(true);journal.flush();
        log.sample(pos(),true);playing=false;usb.reset();main.removeCallbacks(heartbeat);checkpoint(false);
        handoff.cancel();
        if(focusRegistered&&abandon){manager.abandonAudioFocusRequest(focus);hasFocus=focusRegistered=false;duck=1;}
        if(session.isActive())publish();
        if(foreground&&abandon){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;}
    }
    void pause(){pauseInternal(true);}
    private void releasePlayer(){
        listen(true);seeking=false;
        log.sample(pos(),true);usb.reset();usingCache=false;
        main.removeCallbacks(heartbeat);seekUntil=0;
        ready=false;playing=false;buffering=false;
        MediaPlayer prior=player;player=null;if(prior!=null)handoff.releaseActive(prior);
        online=false;rack.detach();
    }
    private void finishPlayback(){
        handoff.sampleTraffic();metrics.end(requestId);
        playToken++;stopLyric();
        handoff.cancel();pause();releasePlayer();journal.meter.reset();pendingSeek=0;checkpoint(false);session.setActive(false);
        getSystemService(NotificationManager.class).cancel(NOTE);stopSelf();
        if(changed!=null)changed.run();
    }
    private PendingIntent openApp(){
        return PendingIntent.getActivity(this,0,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
    }
    private PendingIntent command(String action){
        int code="prev".equals(action)?1:"toggle".equals(action)?2:"next".equals(action)?3:4;
        return PendingIntent.getService(this,code,new Intent(this,Playback.class).setAction(action),PendingIntent.FLAG_IMMUTABLE);
    }
    private Bitmap image(){
        Song s=lib.now();return s.demo()?album[Math.max(0,Math.min(3,s.art))]:Files.art.get(s);
    }
    private Notification notification(){
        Song s=lib.now();
        return new Notification.Builder(this,CHANNEL).setContentTitle(s.name).setContentText(s.artist)
            .setSmallIcon(android.R.drawable.ic_media_play).setLargeIcon(image()).setContentIntent(openApp())
            .setDeleteIntent(command("stop")).setOnlyAlertOnce(true).setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken()).setShowActionsInCompactView(0,1,2))
            .addAction(android.R.drawable.ic_media_previous,"上一首",command("prev"))
            .addAction(isPlaying()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,isPlaying()?"暂停":"播放",command("toggle"))
            .addAction(android.R.drawable.ic_media_next,"下一首",command("next")).build();
    }
    private void publish(){
        Song s=lib.now();
        int st=buffering?PlaybackState.STATE_BUFFERING:playing?PlaybackState.STATE_PLAYING:requested?PlaybackState.STATE_BUFFERING:PlaybackState.STATE_PAUSED;
        publishedArt=image();
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,s.name)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,s.artist).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,publishedArt)
            .putLong(MediaMetadata.METADATA_KEY_DURATION,duration()).build());
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PLAY_PAUSE|
                PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP)
            .setState(st,pos(),playing&&!buffering?1f:0f).build());
        getSystemService(NotificationManager.class).notify(NOTE,notification());
        if(changed!=null)changed.run();
    }
    @Override public void onDestroy(){
        dead=true;stopLyric();stopWarm();changed=null;CoverLoader.detach(coverNotify);downloads.close();lyricWork.shutdownNow();maintenance.shutdownNow();
        try{unregisterReceiver(unplug);}catch(IllegalArgumentException ignored){}
        if(focusRegistered)manager.abandonAudioFocusRequest(focus);
        ++playToken;checkpoint(false);handoff.cancel();releasePlayer();journal.close();handoff.close();main.removeCallbacksAndMessages(null);session.release();getSystemService(NotificationManager.class).cancel(NOTE);
        super.onDestroy();
    }
}
