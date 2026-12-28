package studio.flow;

import java.util.*;
import java.io.*;
import static studio.flow.FlowTest.check;

final class PlaybackPathTest {
    static void run(){
        try{
            byte[] bytes=new byte[3*AudioWindow.BLOCK+27];new Random(8).nextBytes(bytes);
            int[] opened={0},read={0};
            AudioWindow w=new AudioWindow(start->{
                opened[0]++;
                InputStream in=new ByteArrayInputStream(bytes,(int)start,bytes.length-(int)start){
                    public int read(byte[] b,int off,int len){
                        int n=super.read(b,off,len);if(n>0)read[0]+=n;return n;
                    }
                };
                return new AudioWindow.Part(in,bytes.length,bytes.length);
            });
            byte[] data=new byte[32];
            check(w.read(0,data,0,32)==32&&read[0]==65536&&read[0]<bytes.length,"first block before full download");
            check(w.read(65530,data,0,32)==6&&w.read(65536,data,6,26)==26&&opened[0]==1,"no reconnect crossing boundary");
            check(Arrays.equals(data,Arrays.copyOfRange(bytes,65530,65562)),"byte exact handoff");
            check(w.read(bytes.length-9,data,0,32)==9&&data[8]==bytes[bytes.length-1]&&opened[0]==2,"tail seek");
            check(w.read(20,data,0,1)==1&&opened[0]==2&&w.read(bytes.length,data,0,1)==-1,"cached backseek and EOF");
            w.close();
            try{w.read(0,data,0,3);throw new AssertionError();}catch(IOException expected){}
            check(AudioWindow.parse("bytes 42-64/88",42)[0]==65,"inclusive end");
            for(String invalid:new String[]{"bytes 0-100/100","bytes 2-0/20","bytes 5-7/99","bytes 0-3/*",""}){
                try{AudioWindow.parse(invalid,0);throw new AssertionError(invalid);}catch(IOException expected){}
            }
            NetworkGate.Scope request=new NetworkGate.Scope();request.cancel();
            try{request.io(()->1);throw new AssertionError("cancel");}catch(IOException expected){}
            QualityPlan.Choice a=new QualityPlan.Choice(-1,1,3),b=new QualityPlan.Choice(-1,2,3);
            check(QualityPlan.peer(a,Arrays.asList(b))==b,"same tier peer");
            check(QualityPlan.peer(a,Arrays.asList(new QualityPlan.Choice(-1,2,2)))==null,"do not race lower tier");
            check(QualityPlan.mayWarm(true,0,5,true,14000)&&!QualityPlan.mayWarm(true,2,5,true,12000)
                &&!QualityPlan.mayWarm(true,0,5,true,30000)&&!QualityPlan.mayWarm(false,0,5,true,9000),"bounded preloading");
        }catch(Exception ex){throw new AssertionError(ex);}
    }
}
