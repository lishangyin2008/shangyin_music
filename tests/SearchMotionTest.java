package studio.flow;

import java.io.File;
import javax.imageio.ImageIO;

public final class SearchMotionTest {
    private static void check(Studio u,String key){
        for(Studio.Hit h:u.hits)if(h.key.equals(key)){
            if(key.equals(u.at(h.x+h.w/2,h.y+h.h/2)))return;
        }
        throw new AssertionError("missing or obscured "+key);
    }
    public static void main(String[] args) throws Exception {
        Preview.covers=ImageIO.read(new File("app/src/main/assets/covers.png"));
        for(int w:new int[]{320,360,412}){
            Studio u=new Studio(new Library());
            u.tab=Navigation.SEARCH;
            u.recentQueries.add("深夜漫游");
            u.recentQueries.add("海边的风");
            SearchPage page=u.searchPage;
            page.type=3;
            assert page.animate(u,.016f);
            assert page.selection.value>0 && page.selection.value<3;
            for(int i=0;i<120;i++)page.animate(u,.016f);
            assert page.selection.value==3;
            page.filters=true;
            u.source=Library.QQ;
            page.animate(u,.016f);
            assert page.selection.value==3;
            u.sound.reduceMotion=true;
            u.source=Library.LOCAL;
            assert !page.animate(u,.016f) && page.selection.value==1;
            Preview.screen(u,w,700,1);
            check(u,"source:"+Library.QQ);
            page.filters=false;
            page.type=0;
            page.animate(u,.016f);
            java.awt.image.BufferedImage search=Preview.screen(u,w,700,1);
            check(u,"recentQuery:0");
            check(u,"searchType:3");
            if(args.length>0)ImageIO.write(search,"png",new File(args[0],"search"+w+".png"));
            u.tab=2;u.filter=2;
            Library.Playlist list=new Library.Playlist("demo","深夜漫游",1);
            u.lib.playlists.add(list);
            u.activePlaylistId=list.id;
            u.sheet="playlistView";
            for(int i=0;i<4;i++)list.songIds.add(i);
            java.awt.image.BufferedImage playlist=Preview.screen(u,w,700,1);
            check(u,"deletePlaylist");
            check(u,"syncLocal");
            if(args.length>0)ImageIO.write(playlist,"png",new File(args[0],"list"+w+".png"));
        }
        System.out.println("PASS search motion, reduced motion, hit routing and local playlist actions");
    }
}
