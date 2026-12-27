package studio.flow;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.concurrent.*;

/** Bound speculative work. Only the caller publishes pages, in original playlist order. */
final class PageWindow {
    interface Read<T> { T get(int start, int end) throws IOException; }
    interface Emit<T> { void send(T value, boolean last) throws IOException; }

    static <T> void run(int first,int size,int batch,int parallel,Read<T> read,Emit<T> emit)throws IOException {
        if(first<0||batch<=0||parallel<=0)throw new IllegalArgumentException();
        if(first>=size)return;
        if(parallel==1||size-first<=batch){
            for(int i=first;i<size;i+=batch){
                NetworkGate.check();
                int end=Math.min(i+batch,size);
                T data=read.get(i,end);
                NetworkGate.check();
                emit.send(data,end==size);
            }
            return;
        }
        int width=Math.min(parallel,(size-first+batch-1)/batch);
        ExecutorService pool=Executors.newFixedThreadPool(width);
        ArrayDeque<FutureTask<T>> pending=new ArrayDeque<>();
        try{
            int cursor=first;
            while(cursor<size||!pending.isEmpty()){
                NetworkGate.check();
                while(cursor<size&&pending.size()<width){
                    int start=cursor,end=Math.min(cursor+batch,size);
                    FutureTask<T> page=new FutureTask<>(()->{
                        NetworkGate.check();
                        return read.get(start,end);
                    });
                    pending.add(page);
                    pool.execute(NetworkGate.scoped(page));
                    cursor=end;
                }
                T value=pending.getFirst().get();
                pending.removeFirst();
                NetworkGate.check();
                emit.send(value,pending.isEmpty()&&cursor==size);
            }
        }catch(InterruptedException ex){
            Thread.currentThread().interrupt();
            throw new IOException("歌单加载已停止",ex);
        }catch(ExecutionException ex){
            Throwable cause=ex.getCause();
            if(cause instanceof IOException)throw (IOException)cause;
            throw new IOException("歌单分批读取失败",cause);
        }finally{
            for(Future<?> job:pending)job.cancel(true);
            pool.shutdownNow();
        }
    }
}
