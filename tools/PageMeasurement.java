package studio.flow;
import java.util.*;
import java.io.*;
/** Models only the wait for pages after the first 64 songs. No network requests. */
final class PageMeasurement {
    static long measure(int width)throws IOException{
        long start=System.nanoTime();
        final int[] next={64};
        PageWindow.run(64,2181,120,width,(a,b)->{
            try{Thread.sleep(30);}catch(InterruptedException ex){throw new IOException(ex);}
            return new int[]{a,b};
        },(range,end)->{if(range[0]!=next[0])throw new IOException("order"); next[0]=range[1];});
        if(next[0]!=2181)throw new IOException("incomplete");
        return (System.nanoTime()-start)/1000000;
    }
    public static void main(String[] args)throws IOException{
        long[] a=new long[7],b=new long[7];
        measure(1);
        measure(3);
        for(int i=0;i<7;i++){a[i]=measure(1);b[i]=measure(3);}
        Arrays.sort(a);Arrays.sort(b);
        System.out.println("Sequential ms "+Arrays.toString(a)+" median "+a[3]);
        System.out.println("Three workers ms "+Arrays.toString(b)+" median "+b[3]);
    }
}
