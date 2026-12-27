package studio.flow;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import studio.flow.Library.FileRef;
import studio.flow.Library.Song;

/** Runs playlist downloads and NCM decryption in a dataSync foreground service. */
public final class DownloadService extends Service {
    private static final String CHANNEL="flow-download";
    private static final int NOTE=20;
    private static final String ACTION_PLAYLIST="studio.flow.action.DOWNLOAD_PLAYLIST";
    private static final String ACTION_NCM="studio.flow.action.DECRYPT_NCM";
    private static final String EXTRA_URL="url",EXTRA_COOKIE="cookie",EXTRA_TREE="tree",EXTRA_URIS="uris",EXTRA_GEN="gen";

    static volatile boolean running;
    static volatile int generation;
    static volatile int handled;
    static volatile int progress,progressTotal;
    static volatile String taskTitle="",status="",report="",reportTitle="";
    static volatile ArrayList<Song> results=new ArrayList<>();
    private final Object completion=new Object();
    private NotificationManager notifications;

    static synchronized boolean startPlaylist(Context ctx,String url,String cookie,Uri tree){
        if(running)return false;
        generation++;
        begin("网易云歌单下载");
        Intent i=new Intent(ctx,DownloadService.class).setAction(ACTION_PLAYLIST)
            .putExtra(EXTRA_URL,url).putExtra(EXTRA_COOKIE,cookie).putExtra(EXTRA_TREE,tree.toString());
        return launch(ctx,i);
    }

    static synchronized boolean startNcm(Context ctx,ArrayList<Uri> uris,Uri tree){
        if(running)return false;
        generation++;
        begin("解密 NCM 文件");
        Intent i=new Intent(ctx,DownloadService.class).setAction(ACTION_NCM)
            .putParcelableArrayListExtra(EXTRA_URIS,uris).putExtra(EXTRA_TREE,tree.toString());
        return launch(ctx,i);
    }

    private static void begin(String title){
        running=true;progress=0;progressTotal=0;taskTitle=title;status="准备中…";report="";reportTitle=title;results=new ArrayList<>();
    }

    private static boolean launch(Context ctx,Intent i){
        i.putExtra(EXTRA_GEN,generation);
        try{
            if(Build.VERSION.SDK_INT>=26)ctx.startForegroundService(i);else ctx.startService(i);
            return true;
        }catch(Exception e){
            running=false;reportTitle="无法开始任务";report="系统不允许启动后台下载："+friendly(e);
            return false;
        }
    }

    @Override public void onCreate(){
        super.onCreate();
        notifications=getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"歌单下载与解密",NotificationManager.IMPORTANCE_LOW));
    }

    @Override public IBinder onBind(Intent intent){return null;}

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null||intent.getIntExtra(EXTRA_GEN,-1)!=generation){stopSelf();return START_NOT_STICKY;}
        startForeground(NOTE,notification());
        final int gen=generation;
        final Intent work=intent;
        new Thread(()->execute(gen,work),"flow-download").start();
        return START_NOT_STICKY;
    }

    private void execute(int gen,Intent intent){
        try{
            if(ACTION_PLAYLIST.equals(intent.getAction()))doPlaylist(gen,intent);
            else if(ACTION_NCM.equals(intent.getAction()))doNcm(gen,intent);
            else throw new IOException("未知任务");
        }catch(Throwable t){
            if(gen==generation)reportTitle=taskTitle+"失败";
            if(gen==generation)report=friendly(t);
        }finally{
            synchronized(completion){
                if(gen==generation){
                    if(report==null||report.isEmpty())report="任务已结束";
                    running=false;
                    try{notifications.cancel(NOTE);}catch(Exception ignored){}
                    stopForeground(STOP_FOREGROUND_REMOVE);
                    stopSelf();
                }
            }
        }
    }

    private void doPlaylist(int gen,Intent intent)throws Exception{
        String url=intent.getStringExtra(EXTRA_URL);
        String cookie=PlaylistLink.cookie(intent.getStringExtra(EXTRA_COOKIE));
        Uri tree=Uri.parse(intent.getStringExtra(EXTRA_TREE));
        update(gen,"正在读取歌单…",0,0);
        Netease.Playlist playlist=Netease.playlist(url,cookie);
        int count=playlist.tracks.size();
        Files.Tree folder=new Files.Tree(getContentResolver(),tree);
        int ok=0,exists=0,failed=0;
        ArrayList<String> failures=new ArrayList<>();
        for(int i=0;i<count;i++){
            if(gen!=generation)return;
            Netease.Track track=playlist.tracks.get(i);
            update(gen,"下载中 "+(i+1)+"/"+count+" · "+shortName(track.name),i,count);
            String base=Files.safeName(String.format(Locale.ROOT,"%04d %s",i+1,(track.artist.isEmpty()?"":track.artist+" - ")+track.name),110);
            if(folder.containsBase(base)){exists++;continue;}
            File temp=null;
            Ncm.Result ncm=null;
            try{
                Netease.Source source=Netease.resolve(track,cookie);
                temp=File.createTempFile("flow-dl-",".part",getCacheDir());
                Netease.download(source.url,"",temp);
                File audio=temp;
                if(Ncm.isNcm(temp)){
                    try(InputStream in=new FileInputStream(temp)){ncm=Ncm.decrypt(in,getCacheDir(),track.name);}
                    audio=ncm.file;
                }
                String ext=Ncm.sniff(audio);
                if(ext.isEmpty())throw new IOException("下载内容不是可识别的音频");
                String name=base+"."+ext;
                if(folder.contains(name)){exists++;continue;}
                Uri out=folder.write(name,Ncm.mime(ext),audio);
                results.add(saved(out,track.name,track.artist,track.album,track.durationMs,Library.NETEASE,ext));
                ok++;
            }catch(Exception e){
                failed++;failures.add(track.name+"："+friendly(e));
            }finally{
                if(temp!=null)temp.delete();
                if(ncm!=null&&ncm.file!=null)ncm.file.delete();
            }
        }
        reportTitle="歌单下载完成";
        String subject="歌单「"+playlist.name+"」";
        if(playlist.declaredTotal>count)subject+="（共 "+playlist.declaredTotal+" 首，本次处理前 "+count+" 首）";
        report=summary(subject,ok,exists,failed,failures);
    }

    private void doNcm(int gen,Intent intent)throws Exception{
        ArrayList<Uri> uris=intent.getParcelableArrayListExtra(EXTRA_URIS);
        if(uris==null||uris.isEmpty())throw new IOException("没有选择 NCM 文件");
        Uri tree=Uri.parse(intent.getStringExtra(EXTRA_TREE));
        Files.Tree folder=new Files.Tree(getContentResolver(),tree);
        int ok=0,failed=0;
        ArrayList<String> failures=new ArrayList<>();
        for(int i=0;i<uris.size();i++){
            if(gen!=generation)return;
            Uri uri=uris.get(i);
            String label=Files.name(getContentResolver(),uri);
            update(gen,"解密中 "+(i+1)+"/"+uris.size()+" · "+shortName(label),i,uris.size());
            Ncm.Result result=null;
            try(InputStream in=getContentResolver().openInputStream(uri)){
                if(in==null)throw new IOException("无法读取文件");
                result=Ncm.decrypt(in,getCacheDir(),label);
                String base=Files.safeName((result.artist.isEmpty()?"":result.artist+" - ")+result.title,110);
                String name=folder.unique(base,result.ext);
                Uri out=folder.write(name,Ncm.mime(result.ext),result.file);
                results.add(saved(out,result.title,result.artist,result.album,result.durationMs,Library.NETEASE,result.ext));
                ok++;
            }catch(Exception e){
                failed++;failures.add(label+"："+friendly(e));
            }finally{
                if(result!=null&&result.file!=null)result.file.delete();
            }
        }
        reportTitle="NCM 解密完成";
        report=summary("NCM 文件",ok,0,failed,failures);
    }

    private Song saved(Uri out,String title,String artist,String album,int durationMs,int origin,String ext){
        Song song=null;
        try{song=Files.read(this,out);}catch(Exception ignored){}
        if(song==null){
            song=new Song(title,artist,album,durationMs,-1,origin|Library.LOCAL);
            song.files.add(new FileRef(out.toString(),Ncm.mime(ext),0,0,0));
        }else{
            if(title!=null&&!title.isEmpty())song.name=title;
            if(artist!=null&&!artist.isEmpty())song.artist=artist;
            if(album!=null&&!album.isEmpty())song.album=album;
            if(durationMs>0)song.time=durationMs;
            song.origins|=origin|Library.LOCAL;
        }
        return song;
    }

    private static String summary(String subject,int ok,int exists,int failed,ArrayList<String> failures){
        StringBuilder b=new StringBuilder();
        b.append(subject).append("：成功 ").append(ok).append(" 首");
        if(exists>0)b.append("，已存在 ").append(exists).append(" 首");
        if(failed>0)b.append("，失败 ").append(failed).append(" 首");
        b.append("。\n文件已保存到所选文件夹并加入资料库。");
        if(!failures.isEmpty()){
            b.append("\n\n未完成：\n");
            for(int i=0;i<Math.min(8,failures.size());i++)b.append("· ").append(failures.get(i)).append('\n');
            if(failures.size()>8)b.append("… 另有 ").append(failures.size()-8).append(" 首\n");
        }
        return b.toString().trim();
    }

    private void update(int gen,String message,int current,int total){
        if(gen!=generation)return;
        status=message;progress=current;progressTotal=total;
        try{notifications.notify(NOTE,notification());}catch(Exception ignored){}
    }

    private Notification notification(){
        Intent open=new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pending=PendingIntent.getActivity(this,0,open,PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(taskTitle)
            .setContentText(status).setContentIntent(pending).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false);
        if(progressTotal>0)builder.setProgress(progressTotal,Math.max(0,Math.min(progressTotal,progress)),false);
        else builder.setProgress(0,0,true);
        return builder.build();
    }

    private static String shortName(String name){
        if(name==null)return "";
        name=name.trim();
        return name.length()>15?name.substring(0,14)+"…":name;
    }

    private static String friendly(Throwable t){
        String message=t==null?"":t.getMessage();
        if(message==null||message.trim().isEmpty())message=t.getClass().getSimpleName();
        message=message.replace('\n',' ').replace('\r',' ').trim();
        return message.length()>140?message.substring(0,138)+"…":message;
    }

    @Override public void onDestroy(){
        synchronized(completion){
            if(running){running=false;reportTitle=taskTitle;report="下载任务被系统中断，已保存的文件会保留。";}
        }
        super.onDestroy();
    }
}
