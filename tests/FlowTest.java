package studio.flow;
import java.util.*;
import java.nio.file.*;
import studio.flow.Library.Song;
import studio.flow.Library.FileRef;
import javax.imageio.ImageIO;
import java.io.File;

public final class FlowTest {
    static int checks;
    static void check(boolean ok,String description){
        if(!ok)throw new AssertionError(description);
        checks++;
    }
    static Song item(String name,String file,int ms,String codec){
        Song s=new Song(name,"Flow Studio","",ms,-1,Library.LOCAL);
        s.files.add(new FileRef(file,codec,48000,16,320));return s;
    }
    static List<Song> fixture(String name,int origin)throws Exception{
        return Library.parse(java.nio.file.Files.readString(Paths.get("examples",name+"-demo.csv")),origin);
    }
    static void verifyData()throws Exception{
        Library lib=new Library();
        check(lib.adjacent(-1)==3&&lib.adjacent(1)==1,"queue wraps both ways");
        for(Song s:fixture("netease",4))lib.add(s);
        for(Song s:fixture("qq",8))lib.add(s);
        check(lib.songs.size()==9,"one common version, four distinct versions");
        check(lib.songs.get(5).origins==12,"dual platform flags");
        check(lib.shown("LIVE",0).size()==1,"live not folded");
        check(lib.shown("QQ音乐",0).size()==3,"source search");
        check(lib.shown("",4).isEmpty(),"no export of catalogue items or demos");
        lib.songs.get(5).liked=true;
        int local=lib.add(item("红色时差","content://one",32040,"audio/mpeg"));
        check(local==5&&lib.songs.get(local).liked,"local match preserves favorite");
        check(lib.songs.get(local).origins==14,"local plus two providers");
        check(lib.shown("",4).equals(Arrays.asList(5)),"MP3 copy filter");
        check(lib.add(item("红色时差","content://one",32040,"audio/mpeg"))==5&&lib.songs.get(5).files.size()==1,"URI deduplication");
        lib.add(item("红色时差","content://two",32500,"audio/flac"));
        lib.prefer=2;check(lib.candidates(lib.songs.get(5)).equals(Arrays.asList(1,0)),"lossless first");
        lib.prefer=1;check(lib.candidates(lib.songs.get(5)).equals(Arrays.asList(0,1)),"HD first");
        lib.prefer=3;check(lib.candidates(lib.songs.get(5)).size()==2,"missing quality does not block playback");
        check(lib.add(item("红色时差","content://three",38000,"audio/mpeg"))!=5,"duration guard");
        check(lib.add(item("红色时差","content://four",0,"audio/mpeg"))!=5,"require durations");
        check(new FileRef("","audio/flac",96000,24,0).tier().equals("Hi-Res"),"24 bit / 96 kHz");
        check(new FileRef("","audio/flac",44100,16,0).tier().equals("无损"),"16 bit / 44.1 kHz");
        check(new FileRef("","audio/mpeg",44100,0,128).tier().isEmpty(),"no HD for low bitrate");
        for(int i:new int[]{0,1,0,3,0})lib.remember(i);
        check(lib.history.equals(Arrays.asList(0,3,1)),"MRU unique");
        lib.setQueue(Arrays.asList(4,5,6,1));check(lib.queue.equals(Arrays.asList(5,1)),"nonplayable rows excluded");
        check(Library.parse("\ufeffsong_name,artist_names\r\n\"One,Two\",\"A\"\"B\"\r\n",4).get(0).artist.equals("A\"B"),"quoted CSV");
        try{Library.parse("junk\nfoo",4);throw new AssertionError();}catch(IllegalArgumentException ok){checks++;}
        Studio view=new Studio(lib);view.tab=1;view.source=8;check(view.browseItems().size()==3,"QQ filter");
        view.query="红色";check(view.browseItems().equals(Arrays.asList(5)),"source and text jointly");
        Song alt=item("same","content://a",30000,"audio/mpeg");
        Song duplicate=item("same","content://b",33000,"audio/mpeg");
        lib.add(alt);lib.add(duplicate);
        int before=lib.songs.size();lib.add(item("same","content://c",31500,"audio/mpeg"));
        check(lib.songs.size()==before+1,"ambiguous matches remain separate");
    }
    static void verifyLayout(int w,int h)throws Exception{
        Library db=new Library();Studio ui=new Studio(db);ui.length=32000;
        Preview.screen(ui,w,h,1);
        String play=ui.at(ui.coverW-24,ui.deckY+ui.coverH-46);
        check(play.equals("deckPlay"),"deck play button");
        check(ui.at(w-42,55).equals("custom"),"top add");
        float bottom=ui.nav,player=ui.mini;
        for(int i=0;i<4;i++){
            ui.index=i;ui.drag=i%2==0?-.7f:.3f;
            Preview.screen(ui,w,h,1);
            check(ui.nav==bottom&&ui.mini==player&&db.current==0,"stationary dock");
            for(int j=0;j<4;j++)check(ui.at(21+(j+.5f)*(w-42)/4,ui.nav+24).equals("tab:"+j),"tab");
        }
        ui.drag=0;
        for(String sheet:Arrays.asList("custom","import","queue","quality")){
            ui.sheet=sheet;Preview.screen(ui,w,h,1);
            check(ui.at(w-40,ui.sheetY+47).equals("dismiss"),"dismiss "+sheet);
            check(!ui.at(42,bottom+28).startsWith("tab"),"modal blocks taps");
        }
        ui.sheet="";ui.player=true;Preview.screen(ui,w,h,1);
        check(ui.at(w/2,ui.seekY).equals("seek"),"seek");
        check(ui.at(w-71,ui.nav+31).equals("queue"),"queue button");
        for(Studio.Hit t:ui.hits)check(t.y+t.h<=h&&t.w>0,"control visible "+t.key);
        ui.player=false;ui.tab=1;Preview.screen(ui,w,h,1);
        check(ui.at(110,26+90).equals("input"),"search");
    }
    static void verifyInsets(int top,int bottom){
        int w=412,h=892;
        Studio ui=new Studio(new Library());
        Preview brush=new Preview(new java.awt.image.BufferedImage(w,h,1).createGraphics());
        try{
            ui.draw(brush,w,h,top,bottom);
            check(ui.at(w-42,top+29).equals("custom"),"header offset");
            check(ui.nav==h-bottom-71,"dock offset");
            check(ui.at(w/2,top-1).isEmpty(),"system status area");
            check(ui.at(w/2,h-bottom+1).isEmpty(),"system navigation area");
            for(int i=0;i<4;i++)
                check(ui.at(21+(i+.5f)*(w-42)/4,ui.nav+24).equals("tab:"+i),"safe tab");
            ui.player=true;ui.draw(brush,w,h,top,bottom);
            check(ui.at(w-71,ui.nav+31).equals("queue"),"player respects navigation inset");
        }finally{brush.g.dispose();}
    }
    public static void main(String[] args)throws Exception{
        verifyData();Preview.covers=ImageIO.read(new File("app/src/main/assets/covers.png"));
        for(int[] size:new int[][]{{350,650},{360,800},{384,854},{412,892},{448,998}})verifyLayout(size[0],size[1]);
        verifyInsets(24,48);
        verifyInsets(36,16);
        verifyInsets(46,26);
        System.out.println("PASS "+checks+" assertions including five viewports");
    }
}
