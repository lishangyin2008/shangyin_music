package studio.flow;

import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

final class NetworkGate {
    private static volatile boolean blocked;
    private static volatile long epoch;
    private static final ThreadLocal<Scope> group=new ThreadLocal<>();
    private static final Map<HttpURLConnection,Scope> active=new WeakHashMap<>();
    private static final ExecutorService cleanup=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"flow-disconnect");t.setDaemon(true);return t;
    });

    static long revision(){return epoch;}
    static int timeout(int normal){
        Scope scope=group.get();
        return scope==null?normal:Math.min(normal,scope.timeoutMs);
    }

    /** A cancelled request and all its worker pages stay cancelled after reconnecting. */
    static final class Scope {
        final long id=epoch;
        final int timeoutMs;
        Scope(){this(Integer.MAX_VALUE);}
        Scope(int timeoutMs){this.timeoutMs=Math.max(1,timeoutMs);}
        volatile boolean cancelled;
        interface IO<T>{ T run()throws IOException; }
        <T>T io(IO<T> job)throws IOException{
            Scope old=group.get();group.set(this);
            try{check();return job.run();}
            finally{if(old==null)group.remove();else group.set(old);}
        }
        Runnable wrap(Runnable job){
            return ()->{
                Scope old=group.get();
                group.set(this);
                try{job.run();}
                finally{if(old==null)group.remove();else group.set(old);}
            };
        }
        void cancel(){
            synchronized(NetworkGate.class){
                if(cancelled)return;
                cancelled=true;
                closeMatching(this);
            }
        }
    }
    static Runnable scoped(Runnable job){
        Scope inherited=group.get();
        return (inherited==null?new Scope():inherited).wrap(job);
    }
    static void check()throws IOException{
        Scope s=group.get();
        if(blocked||Thread.currentThread().isInterrupted()||s!=null&&(s.id!=epoch||s.cancelled))
            throw new IOException("网络任务已停止");
    }
    static synchronized void register(HttpURLConnection c)throws IOException{
        check();
        URL u=c.getURL();
        if(!"https".equalsIgnoreCase(u.getProtocol())||u.getUserInfo()!=null)throw new IOException("拒绝不安全的重定向");
        active.put(c,group.get());
    }
    static void release(HttpURLConnection c){
        if(c==null)return;
        synchronized(NetworkGate.class){active.remove(c);}
        c.disconnect();
    }
    private static void closeMatching(Scope target){
        ArrayList<HttpURLConnection> stop=new ArrayList<>();
        Iterator<Map.Entry<HttpURLConnection,Scope>> it=active.entrySet().iterator();
        while(it.hasNext()){
            Map.Entry<HttpURLConnection,Scope> e=it.next();
            if(target==null||target==e.getValue()){stop.add(e.getKey());it.remove();}
        }
        if(!stop.isEmpty())cleanup.execute(()->{
            for(HttpURLConnection c:stop)try{c.disconnect();}catch(Exception ignored){}
        });
    }
    static synchronized void offline(boolean value){
        if(value==blocked)return;
        blocked=value;epoch++;
        if(value)closeMatching(null);
    }
    static String reason(Throwable e){
        String s=e.getMessage();
        if(s==null||s.isEmpty()||s.length()>80||s.contains("/")||s.contains("=")||s.contains("?")||s.toLowerCase(Locale.ROOT).contains("cookie"))
            return "连接失败，请稍后重试";
        return s;
    }
}
