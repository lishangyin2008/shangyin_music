package studio.flow;

public final class InteractionKitTest {
    public static void main(String[] args) {
        assert InteractionKit.ticks("toggleAutoSync");
        assert InteractionKit.ticks("audioLevel");
        assert InteractionKit.ticks("plPlatform:3");
        assert !InteractionKit.ticks("eq:1");
        assert !InteractionKit.ticks("dismiss");
        assert InteractionKit.fraction(-1)==0;
        assert InteractionKit.fraction(.4f)==.4f;
        assert InteractionKit.fraction(3)==1;
        Studio u=new Studio(new Library());
        assert !InteractionKit.tickForTap(u,"plPlatform:0");
        assert InteractionKit.tickForTap(u,"plPlatform:1");
        assert !InteractionKit.tickForTap(u,"filter:"+u.filter);
        assert !InteractionKit.tickForTap(u,"source:"+u.source);
        assert !InteractionKit.tickForTap(u,"preset:"+u.sound.preset);
        assert InteractionKit.tickForTap(u,"toggleLyrics");
        assert InteractionKit.detent("balance",-14,5);
        assert !InteractionKit.detent("balance",0,6);
        assert InteractionKit.detent("eq:3",2,0);
        assert !InteractionKit.detent("eq:3",0,0);
        assert !InteractionKit.detent("eq:3",-4,-3);
        assert InteractionKit.detent("crossfeed",91,100);
        assert !InteractionKit.detent("crossfeed",60,65);
        assert InteractionKit.detent("crossfade",4,5);
        u.pressedKey="toggle";u.pressScale=.93f;
        assert u.pressFactor("toggle")==.93f;
        u.sound.reduceMotion=true;
        assert u.pressFactor("toggle")==1;
        u.clearPress();
        assert u.pressedKey.isEmpty()&&u.pressScale==1;
        Preview.covers=new java.awt.image.BufferedImage(256,256,1);
        u.tab=2;
        java.awt.image.BufferedImage idle=Preview.screen(u,360,740,1);
        Studio.Hit tile=u.hits.stream().filter(h->"downloads".equals(h.key)).findFirst().get();
        u.pressX=tile.x+tile.w/2;u.pressY=tile.y+tile.h/2;
        u.pressedKey=tile.key;
        int x=(int)tile.x+14,y=(int)tile.y+12;
        assert Preview.screen(u,360,740,1).getRGB(x,y)!=idle.getRGB(x,y);
        assert u.at(u.pressX,u.pressY).equals(tile.key);
        u.pressReleased=true;
        assert Preview.screen(u,360,740,1).getRGB(x,y)==idle.getRGB(x,y);
        u.clearPress();
        assert Preview.screen(u,360,740,1).getRGB(x,y)==idle.getRGB(x,y);
        System.out.println("InteractionKitTest OK");
    }
}
