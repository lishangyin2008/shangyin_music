package studio.flow;
import static studio.flow.Spring.*;
import static studio.flow.Theme.*;

/** Pure UI and bounded parameter edits. Effects are committed on gesture release. */
final class SoundPanel {
    float mid,left,right,fadeLeft,fadeRight,feedLeft,feedRight;
    private static final String[] TITLE={"频率","增益","Q 值"};
    void draw(Studio u,float y,float foot){
        Brush g=u.g;
        SoundProfile p=u.sound;
        float w=u.w;
        u.upper=y;u.lower=u.h-foot-6;u.sheetMax=Math.max(0,y+808-u.lower);
        g.save();g.clip(0,y,w,u.lower-y,0);
        y-=Math.min(u.sheetScroll,u.sheetMax);
        int acc=u.accent();
        // 顶部单行实际链路状态 + 一键旁路（绝不虚标 bit-perfect）
        u.left(u.output+"  ·  "+u.effects,24,y+12,11.8f,true,p.bypass?TEXT_TERTIARY:TEXT_SECONDARY,w-122);
        String bpLabel=p.bypass?"已旁路":"旁路";
        if(p.bypass)g.fill(w-84,y,64,26,13,acc);
        else u.glass(w-84,y,64,26,13,0x22ffffff,0x0cffffff,false);
        u.center(bpLabel,w-52,y+13,11.5f,true,p.bypass?Theme.onAccent(acc):TEXT_PRIMARY,60);
        u.hit(w-90,y-6,74,38,"audioBypass","音效旁路开关");
        y+=34;
        float seg=(w-40)/4f;
        for(int i=0;i<4;i++){
            float x=20+i*seg;
            boolean active=!p.bypass&&p.preset==i;
            if(active)g.fill(x+3,y,seg-6,36,18,Spring.withAlpha(acc,.24f));
            else u.glass(x+3,y,seg-6,36,18,0x1cffffff,0x08ffffff,false);
            if(active)g.edge(x+3.5f,y+.5f,seg-7,35,17.5f,1.1f,acc);
            u.center(SoundProfile.NAMES[i],x+seg/2,y+18,13f,active,active?acc:TEXT_PRIMARY,seg-4);
            u.hit(x,y,seg,36,"preset:"+i,SoundProfile.NAMES[i]);
        }
        y+=46;u.glass(20,y,w-40,148,20,0x1dffffff,0x0affffff);
        mid=y+74;seg=(w-56)/10;
        g.fill(32,mid,w-64,1,0,0x24ffffff);
        for(int i=0;i<10;i++){
            float x=28+(i+.5f)*seg,sy=mid-(p.bypass?0:p.gains[i])*4.2f;
            int barCol=p.bypass?TEXT_TERTIARY:acc;
            u.center((p.gains[i]>0?"+":"")+p.gains[i],x,y+13,9.5f,true,p.gains[i]==0||p.bypass?TEXT_TERTIARY:acc,seg);
            g.fill(x-1.6f,mid-42,3.2f,84,2,0x29ffffff);
            g.fill(x-1.6f,Math.min(mid,sy),3.2f,Math.abs(mid-sy),2,barCol);
            g.fill(x-5.5f,sy-5.5f,11,11,5.5f,p.bypass?0x99ffffff:0xffffffff);
            u.center(SoundProfile.LABEL[i],x,y+134,9.5f,false,TEXT_SECONDARY,seg+2);
            u.hit(x-seg/2,mid-52,seg,104,"eq:"+i,SoundProfile.LABEL[i]+" Hz");
        }
        y+=162;
        String eqHead=p.autoEqName.isEmpty()?"参数均衡  ·  单峰":"AutoEq · "+p.autoEqName;
        u.left(eqHead,26,y+10,12,true,TEXT_SECONDARY,w-190);
        u.right(p.peqFilters.isEmpty()?"导入 AutoEq":"清除预设",w-74,y+10,12f,true,acc,90);
        u.hit(w-162,y-8,92,34,p.peqFilters.isEmpty()?"importAutoEq":"clearAutoEq","AutoEq 预设");
        u.right("重置",w-26,y+10,12f,true,TEXT_SECONDARY,44);
        u.hit(w-66,y-8,52,34,"audioReset","重置均衡器");
        y+=26;seg=(w-40)/3f;
        String[] data={p.peakHz+" Hz",p.peakDb+" dB",Float.toString(p.q10/10f)};
        for(int i=0;i<3;i++){
            float x=20+seg*i;
            u.glass(x+3,y,seg-6,66,16,0x20ffffff,0x0affffff);
            u.center(TITLE[i],x+seg/2,y+13,11,false,TEXT_SECONDARY,seg);
            u.center(data[i],x+seg/2,y+30,13,true,TEXT_PRIMARY,seg);
            for(int k=0;k<2;k++){
                u.center(k==0?"−":"+",x+seg*(.25f+.5f*k),y+50,17,true,acc,seg/2);
                u.hit(x+seg*.5f*k,y+33,seg/2,33,"peak:"+(i*2+k),TITLE[i]+(k==0?"降低":"提高"));
            }
        }
        y+=84;
        u.left("左",26,y,12f,true,TEXT_SECONDARY,28);u.right("右",w-26,y,12f,true,TEXT_SECONDARY,28);
        left=60;right=w-60;
        g.fill(left,y-2,right-left,4,2,0x3fffffff);
        g.fill(w/2-1,y-6,2,12,1,TEXT_SECONDARY);
        g.fill(w/2+p.balance*(right-left)/200-7,y-7,14,14,7,p.bypass?TEXT_TERTIARY:acc);
        u.hit(left-13,y-18,right-left+26,36,"balance","左右声道平衡");
        y+=24;
        u.left("交叉馈送",26,y+6,12.5f,true,TEXT_PRIMARY,96);
        u.right(p.crossfeed==0?"关闭":p.crossfeed+"%",w-26,y+6,12,true,p.bypass?TEXT_TERTIARY:acc,88);
        feedLeft=34;feedRight=w-34;
        float fThumb=feedLeft+(feedRight-feedLeft)*p.crossfeed/100f;
        g.fill(feedLeft,y+28,feedRight-feedLeft,4,2,0x35ffffff);
        if(p.crossfeed>0&&!p.bypass)g.fill(feedLeft,y+28,fThumb-feedLeft,4,2,acc);
        g.fill(fThumb-7,y+23,14,14,7,TEXT_PRIMARY);
        u.hit(20,y+12,w-40,34,"crossfeed","交叉馈送 0 到 100%");
        y+=48;
        u.glass(20,y,w-40,250,20,SURFACE_CARD,0x0bffffff);
        u.toggleRow(20,y,w-40,"防削波增益余量 (Headroom)",p.headroom,"audioHeadroom",true);
        u.toggleRow(20,y+50,w-40,"动态音量均衡",p.autoLevel,"audioLevel",true);
        u.toggleRow(20,y+100,w-40,"下一首预载 · 在线会用流量",p.gapless,"audioGap",true);
        u.toggleRow(20,y+150,w-40,"切歌淡入",p.fade,"audioFade",true);
        u.toggleRow(20,y+200,w-40,"黑胶唱片模式",p.vinyl,"audioVinyl",false);
        y+=262;
        u.left("交叉淡化",26,y+8,12.5f,true,TEXT_PRIMARY,96);
        u.right(!p.gapless?"需开启下一首预载":p.crossfade==0?"关闭 · 无缝衔接":p.crossfade+" 秒",w-26,y+8,12,true,acc,w-150);
        fadeLeft=34;fadeRight=w-34;
        float thumb=fadeLeft+(fadeRight-fadeLeft)*p.crossfade/12f;
        g.fill(fadeLeft,y+31,fadeRight-fadeLeft,4,2,0x35ffffff);
        if(p.crossfade>0)g.fill(fadeLeft,y+31,thumb-fadeLeft,4,2,acc);
        g.fill(thumb-7,y+26,14,14,7,TEXT_PRIMARY);
        u.hit(20,y+16,w-40,35,"crossfade","交叉淡化 0 到 12 秒");
        y+=48;
        u.center("注：经系统音频会话处理，未实测设备不宣称 bit-perfect",w/2,y+10,10.5f,false,TEXT_TERTIARY,w-44);
        g.restore();u.upper=0;u.lower=u.h;
    }
    void drag(SoundProfile p,String k,float x,float y){
        if(k.equals("crossfade")){
            p.crossfade=Overlap.seconds(Math.round(12*(x-fadeLeft)/Math.max(1,fadeRight-fadeLeft)));
        }else if(k.equals("crossfeed")){
            p.crossfeed=Math.round(clamp(100*(x-feedLeft)/Math.max(1,feedRight-feedLeft),0,100));
            if(p.crossfeed<4)p.crossfeed=0;
        }else if(k.equals("balance")){
            p.balance=Math.round(clamp((x-left)/(right-left)*200-100,-100,100));
            if(Math.abs(p.balance)<5)p.balance=0;
        }else{
            int band=Integer.parseInt(k.substring(3));
            p.gains[band]=Math.round(clamp((mid-y)/4.2f,-10,10));p.preset=-1;p.eq=true;p.bypass=false;
        }
    }
    static void apply(SoundProfile p,String key,int n){
        switch(key){
            case "preset":p.choose(n);p.bypass=false;break;
            case "peak":
                int d=n%2==0?-1:1;
                if(n/2==0)p.peakHz=Math.round(clamp((float)(p.peakHz*Math.pow(2,d/3.0)),30,16000));
                if(n/2==1)p.peakDb=(int)clamp(p.peakDb+d,-10,10);
                if(n/2==2)p.q10=(int)clamp(p.q10+2*d,2,60);
                p.eq=true;p.preset=-1;p.bypass=false;break;
            case "audioBypass":p.bypass=!p.bypass;break;
            case "audioHeadroom":p.headroom=!p.headroom;break;
            case "clearAutoEq":p.clearAutoEq();break;
            case "audioReset":p.choose(0);p.peakHz=1000;p.q10=10;p.balance=0;p.crossfeed=0;p.bypass=false;break;
            case "audioLevel":p.autoLevel=!p.autoLevel;break;
            case "audioGap":p.gapless=!p.gapless;break;
            case "audioSkip":p.skip=!p.skip;break;
            case "audioMotion":p.reduceMotion=!p.reduceMotion;break;
            case "audioVinyl":p.vinyl=!p.vinyl;break;
            case "audioFade":p.fade=!p.fade;break;
        }
    }
}
