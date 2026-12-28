package studio.flow;
import static studio.flow.Icons.*;
import static studio.flow.Theme.*;

/** Two-column playback layout keeps the transport and lyrics on screen together. */
final class WidePlayer {
    static void draw(Studio u){
        Brush g=u.g;Library.Song s=u.lib.now();
        float w=u.w,h=u.h,top=u.top,bottom=u.nav+65,split=w*.43f;
        int acc=u.accent(),tone=Studio.artIndex(s);
        g.gradientDiag(0,0,w,h,0,AMBIENT[tone],BG_VOID);
        g.glow(w*.4f,h*.42f,h*.88f,Spring.withAlpha(COVER_GLOW[tone],.35f));
        float cx=split/2+10,cy=top+30;
        u.icon(DOWN,42,cy,20,2,TEXT_PRIMARY);u.hit(10,top,70,60,"back","收起");
        float visible=Spring.clamp(u.wideTools,0,1);
        if(visible>.01f){
            g.saveAlpha(76,top,split-76,60,visible);
            float step=(split-84)/3;
            String[] aux={"quality","sound","queue"};
            for(int i=0;i<3;i++){
                float c=76+step*(i+.5f);
                if(i==0)u.center(u.switching?"…":QualityPlan.NAMES[u.details.isEmpty()?u.lib.prefer:u.actualTier],c,cy,13,true,acc,step);
                if(i==1)u.center("EQ",c,cy,15,true,u.sound.eq?acc:TEXT_SECONDARY,step);
                if(i==2)u.icon(LIST,c,cy,21,2,TEXT_PRIMARY);
                if(visible>.55f)u.hit(c-step/2,cy-24,step,48,aux[i],i==0?"音质":i==1?"听感":"播放队列");
            }
            g.restore();
        }
        float size=Math.min(split-48,bottom-top-146),y=top+59;
        u.softShadow(cx-size/2,y,size,size,19,COVER_GLOW[tone],0.85f);
        g.art(s.art,cx-size/2,y,size,size,19);
        g.edgeDiag(cx-size/2,y,size,size,19,.8f,0x60ffffff,0x0affffff);
        u.center(s.name,cx,y+size+27,22,true,TEXT_PRIMARY,split-48);
        u.center(s.artist,cx,y+size+55,14,false,TEXT_SECONDARY,split-48);
        float x=split+28,end=w-54;
        u.seekStart=x;u.seekEnd=end;u.seekY=bottom-91;
        u.stage.draw(u,x,top+6,end-x,u.seekY-top-34,false);
        if(visible>.01f){
        g.saveAlpha(x-16,u.seekY-24,end-x+32,54,visible);
        float t=Spring.clamp(u.position/(float)Math.max(1,u.length),0,1),r=2+2*u.seekMix;
        int previewMs=u.stage.targetTimeMs();
        boolean hasPreview=previewMs>=0&&u.length>0;
        if(hasPreview){
            float tp=Spring.clamp(previewMs/(float)Math.max(1,u.length),0,1),barW=end-x;
            g.fill(x,u.seekY-r,barW,2*r,r,0x22ffffff);
            if(tp>t){
                g.fill(x,u.seekY-r,barW*t,2*r,r,Spring.withAlpha(acc,0.44f));
                for(float dx=x+barW*t;dx<x+barW*tp;dx+=8f)g.fill(dx,u.seekY-r,Math.min(5f,x+barW*tp-dx),2*r,r,Spring.withAlpha(acc,0.34f));
            }else{
                g.fill(x,u.seekY-r,barW*tp,2*r,r,Spring.withAlpha(acc,0.40f));
                for(float dx=x+barW*tp;dx<x+barW*t;dx+=8f)g.fill(dx,u.seekY-r,Math.min(5f,x+barW*t-dx),2*r,r,0x28ffffff);
            }
            g.fill(x+barW*t-4,u.seekY-4,8,8,4,0x80ffffff);
            g.fill(x+barW*tp-6,u.seekY-6,12,12,6,Spring.withAlpha(acc,0.25f));
            g.edge(x+barW*tp-6,u.seekY-6,12,12,6,1.4f,Spring.withAlpha(acc,0.90f));
        }else{
            g.fill(x,u.seekY-r,end-x,2*r,r,0x36ffffff);
            g.fill(x,u.seekY-r,(end-x)*t,2*r,r,acc);
            g.fill(x+(end-x)*t-6,u.seekY-6,12,12,6,TEXT_PRIMARY);
        }
        if(visible>.55f)u.hit(x-16,u.seekY-21,end-x+32,42,"seek","播放进度");
        u.left(Library.clock(u.position),x,u.seekY+17,11,false,hasPreview?0x66ffffff:TEXT_SECONDARY,64);
        u.right(hasPreview?Library.clock(previewMs):Library.clock(u.length),end,u.seekY+17,11,hasPreview,hasPreview?acc:TEXT_SECONDARY,64);
        g.restore();
        }
        cy=bottom-32;
        if(visible>.01f){
            g.saveAlpha(x-16,cy-32,end-x+32,70,visible);
            u.glass(x-10,cy-29,end-x+20,58,29,SURFACE_GLASS_TOP,SURFACE_GLASS_BOT,true);
            g.restore();
        }
        String[] keys={"mode","prev","toggle","next","like:"+u.lib.current};
        String[] labels={"播放模式","上一首","播放或暂停","下一首",s.liked?"取消喜欢":"喜欢"};
        for(int i=0;i<5;i++){
            float step=(end-x)/5,c=x+step*(i+.5f);
            if(i==0){
                u.icon(u.lib.mode==2?SHUFFLE:REPEAT,c,cy,20,1.85f,u.lib.mode==0?TEXT_SECONDARY:acc);
                if(u.lib.mode==1)u.center("1",c,cy,9,true,acc,10);
            }else if(i==4)u.icon(HEART,c,cy,21,s.liked?0:1.9f,s.liked?CORAL:TEXT_PRIMARY);
            else if(i==2)u.transport(c,cy,28);
            else u.icon(i==1?PREV:NEXT,c,cy,21,0,TEXT_PRIMARY);
            u.hit(c-step/2,cy-26,step,52,keys[i],labels[i]);
        }
    }
}
