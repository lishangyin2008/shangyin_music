package studio.flow;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;

/** Deterministic motion proof using the real Studio drawing code. Pipe BGR24 into ffmpeg. */
public final class Walkthrough {
    static float ease(float x){float t=Math.max(0,Math.min(x,1));return t*t*(3-2*t);}
    public static void main(String[] args)throws Exception{
        Preview.covers=ImageIO.read(new File("app/src/main/assets/covers.png"));
        Library l=new Library();
        Studio u=new Studio(l);
        u.length=32000;
        BufferedImage img=new BufferedImage(824,1784,BufferedImage.TYPE_3BYTE_BGR);
        BufferedOutputStream out=new BufferedOutputStream(System.out,1048576);
        int fps=30;
        for(int i=0;i<fps*12;i++){
            float t=i/(float)fps;
            u.index=t<2?0:t<3.6f?1:t<5.2f?2:t<6.5f?1:0;
            u.drag=0;
            if(t>1.42f&&t<2)u.drag=ease((t-1.42f)/.58f);
            if(t>3.02f&&t<3.6f)u.drag=ease((t-3.02f)/.58f);
            if(t>4.62f&&t<5.2f)u.drag=-ease((t-4.62f)/.58f);
            if(t>5.92f&&t<6.5f)u.drag=-ease((t-5.92f)/.58f);
            u.sheet=t>7&&t<8.8f?"custom":"";
            u.player=t>9.45f;
            u.playing=t>9.14f;
            l.now().liked=t>10.16f;
            if(u.playing)u.position=(int)((t-9.14f)*1000);
            if(t>11.02f){l.current=1;u.position=(int)((t-11.02f)*1000);}
            Graphics2D g=img.createGraphics();g.scale(2,2);
            u.draw(new Preview(g),412,892,26,14);g.dispose();
            out.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
        }
        out.flush();
    }
}
