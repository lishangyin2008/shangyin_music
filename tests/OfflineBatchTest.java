package studio.flow;

import java.nio.file.*;
import studio.flow.Library.*;
import studio.flow.provider.OnlineTrack;

public final class OfflineBatchTest {
    public static void main(String[] args)throws Exception{
        Library library=new Library();
        Path dir=java.nio.file.Files.createTempDirectory("flow-audio-");
        DownloadQueue q=new DownloadQueue();
        for(int n=1;n<=3;n++){
            String name="合成音 "+n;
            int index=library.addOnline(OnlineTrack.netease(n,name,"Synth","",1000,"",false));
            DownloadQueue.Task task=q.upsertTrack(n,name,"Synth","1001",null,null,false);
            q.destination(task,dir.toString());
            if(n==2){
                q.update(task.id,DownloadQueue.FAILED,0,"断网");
                assert q.upsertTrack(n,name,"Synth","1001",null,null,false).state==DownloadQueue.QUEUED;
            }
            Path file=Paths.get(task.directory).resolve(n+".mp3");
            java.nio.file.Files.write(file,ExportBatchTest.tone(200+n*40));
            assert MediaKind.sniff(file.toFile()).equals("mp3");
            Song s=ExportPlanTest.local(name,file.toUri().toString(),"audio/mpeg");s.neteaseId=n;
            for(int repeat=0;repeat<2;repeat++){
                assert library.attachOffline(s)==index;
                library.includeOffline(index,"1001","原创");
            }
            assert library.songs.get(index).files.size()==1;
            assert Paths.get(java.net.URI.create(library.songs.get(index).files.get(0).uri)).equals(file);
            q.update(task.id,DownloadQueue.DONE,100,"完成");
            java.nio.file.Files.delete(file);
        }
        assert library.findPlaylist("offline:ne:1001").songIds.size()==3;
        java.nio.file.Files.delete(dir);
        System.out.println("PASS synthetic files, retry, exact IDs, replay and playlist links");
    }
}
