package studio.flow;

import java.net.*;
import java.io.*;
import java.util.*;

final class NetworkGate {
    private static volatile boolean blocked;
    private static volatile long epoch;
    private static final ThreadLocal<Long> group=new ThreadLocal<>();
    private static final Set<HttpURLConnection> active=Collections.newSetFromMap(new WeakHashMap<>());
    static Runnable scoped(Runnable job){
        long id=epoch;
        return ()->{group.set(id);try{job.run();}finally{group.remove();}};
    }
    static void check()throws IOException{
        Long id=group.get();
        if(blocked||Thread.currentThread().isInterrupted()||id!=null&&id!=epoch)throw new IOException("网络任务已停止");
    }
    static synchronized void register(HttpURLConnection c)throws IOException{
        check();
        URL u=c.getURL();
        if(!"https".equalsIgnoreCase(u.getProtocol())||u.getUserInfo()!=null)throw new IOException("拒绝不安全的重定向");
        active.add(c);
    }
    static synchronized void offline(boolean value){
        if(value==blocked)return;
        blocked=value;epoch++;
        if(value){
            List<HttpURLConnection> stop=new ArrayList<>(active);active.clear();
            new Thread(()->{for(HttpURLConnection c:stop)try{c.disconnect();}catch(Exception ignored){}},"flow-disconnect").start();
        }
    }
    static String reason(Throwable e){
        String s=e.getMessage();
        if(s==null||s.isEmpty()||s.length()>80||s.contains("/")||s.contains("=")||s.contains("?")||s.toLowerCase(Locale.ROOT).contains("cookie"))
            return "连接失败，请稍后重试";
        return s;
    }
}
