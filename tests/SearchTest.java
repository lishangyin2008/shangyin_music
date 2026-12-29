package studio.flow;

import java.util.*;
import studio.flow.provider.OnlineTrack;

final class SearchTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static boolean hit(Studio u,String key,float h){
        return u.hits.stream().anyMatch(t->t.key.equals(key)&&t.h>=h&&key.equals(u.at(t.x+t.w/2,t.y+t.h/2)));
    }
    static void checkScreen(Studio u){
        Preview.covers=new java.awt.image.BufferedImage(128,128,1);
        Preview brush=new Preview(new java.awt.image.BufferedImage(480,1000,1).createGraphics());
        SearchPage page=u.searchPage;
        try{
            u.lib.history.add(0);u.query="";u.source=0;
            for(int[] size:new int[][]{{320,600},{350,650},{360,800},{412,892},{448,998}}){
                int w=size[0],h=size[1];
                page.reset(u);u.keyboardHeight=h-340;
                u.draw(brush,w,h,26,34);
                check(hit(u,"suggest:0",48)&&!hit(u,"row:0",1)&&!hit(u,"forgetQueries",1),"empty page, no library clone");
                for(int i=0;i<6;i++)SearchPage.remember(u.recentQueries,"合成历史 "+i);
                u.draw(brush,w,h,26,34);
                check(hit(u,"forgetQueries",48)&&hit(u,"recentQuery:0",48),"history");
                u.scroll=u.maxScroll;u.draw(brush,w,h,26,34);
                check(hit(u,"recentQuery:5",48)&&hit(u,"suggest:0",48)&&!u.hits.stream().anyMatch(t->t.key.startsWith("suggest:")&&t.y+t.h>332),"IME");
                u.recentQueries.clear();
                page.filters=true;u.draw(brush,w,h,26,34);
                check(hit(u,"source:2",48)&&page.back(u),"source filter back");
                u.source=Library.LOCAL;u.query="合成曲目";page.reset(u);
                u.draw(brush,w,h,26,34);
                check(hit(u,"searchType:3",48)&&hit(u,"clear",48)&&hit(u,"row:6",66),"first local hit");
                u.scroll=u.maxScroll;u.draw(brush,w,h,26,34);
                check(hit(u,"row:15005",66)&&u.hits.size()<40,"large list last tap");
                u.keyboardHeight=0;u.draw(brush,w,h,26,34);
                check(hit(u,"row:15005",66),"max after IME hides");
                float last=u.scroll;
                page.choose(u,SearchPage.ARTIST);u.draw(brush,w,h,26,34);
                check(!hit(u,"searchGroup:0",1),"song title is not artist name");
                page.choose(u,SearchPage.SONG);check(u.scroll==last,"tab retained");
                u.query="";u.source=0;
            }
            u.query="歌手";page.reset(u);page.choose(u,SearchPage.ARTIST);u.scroll=640;
            u.draw(brush,360,800,26,34);
            check(hit(u,"searchGroup:10",64)&&page.open(u,10),"artist entry");
            u.draw(brush,360,800,26,34);
            check(page.queue(u).size()==150&&hit(u,"row:16",66)&&hit(u,"searchUp",48),"artist tracks");
            check(page.back(u)&&u.scroll==640,"detail scroll restore");
            u.query="专辑 12";page.reset(u);page.choose(u,SearchPage.ALBUM);u.draw(brush,360,800,26,34);
            check(hit(u,"searchGroup:4",64)&&!hit(u,"searchGroup:5",1),"same album title across artists");
            check(!page.canSearchOnline(u),"album local only");
            String id=u.lib.createPlaylist("合成清晨").id;
            u.query="清晨";page.reset(u);page.choose(u,SearchPage.PLAYLIST);
            u.draw(brush,360,800,26,34);
            check(hit(u,"pl:"+id,64)&&!page.canSearchOnline(u),"existing local playlist");
            u.lib.renamePlaylist(id,"改名");u.draw(brush,360,800,26,34);
            check(!hit(u,"pl:"+id,1),"rename invalidates");
            studio.flow.provider.RemotePlaylist r=new studio.flow.provider.RemotePlaylist();
            r.name="清晨";r.id=120;
            u.neteaseBound=true;u.neteaseSubscribed.add(r);u.bookmarks.items.add(r);
            u.draw(brush,360,800,26,34);
            check(!hit(u,"extPl:ns:0",1),"offline has no platform action");
            u.globalSourceOrder=0;u.draw(brush,360,800,26,34);
            check(hit(u,"extPl:ns:0",64)&&!hit(u,"extPl:saved:0",1),"playlist id once");
            page.choose(u,SearchPage.SONG);check(page.canSearchOnline(u),"songs online");
            u.source=Library.LOCAL;check(!page.canSearchOnline(u),"local never requests");
            u.query="";u.source=0;check(!page.canSearchOnline(u),"clear invalidates");
        }finally{brush.g.dispose();}
    }
    public static void main(String[] args){
        List<String> history=new ArrayList<>();
        for(int i=0;i<8;i++)SearchPage.remember(history,"海风 "+i);
        SearchPage.remember(history," 海风　５ ");
        SearchPage.remember(history,"　 ");
        check(history.size()==6&&Library.norm(history.get(0)).equals("海风 5")&&history.contains("海风 2"),"NFKC history");
        SearchPage.remember(history,"Flow");SearchPage.remember(history,"FLOW");
        check(history.get(0).equals("FLOW")&&!history.contains("Flow"),"history casing");
        Library lib=new Library();
        Studio u=new Studio(lib);u.tab=Navigation.SEARCH;u.query="合成";
        OnlineTrack saved=OnlineTrack.netease(101,"合成音乐","甲","清晨",1000,"",false);
        OnlineTrack live=OnlineTrack.netease(102,"合成音乐","甲","现场",2000,"",false);
        OnlineTrack other=OnlineTrack.qq("q1","合成音乐","乙","清晨",1000,"",false);
        Collections.addAll(u.onlineResults,saved,live,other);
        lib.addOnline(saved);
        check(u.filteredOnline().equals(Arrays.asList(live,other)),"exact identity only");
        u.source=Library.QQ;
        check(u.filteredOnline().equals(Collections.singletonList(other)),"selected source");
        lib.addOnline(other);
        check(u.filteredOnline().isEmpty(),"saved row invalidates visible ids");
        u.query="关键词别名";
        check(u.filteredOnline().size()==1,"retain hits with no visible local match");
        u.source=Library.LOCAL;check(u.filteredOnline().isEmpty(),"local scope");
        u.source=0;u.globalSourceOrder=3;check(u.filteredOnline().isEmpty(),"offline");
        check(lib.songs.size()==6&&lib.playlists.isEmpty()&&lib.queue.size()==4,"search is read only");
        for(int i=0;i<15000;i++)lib.songs.add(new Library.Song("合成曲目 "+i,"歌手 "+(i%100),"专辑 "+(i%40),90000,0,Library.LOCAL));
        u.source=Library.LOCAL;u.query="合成曲目";
        List<Integer> hits=u.browseItems();
        check(hits.size()==15000&&hits==u.browseItems(),"large result reuse");
        u.query="合成曲目　１４９９９";
        check(u.browseItems().equals(Collections.singletonList(15005)),"Chinese query");
        checkScreen(u);
        System.out.println("PASS 5 IME viewports, categories, filters, scroll restoration, search history, stable provider identity, offline and 15000 synthetic tracks");
    }
}
