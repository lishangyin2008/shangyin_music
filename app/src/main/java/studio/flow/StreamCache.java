package studio.flow;

import android.content.Context;
import android.media.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import studio.flow.Library.Song;

/** Index reads are memory-only, including during a draw. */
final class StreamCache {
    private static final ConcurrentMap<String,Entry> entries=new ConcurrentHashMap<>();
    static volatile long revision;
    static final class Entry {
        final File file;final int tier;final long bytes;final String details;
        Entry(File f,int q,String text){file=f;bytes=f.length();tier=q;details=text;}
    }
    private static File folder(Context c){
        File f=new File(c.getFilesDir(),"cached_audio");if(!f.isDirectory())f.mkdirs();return f;
    }
    private static final java.util.regex.Pattern MID=java.util.regex.Pattern.compile("[a-zA-Z0-9_-]{1,128}");
    static String key(Song s){
        if(s==null||s.demo())return "";
        if(s.neteaseId>0)return "ne_"+s.neteaseId;
        return s.qqMid!=null&&!s.qqMid.isEmpty()&&MID.matcher(s.qqMid).matches()?"qq_"+s.qqMid:"";
    }
    static Entry get(Song s){
        Entry e=entries.get(key(s));
        if(e==null&&s.neteaseId>0&&!s.qqMid.isEmpty())e=entries.get("qq_"+s.qqMid);
        return e;
    }
    static boolean isCached(Context c,Song s){return get(s)!=null;}
    static Library.FileRef describe(MediaFormat fmt,String ext,long size,int duration){
        int rate=Files.fmt(fmt,MediaFormat.KEY_SAMPLE_RATE),bits=Files.fmt(fmt,"bits-per-sample");
        int kb=Files.fmt(fmt,MediaFormat.KEY_BIT_RATE)/1000;
        if(kb==0&&duration>0)kb=(int)(size*8L/duration);
        String mime=fmt.getString(MediaFormat.KEY_MIME);
        return new Library.FileRef("",mime==null?MediaKind.mime(ext):mime,rate,bits,kb);
    }
    static Entry inspect(File file,int expected)throws Exception{
        String ext=MediaKind.sniff(file);
        if(ext.isEmpty()||file.length()<1024)throw new IOException("不完整的音频");
        MediaExtractor ex=new MediaExtractor();
        try{
            ex.setDataSource(file.getAbsolutePath());
            for(int n=0;n<ex.getTrackCount();n++){
                MediaFormat fmt=ex.getTrackFormat(n);
                String mime=fmt.getString(MediaFormat.KEY_MIME);
                if(mime==null||!mime.startsWith("audio/"))continue;
                int duration=fmt.containsKey(MediaFormat.KEY_DURATION)?(int)(fmt.getLong(MediaFormat.KEY_DURATION)/1000):0;
                if(!QualityPlan.complete(duration,expected))throw new IOException("缺少完整音频或时长不匹配");
                ex.selectTrack(n);
                if(ex.getSampleTime()<0)throw new IOException("音轨不可读");
                Library.FileRef ref=describe(fmt,ext,file.length(),duration);
                return new Entry(file,QualityPlan.tier(ref),ref.details());
            }
            throw new IOException("未找到可用音轨");
        }finally{ex.release();}
    }
    static void scan(Context c){
        File[] files=folder(c).listFiles();
        if(files!=null)for(File f:files){
            if(Thread.currentThread().isInterrupted())return;
            String name=f.getName();
            if(!name.matches("(ne|qq)_[a-zA-Z0-9_-]+[.](mp3|flac|m4a|aac|wav|ogg|alac)"))continue;
            try{
                Entry e=inspect(f,0);
                synchronized(StreamCache.class){if(f.isFile())entries.putIfAbsent(name.substring(0,name.lastIndexOf('.')),e);}
            }catch(Exception ignored){}
        }
        revision++;
    }
    static void saveFrom(Context c,Song song,File temp,AtomicBoolean cancel,long limit)throws Exception{
        String id=key(song);
        if(id.isEmpty())throw new IOException("曲目编号无效");
        String ext=MediaKind.sniff(temp);
        Entry info=inspect(temp,song.time);
        synchronized(StreamCache.class){
            NetworkGate.check();
            if(cancel.get()||Prefs.get(c).globalSourceOrder==3)throw new IOException("任务已停止");
            Entry old=get(song);
            if(old!=null&&old.tier>info.tier)throw new IOException("保留已有高音质版本");
            if(limit>0&&totalBytes(c)-(old==null?0:old.bytes)+info.bytes>limit)throw new IOException("已达到离线容量上限");
            File target=new File(folder(c),id+"."+ext);
            android.system.Os.rename(temp.getAbsolutePath(),target.getAbsolutePath());
            if(old!=null&&!old.file.equals(target)){old.file.delete();entries.values().remove(old);}
            entries.put(id,new Entry(target,info.tier,info.details));revision++;
        }
    }
    static long downloadToTemp(Context c,String url,int platform,File temp,AtomicBoolean cancel)throws Exception{
        NetworkGate.check();
        if(cancel.get())throw new IOException("已停止");
        return platform==2?QqMusic.downloadStream(url,temp):Netease.download(url,"",temp,cancel);
    }
    static long totalBytes(Context c){long sum=0;for(Entry e:entries.values())sum+=e.bytes;return sum;}
    static synchronized boolean remove(Song s){
        Entry e=get(s);if(e==null||!e.file.delete())return false;
        entries.values().remove(e);revision++;return true;
    }
}
