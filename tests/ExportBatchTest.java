package studio.flow;

import java.io.*;
import java.util.*;
import studio.flow.ExportPlan.Row;

public final class ExportBatchTest {
    static byte[] tone(int pitch) throws Exception {
        byte[] pcm=new byte[44100*4];
        for (int i=0;i<44100;i++) {
            short v=(short)(Math.sin(i*2*Math.PI*pitch/44100)*3000);
            pcm[i*4]=pcm[i*4+2]=(byte)v;
            pcm[i*4+1]=pcm[i*4+3]=(byte)(v>>>8);
        }
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        try (Mp3Encoder encoder=new Mp3Encoder(bytes,44100,2,128,"Tone "+pitch,"Synth","")) {
            encoder.writePcm16(pcm,0,pcm.length);
            encoder.finish();
        }
        return bytes.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        Map<String,byte[]> src=new HashMap<>(), dest=new HashMap<>();
        Library lib=new Library();
        for (int i=0;i<3;i++) {
            String uri="content://test/"+i;
            lib.songs.add(ExportPlanTest.local("Tone "+i,uri,"audio/mpeg"));
            src.put(uri,tone(320+40*i));
        }
        ExportPlan plan=new ExportPlan();
        plan.addLocal(lib,Arrays.asList(4,5,6));
        List<Row> all=plan.batch();
        ExportBatch.Writer write=(item,job)->{
            byte[] data=src.get(item.uri);
            job.phase("写入",data.length);
            if (dest.containsKey(item.uri))
                return job.compare(new ByteArrayInputStream(data),new ByteArrayInputStream(dest.get(item.uri)),true)<0;
            ByteArrayOutputStream result=new ByteArrayOutputStream();
            job.copy(new ByteArrayInputStream(data),result,0,true);
            assert job.snapshot().count==data.length;
            dest.put(item.uri,result.toByteArray());
            return true;
        };
        ExportBatch one=new ExportBatch(all.subList(0,1),"mp3",128);
        one.phase("转换为 MP3",-1);
        one.decoded(50000,-1);
        assert !one.snapshot().current().contains("%");
        one.decoded(50000,200000);
        assert one.snapshot().current().contains("25%");
        one.run(write);
        assert one.snapshot().completed==1;
        ExportBatch more=new ExportBatch(all,"mp3",128);
        more.run(write);
        assert more.snapshot().completed==2 && more.snapshot().duplicates==1 && more.snapshot().speed>0;
        assert dest.size()==3;
        for (String key:src.keySet()) assert Arrays.equals(src.get(key),dest.get(key));
        byte[] a=src.get(all.get(0).uri), b=src.get(all.get(1).uri);
        assert more.compare(new ByteArrayInputStream(a),new ByteArrayInputStream(b),true)==-1;
        assert more.compare(new ByteArrayInputStream(a),new ByteArrayInputStream(a,0,45),true)==-1;
        assert more.compare(new ByteArrayInputStream(a),new ByteArrayInputStream(a,0,45),false)==45;
        ExportBatch cancel=new ExportBatch(all,"wav",320);
        cancel.run((item,job)->{
            job.phase("读取",-1);
            assert !job.snapshot().current().contains("%");
            job.copy(new ByteArrayInputStream(a),new ByteArrayOutputStream(){
                @Override public void write(byte[] data,int off,int n) { job.cancelled.set(true); }
            },0,false);
            return true;
        });
        assert cancel.retry().size()==3 && cancel.snapshot().failed==0;
        for (boolean denied:new boolean[]{true,false}) {
            ExportBatch broken=new ExportBatch(all,"mp3",320);
            broken.run((item,job)->{
                if (item==all.get(0)) return false;
                if (denied) throw new SecurityException();
                throw new ExportBatch.Disconnected();
            });
            assert broken.snapshot().pending==1 && broken.snapshot().failed==1 && broken.retry().size()==2;
            ExportBatch retry=new ExportBatch(broken.retry(),"mp3",320);
            retry.run(write);
            assert retry.snapshot().duplicates==2 && retry.retry().isEmpty();
        }
        System.out.println("PASS synthetic MP3: 1 then 2 more, duplicate, prefix, cancel, disconnect, revocation, retry");
    }
}
