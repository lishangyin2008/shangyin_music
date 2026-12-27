package studio.flow;
import static studio.flow.Icons.*;
import java.util.*;
import studio.flow.Library.Song;
import studio.flow.Library.Playlist;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** Single scene graph for ShangyinMusic (Android Canvas + off-device preview). */
final class Studio {
    final Library lib;
    static final int WHITE=0xfffcfcff,SECOND=0xffacafbb,BLUE=0xff93c6ff,ROSE=0xffff6280,GREEN=0xff5ee3a1;
    static final String BRAND="ShangyinMusic";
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
    boolean playing,player,editing,accountActive;
    String query="",sheet="",status="",onlineStatus="",sourceLabel="",activePlaylistId="",extPlaylistStatus="";
    boolean neteaseBound,qqBound,extLoading,extTracksLoading;
    final Set<Integer> selected=new LinkedHashSet<>();
    final ArrayList<OnlineTrack> onlineResults=new ArrayList<>();
    final ArrayList<RemotePlaylist> neteaseCreated=new ArrayList<>();
    final ArrayList<RemotePlaylist> neteaseSubscribed=new ArrayList<>();
    final ArrayList<RemotePlaylist> qqPlaylists=new ArrayList<>();
    RemotePlaylist activeExtPlaylist;
    OnlineTrack pendingOnlineTrack;
    int pendingPickSongIdx=-1;
    float w,h,scroll,maxScroll,top,nav,mini,coverH,coverW,deckY,drag,seekY,sheetY,sheetScroll,sheetMax,lower,upper;

    // ===== 苹果式物理动画状态（默认均为静止终态） =====
    float deckPos=Float.NaN;
    float cardScale=1f, cardTilt=0f, shimmerX=0.35f;
    float tabPill=-1f, tabStretch=0f;
    float filterPill=-1f;
    float playerOpen=-1f;
    float sheetOpen=-1f;
    String renderSheet="";
    float coverBreath=-1f;
    float trackSlide=0f;       // 左/右滑换歌连续横向位移 (-1..1)
    int bgFrom=SKY[0], bgTo=SKY[0], glowFrom=GLOW[0], glowTo=GLOW[0];
    float bgMix=1f, ambientPhase=0f;
    float toastAlpha=-1f;
    String pressedKey="";
    float pressScale=1f;
    float overscrollY=0f;

    Brush g;
    Studio(Library l){lib=l;}

    float resolvedPlayer(){return playerOpen<0f?(player?1f:0f):Spring.clamp(playerOpen,0f,1.06f);}
    float resolvedSheet(){return sheetOpen<0f?(sheet.isEmpty()?0f:1f):Spring.clamp(sheetOpen,0f,1.06f);}
    String activeSheet(){return !sheet.isEmpty()?sheet:renderSheet;}
    float resolvedTabPill(){return tabPill<0f?tab:Spring.clamp(tabPill,-0.2f,3.2f);}
    float resolvedFilterPill(){return filterPill<0f?filter:Spring.clamp(filterPill,-0.2f,3.2f);}
    float resolvedCoverBreath(){return coverBreath<0f?(playing?1f:0.93f):Spring.clamp(coverBreath,0.84f,1.06f);}
    float resolvedToastAlpha(){return toastAlpha<0f?(status.isEmpty()?0f:1f):Spring.clamp(toastAlpha,0f,1f);}
    float pressFactor(String key){return !pressedKey.isEmpty()&&pressedKey.equals(key)?pressScale:1f;}

    private int wrapIndex(int i,int n){return ((i%n)+n)%n;}
    float resolvedDeckPos(int n){
        if(n<=0)return 0f;
        if(!Float.isNaN(deckPos))return deckPos;
        return index+Math.max(-1.05f,Math.min(1.05f,drag));
    }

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

    void glass(float x,float y,float a,float b,float r,int light,int dark){
        glass(x,y,a,b,r,light,dark,false);
    }
    void glass(float x,float y,float a,float b,float r,int light,int dark,boolean elevated){
        if(a<=0||b<=0)return;
        g.fill(x,y+(elevated?6f:2.5f),a,b,r,Spring.withAlpha(0xff000000,elevated?0.34f:0.18f));
        g.gradient(x,y,a,b,r,light,dark);
        g.gradientDiag(x,y,a,b,r,elevated?0x24ffffff:0x14e8f3ff,0x04a8cbff);
        float sheenH=Math.min(b*0.38f,24f);
        if(a>r*1.5f&&sheenH>4f){
            g.gradient(x+r*0.28f,y+1f,a-r*0.56f,sheenH,Math.max(0f,Math.min(r-1f,sheenH*0.5f)),
                elevated?0x28ffffff:0x1cffffff,0x00ffffff);
        }
        g.edgeDiag(x+.55f,y+.55f,a-1.1f,b-1.1f,Math.max(0f,r-.55f),elevated?1.25f:1.05f,
            elevated?0x82ffffff:0x5cffffff,elevated?0x309ac8ff:0x1f8cc0ff);
        if(a>2*r+4f){
            g.fill(x+r,y+0.5f,a-2*r,0.9f,0.45f,0x38ffffff);
            g.fill(x+r,y+b-1.2f,a-2*r,0.75f,0.35f,0x14b8d8ff);
        }
    }

    void liquidCapsule(float x,float y,float a,float b,float r){
        g.fill(x,y+1.5f,a,b,r,0x22000000);
        g.gradient(x,y,a,b,r,0x44c2e0ff,0x2268a4ff);
        g.gradientDiag(x,y,a,b,r,0x28ffffff,0x0688c2ff);
        if(a>r*1.4f){
            g.gradient(x+r*0.3f,y+1f,a-r*0.6f,Math.min(b*0.42f,18f),Math.max(0f,r-1f),0x30ffffff,0x00ffffff);
        }
        g.edgeDiag(x+0.5f,y+0.5f,a-1f,b-1f,Math.max(0f,r-0.5f),1.05f,0x72e6f3ff,0x2884bcff);
    }

    void round(float cx,float cy,float d){glass(cx-d/2,cy-d/2,d,d,d/2,0x34ffffff,0x14cddcff,false);}
    void round(float cx,float cy,float d,String key){
        float sc=pressFactor(key);
        if(Math.abs(sc-1f)>0.002f){g.save();g.scale(sc,sc,cx,cy);round(cx,cy,d);g.restore();}
        else round(cx,cy,d);
    }
    void wave(float x,float y,int col){
        int[] lengths={9,20,26,15,9};
        for(int i=0;i<5;i++)g.fill(x+i*5.2f,y-lengths[i]*.5f,3.2f,lengths[i],1.6f,col);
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

    private float fullCoverSize(){
        float available=nav+60-top;
        return Math.max(72,Math.min(w-66,available-419));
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

        // 1. 底层主界面
        if(pOpen<0.996f){
            boolean transitioning=pOpen>0.004f;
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
            dock(foot,transitioning?Spring.clamp(1f-pOpen*2.2f,0f,1f):1f);
            if(transitioning){
                g.restore();
                g.fill(0,0,w,h,0,Spring.withAlpha(0xff000000,0.48f*Spring.clamp(pOpen,0f,1f)));
                hits.clear();
            }
        }

        // 2. 全屏播放器：卡片式跃入展开（从底部迷你播放栏形态与共享封面无缝飞跃放大到全屏！）
        if(pOpen>0.004f){
            if(pOpen<0.996f){
                fullMorphTransition(pOpen);
            }else{
                full();
            }
        }

        // 3. 底部液态玻璃弹层
        if(!sh.isEmpty()&&sOpen>0.004f){
            panel(sh,sOpen);
        }

        // 4. 顶部/底部液态提示胶囊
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

    /** 卡片式跃入展开：迷你播放栏容器与小封面沿着真实几何轨迹跃入全屏播放器。 */
    private void fullMorphTransition(float pOpen){
        float cl=Spring.clamp(pOpen,0f,1f);
        Song s=lib.now();
        int tone=artIndex(s);
        // 外框容器从迷你栏 (13, mini, w-26, 60, r=30) 跃入全屏 (0, 0, w, h, r=0)
        float cx=Spring.lerp(13f,0f,pOpen);
        float cy=Spring.lerp(mini,0f,pOpen);
        float cw=Spring.lerp(w-26f,w,pOpen);
        float ch=Spring.lerp(60f,h,pOpen);
        float cr=Spring.lerp(30f,0f,cl);

        g.save();
        g.fill(cx,cy+6f,cw,ch,cr,Spring.withAlpha(0xff000000,0.45f*cl));
        g.clip(cx,cy,cw,ch,cr);
        // 背景色从深色玻璃过渡为专辑主色调渐变
        int topCol=Spring.lerpColor(0xff2c313f,blendedSky(tone),cl);
        int botCol=Spring.lerpColor(0xff14171f,0xff0b0b13,cl);
        g.gradient(cx,cy,cw,ch,cr,topCol,botCol);
        g.glow(cx+cw*0.14f,cy+ch*0.28f,cw*0.85f,Spring.withAlpha(GLOW[tone],0.32f*cl));

        // 控件与文字在展开中后段优雅淡入并轻上浮
        float ctrlAlpha=Spring.clamp((cl-0.28f)/0.72f,0f,1f);
        if(ctrlAlpha>0.02f){
            g.saveAlpha(cx,cy,cw,ch,ctrlAlpha);
            g.translate(0,(1f-ctrlAlpha)*22f);
            fullControlsOnly(s,false);
            g.restore();
        }
        g.restore();

        // 边框高光在展开期间逐渐隐去
        if(cl<0.95f){
            g.edgeDiag(cx+0.5f,cy+0.5f,cw-1f,ch-1f,cr,1.1f,
                Spring.withAlpha(0xffffffff,0.55f*(1f-cl*0.85f)),
                Spring.withAlpha(0xff9ac8ff,0.22f*(1f-cl*0.85f)));
        }

        // 共享专辑封面从迷你小封面 (23, mini+9, 42, 42, r=13) 飞跃放大到全屏大封面
        float fullSize=fullCoverSize();
        float fx=(w-fullSize)/2f, fy=top+72f;
        float breath=resolvedCoverBreath();
        float endSize=fullSize*breath;
        float endX=fx+(fullSize-endSize)/2f;
        float endY=fy+(fullSize-endSize)/2f;

        float ax=Spring.lerp(23f,endX,pOpen);
        float ay=Spring.lerp(mini+9f,endY,pOpen);
        float as=Spring.lerp(42f,endSize,pOpen);
        float ar=Spring.lerp(13f,24f,cl);

        g.fill(ax+6f*cl,ay+10f*cl,as-12f*cl,as-2f*cl,ar+2f,Spring.withAlpha(0xff000000,0.34f*cl));
        g.art(s.art,ax,ay,as,as,ar);
        g.edgeDiag(ax+0.5f,ay+0.5f,as-1f,as-1f,ar,1.15f,0x66ffffff,0x20a4ccff);
    }

    private boolean DownloadServiceRunningHint(){
        return status.startsWith("下载中")||status.startsWith("解密中")||status.startsWith("解密 NCM")
            ||status.startsWith("转码")||status.startsWith("正在读取歌单");
    }

    void header(String name,boolean main){
        float y=top+29;
        if(main){
            wave(18,y+1,BLUE);
            left(BRAND,49,y,21.5f,true,WHITE,w-206);
        }else{
            left(name,21,y,29,true,WHITE,w-164);
        }
        // 右侧：＋ 添加按钮（所有页面共用）
        String plusKey=main?"custom":tab==3?"audio":"import";
        float ps=pressFactor(plusKey);
        g.save();g.scale(ps,ps,w-38,y);
        round(w-38,y,39);icon(PLUS,w-38,y,20,2.2f,WHITE);
        g.restore();
        hit(w-61,y-24,46,48,plusKey,main?"管理首页卡片":"添加音乐");

        // 队列按钮（首页）
        if(main){
            float qs=pressFactor("queue");
            g.save();g.scale(qs,qs,w-84,y);
            round(w-84,y,39);icon(LIST,w-84,y,19,2,WHITE);
            g.restore();
            hit(w-106,y-24,44,48,"queue","播放队列");
        }

        // 显眼的双平台账号绑定按钮（首页/搜索/资料库均直接可见）
        float ax=main?w-130:w-84;
        float as=pressFactor("accounts");
        g.save();g.scale(as,as,ax,y);
        round(ax,y,39);
        icon(USER,ax,y,19,1.9f,accountActive?BLUE:WHITE);
        if(accountActive)g.fill(ax+10,y-14,8,8,4,GREEN);
        g.restore();
        hit(ax-22,y-24,44,48,"accounts","账号与音源绑定");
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
        float frac=pos-(float)Math.floor(pos);
        int shownIdx=wrapIndex(Math.round(pos),n);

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
        hit(18,t,w-31,coverH,"deck","打开推荐卡片");
        hit(coverW-57,t+coverH-76,66,65,"deckPlay","播放或暂停推荐曲目");
        if(n>1)hit(25+coverW,t+14,w-coverW-27,coverH-28,"nextCard","下一张卡片");

        float dotsY=t+coverH+19;
        int count=Math.min(n,8),start=Math.max(0,shownIdx-count+1);
        float totalDotsW=(count-1)*12f+20f;
        float cX=(w-totalDotsW)/2f;
        for(int i=0;i<count;i++){
            int targetCard=(start+i)%n;
            float dist;
            if(n>1&&targetCard==wrapIndex(base,n))dist=frac;
            else if(n>1&&targetCard==wrapIndex(base+1,n))dist=1f-frac;
            else if(n==1)dist=0f;
            else dist=1f;
            float active=Spring.clamp(1f-dist,0f,1f);
            float size=Spring.lerp(5.5f,20f,active);
            g.fill(cX,dotsY-2.75f,size,5.5f,3,Spring.lerpColor(0x55ffffff,WHITE,active));
            hit(cX-3,dotsY-14,size+6,28,"card:"+targetCard,"查看第 "+(targetCard+1)+" 张卡片");
            cX+=size+6.5f;
        }
        float y=dotsY+39;
        left("换个心情",21,y,22,true,WHITE,w-100);
        icon(RIGHT,120,y+1,14,2.4f,SECOND);hit(12,y-20,128,40,"all","所有音乐");
        float ms=pressFactor("mix");
        g.save();g.scale(ms,ms,w-34,y);icon(SHUFFLE,w-34,y,21,2,BLUE);g.restore();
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

    /** 连续几何叠卡绘制：无限循环齿轮咬合，彻底消灭左边残留。 */
    void drawCard(int id,float y,float effLevel,float detailAlpha,boolean applyPress,float dragAmt){
        float out=effLevel<0f?-effLevel:0f;
        // 飞出 ≥ 96% 直接跳过绘制，杜绝卡片边角残留在屏幕左侧
        if(out>=0.96f)return;
        Song s=lib.songs.get(id);
        float backLevel=Math.max(0f,effLevel);
        // 快速顺滑出画曲线：滑动过半就已干净利落飞向左侧边界
        float outEase=1f-(float)Math.pow(1f-out,1.55);

        float a=coverW-backLevel*11f;
        float b=coverH-backLevel*29f;
        float x=21f+backLevel*31f-outEase*(w+96f);
        float v=y+backLevel*14.5f-out*12f;
        float cx=x+a/2f, cy=v+b/2f;

        float sc=1f-out*0.06f;
        float rot=backLevel*2.4f-out*12f;
        if(applyPress&&effLevel<=0.02f){
            sc*=cardScale;
            rot+=cardTilt*(1f-out*0.4f);
        }

        g.save();
        if(Math.abs(sc-1f)>0.001f)g.scale(sc,sc,cx,cy);
        if(Math.abs(rot)>0.02f)g.rotate(rot,cx,cy);

        int idx=artIndex(s);
        float shadowDrop=(applyPress&&cardScale<0.99f)?2f:5f;
        int shadowColor=(applyPress&&cardScale<0.99f)?0x24000000:0x36000000;
        g.fill(x+2,v+shadowDrop,a+2,b+1,27,shadowColor);

        g.art(s.art,x,v,a,b,26);
        if(backLevel>0.01f){
            g.fill(x,v,a,b,26,Spring.withAlpha(0xff000000,Math.min(0.28f,backLevel*0.13f)));
        }

        if(detailAlpha>0.02f){
            g.gradient(x,v+b*.42f,a,b*.58f,26,SKY[idx]&0x00ffffff,Spring.withAlpha(0xf2070b19,detailAlpha));
            g.gradient(x,v,a,68,26,Spring.withAlpha(0x28000000,detailAlpha),0x00000000);

            if(applyPress&&(Math.abs(cardScale-1f)>0.008f||out>0.01f||dragAmt>0.01f)){
                float sx=x+a*(0.18f+shimmerX*0.64f);
                g.glow(sx,v+b*0.22f,a*0.68f,Spring.withAlpha(0xffffffff,0.12f));
            }

            boolean useAlpha=detailAlpha<0.97f;
            if(useAlpha)g.saveAlpha(x,v,a,b,detailAlpha);
            glass(x+16,v+16,99,32,16,0x78344768,0x6a202b40,false);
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
        g.edgeDiag(x+.6f,v+.6f,a-1.2f,b-1.2f,26,1.25f,0x66ffffff,0x249ec8ff);
        g.restore();
    }

    void tile(float x,float y,float a,float b,int id,boolean big){
        Song s=lib.songs.get(id);
        String key="tile:"+id;
        float sc=pressFactor(key);
        g.save();
        if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,x+a/2,y+b/2);
        g.art(id,x,y,a,b,18);
        g.gradient(x,y+b*.15f,a,b*.85f,18,0x00000000,0xcc090b12);
        g.edgeDiag(x+.5f,y+.5f,a-1,b-1,18,1.05f,0x48ffffff,0x14a0c6ff);
        left(s.name,x+14,y+b-(big?41:22),big?19:16,true,WHITE,a-27);
        if(big)left(Library.MOODS[id],x+14,y+b-18,12.5f,false,0xddffffff,a-30);
        g.restore();
        hit(x,y,a,b,key,s.name);
    }

    void dock(float foot,float miniAlpha){
        Song s=lib.now();
        float y=mini+30;int palette=artIndex(s);
        // 迷你播放栏（按压微缩 + 左/右滑换歌丝滑横向位移 + 展开时淡出）
        if(miniAlpha>0.02f){
            float fullScale=pressFactor("full");
            g.saveAlpha(10,mini-4,w-20,68,miniAlpha);
            if(Math.abs(fullScale-1f)>0.002f)g.scale(fullScale,fullScale,w/2,y);
            glass(13,mini,w-26,60,30,0xe6363c4b,0xdf171a22,true);
            g.gradient(14,mini+1,w-28,58,29,(SKY[palette]&0xffffff)|0x62000000,0x001c2031);

            float cleanSlide=Math.abs(trackSlide)<0.005f?0f:trackSlide;
            float slidePx=cleanSlide*92f;
            float slideAlpha=Spring.clamp(1f-Math.abs(cleanSlide)*0.78f,0.16f,1f);
            g.save();g.clip(18,mini+4,w-164,52,16);
            if(slideAlpha<0.98f)g.saveAlpha(18,mini+4,w-164,52,slideAlpha);
            g.translate(slidePx,0);
            g.art(s.art,23,y-21,42,42,13);
            g.edgeDiag(23,y-21,42,42,13,0.9f,0x55ffffff,0x16ffffff);
            left(s.name,76,y-9,15,true,WHITE,w-208);
            left(s.artist,76,y+11,12,false,0xc7ffffff,w-208);
            if(slideAlpha<0.98f)g.restore();
            g.restore();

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
            g.restore();
        }

        // 独立固定液态玻璃底部导航栏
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
        String key=kind+":"+id;
        float sc=pressFactor(key);
        g.save();
        if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,w/2,y+33);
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
        g.restore();
        hit(a,y,w-31,66,key,s.name+" "+s.artist);
        if(!option)hit(w-64,y,50,66,"like:"+id,"喜欢 "+s.name);
    }

    void onlineRow(OnlineTrack t,String key,float y){
        if(y>lower||y+66<upper||t==null)return;
        float sc=pressFactor(key);
        g.save();
        if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,w/2,y+33);
        g.gradient(19,y+8,50,50,12,
            (t.origins&Library.NETEASE)!=0?0xff662838:0xff1d503f,0xff121928);
        g.edgeDiag(19.5f,y+8.5f,49,49,11.5f,0.9f,0x44ffffff,0x14ffffff);
        icon(MUSIC,44,y+33,22,1.8f,WHITE);
        left(t.title,81,y+21,15.5f,true,WHITE,w-145);
        String desc=(t.artist.isEmpty()?"未知歌手":t.artist)+"  ·  "+t.sourceLabel()+(t.vipOnly?"  ·  会员":"");
        left(desc,81,y+45,12.5f,false,SECOND,w-137);
        round(w-40,y+33,30);icon(MORE,w-40,y+33,14,3.5f,BLUE);
        g.restore();
        hit(19,y,w-31,66,key,t.title+" "+t.artist);
    }

    void onlineRow(int idx,float y){
        ArrayList<OnlineTrack> shown=filteredOnline();
        if(idx<0||idx>=shown.size())return;
        onlineRow(shown.get(idx),"online:"+idx,y);
    }

    void extPlaylistCard(RemotePlaylist rp,String key,float y){
        if(y>lower||y+70<upper||rp==null)return;
        float sc=pressFactor(key);
        boolean isNetease=rp.platform==OnlineTrack.Platform.NETEASE;
        g.save();
        if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,w/2,y+33);
        glass(19,y+4,w-38,62,18,isNetease?0x2e6a2a3b:0x2a1f5c47,0x14151b26,false);
        g.gradient(29,y+12,46,46,12,isNetease?0xff8a3048:0xff1e6b52,0xff181d2b);
        g.edgeDiag(29.5f,y+12.5f,45,45,11.5f,0.9f,0x44ffffff,0x14ffffff);
        icon(MUSIC,52,y+35,20,1.9f,WHITE);
        left(rp.name,87,y+26,15.5f,true,WHITE,w-150);
        String sub=rp.trackCount+" 首  ·  "+(rp.subscribed&&!rp.creator.isEmpty()?"by "+rp.creator:(rp.subscribed?"我收藏":"我创建"));
        left(sub,87,y+47,12,false,SECOND,w-150);
        icon(RIGHT,w-42,y+35,16,2.2f,SECOND);
        g.restore();
        hit(19,y+4,w-38,62,key,rp.name);
    }

    void playlistCard(Playlist p,float y){
        if(y>lower||y+70<upper)return;
        String key="pl:"+p.id;
        float sc=pressFactor(key);
        g.save();
        if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,w/2,y+33);
        glass(19,y+4,w-38,62,18,0x2a456496,0x14172030,false);
        g.gradient(29,y+12,46,46,12,0xff31538a,0xff1c2540);
        icon(LIB,52,y+35,20,2.2f,BLUE);
        left(p.name,87,y+26,16,true,WHITE,w-150);
        left(p.songIds.size()+" 首歌曲  ·  自建歌单",87,y+47,12.5f,false,SECOND,w-150);
        icon(RIGHT,w-42,y+35,16,2.2f,SECOND);
        g.restore();
        hit(19,y+4,w-38,62,key,p.name);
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

    private ArrayList<OnlineTrack> filteredOnline(){
        ArrayList<OnlineTrack> out=new ArrayList<>();
        if(tab!=1||query.trim().isEmpty())return out;
        for(OnlineTrack t:onlineResults){
            if(source==Library.LOCAL)continue;
            if(source!=0&&(t.origins&source)==0)continue;
            out.add(t);
        }
        return out;
    }

    void browse(){
        header(TABS[tab],false);
        float y=top+67;
        if(tab==1){
            glass(19,y,w-38,48,23,0x26ffffff,0x12e0ebff,false);
            icon(FIND,43,y+24,20,1.9f,SECOND);
            if(!editing)left(query.isEmpty()?"同时搜索本地、网易云与 QQ 音乐":query,65,y+24,14.5f,false,query.isEmpty()?SECOND:WHITE,w-116);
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
            y+=52;
            String st=onlineStatus.isEmpty()?"输入关键词同步检索网易云与 QQ 音乐（离线可用）":onlineStatus;
            left(st,22,y,12,false,SECOND,w-44);
            y+=20;

            ArrayList<Integer> localIds=browseItems();
            ArrayList<OnlineTrack> online=filteredOnline();
            upper=y;g.save();g.clip(0,y,w,Math.max(1,mini-y),0);
            float totalH=localIds.size()*66f+(online.isEmpty()?0f:30f+online.size()*66f);
            maxScroll=Math.max(0,totalH+y-mini+26);
            float curY=y-Math.min(scroll,maxScroll)+overscrollY;
            for(int id:localIds){row(id,curY,"row",false);curY+=66;}
            if(!online.isEmpty()){
                left("双平台在线结果（点选播放 / 加歌单 / 下载）",22,curY+15,12.5f,true,BLUE,w-44);
                curY+=30;
                for(int i=0;i<online.size();i++){onlineRow(i,curY);curY+=66;}
            }
            if(localIds.isEmpty()&&online.isEmpty()){
                center("没有找到相关歌曲",w/2,y+64,18,true,WHITE,w-50);
                center("输入关键词可同时搜索网易云与 QQ 音乐",w/2,y+100,13.5f,false,SECOND,w-35);
            }
            g.restore();upper=0;
            return;
        }

        // 资料库：全部 / 喜欢 / 歌单 / 本地
        String[] f={"全部","喜欢","歌单","本地"};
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
        y+=60;

        if(filter==2){
            // 歌单总览：本机自建 + 网易云创建 + 网易云收藏 + QQ 音乐歌单
            upper=y;g.save();g.clip(0,y,w,Math.max(1,mini-y),0);
            float totalH=40f+(lib.playlists.isEmpty()?68f:lib.playlists.size()*72f);
            totalH+=46f+(neteaseBound?(neteaseCreated.isEmpty()?52f:neteaseCreated.size()*72f):62f);
            if(neteaseBound&&!neteaseSubscribed.isEmpty())totalH+=40f+neteaseSubscribed.size()*72f;
            totalH+=46f+(qqBound?(qqPlaylists.isEmpty()?50f:qqPlaylists.size()*72f):58f);
            totalH+=28f;
            maxScroll=Math.max(0,totalH+y-mini+20);
            float curY=y-Math.min(scroll,maxScroll)+overscrollY;

            // 分区 1：本软件自建歌单
            left("我的自建歌单",21,curY+12,14.5f,true,WHITE,w-140);
            center("＋ 新建歌单",w-62,curY+12,13,true,BLUE,96);
            hit(w-114,curY-6,104,36,"newPlaylist","新建歌单");
            curY+=32;
            if(lib.playlists.isEmpty()){
                glass(19,curY+2,w-38,54,16,0x22ffffff,0x10182030,false);
                center("点右上角「＋ 新建歌单」，或在搜索结果中添加",w/2,curY+29,12.5f,false,SECOND,w-54);
                hit(19,curY+2,w-38,54,"newPlaylist","新建歌单");
                curY+=66;
            }else{
                for(Playlist p:lib.playlists){playlistCard(p,curY);curY+=72;}
                curY+=6;
            }

            // 分区 2：网易云音乐歌单（我创建 + 我收藏）
            left("网易云 · 我的歌单",21,curY+16,14.5f,true,WHITE,w-120);
            center(neteaseBound?(extLoading?"同步中…":"刷新"):"去绑定",w-52,curY+16,13,true,BLUE,80);
            hit(w-98,curY-2,88,36,neteaseBound?"refreshExtPl":"accounts",neteaseBound?"刷新外部歌单":"绑定账号");
            curY+=36;
            if(!neteaseBound){
                glass(19,curY+2,w-38,54,16,0x286a2a3b,0x12151b26,false);
                center("登录网易云账号，同步你创建和收藏的歌单",w/2,curY+29,12.5f,false,0xf0e4e8f4,w-54);
                hit(19,curY+2,w-38,54,"accounts","绑定网易云账号");
                curY+=66;
            }else if(neteaseCreated.isEmpty()&&neteaseSubscribed.isEmpty()){
                glass(19,curY+2,w-38,48,16,0x20ffffff,0x0e151b26,false);
                String msg=extLoading?"正在读取网易云歌单…":(extPlaylistStatus.isEmpty()?"点「刷新」同步你的网易云歌单":extPlaylistStatus);
                center(msg,w/2,curY+26,12.5f,false,SECOND,w-54);
                curY+=58;
            }else{
                for(int i=0;i<neteaseCreated.size();i++){extPlaylistCard(neteaseCreated.get(i),"extPl:nc:"+i,curY);curY+=72;}
                if(!neteaseSubscribed.isEmpty()){
                    left("网易云 · 我收藏的歌单",21,curY+16,14.5f,true,WHITE,w-44);
                    curY+=34;
                    for(int i=0;i<neteaseSubscribed.size();i++){extPlaylistCard(neteaseSubscribed.get(i),"extPl:ns:"+i,curY);curY+=72;}
                }
                curY+=6;
            }

            // 分区 3：QQ 音乐歌单
            left("QQ 音乐歌单",21,curY+16,14.5f,true,WHITE,w-120);
            if(!qqBound){
                center("去绑定",w-52,curY+16,13,true,BLUE,76);
                hit(w-98,curY-2,88,36,"accounts","绑定 QQ 音乐账号");
            }
            curY+=36;
            if(!qqBound){
                glass(19,curY+2,w-38,50,16,0x241f5c47,0x10151b26,false);
                center("绑定 QQ 音乐账号后可尝试读取公开歌单",w/2,curY+27,12.5f,false,SECOND,w-54);
                hit(19,curY+2,w-38,50,"accounts","绑定 QQ 音乐账号");
                curY+=60;
            }else if(qqPlaylists.isEmpty()){
                glass(19,curY+2,w-38,48,16,0x20ffffff,0x0e151b26,false);
                center(extLoading?"正在读取 QQ 音乐歌单…":"暂未读取到 QQ 音乐歌单（受接口或隐私限制）",w/2,curY+26,12,false,SECOND,w-54);
                curY+=56;
            }else{
                for(int i=0;i<qqPlaylists.size();i++){extPlaylistCard(qqPlaylists.get(i),"extPl:qq:"+i,curY);curY+=72;}
            }

            g.restore();upper=0;
            return;
        }

        ArrayList<Integer> ids=browseItems();
        upper=y;g.save();g.clip(0,y,w,Math.max(1,mini-y),0);
        maxScroll=Math.max(0,66*ids.size()+y-mini+26);
        float base=y-Math.min(scroll,maxScroll)+overscrollY;
        int begin=Math.max(0,(int)((y-base)/66));
        for(int k=begin;k<ids.size()&&base+k*66<mini;k++)row(ids.get(k),base+k*66,"row",false);
        if(ids.isEmpty()){
            center("这里还没有歌曲",w/2,y+64,18,true,WHITE,w-50);
            center(filter==1?"点爱心，把喜欢的歌收在一起":"点右上角加号，导入音乐或绑定账号",w/2,y+100,14,false,SECOND,w-35);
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
        float dxGlow=(float)Math.sin(ambientPhase)*18f;
        float dyGlow=(float)Math.cos(ambientPhase*0.7f)*14f;
        g.glow(w*.08f+dxGlow,h*.28f+dyGlow,w*.90f,tint[tone]);
        g.glow(w*.89f-dxGlow*0.8f,h*.46f-dyGlow*0.7f,w*.92f,0x79000000|(blendedGlow(tone)&0xffffff));
        fullControlsOnly(s,true);
    }

    private void fullControlsOnly(Song s,boolean drawCover){
        float header=top+28;
        float bs=pressFactor("back");
        g.save();g.scale(bs,bs,36,header);icon(DOWN,36,header,23,2.5f,WHITE);g.restore();
        hit(7,header-25,58,54,"back","收起");
        center("正在播放",w/2,header,15,true,WHITE,w-130);
        round(w-39,header,37,"quality");icon(MORE,w-39,header,18,4,WHITE);
        hit(w-68,header-24,60,48,"quality","音频信息与设置");

        float available=nav+60-top;
        float a=fullCoverSize(),x=(w-a)/2,y=top+72;
        if(drawCover){
            float breath=resolvedCoverBreath();
            float cleanSlide=Math.abs(trackSlide)<0.005f?0f:trackSlide;
            float slidePx=cleanSlide*w*0.62f;
            float slideAlpha=Spring.clamp(1f-Math.abs(cleanSlide)*0.78f,0.20f,1f);
            float slideScale=1f-Math.min(0.10f,Math.abs(cleanSlide)*0.10f);
            float acx=x+a/2, acy=y+a/2;
            g.save();
            if(slideAlpha<0.98f)g.saveAlpha(0,y-20,w,a+40,slideAlpha);
            g.translate(slidePx,0);
            g.scale(breath*slideScale,breath*slideScale,acx,acy);
            float sDrop=breath>0.96f?12f:6f;
            g.fill(x+10,y+sDrop+6,a-20,a-4,28,breath>0.96f?0x1f000000:0x10000000);
            g.fill(x+14,y+sDrop,a-28,a-6,26,breath>0.96f?0x2e000000:0x1a000000);
            g.art(s.art,x,y,a,a,24);
            g.edgeDiag(x+.5f,y+.5f,a-1,a-1,24,1.25f,0x66ffffff,0x20a4ccff);
            if(slideAlpha<0.98f)g.restore();
            g.restore();
        }

        float gap=Math.max(0,available-a-419);
        y+=a+42+gap*.29f;
        float textShift=(Math.abs(trackSlide)<0.005f?0f:trackSlide)*46f;
        g.save();g.translate(textShift,0);
        left(s.name,31,y,25,true,WHITE,w-116);left(s.artist,32,y+31,16,false,0xcdffffff,w-104);
        g.restore();
        round(w-52,y+13,44,"like:"+lib.current);
        float ls=pressFactor("like:"+lib.current);
        g.save();g.scale(ls,ls,w-52,y+13);
        icon(HEART,w-52,y+13,23,s.liked?0:1.9f,s.liked?ROSE:WHITE);
        g.restore();
        hit(w-79,y-15,54,56,"like:"+lib.current,"喜欢");

        Library.FileRef f=s.fileAt(lib.activeFile);
        String tier=f==null?"":f.tier();
        String originTag=!sourceLabel.isEmpty()?sourceLabel:(s.demo()?"Shangyin 原声":s.hasOnline()&&f==null?"在线音源":"本地音频");
        String detail=(tier.isEmpty()?"":tier+"   ·   ")+originTag+(s.files.size()>1?"   ·   "+s.files.size()+" 个版本":"");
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
        center(originTag,w/2,y,13.5f,true,WHITE,w-212);
        hit(36,y-26,74,52,"mode","播放模式");hit(w-110,y-26,74,52,"queue","播放队列");
        hit(112,y-26,w-224,52,"quality","当前音源");
    }

    void panel(String name,float open){
        hits.clear();lower=h;
        float cl=Spring.clamp(open,0f,1f);
        g.fill(0,0,w,h,0,Spring.withAlpha(0xff000008,0.58f*cl));
        boolean custom=name.equals("custom"),queue=name.equals("queue"),quality=name.equals("quality");
        boolean playlistView=name.equals("playlistView");
        boolean onlineAction=name.equals("onlineAction");
        boolean pickPlaylist=name.equals("pickPlaylist");
        boolean extPlaylist=name.equals("extPlaylist");
        Playlist activePl=playlistView?lib.findPlaylist(activePlaylistId):null;
        ArrayList<Integer> items=new ArrayList<>();
        if(custom){for(int i=0;i<lib.songs.size();i++)if(lib.songs.get(i).playable())items.add(i);}
        if(queue)items.addAll(lib.queue);
        if(playlistView&&activePl!=null)items.addAll(activePl.songIds);

        float foot=h-nav-71;
        float wanted;
        if(quality)wanted=348;
        else if(onlineAction)wanted=446;
        else if(pickPlaylist)wanted=Math.min(520,210+68*Math.max(1,lib.playlists.size()));
        else if(extPlaylist)wanted=Math.min(h-top-80,235+66*Math.max(2,activeExtPlaylist==null?2:activeExtPlaylist.tracks.size()));
        else if(queue||custom||playlistView)wanted=170+66*Math.max(1,items.size());
        else wanted=500;
        float targetY=Math.max(top+36,h-foot-wanted);
        sheetY=targetY;
        float slideOffset=(1f-open)*(h-targetY+36f);
        hit(0,0,w,targetY,"dismiss","关闭");

        g.save();
        g.translate(0,slideOffset);
        float y=targetY;
        glass(0,y,w,h-y+40,30,0xf42a3142,0xf010131b,true);
        g.fill(w/2-19,y+11,38,4,2,0x70ffffff);
        String title;
        if(custom)title="首页卡片";
        else if(queue)title="播放队列";
        else if(quality)title="音质偏好";
        else if(onlineAction)title=pendingOnlineTrack==null?"歌曲操作":pendingOnlineTrack.title;
        else if(pickPlaylist)title="添加到自建歌单";
        else if(extPlaylist)title=activeExtPlaylist==null?"外部歌单":activeExtPlaylist.name;
        else if(playlistView)title=activePl==null?"歌单":activePl.name;
        else title="添加到资料库";
        left(title,23,y+48,21,true,WHITE,w-140);
        if(custom){
            center("＋ 本地音乐",w-130,y+47,14,true,BLUE,102);
            hit(w-186,y+24,110,48,"addCard","添加本地音乐卡片");
        }
        round(w-40,y+47,34,"dismiss");icon(X,w-40,y+47,16,2,WHITE);
        hit(w-66,y+22,52,50,"dismiss","关闭");
        y+=85;
        if(onlineAction&&pendingOnlineTrack!=null){
            OnlineTrack ot=pendingOnlineTrack;
            // 精致液态玻璃歌曲名片
            boolean isN=(ot.origins&Library.NETEASE)!=0;
            glass(20,y-4,w-40,70,18,isN?0x36662838:0x321d503f,0x18141925,false);
            g.gradient(30,y+6,50,50,13,isN?0xff8c3048:0xff1f6d54,0xff151a28);
            g.edgeDiag(30.5f,y+6.5f,49,49,12.5f,0.9f,0x55ffffff,0x18ffffff);
            icon(MUSIC,55,y+31,22,1.9f,WHITE);
            left(ot.title,92,y+20,16.5f,true,WHITE,w-124);
            String meta=(ot.artist.isEmpty()?"未知歌手":ot.artist)+"  ·  "+ot.sourceLabel()+(ot.vipOnly?"  ·  会员":"");
            left(meta,92,y+43,12.5f,false,SECOND,w-124);
            float base=y+82;
            button(20,base,w-40,"立即播放  ·  自动切换可用音源","oaPlay",true);
            button(20,base+58,w-40,"添加到自建歌单","oaPlaylist",false);
            button(20,base+116,w-40,"收藏到喜欢","oaLike",false);
            button(20,base+174,w-40,"下载歌单 / 转码导出","oaDownload",false);
            button(20,base+232,w-40,"取消","dismiss",false);
        }else if(pickPlaylist){
            button(20,y,w-40,"＋  新建歌单","newPlaylist",true);
            y+=60;
            upper=y;lower=h-foot-10;sheetMax=Math.max(0,y+lib.playlists.size()*72-lower);
            g.save();g.clip(0,y,w,Math.max(1,lower-y),0);
            float curY=y-Math.min(sheetMax,sheetScroll);
            if(lib.playlists.isEmpty()){
                center("还没有自建歌单，点上方按钮新建",w/2,curY+40,13.5f,false,SECOND,w-44);
            }else{
                for(int i=0;i<lib.playlists.size();i++){
                    Playlist p=lib.playlists.get(i);
                    boolean has=pendingPickSongIdx>=0&&p.songIds.contains(pendingPickSongIdx);
                    String pKey="pickPl:"+p.id;
                    float sc=pressFactor(pKey);
                    g.save();if(Math.abs(sc-1f)>0.002f)g.scale(sc,sc,w/2,curY+33);
                    glass(20,curY+2,w-40,58,17,has?0x383a6bb0:0x22ffffff,0x12151b26,false);
                    left(p.name,40,curY+24,15.5f,true,has?BLUE:WHITE,w-110);
                    left(p.songIds.size()+" 首歌曲",40,curY+44,12,false,SECOND,w-110);
                    if(has)icon(CHECK,w-44,curY+31,18,2.2f,BLUE);
                    g.restore();
                    hit(20,curY+2,w-40,58,pKey,p.name);
                    curY+=68;
                }
            }
            g.restore();upper=0;lower=h;
        }else if(extPlaylist&&activeExtPlaylist!=null){
            RemotePlaylist rp=activeExtPlaylist;
            left(rp.badge()+"  ·  "+(extTracksLoading?"正在加载歌曲…":rp.tracks.size()+" 首可预览"),23,y-8,12.5f,false,SECOND,w-46);
            y+=16;
            float bw=(w-50)/2f;
            button(20,y,bw,"播放全部","extPlayAll",true);
            button(30+bw,y,bw,"下载整张歌单","extDownload",false);
            y+=60;
            upper=y;lower=h-foot-10;
            sheetMax=Math.max(0,y+rp.tracks.size()*66-lower);
            g.save();g.clip(0,y,w,Math.max(1,lower-y),0);
            float base=y-Math.min(sheetMax,sheetScroll);
            if(extTracksLoading){
                center("正在同步歌单曲目…",w/2,base+48,14,false,SECOND,w-44);
            }else if(rp.tracks.isEmpty()){
                center("歌单暂无可读取曲目",w/2,base+48,14,false,SECOND,w-44);
            }else{
                for(int i=0;i<rp.tracks.size();i++){
                    onlineRow(rp.tracks.get(i),"extTrack:"+i,base+66*i);
                }
            }
            g.restore();upper=0;lower=h;
        }else if(custom||queue){
            left(custom?"勾选要显示的歌曲，至少保留一张":items.size()+" 首可播放歌曲",23,y,13,false,SECOND,w-46);
            y+=18;upper=y;lower=h-foot-10;sheetMax=Math.max(0,y+items.size()*66-lower);
            g.save();g.clip(0,y,w,Math.max(1,lower-y),0);y-=Math.min(sheetMax,sheetScroll);
            int start=Math.max(0,(int)((upper-y)/66));
            for(int i=start;i<items.size()&&y+66*i<lower;i++)row(items.get(i),y+66*i,custom?"choose":"queued",custom);
            g.restore();upper=0;lower=h;
        }else if(playlistView&&activePl!=null){
            button(20,y,w-40,"播放全部  ·  "+items.size()+" 首","playPlaylist",true);
            y+=56;
            float bw=(w-50)/2f;
            button(20,y,bw,"重命名","renamePlaylist",false);
            button(30+bw,y,bw,"删除歌单","deletePlaylist",false);
            y+=58;
            upper=y;lower=h-foot-10;sheetMax=Math.max(0,y+items.size()*66-lower);
            g.save();g.clip(0,y,w,Math.max(1,lower-y),0);y-=Math.min(sheetMax,sheetScroll);
            for(int i=0;i<items.size();i++)row(items.get(i),y+66*i,"plRow",false);
            if(items.isEmpty())center("歌单为空，去搜索页添加歌曲",w/2,y+38,13.5f,false,SECOND,w-44);
            g.restore();upper=0;lower=h;
        }else if(quality){
            Library.FileRef f=lib.now().fileAt(lib.activeFile);
            left("当前  ·  "+(f==null?(lib.now().hasOnline()?"在线音源":"无本地音频"):f.details()),22,y,13,false,SECOND,w-44);
            String[] tiers={"HD","无损","Hi-Res"};
            for(int i=0;i<3;i++){
                y+=54;button(22,y-22,w-44,tiers[i],"tier:"+(i+1),lib.prefer==i+1);
            }
            left("下次播放优先选用已有版本，缺少时保留实际音质。",23,y+56,12,false,SECOND,w-44);
        }else{
            upper=y;lower=h-foot-8;
            float contentH=442f;
            sheetMax=Math.max(0,y+contentH-lower);
            g.save();g.clip(0,y,w,Math.max(1,lower-y),0);
            float base=y-Math.min(sheetMax,sheetScroll);
            button(20,base,w-40,"本地音频   ·   可多选","audio",true);
            button(20,base+59,w-40,"网易云歌单链接下载","playlist",false);
            button(20,base+118,w-40,"解密 NCM 文件","ncm",false);
            button(20,base+177,w-40,"绑定网易云 / QQ 音乐账号","accounts",false);
            button(20,base+236,w-40,"新建自建歌单","newPlaylist",false);
            button(20,base+295,w-40,"导入网易云歌单 CSV","netease",false);
            button(20,base+354,w-40,"导入 QQ 音乐清单 CSV","qq",false);
            left("可随时在顶部账号图标绑定双平台凭证或离线使用。",23,base+416,12.5f,false,SECOND,w-46);
            g.restore();upper=0;lower=h;
        }
        g.restore();
    }
}
