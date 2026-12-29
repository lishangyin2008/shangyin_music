package studio.flow;

import java.util.*;
import studio.flow.provider.OnlineTrack;

final class SearchTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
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
        System.out.println("PASS search history, stable provider identity, offline and 15000 synthetic tracks");
    }
}
