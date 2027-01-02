package studio.flow;

import android.app.*;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.SystemClock;
import java.util.Objects;

/** Android owns the controls. The service remains the only transport and source of truth. */
final class SystemMedia {
    private final Playback host;
    private final MediaSession session;
    private final PendingIntent open;
    private final int icon;
    private Bitmap original,cover;
    private String uid,title,artist,album;
    private int length,anchor;
    private long anchoredAt;
    private boolean activeControl;

    SystemMedia(Playback owner,MediaSession session,PendingIntent open){
        host=owner;this.session=session;this.open=open;
        int mark=host.getResources().getIdentifier("flow","drawable",host.getPackageName());
        icon=mark==0?android.R.drawable.ic_media_play:mark;
        session.setSessionActivity(open);
    }
    private PendingIntent command(String action){
        // Explicit and immutable. A late pause must never become play after another controller pauses.
        Intent intent=new Intent(host,Playback.class).setAction(action);
        return PendingIntent.getService(host,0,intent,PendingIntent.FLAG_IMMUTABLE);
    }
    boolean artworkChanged(Bitmap source){return original!=source;}
    private void artwork(Bitmap source){
        if(original==source)return;
        original=source;cover=null;
        if(source==null||source.isRecycled())return;
        int w=source.getWidth(),h=source.getHeight(),size=Math.max(w,h);
        cover=size<=320?source:Bitmap.createScaledBitmap(source,Math.max(1,w*320/size),Math.max(1,h*320/size),true);
    }
    private int lastLyrics=-1;
    private int lyricIcon(){
        String name=new String[]{"lyric_off","lyric_on","lyric_lock"}[host.desktop.state()];
        return host.getResources().getIdentifier(name,"drawable",host.getPackageName());
    }
    private String lyricLabel(){
        return new String[]{"开启桌面歌词","关闭桌面歌词","解锁桌面歌词"}[host.desktop.state()];
    }
    private Notification notification(){
        Notification.Builder b=new Notification.Builder(host,Playback.CHANNEL)
            .setCategory(Notification.CATEGORY_TRANSPORT).setOnlyAlertOnce(true).setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setSmallIcon(icon)
            .setContentTitle(title).setContentText(artist).setLargeIcon(cover)
            .setContentIntent(open).setDeleteIntent(command("dismiss"))
            .setStyle(new Notification.MediaStyle().setMediaSession(session.getSessionToken())
                .setShowActionsInCompactView(0,1,2))
            .addAction(android.R.drawable.ic_media_previous,"上一首",command("prev"))
            .addAction(activeControl?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,
                activeControl?"暂停":"播放",command(activeControl?"pause":"play"))
            .addAction(android.R.drawable.ic_media_next,"下一首",command("next"));
        int lyric=lyricIcon();
        if(lyric!=0)b.addAction(lyric,lyricLabel(),command(DesktopLyrics.ACTION));
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
        return b.build();
    }
    private MediaProgress progress(){
        return new MediaProgress(host.ready,host.playing,host.requested,host.buffering,host.duration(),host.pos());
    }
    private void timeline(MediaProgress p,long now){
        long actions=PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_STOP|
            PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE;
        if(!host.lib.queue.isEmpty())actions|=PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS;
        if(p.canSeek)actions|=PlaybackState.ACTION_SEEK_TO;
        int state=p.waiting?PlaybackState.STATE_BUFFERING:
            p.advancing?PlaybackState.STATE_PLAYING:PlaybackState.STATE_PAUSED;
        anchor=p.position;anchoredAt=now;
        PlaybackState.Builder transport=new PlaybackState.Builder().setActions(actions);
        int lyric=lyricIcon();
        if(lyric!=0)transport.addCustomAction(DesktopLyrics.ACTION,lyricLabel(),lyric);
        session.setPlaybackState(transport
            .setState(state,anchor,p.advancing?1f:0f,now).build());
    }
    // Reuse the service heartbeat. No timer, metadata resend or notification churn.
    void correctDrift(){
        if(!session.isActive()||!host.ready||host.buffering)return;
        MediaProgress p=progress();
        long now=SystemClock.elapsedRealtime();
        if(p.drifted(anchor,now-anchoredAt))timeline(p,now);
    }
    void publish(Bitmap source,boolean promote){
        Library.Song song=host.lib.now();
        MediaProgress p=progress();
        boolean changed=original!=source||!Objects.equals(song.uid,uid)||!Objects.equals(song.name,title)
            ||!Objects.equals(song.artist,artist)||!Objects.equals(song.album,album)||length!=p.length;
        if(changed){
            artwork(source);
            uid=song.uid;title=song.name;artist=song.artist;album=song.album;length=p.length;
            MediaMetadata.Builder metadata=new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE,title)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE,title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST,artist)
                .putString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE,artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM,album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION,length);
            if(cover!=null)metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,cover);
            session.setMetadata(metadata.build());
        }
        timeline(p,SystemClock.elapsedRealtime());
        boolean showPause=p.advancing||p.waiting;
        int mode=host.desktop.state();
        boolean update=changed||showPause!=activeControl||mode!=lastLyrics;
        lastLyrics=mode;
        activeControl=showPause;
        if(promote)host.startForeground(Playback.NOTE,notification());
        else if(update)host.getSystemService(NotificationManager.class).notify(Playback.NOTE,notification());
    }
    void stopped(){
        session.setPlaybackState(new PlaybackState.Builder()
            .setState(PlaybackState.STATE_STOPPED,0,0f).build());
        session.setActive(false);
        session.setMetadata(null);
        uid=title=artist=album=null;original=cover=null;length=0;
    }
}
