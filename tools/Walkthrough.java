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

        Spring deckPos=Spring.fromResponse(0f,0.25f,0.90f,0.004f);
        Spring cardScale=Spring.fromResponse(1f,0.20f,0.62f,0.001f);
        Spring cardTilt=Spring.fromResponse(0f,0.22f,0.86f,0.02f);
        Spring tabPill=Spring.fromResponse(0f,0.28f,0.84f,0.002f);
        Spring playerOpen=Spring.fromResponse(0f,0.36f,0.89f,0.002f);
        Spring coverBreath=Spring.fromResponse(0.91f,0.38f,0.85f,0.001f);
        Spring trackSlide=Spring.fromResponse(0f,0.24f,0.88f,0.004f);

        Spring lyrics=Spring.fromResponse(0,.42f,.94f,.001f);
        Spring sheet=Spring.fromResponse(0,.34f,.89f,.001f);
        u.lyricsSheet=Lyrics.guide(0);u.guide=true;
        for(int i=0;i<fps*14;i++){
            float t=i/(float)fps;

            cardScale.setTarget(t>.34f&&t<.52f?.955f:1);
            if(i==36||i==87){deckPos.setTarget(i==36?1:0);deckPos.velocity=i==36?4.2f:-4.2f;}
            u.player=t>=2.15f;
            playerOpen.setResponse(u.player?0.38f:0.36f,u.player?0.86f:0.72f);
            playerOpen.setTarget(u.player?1:0);
            u.playing=t>2.8f;coverBreath.setTarget(u.playing?1f:.91f);
            l.now().liked=t>3.35f;
            u.lyricsOpen=t>=4.0f&&t<12.8f;
            lyrics.setTarget(u.lyricsOpen?1:0);lyrics.step(dt);u.lyricMix=lyrics.value;
            if(t>2.8f)u.position=(int)((t-2.8f)*1000)+10850;
            u.scrubbing=t>=6.15f&&t<7.3f;
            if(u.scrubbing){
                float p=Spring.clamp((t-6.15f)/1.15f,0,1);
                u.position=Math.round(14200+9800*p*p*(3-2*p));
                u.seekMix=(float)Math.sin(Math.PI*p);
            }else if(t>=7.3f){u.position=(int)(24000+(t-7.3f)*1000);u.seekMix=0;}
            if(i==492)u.stage.jump();
            if(t>=8.2f)u.position=(int)(9000+(t-8.2f)*1000);
            u.stage.step(dt,false);
            boolean sound=t>9.65f&&t<12.15f;
            u.sheet=sound?"sound":"";u.renderSheet="sound";
            sheet.setTarget(sound?1:0);sheet.step(dt);u.sheetOpen=sheet.value;
            if(i==632)u.sound.choose(1);
            if(i==679)u.sound.choose(2);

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
