package studio.flow;

import static studio.flow.FlowTest.check;
import java.awt.image.BufferedImage;
import java.util.ArrayList;

final class ShelfTest {
    private static boolean has(Studio u,String key){
        return u.hits.stream().anyMatch(t->key.equals(t.key));
    }
    static void run(){
        Preview brush=new Preview(new BufferedImage(490,1100,1).createGraphics());
        try{
            for(int[] size:new int[][]{{350,650},{360,800},{384,854},{412,892},{448,998}}){
                int w=size[0],h=size[1];
                Studio u=new Studio(new Library());
                u.tab=Navigation.SHELF;
                u.draw(brush,w,h,26,34);
                check(has(u,"saveAlbum")&&!has(u,"sleeve:0"),"empty shelf");
                Preview.sampleLibrary(u);
                for(int i=0;i<20;i++)u.lib.createPlaylist("歌单"+i);
                u.draw(brush,w,h,26,34);
                check(u.hits.stream().filter(t->t.key.equals("sleeve:0")).count()==1,"only cover opens record");
                check(has(u,"focusAlbum:1"),"adjacent cover only focuses");
                check(u.at(w-86,56).equals("search"),"search anchor");
                u.collection.rack.snap(2);
                u.shelf.setMode(u,1);
                u.draw(brush,w,h,26,34);
                check(has(u,"shelfPick:2")&&has(u,"shelfCenter:1"),"spine selection retained");
                u.shelf.change(u,1);
                u.draw(brush,w,h,26,34);
                check(u.shelf.mode()==0&&u.shelf.count(u)==20,"independent CD mode");
                u.shelf.setMode(u,2);
                u.draw(brush,w,h,26,34);
                u.scroll=u.maxScroll;
                u.draw(brush,w,h,26,34);
                check(has(u,"shelfPick:19"),"final CD in grid reachable");
                float pos=u.scroll;
                u.navigation.go(u,Navigation.SEARCH);
                u.recentQueries.add("演示");
                u.draw(brush,w,h,26,34);
                check(has(u,"recentQuery:0")&&has(u,"forgetQueries")&&!has(u,"row:0"),"search landing");
                u.navigation.back(u);
                check(u.tab==Navigation.SHELF&&u.scroll==pos&&u.shelf.mode()==2,"search return restores grid");
                u.shelf.change(u,0);
                check(u.shelf.mode()==1,"album mode retained");
                u.shelf.change(u,2);
                u.draw(brush,w,h,26,34);
                check(!has(u,"shelfMode")&&!has(u,"shelfFilter")&&u.shelf.mix.ids.isEmpty()&&!has(u,"dailyPlay")&&has(u,"dailyBrowse"),"no fake daily records");
                u.lib.playlists.get(0).songIds.addAll(java.util.Arrays.asList(0,1,2,3));
                u.shelf.mix.invalidate();u.draw(brush,w,h,26,34);
                check(has(u,"dailyPlay")&&has(u,"dailyRefresh")&&u.shelf.mix.ids.size()==4,"playlist controls");
                ArrayList<Integer> day=new ArrayList<>(u.shelf.mix.ids);
                u.draw(brush,w,h,26,34);
                check(day.equals(u.shelf.mix.ids),"daily order stable");
                u.navigation.go(u,Navigation.MINE);
                u.draw(brush,w,h,26,34);
                check(has(u,"tools")&&has(u,"recent")&&has(u,"queue")&&has(u,"downloads")&&has(u,"import"),"utility routes retained");
                u.navigation.go(u,Navigation.DEVICES);u.navigation.back(u);
                check(u.tab==Navigation.MINE,"device return");
                u.scroll=122;
                u.navigation.filter(u,2,false);
                check(u.scroll==0,"fresh playlist list starts at top");
                u.scroll=200;
                u.navigation.filter(u,0,false);
                check(u.scroll==122,"restore songs");
                u.navigation.filter(u,2,false);
                check(u.scroll==200,"restore playlist position");
                u.navigation.go(u,Navigation.SEARCH);
                for(int i=0;i<6;i++)u.recentQueries.add("搜索"+i);
                u.keyboardHeight=h-340;
                u.draw(brush,w,h,26,34);
                check(u.contentBottom()==332&&u.maxScroll>0,"IME bounds");
                u.scroll=u.maxScroll;
                u.draw(brush,w,h,26,34);
                check(has(u,"recentQuery:5")&&u.hits.stream().noneMatch(t->t.key.startsWith("recentQuery:")&&t.y+t.h>332),"last term above keyboard");
                u.keyboardHeight=0;
                u.draw(brush,w,h,26,34);
                check(u.scroll<=u.maxScroll&&u.contentBottom()<u.mini,"keyboard dismissal clamps list");
                u.navigation.go(u,Navigation.HOME_PAGE);
                u.sheet="settings";u.preferences.open();
                u.draw(brush,w,h,26,34);
                check(has(u,"settingsSection:5")&&!has(u,"tab:0"),"directory blocks dock");
                u.preferences.select(u,4);
                u.draw(brush,w,h,26,34);
                check(has(u,"downloadFormat")&&!has(u,"playlist"),"download settings independent of playlist import");
                u.sheet="";
                u.navigation.openSettingsDevice(u);
                u.navigation.back(u);
                u.draw(brush,w,h,26,34);
                check(u.tab==Navigation.HOME_PAGE&&has(u,"settingsDevice"),"device returns to settings section");
                check(u.preferences.back(u)&&!u.preferences.back(u),"return to directory then close");
            }
        }finally{brush.g.dispose();}
    }
}
