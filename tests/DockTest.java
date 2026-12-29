package studio.flow;

import java.awt.image.BufferedImage;
import java.util.Collections;

/** Change only the history art. The page must show through both bars without stealing a tap. */
final class DockTest {
    static void check(boolean ok,String item){
        if(!ok)throw new AssertionError(item);
    }
    private static int[] render(int mode,int foot,boolean blur,int color){
        int w=412,h=892;
        Preview.covers=new BufferedImage(256,256,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<128;y++)for(int x=128;x<256;x++)Preview.covers.setRGB(x,y,color);
        BufferedImage image=new BufferedImage(w,h,BufferedImage.TYPE_INT_RGB);
        Preview brush=new Preview(image.createGraphics());brush.surface=image;
        Studio u=new Studio(new Library());
        u.accentMode=mode;u.homeFx.values[3]=blur?50:0;
        u.lib.history.addAll(Collections.nCopies(9,1));
        try{
            u.draw(brush,w,h,26,foot);
            u.scroll=u.maxScroll-186;
            u.draw(brush,w,h,26,foot);
            int m=(int)u.mini,n=(int)u.nav;
            int[] sample={image.getRGB(44,m-3),image.getRGB(44,m+5),
                image.getRGB(44,m+64),image.getRGB(44,n+15)};
            check(u.at(44,m-3).isEmpty()&&u.at(44,m+64).isEmpty(),"no hidden history taps");
            check("full".equals(u.at(44,m+26))&&"toggle".equals(u.at(w-86,m+30))
                &&"next".equals(u.at(w-42,m+30))&&"like:0".equals(u.at(w-130,m+30)),"mini targets");
            for(int i=0;i<3;i++)
                check(("tab:"+i).equals(u.at(Navigation.INSET+Navigation.span(w)*(i+.5f),n+30)),"tabs");
            u.scroll=u.maxScroll;
            u.draw(brush,w,h,26,foot);
            check(u.hits.stream().anyMatch(t->t.key.equals("history:1")&&t.h>=65.99f
                &&Math.abs(t.y+t.h-m+12)<.1f),"complete last row");
            check("like:1".equals(u.at(w-40,m-45)),"last heart");
            u.tab=Navigation.SEARCH;u.keyboardHeight=370;u.scroll=0;
            u.draw(brush,w,h,26,foot);
            check(u.hits.stream().noneMatch(t->t.key.startsWith("history:")&&t.y+t.h>h-378),"IME bound");
            return sample;
        }finally{brush.g.dispose();}
    }
    public static void main(String[] args){
        for(int mode=0;mode<3;mode++)for(int foot:new int[]{12,48})for(boolean blur:new boolean[]{false,true}){
            int[] red=render(mode,foot,blur,0xffff1010),blue=render(mode,foot,blur,0xff1010ff);
            for(int i=0;i<red.length;i++){
                int delta=((red[i]>>16)&255)-((blue[i]>>16)&255);
                check(delta>(i%2==0?160:blur?38:12),"sample "+i+" blur="+blur+" red delta="+delta);
            }
        }
        System.out.println("PASS dock: three themes, gesture/buttons, blur/fallback, both lenses, hit targets, last row, IME");
    }
}
