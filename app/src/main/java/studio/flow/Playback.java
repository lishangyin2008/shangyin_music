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
    private volatile int playToken;
    private MediaSession session;
    private MediaPlayer player;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private AudioAttributes attrs;
    private static final String STREAM_UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private boolean ready,requested,playing,interrupted,hasFocus,foreground;
    private int pendingSeek;
    private File streamTempFile;
    private FileInputStream streamTempInput;
    private final Bitmap[] album=new Bitmap[4];
    private final Handler main=new Handler(Looper.getMainLooper());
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
        lib=State.load(this);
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
                    if(ready&&player!=null)try{player.setVolume(1,1);}catch(IllegalStateException ignored){}
                    if(interrupted){interrupted=false;resume();}
                }else if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){
                    if(ready&&player!=null)try{player.setVolume(.22f,.22f);}catch(IllegalStateException ignored){}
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
        for(int i:lib.deck)fetchArt(i);
        if(!lib.deck.contains(lib.current))fetchArt(lib.current);
        updateDefaultSourceLabel();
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
        }else if((s.coverUrl!=null&&s.coverUrl.startsWith("https://"))||s.neteaseId>0){
            final String knownUrl=s.coverUrl;
            final long nid=s.neteaseId;
            Files.worker.execute(()->{
                HttpURLConnection conn=null;
                try{
                    String url=knownUrl;
                    if((url==null||!url.startsWith("https://"))&&nid>0){
                        String cookie=AuthManager.get(Playback.this).cookie(OnlineTrack.Platform.NETEASE);
                        url=Netease.fetchTrackCover(nid,cookie);
                        if(url.startsWith("https://")){s.coverUrl=url;}
                    }
                    if(url==null||!url.startsWith("https://"))return;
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
    void store(){State.save(this,lib);}
    boolean isPlaying(){return playing||requested;}
    int duration(){
        if(ready&&player!=null)try{return Math.max(1,player.getDuration());}catch(Exception ignored){}
        return Math.max(1,lib.now().time);
    }
    int pos(){
        if(ready&&player!=null)try{return player.getCurrentPosition();}catch(Exception ignored){}
        return pendingSeek;
    }
    void seek(int ms){
        pendingSeek=Math.min(Math.max(ms,0),duration());
        if(ready&&player!=null)try{player.seekTo(pendingSeek,MediaPlayer.SEEK_CLOSEST);}catch(IllegalStateException ignored){}
        if(session.isActive())publish();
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
        if(id<0||id>=lib.songs.size()||!lib.songs.get(id).playable())return;
        final int token=++playToken;
        releasePlayer();requested=true;interrupted=false;pendingSeek=Math.max(0,startPos);
        lib.current=id;lib.activeFile=0;
        if(!lib.queue.contains(id))lib.queue.add(id);
        fetchArt(id);
        fetchLyricsFor(token,lib.now());
        promote();
        if(!getFocus()){pause();return;}
        Song s=lib.now();
        int effOrder=effectiveSourceOrder(s);
        // 仅本地离线模式不发起在线请求
        if(effOrder==3){
            attemptLocal(token,lib.candidates(s),0,false);
        }else if((effOrder==1||effOrder==2)&&s.hasOnline()){
            ArrayList<MusicProvider> ordered=buildOnlineProviders(s,effOrder);
            if(!ordered.isEmpty()){
                attemptOnlineProviders(token,s,ordered,0,"");
                return;
            }
            attemptLocal(token,lib.candidates(s),0,true);
        }else{
            attemptLocal(token,lib.candidates(s),0,true);
        }
    }
    /** 将单曲 bitmask 偏好 (2=本地,4=网易云,8=QQ) 与全局枚举 (0=自动,1=网易云,2=QQ,3=仅本地) 统一归一化。 */
    private int effectiveSourceOrder(Song s){
        if(s!=null&&s.preferredSource!=0){
            if(s.preferredSource==Library.NETEASE)return 1;
            if(s.preferredSource==Library.QQ)return 2;
            if(s.preferredSource==Library.LOCAL)return 3;
        }
        return Prefs.get(this).globalSourceOrder;
    }
    void fetchLyricsFor(final int token,final Song s){
        activeLyrics=Lyrics.EMPTY;
        activeLyricsSongId=s==null?-1:s.neteaseId;
        if(s==null||s.neteaseId<=0)return;
        final long nid=s.neteaseId;
        final String cookie=AuthManager.get(this).cookie(OnlineTrack.Platform.NETEASE);
        Files.worker.execute(()->{
            Lyrics.Sheet sheet=Netease.fetchLyrics(nid,cookie);
            main.post(()->{
                if(token!=playToken||activeLyricsSongId!=nid)return;
                activeLyrics=sheet==null?Lyrics.EMPTY:sheet;
                if(changed!=null)changed.run();
            });
        });
    }
    long cacheSizeBytes(){
        long sum=0;
        File[] files=getCacheDir().listFiles();
        if(files!=null)for(File f:files)if(f.isFile())sum+=f.length();
        return sum;
    }
    int clearStreamCache(){
        int count=0;
        File[] files=getCacheDir().listFiles();
        if(files!=null){
            for(File f:files){
                if(f.isFile()&&f!=streamTempFile&&f.delete())count++;
            }
        }
        return count;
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
    private void attemptLocal(final int token,final ArrayList<Integer> order,final int k,final boolean allowOnline){
        if(token!=playToken)return;
        releasePlayer();
        Song s=lib.now();
        if(k>=order.size()){
            // 本地文件全部不可用或纯在线条目 → 自动尝试双平台在线音源切换
            if(allowOnline&&s.hasOnline()){
                int eff=effectiveSourceOrder(s);
                attemptOnlineProviders(token,s,buildOnlineProviders(s,eff),0,"");
                return;
            }
            finishPlayback();
            Toast.makeText(this,allowOnline?"本地版本均不可用，请重新选择文件":"仅本地模式下无可用本地音频",Toast.LENGTH_LONG).show();
            return;
        }
        lib.activeFile=order.get(k);
        FileRef file=s.files.get(lib.activeFile);
        activeSourceLabel=s.demo()?"内置试听":"本地播放";
        final MediaPlayer mp=new MediaPlayer();player=mp;
        Runnable fail=()->{if(token==playToken&&mp==player)attemptLocal(token,order,k+1,allowOnline);};
        attachListeners(token,mp,s,fail);
        try{
            if(s.demo()){
                try(AssetFileDescriptor afd=getAssets().openFd(file.uri.substring(6))){
                    mp.setDataSource(afd.getFileDescriptor(),afd.getStartOffset(),afd.getLength());
                }
            }else if(file.uri.startsWith("content://"))mp.setDataSource(this,Uri.parse(file.uri));
            else throw new IllegalArgumentException("Unsupported source");
            mp.prepareAsync();publish();
        }catch(Exception e){main.post(fail);}
    }

    private ArrayList<MusicProvider> buildOnlineProviders(Song s,int effOrder){
        ArrayList<MusicProvider> list=new ArrayList<>(2);
        boolean preferQq=effOrder==2;
        if(preferQq){
            if(s.qqMid!=null&&!s.qqMid.isEmpty())list.add(QqMusic.provider());
            if(s.neteaseId>0)list.add(Netease.provider());
        }else{
            if(s.neteaseId>0)list.add(Netease.provider());
            if(s.qqMid!=null&&!s.qqMid.isEmpty())list.add(QqMusic.provider());
        }
        return list;
    }

    private void attemptOnlineProviders(final int token,final Song s,
                                        final ArrayList<MusicProvider> providers,final int idx,final String lastErr){
        if(token!=playToken)return;
        if(idx>=providers.size()){
            finishPlayback();
            String msg=lastErr.isEmpty()?"在线音源均不可用（可能需要登录/会员或已下架）":"无法播放："+lastErr;
            Toast.makeText(this,msg,Toast.LENGTH_LONG).show();
            return;
        }
        final MusicProvider prov=providers.get(idx);
        final String cookie=AuthManager.get(this).cookie(prov.platform());
        activeSourceLabel=(idx>0?"已切换 ":"正在连接 ")+prov.displayName();
        publish();
        ONLINE_POOL.execute(()->{
            MusicProvider.StreamSource stream=null;
            String err="";
            try{
                OnlineTrack ot=new OnlineTrack();
                ot.title=s.name;ot.artist=s.artist;ot.album=s.album;ot.durationMs=s.time;
                ot.neteaseId=s.neteaseId;ot.qqMid=s.qqMid==null?"":s.qqMid;
                stream=prov.resolve(ot,cookie,"exhigh","mp3");
            }catch(Exception e){
                err=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
            }
            final MusicProvider.StreamSource resolved=stream;
            final String finalErr=err;
            main.post(()->{
                if(token!=playToken)return;
                if(resolved==null||resolved.url.isEmpty()){
                    attemptOnlineProviders(token,s,providers,idx+1,finalErr);
                    return;
                }
                if(idx>0){
                    Toast.makeText(this,"已自动切换至 "+prov.displayName(),Toast.LENGTH_SHORT).show();
                }
                startOnlineUrl(token,s,prov,resolved,providers,idx);
            });
        });
    }

    private void startOnlineUrl(final int token,final Song s,final MusicProvider prov,
                                final MusicProvider.StreamSource stream,
                                final ArrayList<MusicProvider> providers,final int idx){
        if(token!=playToken)return;
        releasePlayer();
        final String baseLabel=prov.displayName()+"在线"+(stream.br>0?" · "+(stream.br/1000)+"k":"");
        activeSourceLabel=baseLabel+" · 连接中";
        final MediaPlayer mp=new MediaPlayer();player=mp;
        final Runnable cacheFallback=()->{
            if(token!=playToken)return;
            if(Prefs.get(Playback.this).weakNetCacheFallback){
                startOnlineCachedFallback(token,s,prov,stream,providers,idx);
            }else{
                attemptOnlineProviders(token,s,providers,idx+1,"音频直连失败（已关闭缓存回退）");
            }
        };
        attachListeners(token,mp,s,baseLabel,cacheFallback);
        try{
            Map<String,String> headers=new HashMap<>();
            headers.put("User-Agent",STREAM_UA);
            headers.put("Referer",prov.platform()==OnlineTrack.Platform.NETEASE?"https://music.163.com/":"https://y.qq.com/");
            // 严禁向 CDN 播放地址发送账号 Cookie
            mp.setDataSource(this,Uri.parse(stream.url),headers);
            mp.prepareAsync();publish();
        }catch(Exception e){main.post(cacheFallback);}
    }

    /** 直连流媒体受代理/CDN 影响出错或无音轨时，自动缓存单曲至私有临时文件后本地解码播放（绝不把 Cookie 传给 CDN）。 */
    private void startOnlineCachedFallback(final int token,final Song s,final MusicProvider prov,
                                           final MusicProvider.StreamSource stream,
                                           final ArrayList<MusicProvider> providers,final int idx){
        if(token!=playToken)return;
        releasePlayer();
        activeSourceLabel=prov.displayName()+" · 缓冲中…";
        publish();
        ONLINE_POOL.execute(()->{
            File tmp=new File(getCacheDir(),"online_stream_"+token+".tmp");
            String err="";
            try{
                if(prov.platform()==OnlineTrack.Platform.NETEASE){
                    Netease.download(stream.url,"",tmp);
                }else{
                    QqMusic.downloadStream(stream.url,tmp);
                }
                if(tmp.length()<1024)throw new IOException("音频文件过小");
            }catch(Exception e){
                err=e.getMessage()==null?"音频缓冲失败":e.getMessage();
                tmp.delete();
            }
            final String finalErr=err;
            main.post(()->{
                if(token!=playToken){tmp.delete();return;}
                if(!finalErr.isEmpty()||!tmp.exists()){
                    attemptOnlineProviders(token,s,providers,idx+1,finalErr);
                    return;
                }
                releasePlayer();
                final String baseLabel=prov.displayName()+"缓存"+(stream.br>0?" · "+(stream.br/1000)+"k":"");
                activeSourceLabel=baseLabel;
                final MediaPlayer mp=new MediaPlayer();player=mp;
                streamTempFile=tmp;
                Runnable fail=()->{
                    if(token==playToken&&mp==player)attemptOnlineProviders(token,s,providers,idx+1,"音频解码失败");
                };
                attachListeners(token,mp,s,baseLabel,fail);
                try{
                    FileInputStream fis=new FileInputStream(tmp);
                    streamTempInput=fis;
                    mp.setDataSource(fis.getFD());
                    mp.prepareAsync();publish();
                }catch(Exception e){main.post(fail);}
            });
        });
    }

    private void attachListeners(final int token,final MediaPlayer mp,final Song s,final Runnable fail){
        attachListeners(token,mp,s,activeSourceLabel,fail);
    }
    private void attachListeners(final int token,final MediaPlayer mp,final Song s,
                                 final String readyLabel,final Runnable fail){
        mp.setAudioAttributes(attrs);
        mp.setOnErrorListener((m,what,extra)->{
            android.util.Log.w("Flow","MediaPlayer error what="+what+" extra="+extra);
            main.post(fail);
            return true;
        });
        mp.setOnInfoListener((m,what,extra)->{
            if(token!=playToken||mp!=player)return false;
            if(what==MediaPlayer.MEDIA_INFO_BUFFERING_START){
                activeSourceLabel="正在缓冲…";if(changed!=null)changed.run();
            }else if(what==MediaPlayer.MEDIA_INFO_BUFFERING_END){
                activeSourceLabel=readyLabel;if(changed!=null)changed.run();
            }
            return false;
        });
        mp.setOnPreparedListener(m->{
            if(token!=playToken||mp!=player)return;
            // 防护：若流媒体无任何音轨信息，视为无效流并回退缓存/下一音源
            try{
                MediaPlayer.TrackInfo[] tracks=mp.getTrackInfo();
                if(tracks!=null&&tracks.length>0){
                    boolean hasAudio=false;
                    for(MediaPlayer.TrackInfo ti:tracks){
                        if(ti.getTrackType()==MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO){hasAudio=true;break;}
                    }
                    if(!hasAudio){main.post(fail);return;}
                }
            }catch(Exception ignored){}
            ready=true;
            activeSourceLabel=readyLabel;
            try{int dur=mp.getDuration();if(dur>0)s.time=dur;}catch(Exception ignored){}
            if(pendingSeek>0)seek(pendingSeek);
            if(requested)startReady();else publish();
        });
        mp.setOnCompletionListener(m->{
            if(token!=playToken||m!=player||!ready||!playing)return;
            if(lib.mode==1)play(lib.current);else next(1);
        });
    }

    private void startReady(){
        if(player==null)return;
        try{
            player.setVolume(1,1);
            player.start();
            if(manager!=null&&manager.getStreamVolume(AudioManager.STREAM_MUSIC)==0){
                Toast.makeText(this,"提示：当前媒体音量为 0，请按音量 + 键调大",Toast.LENGTH_SHORT).show();
            }
        }catch(RuntimeException e){pause();return;}
        playing=true;requested=false;lib.remember(lib.current);store();publish();
    }
    private void pauseInternal(boolean abandon){
        requested=false;interrupted=false;
        if(playing&&ready&&player!=null)try{player.pause();}catch(Exception ignored){}
        playing=false;
        if(hasFocus&&abandon){manager.abandonAudioFocusRequest(focus);hasFocus=false;}
        if(session.isActive())publish();
        if(foreground&&abandon){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;}
    }
    void pause(){pauseInternal(true);}
    private void releasePlayer(){
        ready=false;playing=false;
        MediaPlayer prior=player;player=null;if(prior!=null)try{prior.release();}catch(Exception ignored){}
        if(streamTempInput!=null){try{streamTempInput.close();}catch(IOException ignored){}streamTempInput=null;}
        if(streamTempFile!=null){try{streamTempFile.delete();}catch(Exception ignored){}streamTempFile=null;}
    }
    private void finishPlayback(){
        playToken++;
        pause();releasePlayer();pendingSeek=0;session.setActive(false);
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
        releasePlayer();session.release();getSystemService(NotificationManager.class).cancel(NOTE);
        super.onDestroy();
    }
}
