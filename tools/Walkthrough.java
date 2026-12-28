package studio.flow;

import java.awt.*;
import java.awt.image.*;
import java.io.*;
import javax.imageio.ImageIO;

/** Shared production renderer. Offline 60 fps choreography, no audio. */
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

        Spring deckPos=Spring.fromResponse(0f,0.29f,0.73f,0.004f);
        Spring cardScale=Spring.fromResponse(1f,0.20f,0.62f,0.001f);
        Spring cardTilt=Spring.fromResponse(0f,0.22f,0.86f,0.02f);
        Spring tabPill=Spring.fromResponse(0f,0.31f,0.64f,0.002f);
        Spring playerOpen=Spring.fromResponse(0f,0.36f,0.89f,0.002f);
        Spring coverBreath=Spring.fromResponse(0.91f,0.38f,0.85f,0.001f);
        Spring trackSlide=Spring.fromResponse(0f,0.24f,0.88f,0.004f);

        Spring lyrics=Spring.fromResponse(0,.38f,.78f,.001f);
        Spring sheet=Spring.fromResponse(0,.37f,.71f,.001f);
        u.lyricsSheet=Lyrics.guide(0);u.guide=true;
        Spring focus=Spring.fromResponse(0,.42f,.81f,.001f);
        Spring transport=Spring.fromResponse(0,.24f,.8f,.002f);
        for(int i=0;i<fps*18;i++){
            float t=i/(float)fps;

            cardScale.setTarget(t>.34f&&t<.52f?.955f:1);
            if(i==36||i==87){deckPos.setTarget(i==36?1:0);deckPos.velocity=i==36?4.2f:-4.2f;}
            u.player=t>=2.15f&&t<9.65f;
            playerOpen.setResponse(u.player?0.40f:0.38f,u.player?0.74f:0.62f);
            playerOpen.setTarget(u.player?1:0);
            if(t>1.80f&&t<2.15f)playerOpen.snap((t-1.80f)*1.35f);
            if(t>9.36f&&t<9.65f)playerOpen.snap(1-(t-9.36f)*1.12f);
            u.playing=t>2.8f;
            transport.setTarget(u.playing?1:0);transport.step(dt);u.playAmount=transport.value;
            coverBreath.setTarget(u.playing?1f:.91f);
            l.now().liked=t>3.35f;
            u.lyricsOpen=t>=4.0f&&t<9.30f;
            lyrics.setTarget(u.lyricsOpen?1:0);lyrics.step(dt);u.lyricMix=lyrics.value;
            if(t>2.8f)u.position=(int)((t-2.8f)*1000)+10850;
            focus.setTarget(t>=6.2f&&t<7.6f?1:0);focus.step(dt);u.lyricFocus=focus.value;
            if(i==480)u.stage.move(u.stage.offset(),-142);
            if(i==548)u.stage.follow();
            u.stage.step(dt,false);
            if(i==605)Preview.sampleLibrary(u);
            boolean calendar=t>10.2f&&t<12.45f,records=t>13.1f&&t<15.45f;
            u.sheet=calendar?"calendar":records?"records":"";
            u.renderSheet=t<13?"calendar":"records";
            sheet.setTarget(calendar||records?1:0);sheet.step(dt);u.sheetOpen=sheet.value;

            if(i==819)u.collection.beginSleeve(u,1);
            if(i>=819&&i<844)u.collection.dragSleeve((i-819)*4,412);
            if(i==844)u.collection.releaseSleeve(430,false);
            if(i==906)u.collection.openSleeve(u,1);
            float drag=Spring.clamp((t-16f)/.6f,0,1);
            if(t>=16&&t<16.6f)tabPill.snap(drag*2.13f);
            if(t>=16.6f){u.tab=2;tabPill.setTarget(2);}
            if(t>17.38f){u.tab=0;tabPill.setTarget(0);}
            u.tabLift=(float)Math.sin(drag*Math.PI);
            u.collection.stepDrawer(dt,false);
            deckPos.step(dt);cardScale.step(dt);cardTilt.step(dt);
            tabPill.step(dt);playerOpen.step(dt);coverBreath.step(dt);trackSlide.step(dt);

            u.deckPos=deckPos.value;
            u.index=((Math.round(deckPos.value)%4)+4)%4;
            u.cardScale=cardScale.value;
            u.cardTilt=cardTilt.value;
            u.tabPill=tabPill.value;
            u.tabStretch=tabPill.velocity*.85f+u.tabLift*7;
            u.playerOpen=playerOpen.value;
            u.coverBreath=coverBreath.value;
            u.trackSlide=trackSlide.value;
            u.ambientPhase=t*0.55f;

            Graphics2D g=img.createGraphics();g.scale(2,2);
            Preview proof=new Preview(g);proof.surface=img;u.draw(proof,412,892,26,14);g.dispose();
            out.write(((DataBufferByte)img.getRaster().getDataBuffer()).getData());
        }
        out.flush();
    }
}
