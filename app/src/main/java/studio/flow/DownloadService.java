package studio.flow;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class DownloadService extends Service {
    private static final String CHANNEL="flow-download";
    private static final int NOTE=20;
    private static final String ACTION_PLAYLIST="studio.flow.action.DOWNLOAD_PLAYLIST";
    private static final String ACTION_CANCEL="studio.flow.action.CANCEL_DOWNLOAD";
    private static final String ACTION_PAUSE="studio.flow.action.PAUSE_DOWNLOAD";
    private static final String EXTRA_URL="url",EXTRA_COOKIE="cookie",EXTRA_TREE="tree",EXTRA_GEN="gen";
    private static final String EXTRA_QUALITY="quality",EXTRA_FORMAT="format";

    private static final ExecutorService WORKER=Executors.newSingleThreadExecutor();
    private static final AtomicBoolean CANCEL=new AtomicBoolean(false);
    private static final AtomicBoolean PAUSE=new AtomicBoolean(false);

    static volatile boolean running;
    static volatile boolean paused;
    static volatile int generation;
    static volatile int handled;
    static volatile int progress,progressTotal;
    static volatile String taskTitle="",status="",report="",reportTitle="";

    private final Object completion=new Object();
    private NotificationManager notifications;

    static synchronized boolean startPlaylist(Context ctx,String url,String cookie,Uri tree,
                                              DownloadOptions.Quality quality,DownloadOptions.Format format){
        return startPlaylist(ctx,url,cookie,tree,quality,format,null);
    }
    static synchronized boolean startPlaylist(Context ctx,String url,String cookie,Uri tree,DownloadOptions.Quality quality,DownloadOptions.Format format,long[] subset){
        if(running||Prefs.get(ctx).globalSourceOrder==3)return false;
        Prefs.get(ctx).downloadQueue.setPausedAllFlag(false);
        CANCEL.set(false);PAUSE.set(false);paused=false;
        generation++;
        begin("网易云歌单下载");
        Intent i=new Intent(ctx,DownloadService.class).setAction(ACTION_PLAYLIST)
            .putExtra(EXTRA_URL,url).putExtra(EXTRA_COOKIE,cookie).putExtra(EXTRA_TREE,tree.toString())
            .putExtra(EXTRA_QUALITY,quality.apiLevel).putExtra(EXTRA_FORMAT,format.key);
        if(subset!=null)i.putExtra("requested",subset);
        return launch(ctx,i);
    }

    static void requestPauseToggle(Context ctx){
        boolean next=!PAUSE.get();
        PAUSE.set(next);paused=next;
        Prefs.get(ctx).downloadQueue.setPausedAll(next);
        Prefs.get(ctx).saveQueue();
        status=next?"已暂停":"已继续下载…";
    }

    private static void markCancelled() {
        // UI cancellation also sends a service intent. Count the transition once.
        if (!CANCEL.getAndSet(true) && running) {
            Diagnostics.PROCESS.record(Diagnostics.Site.QUEUE, Diagnostics.Reason.CANCELLED);
        }
        PAUSE.set(false);
        paused = false;
    }

    static void requestCancel(Context ctx){
        markCancelled();
        status="正在取消…";
        try{ctx.startService(new Intent(ctx,DownloadService.class).setAction(ACTION_CANCEL));}catch(RuntimeException ignored){}
    }

    private static void begin(String title){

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
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,"歌单下载与转码",NotificationManager.IMPORTANCE_LOW));
    }

    @Override public IBinder onBind(Intent intent){return null;}

    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent!=null&&ACTION_CANCEL.equals(intent.getAction())){
            markCancelled();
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
            else throw new IOException("未知任务");
        }catch(Throwable t){
            if(gen==generation){
                reportTitle=CANCEL.get()?taskTitle+"已取消":taskTitle+"失败";
                report=CANCEL.get()?"任务已取消，已保存的文件会保留。":friendly(t);
            }
        }finally{
            if(gen==generation){Prefs pref=Prefs.get(this);pref.downloadQueue.pauseActiveOnStop();pref.saveQueue();}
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

    private static void validateAudio(File file)throws IOException{
        android.media.MediaExtractor extractor=new android.media.MediaExtractor();
        try{
            extractor.setDataSource(file.getAbsolutePath());
            if(extractor.getDrmInitData()!=null||extractor.getTrackCount()!=1)
                throw new IOException("仅支持无保护的独立音频");
            String type=extractor.getTrackFormat(0).getString(android.media.MediaFormat.KEY_MIME);
            if(type==null||!type.startsWith("audio/"))throw new IOException("文件不是音频");
        }finally{extractor.release();}
    }
    private Netease.Playlist readList(String link,String cookie,int gen)throws IOException{
        for(int retry=0;;retry++){
            if(gen!=generation||CANCEL.get())throw new IOException("任务已停止");
            try{return Netease.playlist(link,cookie);}
            catch(java.net.SocketException|java.net.SocketTimeoutException|java.net.UnknownHostException e){
                if(retry>=5)throw e;
                status="网络中断，等待恢复";
                for(int k=0;k<(5<<retry)&&!CANCEL.get()&&gen==generation;k++)SystemClock.sleep(200);
            }
        }
    }
    private void doPlaylist(int gen,Intent intent)throws Exception{
        String url=intent.getStringExtra(EXTRA_URL);
        String cookie=PlaylistLink.cookie(intent.getStringExtra(EXTRA_COOKIE));
        Uri tree=Uri.parse(intent.getStringExtra(EXTRA_TREE));
        DownloadOptions.Quality targetQuality=DownloadOptions.Quality.fromKey(intent.getStringExtra(EXTRA_QUALITY));
        DownloadOptions.Format targetFormat=DownloadOptions.Format.fromKey(intent.getStringExtra(EXTRA_FORMAT));

        if(Prefs.get(this).globalSourceOrder==3)throw new IOException("仅本地模式已开启");
        long[] requested=intent.getLongArrayExtra("requested");
        Set<Long> subset=new HashSet<>();
        if(requested!=null)for(long k:requested)subset.add(k);
        update(gen,"正在读取歌单…",0,0);
        Netease.Playlist playlist=new Netease.Playlist();
        Map<Long,org.json.JSONObject> memberships=new LinkedHashMap<>();
        for(String link:url.split(",")){
            if(CANCEL.get()||gen!=generation)return;
            Netease.Playlist part=readList(link,cookie,gen);
            playlist.name+=(playlist.name.isEmpty()?"":"、")+part.name;
            for(Netease.Track tr:part.tracks){
                if(requested!=null&&!subset.contains(tr.id))continue;
                if(!memberships.containsKey(tr.id)){
                    memberships.put(tr.id,new org.json.JSONObject());playlist.tracks.add(tr);
                }
                memberships.get(tr.id).put(""+part.id,part.name);
            }
        }
        int count=playlist.tracks.size();
        if(requested!=null)for(Netease.Track t:playlist.tracks)subset.remove(t.id);

        Prefs prefs=Prefs.get(this);
        DownloadQueue dq=prefs.downloadQueue;
        for(Netease.Track tr:playlist.tracks){
            DownloadQueue.Task task=dq.upsertTrack(tr.id,tr.name,tr.artist,url,targetQuality,targetFormat,false);
            dq.destination(task,tree.toString());
        }
        prefs.saveQueue();
        OfflineInbox.receipts(this).edit().putString("folder",tree.toString()).apply();
        Files.Tree folder;
        try{folder=new Files.Tree(getContentResolver(),tree);}
        catch(Exception e){throw new IOException("保存目录失效，请重新授予读写权限");}

        int ok=0,exists=0,failed=0,canceled=0,convertedCount=0,fallbackCount=0,lossyKeptCount=0;
        ArrayList<String> failures=new ArrayList<>();
        ArrayList<String> samples=new ArrayList<>();

        int attempts=0;long previous=-1;
        for(int i=0;i<count;i++){
            if(previous!=playlist.tracks.get(i).id){attempts=0;previous=playlist.tracks.get(i).id;}

            if(prefs.globalSourceOrder==3){canceled=count-i;break;}
            while(PAUSE.get()&&!CANCEL.get()&&gen==generation){
                status="已暂停 "+i+"/"+count+"（点继续恢复）";
                try{Thread.sleep(350);}catch(InterruptedException ignored){break;}
            }
            if(gen!=generation||CANCEL.get()){canceled=count-i;break;}
            Netease.Track track=playlist.tracks.get(i);
            String taskId="ne:"+track.id+":"+targetFormat.key+":"+targetQuality.apiLevel;
            if(dq.paused(taskId))continue;
            dq.update(taskId,DownloadQueue.RUNNING,10,"解析地址");
            prefs.saveQueue();
            update(gen,(i+1)+"/"+count+" · "+shortName(track.name)+"\n完成 "+ok+" · 跳过 "+exists+" · 失败 "+failed,i,count);

            String base=Files.safeName(String.format(Locale.ROOT,"NE%d %s",track.id,(track.artist.isEmpty()?"":track.artist+" - ")+track.name),110);
            boolean fileExists=targetFormat==DownloadOptions.Format.ORIGINAL
                ?folder.containsBase(base)
                :folder.contains(base+"."+targetFormat.ext);
            if(fileExists){
                exists++;
                dq.update(taskId,DownloadQueue.DONE,100,"已存在");
                continue;
            }

            File temp=null,converted=null;
            try{
                Netease.Source source=Netease.downloadGrant(track.id,cookie,targetQuality);
                if(source==null){
                    exists++;dq.update(taskId,DownloadQueue.CANCELLED,0,"下载授权失效，已跳过");continue;
                }
                if(source.fellBack)fallbackCount++;
                if(CANCEL.get()){canceled=count-i;dq.update(taskId,DownloadQueue.CANCELLED,0,"已取消");break;}
                dq.update(taskId,DownloadQueue.RUNNING,40,"下载中");
                temp=File.createTempFile("flow-dl-",".part",getCacheDir());
                final int index=i,completed=ok,skipped=exists,errors=failed;
                long[] meter={SystemClock.elapsedRealtime(),0};
                long bytes=Netease.download(source.url,"",temp,CANCEL,total->{
                    if(gen!=generation||CANCEL.get())throw new IOException("任务已停止");
                    while(PAUSE.get()&&!CANCEL.get()&&gen==generation)SystemClock.sleep(200);
                    long now=SystemClock.elapsedRealtime(),dt=now-meter[0];
                    if(dt<700&&total!=source.size)return;
                    int percent=(int)Math.min(99,total*100/source.size);
                    String speed=((total-meter[1])*1000/Math.max(dt,1)/1024)+" KB/s";
                    meter[0]=now;meter[1]=total;
                    dq.update(taskId,DownloadQueue.RUNNING,percent,speed);
                    update(gen,(index+1)+"/"+count+" "+shortName(track.name)+" · "+speed+
                        "\n完成 "+completed+" 跳过 "+skipped+" 失败 "+errors,index,count);
                });
                if(bytes!=source.size)throw new IOException("下载长度不匹配");
                validateAudio(temp);
                File audio=temp;
                String ext=MediaKind.sniff(audio);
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
                    exists++;
                    dq.update(taskId,DownloadQueue.DONE,100,"已存在");
                    continue;
                }
                if(CANCEL.get()||gen!=generation)throw new IOException("已取消");
                Uri out=folder.write(name,MediaKind.mime(finalExt),audio);
                OfflineInbox.save(this,out,tree,track,finalExt,memberships.get(track.id));


                dq.update(taskId,DownloadQueue.DONE,100,finalExt.toUpperCase(Locale.ROOT));
                ok++;
                if(samples.size()<6){
                    StringBuilder note=new StringBuilder();
                    note.append(shortName(track.name)).append(" → ").append(finalExt.toUpperCase(Locale.ROOT));
                    note.append("（").append(DownloadOptions.levelLabel(source.level));
                    if(source.br>0&&!wasConverted)note.append(" ").append(source.br/1000).append("k");
                    if(wasConverted&&"mp3".equals(finalExt))note.append(" → ").append(targetQuality.targetMp3Kbps).append("k");
                    if(keptLossy)note.append("·未伪升无损");
                    note.append("）");
                    samples.add(note.toString());
                }
            }catch(Exception e){
                if(CANCEL.get()){canceled=count-i;dq.update(taskId,DownloadQueue.CANCELLED,0,"已取消");break;}
                if((e instanceof java.net.SocketException||e instanceof java.net.UnknownHostException||
                        e instanceof java.net.SocketTimeoutException||e instanceof EOFException)&&attempts++<5){
                    status="网络中断，等待恢复 · "+shortName(track.name);
                    for(int k=0;k<Math.min(120,5<<attempts)&&!CANCEL.get()&&gen==generation;k++)SystemClock.sleep(200);
                    i--;continue;
                }
                Diagnostics.PROCESS.failure(Diagnostics.Site.QUEUE, e);
                String em=friendly(e);
                dq.update(taskId,DownloadQueue.FAILED,0,em);
                failed++;failures.add(track.name+"："+em);
            }finally{
                if(temp!=null)temp.delete();
                if(converted!=null)converted.delete();
            }
        }
        if(canceled>0)dq.pauseActiveOnStop();
        else for(long missing:subset){
            failed++;dq.update("ne:"+missing+":"+targetFormat.key+":"+targetQuality.apiLevel,DownloadQueue.FAILED,0,"歌单中未找到");
        }
        prefs.saveQueue();
        reportTitle=canceled>0?"歌单下载已取消":"歌单下载完成";
        String subject="歌单「"+playlist.name+"」["+targetQuality.label+" → "+targetFormat.label+"]";
        if(playlist.declaredTotal>count)subject+="（共 "+playlist.declaredTotal+" 首，本次处理前 "+count+" 首）";
        report=summary(subject,ok,exists,failed,canceled,convertedCount,fallbackCount,lossyKeptCount,samples,failures);
    }


    private static String summary(String subject,int ok,int exists,int failed,int canceled,
                                  int convertedCount,int fallbackCount,int lossyKeptCount,
                                  ArrayList<String> samples,ArrayList<String> failures){
        StringBuilder b=new StringBuilder();
        b.append(subject).append("：成功 ").append(ok).append(" 首");
        if(convertedCount>0)b.append("，格式转换 ").append(convertedCount).append(" 首");
        if(fallbackCount>0)b.append("，音质回退 ").append(fallbackCount).append(" 首");
        if(lossyKeptCount>0)b.append("，保留有损未伪升 ").append(lossyKeptCount).append(" 首");
        if(exists>0)b.append("，跳过 ").append(exists).append(" 首");
        if(failed>0)b.append("，失败 ").append(failed).append(" 首");
        if(canceled>0)b.append("，未处理 ").append(canceled).append(" 首");
        b.append("。");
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
        Notification.Builder builder=new Notification.Builder(this,CHANNEL).setStyle(new Notification.BigTextStyle().bigText(status))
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
