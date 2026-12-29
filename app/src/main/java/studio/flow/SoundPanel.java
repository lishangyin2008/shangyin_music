package studio.flow;
import static studio.flow.Spring.*;
import static studio.flow.Theme.*;

/** Pure UI and bounded parameter edits. Effects are committed on gesture release. */
final class SoundPanel {
    float mid,left,right,fadeLeft,fadeRight;
    private static final String[] TITLE={"频率","增益","Q 值"};
    void draw(Studio u,float y,float foot){
        Brush g=u.g;
        SoundProfile p=u.sound;
        float w=u.w;
        u.upper=y;u.lower=u.h-foot-6;u.sheetMax=Math.max(0,y+722-u.lower);
        g.save();g.clip(0,y,w,u.lower-y,0);
        y-=Math.min(u.sheetScroll,u.sheetMax);
        u.left(u.output+"   ·   "+u.effects,26,y+6,12,true,TEXT_SECONDARY,w-52);
        y+=24;int acc=u.accent();
        float seg=(w-40)/4f;
        for(int i=0;i<4;i++){
            float x=20+i*seg;
            if(p.preset==i)g.fill(x+3,y,seg-6,36,18,acc);
            else u.glass(x+3,y,seg-6,36,18,0x23ffffff,0x0bffffff);
            u.center(SoundProfile.NAMES[i],x+seg/2,y+18,13.5f,true,p.preset==i?Theme.onAccent(acc):TEXT_PRIMARY,seg-4);
            u.hit(x,y,seg,36,"preset:"+i,SoundProfile.NAMES[i]);
        }
        y+=48;u.glass(20,y,w-40,152,20,0x1dffffff,0x0affffff);
        mid=y+76;seg=(w-56)/10;
        g.fill(32,mid,w-64,1,0,0x24ffffff);
        for(int i=0;i<10;i++){
            float x=28+(i+.5f)*seg,sy=mid-p.gains[i]*4.4f;
            u.center((p.gains[i]>0?"+":"")+p.gains[i],x,y+13,9.5f,true,p.gains[i]==0?TEXT_TERTIARY:acc,seg);
            g.fill(x-1.6f,mid-44,3.2f,88,2,0x29ffffff);
            g.fill(x-1.6f,Math.min(mid,sy),3.2f,Math.abs(mid-sy),2,acc);
            g.fill(x-5.5f,sy-5.5f,11,11,5.5f,0xffffffff);
            u.center(SoundProfile.LABEL[i],x,y+138,9.5f,false,TEXT_SECONDARY,seg+2);
            u.hit(x-seg/2,mid-52,seg,104,"eq:"+i,SoundProfile.LABEL[i]+" Hz");
        }
        y+=168;
        u.left("参数均衡  ·  单峰",26,y+8,12,true,TEXT_SECONDARY,w-150);
        u.right("重置",w-26,y+8,12.5f,true,acc,85);
        u.hit(w-101,y-9,84,34,"audioReset","重置均衡器");
        y+=24;seg=(w-40)/3f;
        String[] data={p.peakHz+" Hz",p.peakDb+" dB",Float.toString(p.q10/10f)};
        for(int i=0;i<3;i++){
            float x=20+seg*i;
            u.glass(x+3,y,seg-6,68,16,0x23ffffff,0x0affffff);
            u.center(TITLE[i],x+seg/2,y+13,11,false,TEXT_SECONDARY,seg);
            u.center(data[i],x+seg/2,y+31,13,true,TEXT_PRIMARY,seg);
            for(int k=0;k<2;k++){
                u.center(k==0?"−":"+",x+seg*(.25f+.5f*k),y+52,17,true,acc,seg/2);
                u.hit(x+seg*.5f*k,y+34,seg/2,34,"peak:"+(i*2+k),TITLE[i]+(k==0?"降低":"提高"));
            }
        }
        y+=86;
        u.left("左",26,y,12.5f,true,TEXT_SECONDARY,32);u.right("右",w-26,y,12.5f,true,TEXT_SECONDARY,32);
        left=62;right=w-62;
        g.fill(left,y-2,right-left,4,2,0x3fffffff);
        g.fill(w/2-1,y-6,2,12,1,TEXT_SECONDARY);
        g.fill(w/2+p.balance*(right-left)/200-7,y-7,14,14,7,acc);
        u.hit(left-13,y-18,right-left+26,36,"balance","左右声道平衡");
        y+=22;
        u.glass(20,y,w-40,250,20,SURFACE_CARD,0x0bffffff);
        u.toggleRow(20,y,w-40,"动态音量均衡",p.autoLevel,"audioLevel",true);
        u.toggleRow(20,y+50,w-40,"下一首预载 · 在线会用流量",p.gapless,"audioGap",true);
        u.toggleRow(20,y+100,w-40,"切歌淡入",p.fade,"audioFade",true);
        u.toggleRow(20,y+150,w-40,"黑胶唱片",p.vinyl,"audioVinyl",true);
        u.toggleRow(20,y+200,w-40,"减少动态效果",p.reduceMotion,"audioMotion",false);
        y+=262;
        u.left("交叉淡化",26,y+8,13,true,TEXT_PRIMARY,96);
        u.right(!p.gapless?"需开启下一首预载":p.crossfade==0?"关闭 · 无缝衔接":p.crossfade+" 秒",w-26,y+8,12,true,acc,w-150);
        fadeLeft=34;fadeRight=w-34;
        float thumb=fadeLeft+(fadeRight-fadeLeft)*p.crossfade/12f;
        g.fill(fadeLeft,y+31,fadeRight-fadeLeft,4,2,0x35ffffff);
        if(p.crossfade>0)g.fill(fadeLeft,y+31,thumb-fadeLeft,4,2,acc);
        g.fill(thumb-7,y+26,14,14,7,TEXT_PRIMARY);
        u.hit(20,y+16,w-40,35,"crossfade","交叉淡化 0 到 12 秒");
        g.restore();u.upper=0;u.lower=u.h;
    }
    void drag(SoundProfile p,String k,float x,float y){
        if(k.equals("crossfade")){
            p.crossfade=Overlap.seconds(Math.round(12*(x-fadeLeft)/Math.max(1,fadeRight-fadeLeft)));
        }else if(k.equals("balance")){
            p.balance=Math.round(clamp((x-left)/(right-left)*200-100,-100,100));
            if(Math.abs(p.balance)<5)p.balance=0;
        }else{
            int band=Integer.parseInt(k.substring(3));
            p.gains[band]=Math.round(clamp((mid-y)/4.4f,-10,10));p.preset=-1;p.eq=true;
        }
    }
    static void apply(SoundProfile p,String key,int n){
        switch(key){
            case "preset":p.choose(n);break;
            case "peak":
                int d=n%2==0?-1:1;
                if(n/2==0)p.peakHz=Math.round(clamp((float)(p.peakHz*Math.pow(2,d/3.0)),30,16000));
                if(n/2==1)p.peakDb=(int)clamp(p.peakDb+d,-10,10);
                if(n/2==2)p.q10=(int)clamp(p.q10+2*d,2,60);
                p.eq=true;p.preset=-1;break;
            case "audioReset":p.choose(0);p.peakHz=1000;p.q10=10;p.balance=0;break;
            case "audioLevel":p.autoLevel=!p.autoLevel;break;
            case "audioGap":p.gapless=!p.gapless;break;
            case "audioSkip":p.skip=!p.skip;break;
            case "audioMotion":p.reduceMotion=!p.reduceMotion;break;
            case "audioVinyl":p.vinyl=!p.vinyl;break;
            case "audioFade":p.fade=!p.fade;break;
        }
    }
}
