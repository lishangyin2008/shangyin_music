package studio.flow;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;
import static studio.flow.FlowTest.check;

final class PolishTest {
    private static boolean visible(Studio u,String key){
        return u.hits.stream().anyMatch(h->h.key.equals(key));
    }
    private static void smooth(Spring spring,int hz){
        float previous=Math.abs(spring.target-spring.value);
        for(int i=0;i<2*hz;i++){
            spring.step(1f/hz);
            float distance=Math.abs(spring.target-spring.value);
            if(distance>previous+.00001f)throw new AssertionError("reverse travel at "+hz+" Hz");
            previous=distance;
        }
        check(spring.value==spring.target&&spring.velocity==0,"settles at "+hz);
    }
    private static double imageDelta(BufferedImage a,BufferedImage b){
        long sum=0;
        for(int y=0;y<a.getHeight();y+=2)for(int x=0;x<a.getWidth();x+=2){
            int c=a.getRGB(x,y),d=b.getRGB(x,y);
            for(int shift=0;shift<24;shift+=8)sum+=Math.abs(((c>>shift)&255)-((d>>shift)&255));
        }
        return sum*4d/(3*a.getWidth()*a.getHeight());
    }
    private static void playerFrames(){
        Studio u=new Studio(new Library());u.deckPos=2;u.spin=157;u.coverBreath=.91f;
        PerceptualPalette.Swatch sample = new PerceptualPalette.Swatch(0xff3c2833, Theme.SILVER, 0xff554488);
        u.light.source=song->song==u.lib.now()?sample:null;
        for(int mode=0;mode<3;mode++){
            u.sound.vinyl=mode==1;
            u.lyricsOpen=mode==2;
            for(float p:new float[]{.0001f,.5f,.9999f}){
                u.playerOpen=p;u.player=true;
                BufferedImage opening=Preview.screen(u,360,800,1);
                u.player=false;
                check(imageDelta(opening,Preview.screen(u,360,800,1))==0,"identical when reversing "+mode+" at "+p);
                if(p==.5f)continue;
                u.playerOpen=Math.round(p);
                double delta=imageDelta(opening,Preview.screen(u,360,800,1));
                check(delta<1,"no end-frame jump "+mode+" at "+p+" delta "+delta);
            }
        }
    }
    static void run(){
        playerFrames();
        for(int hz:new int[]{60,90,120,144}){
            Spring p=Spring.fromResponse(0,.5f,1,.001f);
            p.settlePlayer(true);
            int mid=Math.round(.17f*hz);
            for(int i=0;i<mid;i++)p.step(1f/hz);
            check(p.value>.55f&&p.value<.78f,"opening has room to decelerate");
            for(int i=mid;i<Math.ceil(.289*hz);i++){
                check(!p.settled(),"no premature snap at "+hz);p.settlePlayer(true);p.step(1f/hz);
            }
            check(p.settled()&&p.value==1,"no opening tail at "+hz);
            p.settlePlayer(false);
            for(int i=0;i<Math.ceil(.30*hz);i++)p.step(1f/hz);
            check(p.settled()&&p.value==0,"no closing tail at "+hz);
            p.settlePlayer(true);
            for(int i=0;i<hz/7;i++)p.step(1f/hz);
            float before=p.value;p.settlePlayer(false);
            check(p.value==before,"interrupt without a jump at "+hz);
            smooth(p,hz);
            p.snap(.92f);p.velocity=4;p.settlePlayer(true);smooth(p,hz);
            p.snap(.04f);p.velocity=-4;p.settlePlayer(false);smooth(p,hz);
            for(float start:new float[]{.04f,.75f,.999f,1f}){
                Spring card=Spring.fromResponse(start,.39f,1,.001f);
                card.settleCard(1,18);smooth(card,hz);
                card.snap(-start);card.settleCard(-1,-18);smooth(card,hz);
            }
        }
        Studio u=new Studio(new Library());u.deckPos=2;u.length=32000;
        for(float progress:new float[]{0,.001f,.015f,.25f,.48f,.75f,.995f,1}){
            u.playerOpen=progress;u.player=progress>0;
            BufferedImage frame=Preview.screen(u,360,800,1);
            int bright=0;
            for(int x=20;x<340;x+=6)for(int y=60;y<750;y+=6){
                int c=frame.getRGB(x,y);
                if(((c>>16)&255)+((c>>8)&255)+(c&255)>165)bright++;
            }
            check(bright>140,"artwork remains visible at "+progress);
            int sky=u.light.sky;u.player=!u.player;u.light.prepare(u);
            check(sky==u.light.sky,"same backdrop when reversing");
        }
        String cover="https://p.qpic.cn/music/a?b=1&c=2";
        check(cover.equals(RemotePlaylist.qqImage("//p.qpic.cn/music/a?b=1&amp;c=2")),"QQ protocol relative");
        check(cover.equals(RemotePlaylist.qqImage(cover.replace("https:","http:"))),"QQ HTTPS upgrade");
        check(RemotePlaylist.qqImage("https://fakeqpic.cn/x").isEmpty()&&RemotePlaylist.qqImage("null").isEmpty(),"invalid cover");
        RemotePlaylist saved=new RemotePlaylist(OnlineTrack.Platform.QQ,41,"山海","测试","",5,true);
        OnlineTrack track=new OnlineTrack();track.coverUrl=cover;
        saved.useTrackCover(Arrays.asList(new OnlineTrack(),track));
        track.coverUrl="other";saved.useTrackCover(Arrays.asList(track));
        check(cover.equals(saved.coverUrl),"first real artwork retained");
        u.playerOpen=-1;u.player=false;u.tab=2;u.filter=2;u.neteaseBound=u.qqBound=true;
        for(int i=0;i<2181;i++)u.neteaseCreated.add(new RemotePlaylist());
        u.qqPlaylists.add(new RemotePlaylist());u.qqSubscribed.add(saved);
        for(int width:new int[]{350,412,480}){
            u.playlistPlatform=0;u.foldedPlaylists=0;u.scroll=64000;
            Preview.screen(u,width,820,1);
            check(visible(u,"plPlatform:3")&&!visible(u,"extPl:qq:0")&&u.hits.size()<50,"fixed platform selectors and bounded rows");
            u.playlistPlatform=3;
            Preview.screen(u,width,820,1);
            check(u.scroll==0&&visible(u,"extPl:qq:0")&&visible(u,"extPl:qs:0"),"QQ created and saved");
            u.foldedPlaylists=8;
            Preview.screen(u,width,820,1);
            check(!visible(u,"extPl:qq:0")&&visible(u,"extPl:qs:0"),"fold created");
            u.foldedPlaylists=16;
            Preview.screen(u,width,820,1);
            check(visible(u,"extPl:qq:0")&&!visible(u,"extPl:qs:0"),"fold saved");
        }
    }
}
