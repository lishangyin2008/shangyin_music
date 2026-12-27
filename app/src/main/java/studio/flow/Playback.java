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
import java.util.*;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;

/** The main looper owns playback. Only granted documents and packaged audio can be opened. */
public final class Playback extends Service {
    static final String CHANNEL="flow-playback";
    static final int NOTE=10;
    Library lib;
    Runnable changed;
    private MediaSession session;
    private MediaPlayer player;
    private AudioManager manager;
    private AudioFocusRequest focus;
    private AudioAttributes attrs;
    private boolean ready,requested,playing,interrupted,hasFocus,foreground;
    private int pendingSeek;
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
        super.onCreate();lib=State.load(this);
        try(java.io.InputStream input=getAssets().open("covers.png")){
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
        session=new MediaSession(this,"Flow");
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
    }
    void fetchArt(int id){
        Song s=lib.songs.get(id);if(s.demo()||!s.playable())return;
        String uri=s.files.get(0).uri;
        Files.worker.execute(()->{Files.loadCover(this,s,uri);main.post(()->{if(changed!=null)changed.run();});});
    }
    void store(){State.save(this,lib);}
    boolean isPlaying(){return playing||requested;}
    int duration(){
        if(ready&&player!=null)try{return Math.max(1,player.getDuration());}catch(Exception ignored){}
        return lib.now().time;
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
        releasePlayer();requested=true;interrupted=false;pendingSeek=Math.max(0,startPos);
        lib.current=id;lib.activeFile=0;
        if(!lib.queue.contains(id))lib.queue.add(id);
        fetchArt(id);
        promote();
        if(!getFocus()){pause();return;}
        attempt(lib.candidates(lib.now()),0);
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
    private void attempt(ArrayList<Integer> order,int k){
        releasePlayer();
        if(k>=order.size()){
            finishPlayback();
            Toast.makeText(this,"本地版本均不可用，请重新选择文件",Toast.LENGTH_LONG).show();return;
        }
        Song s=lib.now();lib.activeFile=order.get(k);
        FileRef file=s.files.get(lib.activeFile);
        final MediaPlayer mp=new MediaPlayer();player=mp;
        Runnable fail=()->{if(mp==player)attempt(order,k+1);};
        mp.setAudioAttributes(attrs);
        mp.setOnErrorListener((m,what,extra)->{main.post(fail);return true;});
        mp.setOnPreparedListener(m->{
            if(mp!=player)return;
            ready=true;s.time=duration();
            if(pendingSeek>0)seek(pendingSeek);
            if(requested)startReady();else publish();
        });
        mp.setOnCompletionListener(m->{
            if(m!=player||!ready||!playing)return;
            if(lib.mode==1)play(lib.current);else next(1);
        });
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
    private void startReady(){
        try{player.setVolume(1,1);player.start();}catch(RuntimeException e){pause();return;}
        playing=true;requested=false;lib.remember(lib.current);store();publish();
    }
    private void pauseInternal(boolean abandon){
        requested=false;interrupted=false;
        if(playing&&ready)try{player.pause();}catch(Exception ignored){}
        playing=false;
        if(hasFocus&&abandon){manager.abandonAudioFocusRequest(focus);hasFocus=false;}
        if(session.isActive())publish();
        if(foreground&&abandon){stopForeground(STOP_FOREGROUND_DETACH);foreground=false;}
    }
    void pause(){pauseInternal(true);}
    private void releasePlayer(){
        ready=false;playing=false;
        MediaPlayer prior=player;player=null;if(prior!=null)prior.release();
    }
    private void finishPlayback(){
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
        Song s=lib.now();return s.demo()?album[s.art]:Files.art.get(s);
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
