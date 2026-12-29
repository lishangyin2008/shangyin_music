package studio.flow;

import static studio.flow.FlowTest.check;
import java.awt.image.BufferedImage;

final class ProfileTest {
    private static boolean has(Studio u,String key){
        return u.hits.stream().anyMatch(h->key.equals(h.key));
    }
    static void run(){
        check("云 端".equals(ProfilePage.cleanName("  云\n端  ")),"single-line profile name");
        check(ProfilePage.cleanName(null).isEmpty(),"default identity");
        String longName="星河🌙星河🌙星河🌙星河🌙星河🌙星河🌙星🌙星";
        String shortName=ProfilePage.cleanName(longName);
        check(shortName.endsWith("🌙")&&shortName.codePointCount(0,shortName.length())==20,"preserve unicode");
        Preview brush=new Preview(new BufferedImage(490,1100,1).createGraphics());
        try{
            for(int[] size:new int[][]{{350,650},{360,800},{384,854},{412,892},{448,998}}){
                int w=size[0],h=size[1];
                Studio u=new Studio(new Library());u.tab=Navigation.MINE;
                u.profile.nickname=shortName;
                u.draw(brush,w,h,26,34);
                check("profile".equals(u.at(41,56))&&"import".equals(u.at(w-134,56)),"profile hit regions");
                u.sheet="profile";u.draw(brush,w,h,26,34);
                check(has(u,"profileAvatar")&&has(u,"profileCover")&&has(u,"profileName"),"all fields editable");
                check(!has(u,"tab:0")&&u.hits.stream().noneMatch(t->t.key.startsWith("profile")&&t.y+t.h>h-34),"profile respects safe area");
                u.sheet="tools";u.draw(brush,w,h,26,34);
                check(has(u,"devices")&&has(u,"accounts")&&has(u,"calendar")&&has(u,"custom"),"toolbox");
                u.sheet="";u.navigation.openToolsDevice(u);u.navigation.back(u);
                check(u.sheet.equals("tools")&&u.tab==Navigation.MINE,"return to toolbox");
                u.sheet="recent";u.lib.remember(1);u.draw(brush,w,h,26,34);
                check(has(u,"history:1"),"recent playback");
                u.sheet="";u.filter=2;u.playlistPlatform=3;u.qqBound=true;
                u.foldedPlaylists=2;u.foldGroups();
                check(u.allCollapsed()&&u.foldedPlaylists==26,"only fold QQ groups");
                u.foldGroups();
                check(!u.allCollapsed()&&u.foldedPlaylists==2,"preserve other platform folds");
            }
        }finally{brush.g.dispose();}
    }
}
