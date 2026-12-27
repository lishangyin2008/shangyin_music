package studio.flow;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;

/**
 * 60 fps 确定性动效演示（调用真实 Studio 绘制与与端上完全一致的连续 deckPos 弹簧引擎）。
 * 展示：按压弹性、长按浮起拖拽切卡、反向连续拉回、底栏液态胶囊滑行、弹层弹簧升降、全屏播放器上浮展开与封面呼吸。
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

        Spring deckPos=Spring.fromResponse(0f,0.34f,0.88f,0.001f);
        Spring cardScale=Spring.fromResponse(1f,0.22f,0.78f,0.001f);
        Spring cardLift=Spring.fromResponse(0f,0.28f,0.84f,0.05f);
        Spring cardTilt=Spring.fromResponse(0f,0.26f,0.82f,0.02f);
        Spring tabPill=Spring.fromResponse(0f,0.30f,0.82f,0.001f);
        Spring sheetOpen=Spring.fromResponse(0f,0.36f,0.88f,0.001f);
        Spring playerOpen=Spring.fromResponse(0f,0.38f,0.90f,0.001f);
        Spring coverBreath=Spring.fromResponse(0.91f,0.42f,0.86f,0.001f);

        for(int i=0;i<fps*11;i++){
            float t=i/(float)fps;

            // 0.0–0.55 静止
            // 0.55–0.90 按压弹性回缩
            // 0.90–1.35 长按浮起并轻微倾斜
            // 1.35–2.25 连续丝滑甩到第 1 张（速度驱动，无硬切无瞬移）
            // 2.25–3.15 连续丝滑甩到第 2 张
            // 3.15–4.15 双向反向拉回第 1 张（验证 C^∞ 连续对称）
            if(t<0.55f){
                cardScale.setTarget(1f);cardLift.setTarget(0f);cardTilt.setTarget(0f);u.cardLifted=false;
            }else if(t<0.90f){
                cardScale.setTarget(0.962f);u.shimmerX=0.28f;
            }else if(t<1.35f){
                cardScale.setTarget(1.038f);cardLift.setTarget(-6f);u.cardLifted=true;u.shimmerX=0.45f;
            }else if(t<2.25f){
                deckPos.setTarget(1f);
                if(t<1.65f){u.shimmerX=0.45f+(t-1.35f)*1.1f;cardTilt.setTarget(-2.4f);}
                else{u.cardLifted=false;cardScale.setTarget(1f);cardLift.setTarget(0f);cardTilt.setTarget(0f);}
            }else if(t<3.15f){
                deckPos.setTarget(2f);
                u.shimmerX=0.6f;
            }else if(t<4.15f){
                deckPos.setTarget(1f);
                u.shimmerX=0.35f;
            }

            // 4.25–5.85 底栏液态胶囊丝滑滑行
            if(t>4.25f&&t<5.25f){u.tab=2;tabPill.setTarget(2f);}
            else if(t>=5.25f&&t<6.2f){u.tab=0;tabPill.setTarget(0f);}

            // 6.25–7.85 底部弹层弹簧升降
            if(t>6.25f&&t<7.75f){u.sheet="custom";u.renderSheet="custom";sheetOpen.setTarget(1f);}
            else{u.sheet="";sheetOpen.setTarget(0f);}

            // 8.05–11.0 全屏播放器丝滑展开与封面呼吸缩放
            if(t>8.05f){u.player=true;playerOpen.setTarget(1f);}
            else{u.player=false;playerOpen.setTarget(0f);}
            u.playing=t>8.55f;
            coverBreath.setTarget(u.playing?1f:0.91f);
            l.now().liked=t>9.55f;
            if(u.playing)u.position=(int)((t-8.55f)*1000);
            if(t>10.15f){l.current=1;u.position=(int)((t-10.15f)*1000);}

            deckPos.step(dt);cardScale.step(dt);cardLift.step(dt);cardTilt.step(dt);
            tabPill.step(dt);sheetOpen.step(dt);playerOpen.step(dt);coverBreath.step(dt);

            u.deckPos=deckPos.value;
            u.index=((Math.round(deckPos.value)%4)+4)%4;
            u.cardScale=cardScale.value;
            u.cardLiftY=cardLift.value;
            u.cardTilt=cardTilt.value;
            u.tabPill=tabPill.value;
            u.tabStretch=tabPill.velocity*0.75f;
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
