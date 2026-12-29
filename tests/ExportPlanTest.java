package studio.flow;

import java.awt.image.BufferedImage;
import java.util.*;
import studio.flow.provider.*;

public final class ExportPlanTest {
    static Library.Song local(String title, String uri, String codec) {
        Library.Song s=new Library.Song(title,"Synth","",3000,-1,Library.LOCAL);
        s.files.add(new Library.FileRef(uri,codec,44100,16,128));
        return s;
    }

    public static void main(String[] args) {
        Preview.covers=new BufferedImage(64,64,BufferedImage.TYPE_INT_RGB);
        Library lib=new Library();
        Studio ui=new Studio(lib);
        ui.navigation.openToolsDevice(ui);
        Preview brush=new Preview(new BufferedImage(480,1000,1).createGraphics());
        try {
            for (int n=0;n<=3;n++) {
                for (int[] size:new int[][]{{350,650},{360,800},{384,854},{412,892},{448,998}}) {
                    ui.draw(brush,size[0],size[1],26,34);
                    for (String key:Arrays.asList("audio","exportPlaylist")) {
                        Studio.Hit hit=ui.hits.stream().filter(h->h.key.equals(key)).findFirst().get();
                        assert key.equals(ui.at(hit.x+hit.w/2,hit.y+hit.h/2));
                    }
                    assert ui.browseItems().size()==n;
                }
                lib.songs.add(local("test "+n,"content://synth/"+n,"audio/mpeg"));
            }
        } finally { brush.g.dispose(); }
        lib.songs.get(4).liked=true;
        lib.songs.get(4).neteaseId=50;
        lib.songs.get(5).qqMid="key";
        lib.songs.add(local("wave","content://synth/4","audio/raw"));
        lib.songs.add(local("not local","https://invalid.test/example","audio/mpeg"));
        assert ui.browseItems().contains(8) && !ui.browseItems().contains(9);
        for (int i=0;i<151;i++)lib.createPlaylist("Mix "+i);
        RemotePlaylist remote=new RemotePlaylist(OnlineTrack.Platform.QQ,1,"我喜欢","","",3,false);
        ui.qqPlaylists.add(remote);
        ui.neteaseSubscribed.add(new RemotePlaylist(OnlineTrack.Platform.NETEASE,2,"List","","",0,true));
        ui.bookmarks.toggle(remote);
        List<ExportPlan.Source> groups=ExportPlan.sources(ui);
        assert groups.stream().filter(p->p.matches(Library.LOCAL,2,"Mix 150")).count()==1;
        assert groups.stream().filter(p->p.matches(Library.LOCAL,1,"")).count()==1;
        assert groups.stream().filter(p->p.matches(Library.NETEASE,1,"")).count()==1;
        assert groups.stream().filter(p->p.matches(Library.QQ,0,"")).count()==1;
        ExportPlan plan=new ExportPlan();
        plan.addLocal(lib,Arrays.asList(0,4,5,8,9,50,4));
        assert plan.batch().size()==3 && plan.rows.size()==6;
        assert plan.filter("wave").size()==1;
        plan.select(plan.filter("test 0"),false);
        remote.tracks.add(OnlineTrack.netease(50,"renamed","","",0,"",false));
        remote.tracks.add(OnlineTrack.qq("key","renamed","","",0,"",false));
        remote.tracks.add(OnlineTrack.qq("other","test 2","Synth","",3000,"",false));
        remote.tracks.add(OnlineTrack.qq("gone","metadata only","","",0,"",false));
        assert ExportPlan.sources(ui).stream().anyMatch(p->p.platform==Library.LOCAL && p.remote==remote);
        plan.addRemote(lib,remote.tracks);
        assert plan.batch().size()==3 && plan.rows.size()==8;
        assert !plan.filter("metadata").get(0).eligible();
        plan.select(plan.rows.values(),false);
        assert plan.batch().isEmpty();
        plan.select(plan.rows.values(),true);
        assert plan.batch().size()==4;
        assert lib.songs.size()==10 && lib.songs.get(6).qqMid.isEmpty();
        System.out.println("PASS device entry after 0–3 imports, groups, UID selection, metadata-only exclusions");
    }
}
