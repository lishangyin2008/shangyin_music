package studio.flow;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.regex.*;

/** A small, seekable, byte-exact window. One connection for sequential reads. */
final class AudioWindow implements Closeable {
    static final int BLOCK=65536;
    private static final Pattern RANGE=Pattern.compile("bytes ([0-9]+)-([0-9]+)/([0-9]+)",Pattern.CASE_INSENSITIVE);
    interface Opener { Part open(long start) throws IOException; }
    static final class Part implements Closeable {
        final InputStream stream;
        final long end,total;
        Part(InputStream stream,long end,long total){this.stream=stream;this.end=end;this.total=total;}
        public void close()throws IOException{stream.close();}
    }
    static long[] parse(String value,long start)throws IOException{
        Matcher m=RANGE.matcher(value==null?"":value.trim());
        try{
            if(m.matches()&&Long.parseLong(m.group(1))==start){
                long end=Long.parseLong(m.group(2)),total=Long.parseLong(m.group(3));
                if(start>=0&&end>=start&&end<total)return new long[]{end+1,total};
            }
        }catch(NumberFormatException ignored){}
        throw new IOException("分段范围无效");
    }
    static Part connect(String address,Map<String,String> headers,long start)throws IOException{
        URL url=new URL(address);
        for(int i=0;i<5;i++){
            NetworkGate.check();
            if(!"https".equalsIgnoreCase(url.getProtocol())||url.getUserInfo()!=null)throw new IOException("无效音频地址");
            final HttpURLConnection c=(HttpURLConnection)url.openConnection();
            NetworkGate.register(c);
            boolean keep=false;
            try{
                c.setConnectTimeout(3500);c.setReadTimeout(5000);
                c.setInstanceFollowRedirects(false);c.setUseCaches(false);
                c.setRequestProperty("User-Agent",headers.get("User-Agent"));
                c.setRequestProperty("Referer",headers.get("Referer"));
                c.setRequestProperty("Accept-Encoding","identity");
                c.setRequestProperty("Range","bytes="+start+"-");
                int code=c.getResponseCode();
                if(code>=300&&code<400&&c.getHeaderField("Location")!=null){
                    url=new URL(url,c.getHeaderField("Location"));continue;
                }
                if(code!=206)throw new IOException("服务器不支持分段");
                long[] range=parse(c.getHeaderField("Content-Range"),start);
                InputStream input=new FilterInputStream(c.getInputStream()){
                    @Override public void close()throws IOException{
                        try{super.close();}finally{NetworkGate.release(c);}
                    }
                };
                keep=true;
                return new Part(input,range[0],range[1]);
            }finally{if(!keep)NetworkGate.release(c);}
        }
        throw new IOException("音频重定向过多");
    }

    private final Opener source;
    private final LinkedHashMap<Long,byte[]> blocks=new LinkedHashMap<Long,byte[]>(16,.75f,true){
        protected boolean removeEldestEntry(Map.Entry<Long,byte[]> e){return size()>16;}
    };
    private Part part;
    private long cursor;
    private boolean closed;
    final long length;
    AudioWindow(Opener source)throws IOException{
        this.source=source;
        part=source.open(0);length=part.total;
    }
    private void drop()throws IOException{Part old=part;part=null;if(old!=null)old.close();}
    private byte[] block(long offset)throws IOException{
        byte[] data=blocks.get(offset);
        if(data!=null)return data;
        data=new byte[(int)Math.min(BLOCK,length-offset)];
        int done=0;
        while(done<data.length){
            if(part==null||cursor!=offset+done||cursor>=part.end){
                drop();cursor=offset+done;part=source.open(cursor);
                if(part.total!=length||part.end<=cursor){drop();throw new IOException("音频长度变化");}
            }
            int n=part.stream.read(data,done,(int)Math.min(data.length-done,part.end-cursor));
            if(n<=0){drop();throw new EOFException("音频未完整返回");}
            cursor+=n;done+=n;
        }
        blocks.put(offset,data);return data;
    }
    synchronized int read(long position,byte[] dest,int offset,int size)throws IOException{
        if(closed||position<0||offset<0||size<0||size>dest.length-offset)throw new IOException("读取位置无效");
        if(size==0)return 0;
        if(position>=length)return -1;
        long start=position-position%BLOCK;
        byte[] data=block(start);
        int inside=(int)(position-start),n=Math.min(size,data.length-inside);
        System.arraycopy(data,inside,dest,offset,n);return n;
    }
    public synchronized void close()throws IOException{closed=true;blocks.clear();drop();}
}
