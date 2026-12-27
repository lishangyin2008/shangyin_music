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
    private static final ExecutorService ONLINE_POOL=Executors.newSingleThreadExecutor();

    Library lib;
    Runnable changed;
    volatile String activeSourceLabel="";
    volatile Lyrics.Sheet activeLyrics=Lyrics.EMPTY;
    volatile long activeLyricsSongId=-1;
    volatile boolean cachingCurrent;
    private final java.util.concurrent.atomic.AtomicBoolean cacheCancel=new java.util.concurrent.atomic.AtomicBoolean(false);
    private volatile int playToken;
    private MediaSession session;
    MediaPlayer player;
    private FileInputStream activeFd;
    final Handoff handoff=new Handoff(this);
    void attachFd(FileInputStream fd){
        closeActiveFd();
        activeFd=fd;
    }
    private void closeActiveFd(){
        if(activeFd!=null){try{activeFd.close();}catch(Exception ignored){}activeFd=null;}
    }
    AudioRack rack;
    boolean online,switching,guide;
    float duck=1;
    int actualTier,failed;
    private long seekUntil;
    String actualDetails="";
    private AudioManager manager;
    private AudioFocusRequest focus;
    AudioAttributes attrs;
    private static final String STREAM_UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    boolean ready,requested,playing,interrupted,hasFocus,foreground;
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
        AuthManager.get(this);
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
                if(change==AudioManager.AUDIOFOCUS_GAIN){
                    duck=1;rack.volume(player,duck);
                    if(interrupted){interrupted=false;resume();}
                }else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){
                    duck=.22f;rack.volume(player,duck);
                }else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){
                    boolean active=isPlaying();pauseInternal(false);interrupted=active;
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
        for(int i:lib.deck)if(i!=lib.current)fetchArt(i);
        CoverLoader.init(this,()->main.post(()->{if(changed!=null)changed.run();}));
        trackMetadata(lib.current);
    }
    private void updateDefaultSourceLabel(){
        Song s=lib.now();
        activeSourceLabel=s.demo()?"内置试听":s.files.isEmpty()?(s.hasOnline()?"在线音源":"仅清单"):"本地播放";
    }
    void fetchArt(int id){
        if(id<0||id>=lib.songs.size())return;
        Song s=lib.songs.get(id);
        if(s.demo()||Files.art.get(s)!=null)return;
        if(!s.files.isEmpty()){
            String uri=s.files.get(0).uri;
            Files.worker.execute(()->{Files.loadCover(this,s,uri);main.post(()->{if(changed!=null)changed.run();});});
        }else if(offline())return;
        else if((s.coverUrl!=null&&s.coverUrl.startsWith("https://"))||s.neteaseId>0){
            final String knownUrl=s.coverUrl;
            final long nid=s.neteaseId;
            Files.worker.execute(()->{
                HttpURLConnection conn=null;
                try{
                    if(offline())return;
                    String url=knownUrl;
                    if((url==null||!url.startsWith("https://"))&&nid>0){
                        String cookie=AuthManager.get(Playback.this).cookie(OnlineTrack.Platform.NETEASE);
                        url=Netease.fetchTrackCover(nid,cookie);
                        if(url.startsWith("https://")){s.coverUrl=url;}
                    }
                    if(offline()||url==null||!url.startsWith("https://"))return;
                    conn=(HttpURLConnection)new URL(url).openConnection();
                    conn.setConnectTimeout(8000);conn.setReadTimeout(10000);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("User-Agent",STREAM_UA);
                    conn.setRequestProperty("Referer","https://music.163.com/");
                    if(conn.getResponseCode()!=200)return;
                    try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                        byte[] buf=new byte[8192];int n;
                        while((n=in.read(buf))>0){out.write(buf,0,n);if(out.size()>4*1024*1024)return;}
                        byte[] raw=out.toByteArray();
                        BitmapFactory.Options op=new BitmapFactory.Options();op.inJustDecodeBounds=true;
                        BitmapFactory.decodeByteArray(raw,0,raw.length,op);
                        op.inJustDecodeBounds=false;op.inSampleSize=1;
                        while(Math.max(op.outWidth,op.outHeight)/op.inSampleSize>640)op.inSampleSize*=2;
                        Bitmap bm=BitmapFactory.decodeByteArray(raw,0,raw.length,op);
                        if(bm!=null)Files.art.put(s,bm);
                    }
                    main.post(()->{if(changed!=null)changed.run();});
                }catch(Exception ignored){}
                finally{if(conn!=null)conn.disconnect();}
            });
        }
    }
    boolean offline(){return Prefs.get(this).globalSourceOrder==3;}
    void refresh(){if(changed!=null)changed.run();}
    void store(){checkpoint(true);}
    private void checkpoint(boolean structure){
        lib.resumeMs=Math.max(0,pos());
        CatalogDb.get(this).save(lib,structure);
    }
    private final Runnable heartbeat=new Runnable(){
        public void run(){if(playing){checkpoint(false);main.postDelayed(this,10000);}}
    };
    boolean isPlaying(){return playing||requested;}
    int duration(){
        if(ready&&player!=null)try{return Math.max(1,player.getDuration());}catch(Exception ignored){}
        return Math.max(1,lib.now().time);
    }
    int pos(){
        if(ready&&SystemClock.uptimeMillis()<seekUntil)return pendingSeek;
        if(ready&&player!=null)try{return player.getCurrentPosition();}catch(Exception ignored){}
        return pendingSeek;
    }
    void seek(int ms){
        pendingSeek=Math.min(Math.max(ms,0),duration());
        if(ready&&player!=null)try{seekUntil=SystemClock.uptimeMillis()+350;player.seekTo(pendingSeek,MediaPlayer.SEEK_CLOSEST);}catch(IllegalStateException ignored){}
        lib.resumeMs=pendingSeek;CatalogDb.get(this).save(lib,false);
        if(session.isActive())publish();else refresh();
    }
    void next(int by){play(lib.adjacent(by));}
    void toggle(){if(isPlaying())pause();else resume();}
    private void resume(){
        interrupted=false;
        if(player==null){play(lib.current,pendingSeek);return;}
        requested=true;promote();
        if(!getFocus()){pause();return;}
        if(ready)startReady();else publish();
    }
    private boolean getFocus(){
        if(!hasFocus)hasFocus=manager.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if(!hasFocus)Toast.makeText(this,"音频被占用，请稍后再试",Toast.LENGTH_SHORT).show();
        return hasFocus;
    }
    void play(int id){play(id,0);}
    void play(int id,int startPos){
        failed=0;startTrack(id,startPos);
    }
    void startTrack(int id,int startPos){
        if(id<0||id>=lib.songs.size()||!lib.songs.get(id).playable())return;
        handoff.cancel();releasePlayer();requested=true;interrupted=false;
        pendingSeek=Math.max(0,startPos);lib.current=id;lib.activeFile=0;
        if(!lib.queue.contains(id)){lib.queue.add(id);lib.queueVersion++;}
        trackMetadata(id);
        promote();
        if(!getFocus()){pause();return;}
        publish();handoff.begin(false);
    }
    void trackMetadata(int id){
        updateDefaultSourceLabel();
        actualTier=0;actualDetails="";
        fetchArt(id);reloadLyrics();
    }
    void changeQuality(int tier){
        lib.prefer=Math.max(1,Math.min(3,tier));checkpoint(false);
        if(!lib.now().playable())return;
        if(offline()&&online){pendingSeek=pos();requested=isPlaying();handoff.cancel();releasePlayer();}
        if(!ready&&!requested&&QualityPlan.options(lib,lib.now(),Prefs.get(this).globalSourceOrder).isEmpty()){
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
    void soundChanged(){
        rack.save();rack.bind(player);rack.volume(player,duck);
        if(!switching&&ready){handoff.cancel();handoff.preload();}
        refresh();
    }
    void unavailable(){
        boolean skip=requested&&rack.profile.skip&&++failed<lib.queue.size();
        if(skip){
            int i=lib.queue.indexOf(lib.current);
            for(int j=1;j<lib.queue.size();j++){
                int id=lib.queue.get((i+j)%lib.queue.size());
                if(lib.songs.get(id).playable()){startTrack(id,0);return;}
            }
        }
        actualDetails="";actualTier=0;
        String detail=handoff.lastError;
        activeSourceLabel=offline()?"未找到可用的本地文件":(detail==null||detail.isEmpty()?"暂无可用音源":detail);
        pause();Toast.makeText(this,activeSourceLabel,Toast.LENGTH_LONG).show();refresh();
    }
    void adopt(MediaPlayer mp,QualityPlan.Choice c,String label,String details,int tier,boolean hot,boolean gapless){
        MediaPlayer old=player;
        boolean run=isPlaying();
        if(old!=null){old.setOnCompletionListener(null);old.release();}
        player=mp;seekUntil=0;ready=true;playing=false;requested=run;failed=0;
        online=c.provider!=0;lib.activeFile=Math.max(0,c.index);
        actualTier=tier;actualDetails=details;activeSourceLabel=label;
        mp.setOnErrorListener((m,a,b)->{
            if(player==m){pendingSeek=pos();requested=isPlaying();handoff.cancel();releasePlayer();handoff.recover();}
            return true;
        });
        mp.setOnSeekCompleteListener(m->{if(m==player){seekUntil=0;refresh();}});
        mp.setOnCompletionListener(m->{
            if(m!=player)return;
            if(lib.mode==1){seek(0);if(playing)startReady();return;}
            if(!handoff.takeNext())next(1);
        });
        if(!gapless)rack.bind(mp);
        if(run)startReady(!hot&&!gapless&&rack.profile.fade);else{rack.volume(mp,duck);if(session.isActive())publish();else refresh();}
        if(hot)changedQuality(true);
        else if(!gapless&&run&&rack.profile.fade)fadeIn(mp,0);
    }
    private void fadeIn(MediaPlayer mp,int step){
        if(mp!=player||!playing)return;
        rack.volume(mp,duck*(step/12f));
        if(step<12)main.postDelayed(()->fadeIn(mp,step+1),16);
    }
    void reloadLyrics(){
        final int token=++playToken;final Song s=lib.now();
        activeLyrics=Lyrics.EMPTY;activeLyricsSongId=s.neteaseId;guide=false;
        final String uri=s.lyricUri;
        if(uri.isEmpty()&&s.demo()){
            activeLyrics=Lyrics.guide(s.art);guide=true;refresh();return;
        }
        if(uri.isEmpty()&&(offline()||s.neteaseId<=0))return;
        Files.worker.execute(()->{
            Lyrics.Sheet result=Lyrics.EMPTY;
            if(!uri.isEmpty()){
                try(InputStream in=getContentResolver().openInputStream(Uri.parse(uri));ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    int n;byte[] b=new byte[8192];
                    while((n=in.read(b))>0){if(out.size()+n>1048576)throw new IOException();out.write(b,0,n);}
                    result=Lyrics.parse(out.toString("UTF-8").replace("\ufeff",""));
                }catch(Exception ignored){}
            }else if(!offline())result=Netease.fetchLyrics(s.neteaseId,AuthManager.get(this).cookie(OnlineTrack.Platform.NETEASE));
            Lyrics.Sheet sheet=result;
            main.post(()->{
                if(token!=playToken||lib.now()!=s)return;
                activeLyrics=sheet==null?Lyrics.EMPTY:sheet;
                if(activeLyrics.isEmpty()&&!uri.isEmpty())Toast.makeText(this,"歌词未读到，请重新选择 UTF-8 文件",Toast.LENGTH_SHORT).show();
                refresh();
            });
        });
    }
    long cacheSizeBytes(){
        long sum=0;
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
        int count=0;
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
    /** 播放页菜单一键缓存当前歌曲（仅处理平台允许返回的普通完整音频）。 */
    void cacheCurrentSong(Runnable onDone){
        cacheSong(lib.now(),onDone);
    }
    /** 缓存指定在线歌曲到应用私有离线目录（不影响当前正在播放的曲目）。 */
    void cacheSong(final Song s,Runnable onDone){
        if(s==null)return;
        if(s.demo()||!s.files.isEmpty()){
            main.post(()->Toast.makeText(this,"已在本地，无需缓存",Toast.LENGTH_SHORT).show());
            return;
        }
        if(StreamCache.isCached(this,s)){
            main.post(()->Toast.makeText(this,"本曲已缓存到本地",Toast.LENGTH_SHORT).show());
            return;
        }
        if(offline()){
            main.post(()->Toast.makeText(this,"当前为仅本地离线模式",Toast.LENGTH_SHORT).show());
            return;
        }
        if(cachingCurrent){
            main.post(()->Toast.makeText(this,"正在缓存当前歌曲…",Toast.LENGTH_SHORT).show());
            return;
        }
        if(s.neteaseId<=0&&(s.qqMid==null||s.qqMid.isEmpty())){
            main.post(()->Toast.makeText(this,"当前歌曲暂无可缓存的在线源",Toast.LENGTH_SHORT).show());
            return;
        }
        cachingCurrent=true;
        cacheCancel.set(false);
        final Prefs prefs=Prefs.get(this);
        final DownloadOptions.Quality q=DownloadOptions.Quality.values()[Math.max(1,Math.min(3,lib.prefer))];
        final String taskId=(s.neteaseId>0?"ne:"+s.neteaseId:"qq:"+s.qqMid)+":cache:"+q.apiLevel;
        final DownloadQueue.Task task=new DownloadQueue.Task(taskId);
        task.trackId=s.neteaseId;
        task.title=s.name;
        task.artist=s.artist;
        task.qualityKey=q.apiLevel;
        task.formatKey="original";
        task.state=DownloadQueue.RUNNING;
        task.progress=10;
        task.message="解析音源";
        if(prefs.downloadQueue.find(taskId)==null)prefs.downloadQueue.restoreTask(task);
        else prefs.downloadQueue.update(taskId,DownloadQueue.RUNNING,10,"解析音源");
        prefs.saveQueue();
        refresh();
        Files.worker.execute(()->{
            File temp=null;
            String toastMsg="缓存失败";
            try{
                String url="";
                String ext="mp3";
                int usedPlatform=0;
                if(s.neteaseId>0&&prefs.globalSourceOrder!=2){
                    String cookie=AuthManager.get(Playback.this).cookie(OnlineTrack.Platform.NETEASE);
                    Netease.Track nt=new Netease.Track();nt.id=s.neteaseId;nt.name=s.name;
                    Netease.Source ns=Netease.resolveForPlayback(nt,cookie,q);
                    url=ns.url;ext=ns.type;usedPlatform=1;
                }
                if(url.isEmpty()&&s.qqMid!=null&&!s.qqMid.isEmpty()){
                    String cookie=AuthManager.get(Playback.this).cookie(OnlineTrack.Platform.QQ);
                    url=QqMusic.resolveUrl(s.qqMid,cookie);ext="m4a";usedPlatform=2;
                }
                if(url.isEmpty()&&s.neteaseId>0){
                    String cookie=AuthManager.get(Playback.this).cookie(OnlineTrack.Platform.NETEASE);
                    Netease.Track nt=new Netease.Track();nt.id=s.neteaseId;nt.name=s.name;
                    Netease.Source ns=Netease.resolveForPlayback(nt,cookie,q);
                    url=ns.url;ext=ns.type;usedPlatform=1;
                }
                if(url.isEmpty())throw new IOException("当前无可用的完整直链");
                prefs.downloadQueue.update(taskId,DownloadQueue.RUNNING,45,"下载中");
                prefs.saveQueue();
                main.post(this::refresh);
                temp=File.createTempFile("flow-cache-",".part",getCacheDir());
                StreamCache.downloadToTemp(Playback.this,url,usedPlatform,temp,cacheCancel);
                String sniff=MediaKind.sniff(temp);
                String finalExt=sniff.isEmpty()?ext:sniff;
                StreamCache.saveFrom(Playback.this,s,temp,finalExt);
                prefs.downloadQueue.update(taskId,DownloadQueue.DONE,100,"已缓存 · "+finalExt.toUpperCase(Locale.ROOT));
                toastMsg="已缓存「"+s.name+"」("+finalExt.toUpperCase(Locale.ROOT)+")";
            }catch(Exception e){
                if(temp!=null)temp.delete();
                String em=e.getMessage()==null?"无法下载完整音频":e.getMessage();
                prefs.downloadQueue.update(taskId,DownloadQueue.FAILED,0,em);
                toastMsg="缓存未完成："+em;
            }finally{
                cachingCurrent=false;
                prefs.saveQueue();
                final String msg=toastMsg;
                main.post(()->{
                    Toast.makeText(Playback.this,msg,Toast.LENGTH_SHORT).show();
                    refresh();
                    if(onDone!=null)onDone.run();
                });
            }
        });
    }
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
            player.start();
            if(manager!=null&&manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
                Toast.makeText(this,"提示：当前媒体音量为 0，请按音量 + 键调大",Toast.LENGTH_SHORT).show();
            }
        }catch(RuntimeException e){pause();return;}
        playing=true;requested=false;
        if(lib.history.isEmpty()||lib.history.get(0)!=lib.current)lib.remember(lib.current);
        main.removeCallbacks(heartbeat);main.postDelayed(heartbeat,10000);
        checkpoint(false);publish();if(!switching)handoff.preload();
    }
    private void pauseInternal(boolean abandon){
        requested=false;interrupted=false;
        if(playing&&ready&&player!=null)try{player.pause();}catch(Exception ignored){}
        playing=false;main.removeCallbacks(heartbeat);checkpoint(false);
        if(ready&&!switching)handoff.cancel();
        if(hasFocus&&abandon){manager.abandonAudioFocusRequest(focus);hasFocus=false;}
        if(session.isActive())publish();
        if(foreground&&abandon){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;}
    }
    void pause(){pauseInternal(true);}
    private void releasePlayer(){
        main.removeCallbacks(heartbeat);seekUntil=0;
        ready=false;playing=false;
        MediaPlayer prior=player;player=null;if(prior!=null)try{prior.release();}catch(Exception ignored){}
        closeActiveFd();
        online=false;rack.detach();
    }
    private void finishPlayback(){
        playToken++;
        handoff.cancel();pause();releasePlayer();pendingSeek=0;checkpoint(false);session.setActive(false);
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
        int st=playing?PlaybackState.STATE_PLAYING:requested?PlaybackState.STATE_BUFFERING:PlaybackState.STATE_PAUSED;
        session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,s.name)
            .putString(MediaMetadata.METADATA_KEY_ARTIST,s.artist).putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,image())
            .putLong(MediaMetadata.METADATA_KEY_DURATION,duration()).build());
        session.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PLAY_PAUSE|
                PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_SEEK_TO|PlaybackState.ACTION_STOP)
            .setState(st,pos(),playing?1f:0f).build());
        getSystemService(NotificationManager.class).notify(NOTE,notification());
        if(changed!=null)changed.run();
    }
    @Override public void onDestroy(){
        changed=null;try{unregisterReceiver(unplug);}catch(IllegalArgumentException ignored){}
        if(hasFocus)manager.abandonAudioFocusRequest(focus);
        ++playToken;checkpoint(false);handoff.close();main.removeCallbacksAndMessages(null);releasePlayer();session.release();getSystemService(NotificationManager.class).cancel(NOTE);
        super.onDestroy();
    }
}
