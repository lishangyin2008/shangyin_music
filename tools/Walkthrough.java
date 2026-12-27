package studio.flow;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;

/**
 * 确定性动效演示（调用真实 Studio 绘制与 Spring 物理引擎，输出 BGR24 至 FFmpeg）。
 * 展示：卡片按压弹性、长按浮起拖拽切卡、底栏液态胶囊滑动、弹层弹簧升降、全屏播放器丝滑展开与封面呼吸。
 */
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
        float dt=1f/fps;

        Spring cardScale=new Spring(1f,Spring.STIFF_PRESS,Spring.DAMP_PRESS);
        Spring cardLift=new Spring(0f,Spring.STIFF_CARD,Spring.DAMP_CARD);
        Spring drag=new Spring(0f,Spring.STIFF_CARD,Spring.DAMP_CARD);
        Spring tabPill=new Spring(0f,Spring.STIFF_SNAPPY,Spring.DAMP_SNAPPY);
        Spring sheetOpen=new Spring(0f,Spring.STIFF_SHEET,Spring.DAMP_SHEET);
        Spring playerOpen=new Spring(0f,Spring.STIFF_SHEET,Spring.DAMP_SHEET);
        Spring coverBreath=new Spring(0.92f,Spring.STIFF_SMOOTH,Spring.DAMP_SMOOTH);

        int prevIdx=0;
        for(int i=0;i<fps*12;i++){
            float t=i/(float)fps;

            // 1. 按压弹性 + 长按浮起拖拽切卡
            if(t<0.7f){cardScale.setTarget(1f);cardLift.setTarget(0f);u.cardLifted=false;drag.setTarget(0f);}
            else if(t<1.05f){cardScale.setTarget(0.955f);u.shimmerX=0.25f;}
            else if(t<1.45f){cardScale.setTarget(1.038f);cardLift.setTarget(-6f);u.cardLifted=true;u.shimmerX=0.45f;}
            else if(t<2.1f){
                float p=ease((t-1.45f)/0.65f);
                drag.snap(p);u.shimmerX=0.45f+p*0.4f;u.cardTilt=-p*2.6f;
            }else if(t<2.15f){
                u.index=1;drag.snap(0f);u.cardLifted=false;cardScale.setTarget(1f);cardLift.setTarget(0f);u.cardTilt=0f;
            }else if(t<3.4f){
                drag.setTarget(0f);
                float p=t>2.7f?ease((t-2.7f)/0.55f):0f;
                if(t>2.7f&&t<3.25f){drag.snap(p);u.shimmerX=0.3f+p*0.5f;}
                if(t>=3.25f&&u.index!=2){u.index=2;drag.snap(0f);}
            }

            // 2. 背景色温同步平滑插值
            if(u.index!=prevIdx){
                u.bgFrom=Studio.SKY[prevIdx];u.bgTo=Studio.SKY[u.index];
                u.glowFrom=Studio.GLOW[prevIdx];u.glowTo=Studio.GLOW[u.index];
                u.bgMix=0f;prevIdx=u.index;
            }
            u.bgMix=Math.min(1f,u.bgMix+dt*2.8f);

            // 3. 底栏液态胶囊滑动演示
            if(t>4.0f&&t<5.4f){u.tab=2;tabPill.setTarget(2f);}
            else if(t>=5.4f&&t<6.4f){u.tab=0;tabPill.setTarget(0f);}

            // 4. 弹层弹簧升降
            if(t>6.7f&&t<8.3f){u.sheet="custom";u.renderSheet="custom";sheetOpen.setTarget(1f);}
            else{u.sheet="";sheetOpen.setTarget(0f);}

            // 5. 全屏播放器丝滑展开与封面呼吸缩放
            if(t>8.65f){u.player=true;playerOpen.setTarget(1f);}
            else{u.player=false;playerOpen.setTarget(0f);}
            u.playing=t>9.0f;
            coverBreath.setTarget(u.playing?1f:0.91f);
            l.now().liked=t>10.2f;
            if(u.playing)u.position=(int)((t-9.0f)*1000);
            if(t>10.9f){l.current=1;u.position=(int)((t-10.9f)*1000);}

            cardScale.step(dt);cardLift.step(dt);drag.step(dt);
            tabPill.step(dt);sheetOpen.step(dt);playerOpen.step(dt);coverBreath.step(dt);

            u.cardScale=cardScale.value;
            u.cardLiftY=cardLift.value;
            u.drag=drag.value;
            u.tabPill=tabPill.value;
            u.tabStretch=tabPill.velocity*0.9f;
            u.sheetOpen=sheetOpen.value;
            if(sheetOpen.value<0.01f&&u.sheet.isEmpty())u.renderSheet="";
            u.playerOpen=playerOpen.value;
            u.coverBreath=coverBreath.value;
            u.ambientPhase=t*0.55f;

            Graphics2D g=img.createGraphics();g.scale(2,2);
            u.draw(new Preview(g),412,892,26,14);g.dispose();
            out.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
        }
        out.flush();
    }
}
