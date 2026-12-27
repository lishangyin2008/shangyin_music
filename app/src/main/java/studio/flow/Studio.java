package studio.flow;
import static studio.flow.Icons.*;
import java.util.*;
import studio.flow.Library.Song;

/** Single scene graph for device and off-device visual tests. All controls stay in display order. */
final class Studio {
    final Library lib;
    static final int WHITE=0xfffcfcff,SECOND=0xffacafbb,BLUE=0xff93c6ff,ROSE=0xffff6280;
    static final String[] TABS={"首页","搜索","资料库","设备"};
    static final int[] SKY={0xff213964,0xff541224,0xff283b31,0xff2e2f39};
    static final int[] GLOW={0xff89b4ff,0xfffa685c,0xffa2daac,0xffc9c6df};
    static int artIndex(Song s){return s.art<0?Math.abs(s.name.hashCode()%4):s.art;}
    static class Hit {
        final float x,y,w,h;
        final String key,label;
        Hit(float X,float Y,float W,float H,String k,String l){x=X;y=Y;w=W;h=H;key=k;label=l;}
        boolean has(float a,float b){return a>=x&&a<x+w&&b>=y&&b<y+h;}
    }
    final ArrayList<Hit> hits=new ArrayList<>();
    int tab,index,filter,position,length,source;
    boolean playing,player,editing;
    String query="",sheet="",status="";
    final Set<Integer> selected=new LinkedHashSet<>();
    float w,h,scroll,maxScroll,top,nav,mini,coverH,coverW,deckY,drag,seekY,sheetY,sheetScroll,sheetMax,lower,upper;

    // ===== 苹果式物理动画状态（默认值均为静止终态，保证无头测试与静态预览兼容） =====
    float deckPos=Float.NaN;  // 连续浮点卡片游标；NaN 表示静止跟随 index + drag
    float cardScale=1f, cardLiftY=0f, cardTilt=0f, shimmerX=0.35f;
    boolean cardLifted;
    float tabPill=-1f, tabStretch=0f;
    float filterPill=-1f;
    float playerOpen=-1f;     // <0 表示跟随 player 布尔值（0 或 1）
    float sheetOpen=-1f;      // <0 表示跟随 sheet 非空状态（0 或 1）
    String renderSheet="";    // 收起动画期间保留渲染的弹层名称
    float coverBreath=-1f;    // <0 表示跟随 playing 状态
    int bgFrom=SKY[0], bgTo=SKY[0], glowFrom=GLOW[0], glowTo=GLOW[0];
    float bgMix=1f, ambientPhase=0f;
    float toastAlpha=-1f;     // <0 表示跟随 status 非空
    String pressedKey="";
    float pressScale=1f;
    float overscrollY=0f;

    Brush g;
    Studio(Library l){lib=l;}

    float resolvedPlayer(){return playerOpen<0f?(player?1f:0f):Spring.clamp(playerOpen,0f,1.08f);}
    float resolvedSheet(){return sheetOpen<0f?(sheet.isEmpty()?0f:1f):Spring.clamp(sheetOpen,0f,1.08f);}
    String activeSheet(){return !sheet.isEmpty()?sheet:renderSheet;}
    float resolvedTabPill(){return tabPill<0f?tab:Spring.clamp(tabPill,-0.2f,3.2f);}
    float resolvedFilterPill(){return filterPill<0f?filter:Spring.clamp(filterPill,-0.2f,3.2f);}
    float resolvedCoverBreath(){return coverBreath<0f?(playing?1f:0.93f):Spring.clamp(coverBreath,0.82f,1.06f);}
    float resolvedToastAlpha(){return toastAlpha<0f?(status.isEmpty()?0f:1f):Spring.clamp(toastAlpha,0f,1f);}
    float pressFactor(String key){return !pressedKey.isEmpty()&&pressedKey.equals(key)?pressScale:1f;}

    void hit(float x,float y,float width,float height,String key,String label){
        float yy=Math.max(y,upper),hh=Math.min(y+height,lower)-yy;
        if(hh>0)hits.add(new Hit(x,yy,width,hh,key,label));
    }
    String at(float x,float y){
        for(int i=hits.size()-1;i>=0;i--)if(hits.get(i).has(x,y))return hits.get(i).key;
        return "";
    }
    void left(String t,float x,float mid,float size,boolean bold,int c,float width){g.text(t,x,mid,size,bold,c,0,width);}
    void center(String t,float x,float mid,float size,boolean bold,int c,float width){g.text(t,x,mid,size,bold,c,1,width);}
    void icon(String s,float cx,float cy,float sz,float line,int color){g.path(s,cx-sz/2,cy-sz/2,sz,line,color);}

    /** 增强版液态玻璃容器：柔和外阴影 + 通透折射双渐变 + 顶部弧光 + 左上亮右下柔方向棱边。 */
    void glass(float x,float y,float a,float b,float r,int light,int dark){
        glass(x,y,a,b,r,light,dark,false);
    }
    void glass(float x,float y,float a,float b,float r,int light,int dark,boolean elevated){
        if(a<=0||b<=0)return;
        float shadowAlpha=elevated?0.34f:0.18f;
        g.fill(x,y+(elevated?6f:2.5f),a,b,r,Spring.withAlpha(0xff000000,shadowAlpha));
        g.gradient(x,y,a,b,r,light,dark);
        // 斜向液态折射 sheen
        g.gradientDiag(x,y,a,b,r,elevated?0x24ffffff:0x14e8f3ff,0x04a8cbff);
        // 顶部柔和弧面高光带
        float sheenH=Math.min(b*0.38f,24f);
        if(a>r*1.5f&&sheenH>4f){
            g.gradient(x+r*0.28f,y+1f,a-r*0.56f,sheenH,Math.max(0f,Math.min(r-1f,sheenH*0.5f)),
                elevated?0x28ffffff:0x1cffffff,0x00ffffff);
        }
        // 方向性斜向棱边（左上迎光、右下折射冷蓝）
        g.edgeDiag(x+.55f,y+.55f,a-1.1f,b-1.1f,Math.max(0f,r-.55f),elevated?1.25f:1.05f,
            elevated?0x82ffffff:0x5cffffff,elevated?0x309ac8ff:0x1f8cc0ff);
        // 顶部 1px 极光高光与底部极细反光
        if(a>2*r+4f){
            g.fill(x+r,y+0.5f,a-2*r,0.9f,0.45f,0x38ffffff);
            g.fill(x+r,y+b-1.2f,a-2*r,0.75f,0.35f,0x14b8d8ff);
        }
    }

    /** 液态玻璃高亮胶囊滑块（底栏/分段条共用）。 */
    void liquidCapsule(float x,float y,float a,float b,float r){
        g.fill(x,y+1.5f,a,b,r,0x22000000);
        g.gradient(x,y,a,b,r,0x44c2e0ff,0x2268a4ff);
        g.gradientDiag(x,y,a,b,r,0x28ffffff,0x0688c2ff);
        if(a>r*1.4f){
            g.gradient(x+r*0.3f,y+1f,a-r*0.6f,Math.min(b*0.42f,18f),Math.max(0f,r-1f),0x30ffffff,0x00ffffff);
        }
        g.edgeDiag(x+0.5f,y+0.5f,a-1f,b-1f,Math.max(0f,r-0.5f),1.05f,0x72e6f3ff,0x2884bcff);
    }

    void round(float cx,float cy,float d){
        glass(cx-d/2,cy-d/2,d,d,d/2,0x34ffffff,0x14cddcff,false);
    }
    void round(float cx,float cy,float d,String key){
        float sc=pressFactor(key);
        if(Math.abs(sc-1f)>0.002f){g.save();g.scale(sc,sc,cx,cy);round(cx,cy,d);g.restore();}
        else round(cx,cy,d);
    }
    void wave(float x,float y,int col){
        int[] lengths={9,20,28,16,9};
        for(int i=0;i<5;i++)g.fill(x+i*5.8f,y-lengths[i]*.5f,3.6f,lengths[i],2,col);
    }

    private int wrapIndex(int i,int n){return ((i%n)+n)%n;}
    float resolvedDeckPos(int n){
        if(n<=0)return 0f;
        if(!Float.isNaN(deckPos))return deckPos;
        return index+Math.max(-1.05f,Math.min(1.05f,drag));
    }

    int blendedSky(int fallbackPalette){
        if(tab==0&&!lib.deck.isEmpty()&&!Float.isNaN(deckPos)){
            int n=lib.deck.size();
            int b=(int)Math.floor(deckPos);
            float f=deckPos-(float)Math.floor(deckPos);
            int p0=artIndex(lib.songs.get(lib.deck.get(wrapIndex(b,n))));
            int p1=artIndex(lib.songs.get(lib.deck.get(wrapIndex(b+1,n))));
            return Spring.lerpColor(SKY[p0],SKY[p1],f);
        }
        if(bgMix<0.999f)return Spring.lerpColor(bgFrom,bgTo,bgMix);
        return SKY[fallbackPalette];
    }
    int blendedGlow(int fallbackPalette){
        if(tab==0&&!lib.deck.isEmpty()&&!Float.isNaN(deckPos)){
            int n=lib.deck.size();
            int b=(int)Math.floor(deckPos);
            float f=deckPos-(float)Math.floor(deckPos);
            int p0=artIndex(lib.songs.get(lib.deck.get(wrapIndex(b,n))));
            int p1=artIndex(lib.songs.get(lib.deck.get(wrapIndex(b+1,n))));
            return Spring.lerpColor(GLOW[p0],GLOW[p1],f);
        }
        if(bgMix<0.999f)return Spring.lerpColor(glowFrom,glowTo,bgMix);
        return GLOW[fallbackPalette];
    }

    void draw(Brush b,float width,float height,float head,float foot){
        w=width;h=height;top=head;g=b;hits.clear();upper=0;lower=h;
        nav=h-foot-71;mini=nav-69;
        if(lib.deck.isEmpty()){
            for(int i=0;i<Math.min(4,lib.songs.size());i++)lib.deck.add(i);
        }
        if(index<0||index>=lib.deck.size())index=0;
        int palette=artIndex(lib.songs.get(lib.deck.get(index)));
        g.fill(0,0,w,h,0,0xff08090d);

        float pOpen=resolvedPlayer();
        float sOpen=resolvedSheet();
        String sh=activeSheet();

        // 1. 底层主界面（首页/搜索/资料库/设备 + 独立固定底栏）
        if(pOpen<0.996f){
            boolean transitioning=pOpen>0.004f;
            ArrayList<Hit> saved=null;
            if(transitioning){
                float underScale=Spring.lerp(1f,0.942f,Spring.clamp(pOpen,0f,1f));
                g.save();
                g.scale(underScale,underScale,w*0.5f,h*0.42f);
            }
            int skyColor=tab==0?blendedSky(palette):0xff1a2333;
            g.gradient(0,0,w,h*.59f,0,skyColor,0xff08090d);
            if(tab==0){
                int glowColor=Spring.withAlpha(blendedGlow(palette),0.20f);
                g.glow(w*.17f+(shimmerX-0.35f)*22f,top+182,w*.74f,glowColor);
            }
            g.save();lower=mini-3;g.clip(0,0,w,lower,0);
            switch(tab){case 0:home();break; case 1:case 2:browse();break;case 3:devices();break;}
            g.restore();upper=0;lower=h;
            g.gradient(0,mini-32,w,32,0,0x0008090d,0xff08090d);
            dock(foot);
            if(transitioning){
                g.restore();
                // 转场压暗层，模拟 Apple Music 底层景深
                g.fill(0,0,w,h,0,Spring.withAlpha(0xff000000,0.42f*Spring.clamp(pOpen,0f,1f)));
                saved=new ArrayList<>(hits);hits.clear();
            }
            if(pOpen>0.5f&&saved!=null)hits.clear();
        }

        // 2. 全屏播放器（苹果式上浮圆角转场）
        if(pOpen>0.004f){
            boolean transitioning=pOpen<0.996f;
            if(transitioning){
                float cl=Spring.clamp(pOpen,0f,1f);
                float scaleP=Spring.lerp(0.955f,1f,cl);
                float ty=(1f-pOpen)*h*0.16f;
                float corner=Spring.lerp(34f,0f,cl);
                g.saveAlpha(0,0,w,h,Math.min(1f,cl*1.25f));
                g.translate(0,ty);
                g.scale(scaleP,scaleP,w*0.5f,h*0.5f);
                if(corner>0.5f){g.save();g.clip(0,0,w,h,corner);}
                full();
                if(corner>0.5f)g.restore();
                g.restore();
            }else{
                full();
            }
        }

        // 3. 底部液态玻璃弹层（带阻尼升起/收起动画）
        if(!sh.isEmpty()&&sOpen>0.004f){
            panel(sh,sOpen);
        }

        // 4. 顶部/底部液态提示胶囊（淡入上浮动画）
        float ta=resolvedToastAlpha();
        if(!status.isEmpty()&&ta>0.01f){
            float y=(sh.isEmpty()||sOpen<0.01f)?mini-51:top+5;
            y+=(1f-ta)*8f;
            g.saveAlpha(24,y-4,w-48,50,ta);
            glass(28,y,w-56,42,21,0xee39465a,0xe6182030,true);
            boolean canCancel=DownloadServiceRunningHint();
            center(status,w/2-(canCancel?22:0),y+21,13,true,WHITE,w-(canCancel?118:72));
            if(canCancel){
                left("取消",w-76,y+21,13,true,BLUE,40);
                hit(w-86,y,56,42,"cancelDownload","取消当前任务");
            }
            g.restore();
        }
    }

    private boolean DownloadServiceRunningHint(){
        return status.startsWith("下载中")||status.startsWith("解密中")||status.startsWith("解密 NCM")
            ||status.startsWith("转码")||status.startsWith("正在读取歌单");
    }

    void header(String name,boolean main){
        float y=top+29;
        if(main){wave(22,y+1,BLUE);left("流音",58,y,29,true,WHITE,110);}
        else left(name,21,y,30,true,WHITE,w-120);
        String plusKey=main?"custom":tab==3?"audio":"import";
        float ps=pressFactor(plusKey);
        g.save();g.scale(ps,ps,w-42,y);
        round(w-42,y,41);icon(PLUS,w-42,y,21,2.2f,WHITE);
        g.restore();
        hit(w-67,y-24,50,48,plusKey,main?"管理首页卡片":"添加音乐");
        if(main){
            float qs=pressFactor("queue");
            g.save();g.scale(qs,qs,w-94,y);
            round(w-94,y,41);icon(LIST,w-94,y,20,2,WHITE);
            g.restore();
            hit(w-118,y-24,48,48,"queue","播放队列");
        }
    }

    void home(){
        header("",true);
        deckY=top+74;
        coverW=w-78;
        coverH=Math.min(coverW*1.01f,Math.max(243,(mini-deckY)*.541f));
        float t=deckY-scroll+overscrollY;
        g.save();upper=top+58;g.clip(0,upper,w,mini-upper,0);
        int n=lib.deck.size();
        float pos=resolvedDeckPos(n);
        int base=(int)Math.floor(pos);
        float frac=pos-(float)Math.floor(pos); // 绝对连续 [0, 1)，双向滑卡零跳变
        int shownIdx=wrapIndex(Math.round(pos),n);

        // 由远到近绘制 4 张卡，层级完全由连续 effLevel = layer - frac 决定
        for(int layer=Math.min(n-1,3);layer>=0;layer--){
            int deckIdx=wrapIndex(base+layer,n);
            int id=lib.deck.get(deckIdx);
            float effLevel=layer-frac;
            if(effLevel>2.99f)continue;
            float detailAlpha=effLevel<=0f?1f:Spring.clamp(1f-effLevel*1.22f,0f,1f);
            boolean isPrimary=layer==0;
            boolean applyPress=(effLevel<=0.02f&&effLevel>-0.98f&&isPrimary)||(layer==1&&frac>0.55f);
            drawCard(id,t,effLevel,detailAlpha,applyPress,Math.abs(frac));
        }
        // 当 n==1 时不重复绘；n>1 时若向右略滑出 base 边界，base 已经包含前一张！
        hit(18,t,w-31,coverH,"deck","打开推荐卡片");
        hit(coverW-57,t+coverH-76,66,65,"deckPlay","播放或暂停推荐曲目");
        if(n>1)hit(25+coverW,t+14,w-coverW-27,coverH-28,"nextCard","下一张卡片");

        // 圆点指示器随连续 frac 丝滑伸缩过渡
        float dotsY=t+coverH+19;
        int count=Math.min(n,8),dotId=Math.min(count-1,shownIdx),start=Math.max(0,shownIdx-count+1);
        float dotUnit=12f;
        float totalDotsW=(count-1)*dotUnit+20f;
        float cX=(w-totalDotsW)/2f;
        for(int i=0;i<count;i++){
            int targetCard=(start+i)%n;
            float dist=Math.min(Math.abs(pos-Math.floor(pos)-((targetCard-base+n)%n)),
                                Math.abs(((targetCard-base+n)%n)-(pos-Math.floor(pos))));
            if(n>1&&targetCard==wrapIndex(base,n))dist=frac;
            else if(n>1&&targetCard==wrapIndex(base+1,n))dist=1f-frac;
            else dist=1f;
            float active=Spring.clamp(1f-dist,0f,1f);
            float size=Spring.lerp(5.5f,20f,active);
            int dc=Spring.lerpColor(0x55ffffff,WHITE,active);
            g.fill(cX,dotsY-2.75f,size,5.5f,3,dc);
            hit(cX-3,dotsY-14,size+6,28,"card:"+targetCard,"查看第 "+(targetCard+1)+" 张卡片");
            cX+=size+6.5f;
        }
        float y=dotsY+39;
        left("换个心情",21,y,22,true,WHITE,w-100);
        icon(RIGHT,120,y+1,14,2.4f,SECOND);hit(12,y-20,128,40,"all","所有音乐");
        float ms=pressFactor("mix");
        g.save();g.scale(ms,ms,w-34,y);
        icon(SHUFFLE,w-34,y,21,2,BLUE);
        g.restore();
        hit(w-57,y-20,45,41,"mix","随机播放");
        float unit=Math.min((w-51)*.552f,Math.max(160,mini-30-(y+28+scroll-overscrollY)));
        float wide=(w-51)*.53f;
        y+=28;
        int featured=lib.deck.get(shownIdx);
        int first=featured<4?(featured+1)%4:1;
        tile(21,y,wide,unit,first,true);
        tile(31+wide,y,w-52-wide,(unit-10)/2,(first+1)%4,false);
        tile(31+wide,y+(unit+10)/2,w-52-wide,(unit-10)/2,(first+2)%4,false);
        y+=unit+37;
        if(lib.history.size()>0){
            left("最近播放",21,y,22,true,WHITE,w-40);y+=22;
            for(int i=0;i<Math.min(5,lib.history.size());i++){row(lib.history.get(i),y,"history",false);y+=66;}
        }
        maxScroll=Math.max(0,y+(scroll-overscrollY)-mini+12);
        g.restore();upper=0;
    }

    /** 连续几何叠卡绘制：effLevel ∈ (-1, 3]，零 clipPath，GPU 120Hz 丝滑无抖动。 */
    void drawCard(int id,float y,float effLevel,float detailAlpha,boolean applyPress,float dragAmt){
        Song s=lib.songs.get(id);
        float backLevel=Math.max(0f,effLevel);
        float out=effLevel<0f?-effLevel:0f; // 飞出左侧进度 (0..1]
        // 抛物缓动：飞出时轻快加速上扬
        float outEase=out*(0.88f+0.12f*out);

        float a=coverW-backLevel*11f;
        float b=coverH-backLevel*29f;
        float x=21f+backLevel*31f-outEase*(w+42f);
        float v=y+backLevel*14.5f-out*12f;
        float cx=x+a/2f, cy=v+b/2f;

        float sc=1f-out*0.055f;
        float extraY=0f;
        float rot=backLevel*2.4f-out*10.5f;
        boolean liftedNow=false;
        if(applyPress&&effLevel<=0.02f){
            sc*=cardScale;
            extraY=cardLiftY;
            rot+=cardTilt*(1f-out*0.4f);
            liftedNow=cardLifted;
        }

        g.save();
        if(extraY!=0f)g.translate(0,extraY);
        if(Math.abs(sc-1f)>0.001f)g.scale(sc,sc,cx,cy);
        if(Math.abs(rot)>0.02f)g.rotate(rot,cx,cy);

        int idx=artIndex(s);
        // 动态柔和阴影：按压收紧、长按浮起扩散
        float shadowDrop=liftedNow?15f:(applyPress&&cardScale<0.99f?2f:5f);
        float shadowSpread=liftedNow?6f:2.5f;
        int shadowColor=liftedNow?0x58000000:(applyPress&&cardScale<0.99f?0x26000000:0x36000000);
        g.fill(x-shadowSpread*0.3f+2,v+shadowDrop,a+shadowSpread*0.6f,b+1,27,shadowColor);

        g.art(s.art,x,v,a,b,26);

        // 后层卡片暗化遮罩随层级连续渐变（无 clipPath，零性能开销）
        if(backLevel>0.01f){
            float shade=Math.min(0.28f,backLevel*0.13f);
            g.fill(x,v,a,b,26,Spring.withAlpha(0xff000000,shade));
        }

        // 细节层（歌名、标签、播放按钮）随 detailAlpha 柔和淡入，不再突然蹦出来
        if(detailAlpha>0.02f){
            // 用圆角渐变替代重型 clipPath，GPU 帧率提升显著
            g.gradient(x,v+b*.42f,a,b*.58f,26,SKY[idx]&0x00ffffff,Spring.withAlpha(0xf2070b19,detailAlpha));
            g.gradient(x,v,a,68,26,Spring.withAlpha(0x28000000,detailAlpha),0x00000000);

            // 仅在按压/浮起/滑动时叠加轻量高光，静止时零多余 Shader 分配
            if(applyPress&&(liftedNow||Math.abs(cardScale-1f)>0.008f||out>0.01f||dragAmt>0.01f)){
                float highlightStrength=liftedNow?0.20f:0.12f;
                float sx=x+a*(0.18f+shimmerX*0.64f);
                g.glow(sx,v+b*0.22f,a*0.68f,Spring.withAlpha(0xffffffff,highlightStrength));
            }

            boolean useAlpha=detailAlpha<0.97f;
            if(useAlpha)g.saveAlpha(x,v,a,b,detailAlpha);
            glass(x+16,v+16,99,32,16,0x78344768,0x6a202b40,liftedNow);
            icon(STAR,x+33,v+32,16,0,WHITE);left(s.demo()?Library.LABELS[id]:"我的单曲",x+47,v+32,13,true,WHITE,63);
            left(s.name,x+21,v+b-59,28,true,WHITE,a-102);
            left(s.artist+(s.demo()?"  ·  "+Library.MOODS[id]:""),x+22,v+b-27,13.5f,false,0xe8ffffff,a-98);

            float px=x+a-45,py=v+b-46;
            float pScale=applyPress?pressFactor("deckPlay"):1f;
            if(Math.abs(pScale-1f)>0.002f){g.save();g.scale(pScale,pScale,px,py);}
            g.fill(px-25,py-22,50,50,25,0x36000000);
            g.fill(px-25,py-25,50,50,25,0xf8ffffff);
            g.edgeDiag(px-24.5f,py-24.5f,49,49,24.5f,1.2f,0xffffffff,0x44a0c4ff);
            icon(id==lib.current&&playing?PAUSE:PLAY,px+.5f,py,23,0,0xff121525);
            if(Math.abs(pScale-1f)>0.002f)g.restore();
            if(useAlpha)g.restore();
        }

        // 方向性液态玻璃棱边：长按浮起时亮边更加通透明显
        if(liftedNow){
            g.edgeDiag(x+.5f,v+.5f,a-1f,b-1f,26,1.9f,0xd8ffffff,0x62a8d4ff);
        }else{
            g.edgeDiag(x+.6f,v+.6f,a-1.2f,b-1.2f,26,1.25f,0x66ffffff,0x249ec8ff);
        }
        g.restore();
    }

    void tile(float x,float y,float a,float b,int id,boolean big){
        Song s=lib.songs.get(id);
        String key="tile:"+id;
        float sc=pressFactor(key);
        g.save();
        if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,x+a/2,y+b/2);
        g.art(id,x,y,a,b,18);
        g.save();g.clip(x,y,a,b,18);g.gradient(x,y+b*.15f,a,b*.85f,0,0x00000000,0xcc090b12);g.restore();
        g.edgeDiag(x+.5f,y+.5f,a-1,b-1,18,1.05f,0x48ffffff,0x14a0c6ff);
        left(s.name,x+14,y+b-(big?41:22),big?19:16,true,WHITE,a-27);
        if(big)left(Library.MOODS[id],x+14,y+b-18,12.5f,false,0xddffffff,a-30);
        g.restore();
        hit(x,y,a,b,key,s.name);
    }

    void dock(float foot){
        Song s=lib.now();
        float y=mini+30;int palette=artIndex(s);
        // 独立固定液态玻璃迷你播放栏
        glass(13,mini,w-26,60,30,0xe6363c4b,0xdf171a22,true);
        g.gradient(14,mini+1,w-28,58,29,(SKY[palette]&0xffffff)|0x62000000,0x001c2031);
        g.art(s.art,23,y-21,42,42,13);
        g.edgeDiag(23,y-21,42,42,13,0.9f,0x55ffffff,0x16ffffff);
        left(s.name,76,y-9,15,true,WHITE,w-208);
        left(s.artist,76,y+11,12,false,0xc7ffffff,w-208);
        hit(13,mini,w-26,60,"full","展开播放器");
        for(int i=0;i<3;i++){
            float cx=w-132+i*45;
            String k=new String[]{"like:"+lib.current,"toggle","next"}[i];
            float ps=pressFactor(k);
            g.save();g.scale(ps,ps,cx,y);
            icon(i==0?HEART:i==1?(playing?PAUSE:PLAY):NEXT,cx,y,i==0?22:24,i==0&&!s.liked?1.9f:0,i==0&&s.liked?ROSE:WHITE);
            g.restore();
            hit(cx-22,mini,44,60,k,new String[]{"喜欢","播放或暂停","下一首"}[i]);
        }

        // 独立固定液态玻璃底部导航栏 + 平滑滑行液态选中胶囊
        glass(13,nav,w-26,65,33,0xe4272a34,0xe0121319,true);
        float span=(w-42)/4;
        float pillPos=resolvedTabPill();
        float stretch=Math.min(18f,Math.abs(tabStretch)*0.6f);
        float pillX=21+span*pillPos-stretch*0.5f;
        liquidCapsule(pillX,nav+6,span+stretch,53,27);
        for(int i=0;i<4;i++){
            float x=21+span*(i+.5f);
            float activeAmt=Math.max(0f,1f-Math.abs(pillPos-i));
            int c=Spring.lerpColor(0xffc1c3ce,BLUE,activeAmt);
            float ps=pressFactor("tab:"+i);
            g.save();g.scale(ps,ps,x,nav+32);
            String symbol=new String[]{HOME,FIND,LIB,DEVICE}[i];
            icon(symbol,x,nav+23,22,i==0&&activeAmt>0.55f?0:i==2?2.6f:2,c);
            center(TABS[i],x,nav+46,11.5f,true,c,span);
            g.restore();
            hit(x-span/2,nav,span,65,"tab:"+i,TABS[i]);
        }
    }

    void row(int id,float y,String kind,boolean option){
        float a=19;
        if(y>lower||y+66<upper)return;
        Song s=lib.songs.get(id);
        boolean cur=id==lib.current&&playing;
        g.art(s.art,a,y+8,50,50,12);
        g.edgeDiag(a,y+8,50,50,12,0.8f,0x38ffffff,0x10ffffff);
        left(s.name,81,y+21,15.5f,true,cur?BLUE:WHITE,w-145);
        String desc=(s.artist.isEmpty()?"未知歌手":s.artist)+"  ·  "+s.sources()+(s.playable()?"":"  ·  仅清单");
        left(desc,81,y+45,12.5f,false,SECOND,w-137);
        if(option){
            boolean active=kind.equals("choose")?lib.deck.contains(id):selected.contains(id);
            int c=active?BLUE:SECOND;
            g.edge(w-51,y+22,22,22,11,1.5f,c);
            if(active)icon(CHECK,w-40,y+33,15,2.1f,BLUE);
        }else icon(HEART,w-40,y+33,20,s.liked?0:1.8f,s.liked?ROSE:SECOND);
        hit(a,y,w-31,66,kind+":"+id,s.name+" "+s.artist);
        if(!option)hit(w-64,y,50,66,"like:"+id,"喜欢 "+s.name);
    }

    void button(float x,float y,float width,String label,String key,boolean active){
        float sc=pressFactor(key);
        g.save();
        if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,x+width/2,y+23);
        if(active){
            g.fill(x,y+2,width,46,23,0x28000000);
            g.gradient(x,y,width,46,23,0xffa8d2ff,0xff7cb4ff);
            g.edgeDiag(x+.5f,y+.5f,width-1,45,22.5f,1.1f,0x99ffffff,0x33ffffff);
        }else{
            glass(x,y,width,46,23,0x2affffff,0x12dce8ff,false);
        }
        center(label,x+width/2,y+23,14,true,active?0xff0f1a2e:WHITE,width-14);
        g.restore();
        hit(x,y,width,46,key,label);
    }

    ArrayList<Integer> browseItems(){
        ArrayList<Integer> ids=lib.shown(tab==1?query:"",tab==1?0:filter);
        if(tab==1&&source!=0)ids.removeIf(id->(lib.songs.get(id).origins&source)==0);
        return ids;
    }

    void browse(){
        header(TABS[tab],false);
        float y=top+67;
        if(tab==1){
            glass(19,y,w-38,48,23,0x26ffffff,0x12e0ebff,false);
            icon(FIND,43,y+24,20,1.9f,SECOND);
            if(!editing)left(query.isEmpty()?"歌曲、歌手、专辑或平台":query,65,y+24,15,false,query.isEmpty()?SECOND:WHITE,w-116);
            hit(19,y,w-38,48,"input","输入搜索内容");
            if(!query.isEmpty()){icon(X,w-42,y+24,18,2,SECOND);hit(w-65,y,45,48,"clear","清空");}
            y+=60;
            int[] masks={0,Library.NETEASE,Library.QQ,Library.LOCAL};
            String[] labels={"全部","网易云","QQ 音乐","本地"};
            float step=(w-36)/4;
            for(int i=0;i<4;i++){
                float x=18+step*i;
                boolean chosen=masks[i]==source;
                if(chosen)liquidCapsule(x,y,step,35,18);
                center(labels[i],x+step/2,y+17,13,true,chosen?BLUE:SECOND,step);
                hit(x,y-2,step,39,"source:"+masks[i],labels[i]);
            }
            y+=55;
            left("搜索已导入的清单和本地音乐（支持双平台智能匹配）",22,y,12,false,SECOND,w-44);
            y+=18;
        }else{
            String[] f={"全部","喜欢","最近","本地"};
            float unit=(w-38)/4;
            glass(19,y,w-38,43,22,0x1cffffff,0x0cd8e4ff,false);
            float fp=resolvedFilterPill();
            liquidCapsule(19+fp*unit+3,y+3,unit-6,37,19);
            for(int i=0;i<4;i++){
                float x=19+i*unit;
                float amt=Math.max(0f,1f-Math.abs(fp-i));
                center(f[i],x+unit/2,y+21,14,true,Spring.lerpColor(SECOND,BLUE,amt),unit);
                hit(x,y,unit,43,"filter:"+i,f[i]);
            }
            y+=61;
        }
        ArrayList<Integer> ids=browseItems();
        upper=y;g.save();g.clip(0,y,w,Math.max(1,mini-y),0);
        maxScroll=Math.max(0,66*ids.size()+y-mini+26);
        float base=y-Math.min(scroll,maxScroll)+overscrollY;
        int begin=Math.max(0,(int)((y-base)/66));
        for(int k=begin;k<ids.size()&&base+k*66<mini;k++)row(ids.get(k),base+k*66,"row",false);
        if(ids.isEmpty()){
            center(tab==1?"没有找到相关歌曲":"这里还没有歌曲",w/2,y+64,18,true,WHITE,w-50);
            center(filter==1&&tab==2?"点爱心，把喜欢的歌收在一起":"点右上角加号，导入音乐或清单",w/2,y+100,14,false,SECOND,w-35);
        }
        g.restore();upper=0;
    }

    void devices(){
        header("设备",false);
        float y=top+73-scroll+overscrollY;upper=top+58;g.save();g.clip(0,upper,w,mini-upper,0);
        glass(19,y,w-38,173,26,0x369abfff,0x14d4e4ff,true);
        float x=w-111;
        glass(x,y+27,68,118,15,0xffcee0ff,0xff576682,false);
        g.fill(x+7,y+35,54,51,8,0xff1a2943);g.art(0,x+10,y+38,48,45,5);
        g.fill(x+12,y+93,44,44,22,0xc5f8faff);g.fill(x+25,y+106,18,18,9,0xff848fa4);
        left("随身听",39,y+42,24,true,WHITE,w-155);
        left("用 OTG 连接播放器",39,y+78,14,false,SECOND,w-152);
        left("选择设备上的音乐文件夹",39,y+101,14,false,SECOND,w-152);
        left("仅复制本地 MP3",39,y+137,13,true,BLUE,w-160);
        y+=198;
        left("准备传输",21,y,20,true,WHITE,w-130);
        ArrayList<Integer> items=lib.shown("",4);
        if(!items.isEmpty()){
            String action=selected.size()==items.size()?"取消全选":"全选";
            center(action,w-50,y,14,true,BLUE,80);hit(w-97,y-22,90,44,"selectAll",action);
        }
        y+=23;
        if(items.isEmpty()){
            left("还没有可传输的本地 MP3",22,y+19,14,false,SECOND,w-42);
            button(19,y+57,w-38,"添加本地音乐","audio",true);
            y+=109;
        }else{
            button(19,y,w-38,"选择目标文件夹  ·  "+selected.size()+" 首","transfer",!selected.isEmpty());
            y+=58;
            for(int id:items){row(id,y,"select",true);y+=66;}
        }
        maxScroll=Math.max(0,y+(scroll-overscrollY)-mini+40);
        g.restore();upper=0;
    }

    void full(){
        Song s=lib.now();
        int tone=artIndex(s);
        int color=blendedSky(tone);
        g.gradient(0,0,w,h,0,color,0xff0b0b13);
        g.gradient(0,0,w,h*.48f,0,0x28cbd8ff,0x00ffffff);
        int[] tint={0x8ef7a2a5,0xcaec6354,0xb6daa866,0x93c5c0d6};
        // 双层呼吸流动环境光晕
        float dxGlow=(float)Math.sin(ambientPhase)*18f;
        float dyGlow=(float)Math.cos(ambientPhase*0.7f)*14f;
        g.glow(w*.08f+dxGlow,h*.28f+dyGlow,w*.90f,tint[tone]);
        g.glow(w*.89f-dxGlow*0.8f,h*.46f-dyGlow*0.7f,w*.92f,0x79000000|(blendedGlow(tone)&0xffffff));

        float header=top+28;
        float bs=pressFactor("back");
        g.save();g.scale(bs,bs,36,header);icon(DOWN,36,header,23,2.5f,WHITE);g.restore();
        hit(7,header-25,58,54,"back","收起");
        center("正在播放",w/2,header,15,true,WHITE,w-130);
        round(w-39,header,37,"quality");icon(MORE,w-39,header,18,4,WHITE);
        hit(w-68,header-24,60,48,"quality","音频信息与设置");

        float available=nav+60-top;
        float a=Math.max(72,Math.min(w-66,available-419)),x=(w-a)/2,y=top+72;
        // Apple Music 经典播放态封面呼吸缩放
        float breath=resolvedCoverBreath();
        float acx=x+a/2, acy=y+a/2;
        g.save();
        g.scale(breath,breath,acx,acy);
        float sDrop=breath>0.96f?12f:6f;
        g.fill(x+10,y+sDrop+6,a-20,a-4,28,breath>0.96f?0x1f000000:0x10000000);
        g.fill(x+14,y+sDrop,a-28,a-6,26,breath>0.96f?0x2e000000:0x1a000000);
        g.art(s.art,x,y,a,a,24);
        g.edgeDiag(x+.5f,y+.5f,a-1,a-1,24,1.25f,0x66ffffff,0x20a4ccff);
        g.restore();

        float gap=Math.max(0,available-a-419);
        y+=a+42+gap*.29f;
        left(s.name,31,y,25,true,WHITE,w-116);left(s.artist,32,y+31,16,false,0xcdffffff,w-104);
        round(w-52,y+13,44,"like:"+lib.current);
        float ls=pressFactor("like:"+lib.current);
        g.save();g.scale(ls,ls,w-52,y+13);
        icon(HEART,w-52,y+13,23,s.liked?0:1.9f,s.liked?ROSE:WHITE);
        g.restore();
        hit(w-79,y-15,54,56,"like:"+lib.current,"喜欢");

        Library.FileRef f=s.fileAt(lib.activeFile);
        String tier=f==null?"":f.tier();
        String detail=(tier.isEmpty()?"":tier+"   ·   ")+(s.demo()?"流音原声":"本地音频")+(s.files.size()>1?"   ·   "+s.files.size()+" 个版本":"");
        center(detail,w/2,y+67+gap*.06f,12,true,0xcfffffff,w-44);
        hit(w/2-78,y+47,156,36,"quality","音质偏好");

        seekY=y+101+gap*.14f;
        float p=Math.max(0,Math.min(1,position/(float)Math.max(1,length)));
        g.fill(32,seekY-2,w-64,4,2,0x36ffffff);g.fill(32,seekY-2,p*(w-64),4,2,WHITE);
        g.fill(26+p*(w-64),seekY-6,12,12,6,WHITE);
        left(Library.clock(position),32,seekY+21,12,false,0xc6ffffff,70);
        g.text(Library.clock(length),w-32,seekY+21,12,false,0xc6ffffff,2,70);
        hit(16,seekY-18,w-32,38,"seek","播放进度");

        y=seekY+83+gap*.16f;
        float dx=(w-64)*.31f;
        float tScale=pressFactor("toggle");
        g.save();g.scale(tScale,tScale,w/2,y);
        g.fill(w/2-36,y-32,72,72,36,0x34000000);
        g.fill(w/2-36,y-36,72,72,36,WHITE);
        g.edgeDiag(w/2-35.5f,y-35.5f,71,71,35.5f,1.2f,0xffffffff,0x44a6ccff);
        icon(playing?PAUSE:PLAY,w/2+(playing?0:2),y,36,0,0xff121420);
        g.restore();
        float pvs=pressFactor("prev"), nxs=pressFactor("next");
        g.save();g.scale(pvs,pvs,w/2-dx,y);icon(PREV,w/2-dx,y,34,0,WHITE);g.restore();
        g.save();g.scale(nxs,nxs,w/2+dx,y);icon(NEXT,w/2+dx,y,34,0,WHITE);g.restore();
        for(int i=-1;i<=1;i++)hit(w/2+dx*i-34,y-36,68,72,i==0?"toggle":i==1?"next":"prev",i==0?"播放或暂停":i==1?"下一首":"上一首");

        y=nav+31;
        glass(36,y-26,w-72,52,26,0x2effffff,0x10dce8ff,true);
        icon(lib.mode==2?SHUFFLE:REPEAT,71,y,22,2,lib.mode==0?WHITE:BLUE);
        if(lib.mode==1)center("1",71,y,9,true,BLUE,10);
        icon(LIST,w-71,y,21,2,WHITE);
        center(s.demo()?"内置试听":"本地播放",w/2,y,14,true,WHITE,w-212);
        hit(36,y-26,74,52,"mode","播放模式");hit(w-110,y-26,74,52,"queue","播放队列");
        hit(112,y-26,w-224,52,"quality","当前音源");
    }

    void panel(String name,float open){
        hits.clear();lower=h;
        float cl=Spring.clamp(open,0f,1f);
        g.fill(0,0,w,h,0,Spring.withAlpha(0xff000008,0.58f*cl));
        boolean custom=name.equals("custom"),queue=name.equals("queue"),quality=name.equals("quality");
        ArrayList<Integer> items=new ArrayList<>();
        if(custom){for(int i=0;i<lib.songs.size();i++)if(lib.songs.get(i).playable())items.add(i);}
        if(queue)items.addAll(lib.queue);
        float foot=h-nav-71;
        float targetY=Math.max(top+36,h-foot-(quality?348:queue||custom?150+66*items.size():430));
        sheetY=targetY;
        float slideOffset=(1f-open)*(h-targetY+36f);
        hit(0,0,w,targetY,"dismiss","关闭");

        g.save();
        g.translate(0,slideOffset);
        float y=targetY;
        glass(0,y,w,h-y+40,30,0xf2282e3d,0xee101218,true);
        g.fill(w/2-19,y+11,38,4,2,0x66ffffff);
        left(custom?"首页卡片":queue?"播放队列":quality?"音质偏好":"添加到资料库",23,y+48,22,true,WHITE,w-95);
        if(custom){
            center("＋ 本地音乐",w-130,y+47,14,true,BLUE,102);
            hit(w-186,y+24,110,48,"addCard","添加本地音乐卡片");
        }
        round(w-40,y+47,34,"dismiss");icon(X,w-40,y+47,16,2,WHITE);
        hit(w-66,y+22,52,50,"dismiss","关闭");
        y+=85;
        if(custom||queue){
            left(custom?"勾选要显示的歌曲，至少保留一张":items.size()+" 首可播放歌曲",23,y,13,false,SECOND,w-46);
            y+=18;upper=y;lower=h-foot-10;sheetMax=Math.max(0,y+items.size()*66-lower);
            g.save();g.clip(0,y,w,Math.max(1,lower-y),0);y-=Math.min(sheetMax,sheetScroll);
            int start=Math.max(0,(int)((upper-y)/66));
            for(int i=start;i<items.size()&&y+66*i<lower;i++)row(items.get(i),y+66*i,custom?"choose":"queued",custom);
            g.restore();upper=0;lower=h;
        }else if(quality){
            Library.FileRef f=lib.now().fileAt(lib.activeFile);
            left("当前  ·  "+(f==null?"无本地音频":f.details()),22,y,13,false,SECOND,w-44);
            String[] tiers={"HD","无损","Hi-Res"};
            for(int i=0;i<3;i++){
                y+=54;button(22,y-22,w-44,tiers[i],"tier:"+(i+1),lib.prefer==i+1);
            }
            left("下次播放优先选用已有版本，缺少时保留实际音质。",23,y+56,12,false,SECOND,w-44);
        }else{
            // 导入面板也支持小屏滚动，防止未来继续增加入口时溢出
            upper=y;lower=h-foot-8;
            float contentH=324f;
            sheetMax=Math.max(0,y+contentH-lower);
            g.save();g.clip(0,y,w,Math.max(1,lower-y),0);
            float base=y-Math.min(sheetMax,sheetScroll);
            button(20,base,w-40,"本地音频   ·   可多选","audio",true);
            button(20,base+59,w-40,"网易云歌单链接下载","playlist",false);
            button(20,base+118,w-40,"解密 NCM 文件","ncm",false);
            button(20,base+177,w-40,"导入网易云歌单 CSV","netease",false);
            button(20,base+236,w-40,"导入 QQ 音乐清单 CSV","qq",false);
            left("歌单下载与解密需要联网，结果保存到你选择的文件夹。",23,base+300,12.5f,false,SECOND,w-46);
            g.restore();upper=0;lower=h;
        }
        g.restore();
    }
}
