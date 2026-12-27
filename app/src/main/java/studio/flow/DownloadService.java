package studio.flow;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import studio.flow.Library.FileRef;
import studio.flow.Library.Song;

/** Runs playlist downloads (with auto NCM decryption & format conversion) and NCM decryption in a dataSync foreground service. */
public final class DownloadService extends Service {
    private static final String CHANNEL="flow-download";
    private static final int NOTE=20;
    private static final String ACTION_PLAYLIST="studio.flow.action.DOWNLOAD_PLAYLIST";
    private static final String ACTION_NCM="studio.flow.action.DECRYPT_NCM";
    private static final String ACTION_CANCEL="studio.flow.action.CANCEL_DOWNLOAD";
    private static final String ACTION_PAUSE="studio.flow.action.PAUSE_DOWNLOAD";
    private static final String EXTRA_URL="url",EXTRA_COOKIE="cookie",EXTRA_TREE="tree",EXTRA_URIS="uris",EXTRA_GEN="gen";
    private static final String EXTRA_QUALITY="quality",EXTRA_FORMAT="format",EXTRA_AUTO_NCM="auto_ncm";

    private static final Object STATE_LOCK=new Object();
    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean CANCEL=new AtomicBoolean(false);
    private static final AtomicBoolean PAUSE=new AtomicBoolean(false);

    static volatile boolean running;
    static volatile boolean paused;
    static volatile int generation;
    static volatile int handled;
    static volatile int progress,progressTotal;
    static volatile String taskTitle="",status="",report="",reportTitle="";
    private static ArrayList<Song> results=new ArrayList<>();
    private final Object completion=new Object();
    private NotificationManager notifications;

    static ArrayList<Song> takeResults(){
        synchronized(STATE_LOCK){
            ArrayList<Song> copy=results;
            results=new ArrayList<>();
            return copy;
        }
    }

    private static void addResult(Song song){
        if(song==null)return;
        synchronized(STATE_LOCK){results.add(song);}
    }

    static synchronized boolean startPlaylist(Context ctx,String url,String cookie,Uri tree,
                                              DownloadOptions.Quality quality,DownloadOptions.Format format,boolean autoNcm){
        if(running)return false;
        CANCEL.set(false);PAUSE.set(false);paused=false;
        generation++;
        begin("网易云歌单下载");
        Intent i=new Intent(ctx,DownloadService.class).setAction(ACTION_PLAYLIST)
            .putExtra(EXTRA_URL,url).putExtra(EXTRA_COOKIE,cookie).putExtra(EXTRA_TREE,tree.toString())
            .putExtra(EXTRA_QUALITY,quality.apiLevel).putExtra(EXTRA_FORMAT,format.key)
            .putExtra(EXTRA_AUTO_NCM,autoNcm);
        return launch(ctx,i);
    }

    static synchronized boolean startNcm(Context ctx,ArrayList<Uri> uris,Uri tree){
        if(running)return false;
        CANCEL.set(false);PAUSE.set(false);paused=false;
        generation++;
        begin("解密 NCM 文件");
        Intent i=new Intent(ctx,DownloadService.class).setAction(ACTION_NCM)
            .putParcelableArrayListExtra(EXTRA_URIS,uris).putExtra(EXTRA_TREE,tree.toString());
        return launch(ctx,i);
    }

    static void requestPauseToggle(Context ctx){
        boolean next=!PAUSE.get();
        PAUSE.set(next);paused=next;
        Prefs.get(ctx).downloadQueue.setPausedAll(next);
        Prefs.get(ctx).saveQueue();
        status=next?"已暂停（当前曲目结束后生效）":"已继续下载…";
    }

    static void requestCancel(Context ctx){
        CANCEL.set(true);PAUSE.set(false);paused=false;
        status="正在取消…";
        try{ctx.startService(new Intent(ctx,DownloadService.class).setAction(ACTION_CANCEL));}catch(RuntimeException ignored){}
    }

    private static void begin(String title){
        synchronized(STATE_LOCK){results=new ArrayList<>();}
        running=true;progress=0;progressTotal=0;taskTitle=title;status="准备中…";report="";reportTitle=title;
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
        if(intent!=null&&ACTION_CANCEL.equals(intent.getAction())){
            CANCEL.set(true);PAUSE.set(false);paused=false;
            status="正在取消…";
            return START_NOT_STICKY;
        }
        if(intent!=null&&ACTION_PAUSE.equals(intent.getAction())){
            requestPauseToggle(this);
            return START_NOT_STICKY;
        }
        if(intent==null||intent.getIntExtra(EXTRA_GEN,-1)!=generation){stopSelf();return START_NOT_STICKY;}
        startForeground(NOTE,notification());
        final int gen=generation;
        final Intent work=intent;
        WORKER.execute(()->execute(gen,work));
        return START_NOT_STICKY;
    }

    @Override public void onTimeout(int startId,int fgsType){
        CANCEL.set(true);
        Prefs.get(this).downloadQueue.pauseActiveOnStop();
        Prefs.get(this).saveQueue();
        synchronized(completion){
            if(running){
                generation++;
                running=false;
                reportTitle=taskTitle;
                report="后台运行时间已达系统上限，已暂停；已保存的文件会保留。";
                try{notifications.cancel(NOTE);}catch(Exception ignored){}
                stopForeground(STOP_FOREGROUND_REMOVE);
                stopSelf();
            }
        }
    }

    private void execute(int gen,Intent intent){
        try{
            if(ACTION_PLAYLIST.equals(intent.getAction()))doPlaylist(gen,intent);
            else if(ACTION_NCM.equals(intent.getAction()))doNcm(gen,intent);
            else throw new IOException("未知任务");
        }catch(Throwable t){
            if(gen==generation){
                reportTitle=CANCEL.get()?taskTitle+"已取消":taskTitle+"失败";
                report=CANCEL.get()?"任务已取消，已保存的文件会保留。":friendly(t);
            }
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
        DownloadOptions.Quality targetQuality=DownloadOptions.Quality.fromKey(intent.getStringExtra(EXTRA_QUALITY));
        DownloadOptions.Format targetFormat=DownloadOptions.Format.fromKey(intent.getStringExtra(EXTRA_FORMAT));
        boolean autoNcm=intent.getBooleanExtra(EXTRA_AUTO_NCM,true);

        update(gen,"正在读取歌单…",0,0);
        Netease.Playlist playlist=Netease.playlist(url,cookie);
        int count=playlist.tracks.size();
        Prefs prefs=Prefs.get(this);
        DownloadQueue dq=prefs.downloadQueue;
        for(Netease.Track tr:playlist.tracks){
            dq.upsertTrack(tr.id,tr.name,tr.artist,url,targetQuality,targetFormat,autoNcm);
        }
        prefs.saveQueue();
        Files.Tree folder=new Files.Tree(getContentResolver(),tree);
        Set<String> seenIds=State.loadDownloadedIds(this);
        int ok=0,exists=0,failed=0,canceled=0,ncmCount=0,convertedCount=0,fallbackCount=0,lossyKeptCount=0;
        ArrayList<String> failures=new ArrayList<>();
        ArrayList<String> samples=new ArrayList<>();

        for(int i=0;i<count;i++){
            while(PAUSE.get()&&!CANCEL.get()&&gen==generation){
                status="已暂停 "+i+"/"+count+"（点继续恢复）";
                try{Thread.sleep(350);}catch(InterruptedException ignored){break;}
            }
            if(gen!=generation||CANCEL.get()){canceled=count-i;break;}
            Netease.Track track=playlist.tracks.get(i);
            String taskId="ne:"+track.id+":"+targetFormat.key+":"+targetQuality.apiLevel;
            dq.update(taskId,DownloadQueue.RUNNING,10,"解析地址");
            prefs.saveQueue();
            update(gen,"下载中 "+(i+1)+"/"+count+" · "+shortName(track.name),i,count);
            String trackKey=DownloadOptions.dedupeKey(track.id,targetFormat,targetQuality);
            String base=Files.safeName(String.format(Locale.ROOT,"%04d %s",i+1,(track.artist.isEmpty()?"":track.artist+" - ")+track.name),110);
            boolean fileExists=targetFormat==DownloadOptions.Format.ORIGINAL
                ?folder.containsBase(base)
                :folder.contains(base+"."+targetFormat.ext);
            if(seenIds.contains(trackKey)||fileExists){
                exists++;
                dq.update(taskId,DownloadQueue.DONE,100,"已存在");
                continue;
            }

            File temp=null,converted=null;
            Ncm.Result ncm=null;
            try{
                Netease.Source source=Netease.resolve(track,cookie,targetQuality,targetFormat);
                if(source.fellBack)fallbackCount++;
                if(CANCEL.get()){canceled=count-i;dq.update(taskId,DownloadQueue.CANCELLED,0,"已取消");break;}
                dq.update(taskId,DownloadQueue.RUNNING,40,"下载中");
                temp=File.createTempFile("flow-dl-",".part",getCacheDir());
                Netease.download(source.url,"",temp,CANCEL);
                File audio=temp;
                boolean wasNcm=false;
                if(Ncm.isNcm(temp)){
                    if(!autoNcm)throw new IOException("返回为 NCM 文件（已关闭自动解密）");
                    dq.update(taskId,DownloadQueue.RUNNING,70,"解密 NCM");
                    update(gen,"解密 NCM "+(i+1)+"/"+count+" · "+shortName(track.name),i,count);
                    try(InputStream in=new FileInputStream(temp)){ncm=Ncm.decrypt(in,getCacheDir(),track.name);}
                    audio=ncm.file;
                    wasNcm=true;
                    ncmCount++;
                }
                String ext=Ncm.sniff(audio);
                if(ext.isEmpty())throw new IOException("下载内容不是可识别的音频");
                String finalExt=ext;
                boolean wasConverted=false;
                boolean keptLossy=false;

                if(targetFormat!=DownloadOptions.Format.ORIGINAL&&!ext.equals(targetFormat.ext)){
                    if(targetFormat==DownloadOptions.Format.FLAC&&DownloadOptions.isLossyExt(ext)){
                        // 严格遵守“缺档不假升无损”原则，诚实保留原生格式
                        keptLossy=true;
                        lossyKeptCount++;
                    }else{
                        dq.update(taskId,DownloadQueue.RUNNING,82,"转码中");
                        update(gen,"转码 "+targetFormat.ext.toUpperCase(Locale.ROOT)+" "+(i+1)+"/"+count+" · "+shortName(track.name),i,count);
                        converted=AudioTranscoder.convert(audio,targetFormat.ext,targetQuality.targetMp3Kbps,
                            track.name,track.artist,track.album,getCacheDir(),CANCEL);
                        audio=converted;
                        finalExt=targetFormat.ext;
                        wasConverted=true;
                        convertedCount++;
                    }
                }

                String name=base+"."+finalExt;
                if(folder.contains(name)){
                    exists++;State.recordDownloadedId(this,trackKey);
                    dq.update(taskId,DownloadQueue.DONE,100,"已存在");
                    continue;
                }
                Uri out=folder.write(name,Ncm.mime(finalExt),audio);
                addResult(saved(out,track.name,track.artist,track.album,track.durationMs,Library.NETEASE,finalExt));
                State.recordDownloadedId(this,trackKey);
                seenIds.add(trackKey);
                dq.update(taskId,DownloadQueue.DONE,100,finalExt.toUpperCase(Locale.ROOT));
                ok++;
                if(samples.size()<6){
                    StringBuilder note=new StringBuilder();
                    note.append(shortName(track.name)).append(" → ").append(finalExt.toUpperCase(Locale.ROOT));
                    note.append("（").append(DownloadOptions.levelLabel(source.level));
                    if(source.br>0&&!wasConverted)note.append(" ").append(source.br/1000).append("k");
                    if(wasConverted&&"mp3".equals(finalExt))note.append(" → ").append(targetQuality.targetMp3Kbps).append("k");
                    if(wasNcm)note.append("·已解NCM");
                    if(keptLossy)note.append("·未伪升无损");
                    note.append("）");
                    samples.add(note.toString());
                }
            }catch(Exception e){
                if(CANCEL.get()){canceled=count-i;dq.update(taskId,DownloadQueue.CANCELLED,0,"已取消");break;}
                String em=friendly(e);
                dq.update(taskId,DownloadQueue.FAILED,0,em);
                failed++;failures.add(track.name+"："+em);
            }finally{
                if(temp!=null)temp.delete();
                if(converted!=null)converted.delete();
                if(ncm!=null&&ncm.file!=null)ncm.file.delete();
            }
        }
        if(canceled>0)dq.pauseActiveOnStop();
        prefs.saveQueue();
        reportTitle=canceled>0?"歌单下载已取消":"歌单下载完成";
        String subject="歌单「"+playlist.name+"」["+targetQuality.label+" → "+targetFormat.label+"]";
        if(playlist.declaredTotal>count)subject+="（共 "+playlist.declaredTotal+" 首，本次处理前 "+count+" 首）";
        report=summary(subject,ok,exists,failed,canceled,ncmCount,convertedCount,fallbackCount,lossyKeptCount,samples,failures);
    }

    private void doNcm(int gen,Intent intent)throws Exception{
        ArrayList<Uri> uris=intent.getParcelableArrayListExtra(EXTRA_URIS);
        if(uris==null||uris.isEmpty())throw new IOException("没有选择 NCM 文件");
        Uri tree=Uri.parse(intent.getStringExtra(EXTRA_TREE));
        Files.Tree folder=new Files.Tree(getContentResolver(),tree);
        int ok=0,failed=0,canceled=0;
        ArrayList<String> failures=new ArrayList<>();
        ArrayList<String> samples=new ArrayList<>();
        for(int i=0;i<uris.size();i++){
            if(gen!=generation||CANCEL.get()){canceled=uris.size()-i;break;}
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
                addResult(saved(out,result.title,result.artist,result.album,result.durationMs,Library.NETEASE,result.ext));
                ok++;
                if(samples.size()<6)samples.add(shortName(result.title)+" → "+result.ext.toUpperCase(Locale.ROOT));
            }catch(Exception e){
                failed++;failures.add(label+"："+friendly(e));
            }finally{
                if(result!=null&&result.file!=null)result.file.delete();
            }
        }
        reportTitle=canceled>0?"NCM 解密已取消":"NCM 解密完成";
        report=summary("NCM 文件",ok,0,failed,canceled,ok,0,0,0,samples,failures);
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

    private static String summary(String subject,int ok,int exists,int failed,int canceled,
                                  int ncmCount,int convertedCount,int fallbackCount,int lossyKeptCount,
                                  ArrayList<String> samples,ArrayList<String> failures){
        StringBuilder b=new StringBuilder();
        b.append(subject).append("：成功 ").append(ok).append(" 首");
        if(ncmCount>0)b.append("，自动解 NCM ").append(ncmCount).append(" 首");
        if(convertedCount>0)b.append("，格式转换 ").append(convertedCount).append(" 首");
        if(fallbackCount>0)b.append("，音质回退 ").append(fallbackCount).append(" 首");
        if(lossyKeptCount>0)b.append("，保留有损未伪升 ").append(lossyKeptCount).append(" 首");
        if(exists>0)b.append("，已存在 ").append(exists).append(" 首");
        if(failed>0)b.append("，失败 ").append(failed).append(" 首");
        if(canceled>0)b.append("，未处理 ").append(canceled).append(" 首");
        b.append("。\n文件已保存到所选文件夹并加入资料库。");
        if(!samples.isEmpty()){
            b.append("\n\n输出示例：\n");
            for(String s:samples)b.append("· ").append(s).append('\n');
        }
        if(!failures.isEmpty()){
            b.append("\n未完成：\n");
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
        PendingIntent pending=PendingIntent.getActivity(this,10,open,PendingIntent.FLAG_IMMUTABLE);
        PendingIntent cancelPending=PendingIntent.getService(this,11,
            new Intent(this,DownloadService.class).setAction(ACTION_CANCEL),PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(taskTitle)
            .setContentText(status).setContentIntent(pending).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,"取消",cancelPending);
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
            if(running){CANCEL.set(true);running=false;reportTitle=taskTitle;report="下载任务被系统中断，已保存的文件会保留。";}
        }
        super.onDestroy();
    }
}
