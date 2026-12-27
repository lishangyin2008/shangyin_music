package studio.flow;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;

/**
 * 60 fps 确定性动效演示（ShangyinMusic 0.3.1）：
 * 轻按缩一下松手弹起 → 无限循环齿轮咬合连续滑卡（0→1→2→3→4 回环至首张，零左侧残留）→
 * 底栏液态胶囊滑动 → 迷你播放器卡片式跃入展开至全屏播放页 → 齿轮切歌动画。
 */
public final class Walkthrough {
    public static void main(String[] args)throws Exception{
        Preview.covers=ImageIO.read(new File("app/src/main/assets/covers.png"));
        Library l=new Library();
        Studio u=new Studio(l);
        u.length=32000;
        BufferedImage img=new BufferedImage(824,1784,BufferedImage.TYPE_3BYTE_BGR);
        BufferedOutputStream out=new BufferedOutputStream(System.out,1048576);
        int fps=60;
        float dt=1f/fps;

        Spring deckPos=Spring.fromResponse(0f,0.25f,0.90f,0.004f);
        Spring cardScale=Spring.fromResponse(1f,0.20f,0.62f,0.001f);
        Spring cardTilt=Spring.fromResponse(0f,0.22f,0.86f,0.02f);
        Spring tabPill=Spring.fromResponse(0f,0.28f,0.84f,0.002f);
        Spring playerOpen=Spring.fromResponse(0f,0.36f,0.89f,0.002f);
        Spring coverBreath=Spring.fromResponse(0.91f,0.38f,0.85f,0.001f);
        Spring trackSlide=Spring.fromResponse(0f,0.24f,0.88f,0.004f);

        for(int i=0;i<fps*11;i++){
            float t=i/(float)fps;

            // 轻按缩一下 → 松手 Q 弹回弹（无长按）
            if(t>=0.40f&&t<0.58f){cardScale.setTarget(0.955f);u.shimmerX=0.28f;}
            else{cardScale.setTarget(1f);}

            // 无限循环齿轮一齿一齿咔哒咬合（0→1→2→3→4 回环至第 1 张，绝不残留半张）
            if(Math.abs(t-0.78f)<0.009f){deckPos.setTarget(1f);deckPos.velocity=4.2f;cardTilt.setTarget(-2.4f);}
            else if(Math.abs(t-1.02f)<0.009f){cardTilt.setTarget(0f);}
            else if(Math.abs(t-1.48f)<0.009f){deckPos.setTarget(2f);deckPos.velocity=4.2f;}
            else if(Math.abs(t-2.18f)<0.009f){deckPos.setTarget(3f);deckPos.velocity=4.2f;}
            else if(Math.abs(t-2.88f)<0.009f){deckPos.setTarget(4f);deckPos.velocity=4.2f;}
            else if(Math.abs(t-3.55f)<0.009f){deckPos.setTarget(3f);deckPos.velocity=-4.2f;}

            // 底栏液态胶囊滑动
            if(t>4.15f&&t<5.15f){u.tab=2;u.filter=2;tabPill.setTarget(2f);}
            else if(t>=5.15f&&t<6.05f){u.tab=1;tabPill.setTarget(1f);}
            else if(t>=6.05f){u.tab=0;tabPill.setTarget(0f);}

            // 迷你播放器卡片式跃入展开至全屏播放页
            if(t>6.55f){u.player=true;playerOpen.setTarget(1f);}
            else{u.player=false;playerOpen.setTarget(0f);}
            u.playing=t>7.05f;
            coverBreath.setTarget(u.playing?1f:0.91f);
            l.now().liked=t>8.15f;
            if(u.playing)u.position=(int)((t-7.05f)*1000);

            // 左滑换歌齿轮切入动画（t=9.25）
            if(Math.abs(t-9.25f)<0.009f){
                l.current=1;u.position=1200;
                trackSlide.snap(0.62f);trackSlide.setTarget(0f);trackSlide.velocity=-2.2f;
            }

            deckPos.step(dt);cardScale.step(dt);cardTilt.step(dt);
            tabPill.step(dt);playerOpen.step(dt);coverBreath.step(dt);trackSlide.step(dt);

            u.deckPos=deckPos.value;
            u.index=((Math.round(deckPos.value)%4)+4)%4;
            u.cardScale=cardScale.value;
            u.cardTilt=cardTilt.value;
            u.tabPill=tabPill.value;
            u.tabStretch=tabPill.velocity*0.75f;
            u.playerOpen=playerOpen.value;
            u.coverBreath=coverBreath.value;
            u.trackSlide=trackSlide.value;
            u.ambientPhase=t*0.55f;

            Graphics2D g=img.createGraphics();g.scale(2,2);
            u.draw(new Preview(g),412,892,26,14);g.dispose();
            out.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
        }
        out.flush();
    }
}
