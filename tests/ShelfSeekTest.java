package studio.flow;

import java.awt.image.BufferedImage;
import java.util.Collections;

public final class ShelfSeekTest {
    private static Studio.Hit target(Studio u,String key){
        return u.hits.stream().filter(t->key.equals(t.key)).findFirst().orElseThrow();
    }
    private static void geometry(Studio u,int mode){
        Studio.Hit front=target(u,"shelfPick:75");
        Studio.Hit side=target(u,mode==2?"shelfPick:76":"shelfCenter:76");
        if(mode==2){assert side.x>=front.x+front.w||side.y>=front.y+front.h;return;}
        assert side.x<front.x+front.w-10&&side.x+side.w>front.x+front.w+12;
        assert side.y>front.y+20;
        float mid=side.y+side.h/2;
        assert u.at(front.x+front.w-5,mid).equals(front.key);
        assert u.at(front.x+front.w+10,mid).equals(side.key);
        assert u.at(front.x-10,mid).equals("shelfCenter:74");
    }
    public static void main(String[] args){
        Preview.covers=new BufferedImage(128,128,1);
        Preview brush=new Preview(new BufferedImage(490,1100,1).createGraphics());
        try{
            for(int w:new int[]{350,412,448}){
                Studio u=new Studio(new Library());u.tab=Navigation.SHELF;
                ShelfPage s=u.shelf;s.change(u,1);
                int h=w==350?650:892;
                for(int i=0;i<151;i++){
                    if(i<2){
                        u.draw(brush,w,h,26,34);
                        assert u.hits.stream().noneMatch(t->t.key.equals("shelfSeek"));
                    }
                    u.lib.createPlaylist("合成 "+i+String.join("",Collections.nCopies(12,"长标题🌙")));
                }
                s.filter=1;
                u.draw(brush,w,h,26,34);
                assert s.count(u)==151;
                assert u.at(w/2f,26+137).equals("shelfFind");
                assert s.find(u,"不存在").isEmpty();
                assert s.find(u,"长标题🌙").size()==151;
                for(int mode=0;mode<3;mode++){
                    s.setMode(u,mode);u.draw(brush,w,h,26,34);
                    float y=26+170+20;
                    assert u.at(41,y).equals("shelfFirst")&&u.at(w-41,y).equals("shelfLast");
                    assert u.at(w/2f,y).equals("shelfSeek");
                    s.jump(u,0);u.draw(brush,w,h,26,34);
                    for(int i=0;i<151;i++){
                        s.scrub(u,78+(w-156)*i/150f);
                        assert s.preview==i&&s.cdRack.rack.target==0;
                    }
                    s.release(u,true);assert s.preview<0&&s.cdRack.rack.target==0;
                    for(int pos:new int[]{150,75,0,75}){
                        s.scrub(u,78+(w-156)*pos/150f);s.release(u,false);
                        u.draw(brush,w,h,26,34);
                        assert u.hits.stream().anyMatch(t->t.key.equals("shelfPick:"+pos));
                        if(pos==75)geometry(u,mode);
                        assert s.action(u,pos).equals("pl:"+u.lib.playlists.get(pos).id);
                        float scroll=u.scroll;u.navigation.go(u,Navigation.SEARCH);u.navigation.back(u);
                        u.draw(brush,w,h,26,34);
                        assert u.scroll==scroll&&s.filter==1&&s.cdRack.rack.target==pos;
                        assert !u.playing&&!u.player&&u.sheet.isEmpty();
                    }
                }
                u.scroll=0;u.draw(brush,w,h,26,34);
                s.setMode(u,1);assert s.cdRack.rack.target==0;
                u.qqBound=true;
                u.qqPlaylists.add(new studio.flow.provider.RemotePlaylist(
                    studio.flow.provider.OnlineTrack.Platform.QQ,42,"Synth Mix","","",3,false));
                s.filter=3;assert s.find(u,"mix").isEmpty();
                s.filter=4;ShelfPage.Match remote=s.find(u,"  sYnTh  ").get(0);
                assert s.focusMatch(u,remote)&&s.action(u,0).equals("extPl:qq:0");
                u.qqPlaylists.clear();assert !s.focusMatch(u,remote);
                s.filter=1;
                ShelfPage.Match local=s.find(u,"合成 75长").get(0);
                u.lib.createPlaylist("插入一项");assert s.focusMatch(u,local);
                assert s.cdRack.rack.target==76&&s.filter==1;
                assert !u.playing&&!u.player&&u.sheet.isEmpty();
            }
        }finally{brush.g.dispose();}
        System.out.println("PASS 151 playlist locator, empty/single, long titles, three modes, cancel and return");
    }
}
