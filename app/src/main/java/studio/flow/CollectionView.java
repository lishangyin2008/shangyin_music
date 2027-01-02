package studio.flow;

import java.time.*;
import studio.flow.Library.Song;
import studio.flow.provider.RemotePlaylist;
import studio.flow.provider.OnlineTrack;
import static studio.flow.Icons.*;
import static studio.flow.Theme.*;

/** Shared layout, gestures and rendering for Android and desktop proofs. */
final class CollectionView {
    LocalDate selected=LocalDate.now();
    private LocalDate today=selected;
    private long nextCheck,revision=-1;
    private String daily="",week="",month="";
    private static final String[] DAYS={"一","二","三","四","五","六","日"};
    private static final int[] RAMP={0x10ffffff,0xff224044,0xff2a6161,0xff408c83,0xff68bcaa,0xffa9f1d9};
    static String key(Song s){return s.album.trim().isEmpty()?"track/"+s.uid:s.artist.trim()+" / "+s.album.trim();}
    boolean handles(String name){return name.equals("records")||name.equals("calendar")||name.equals("playOptions");}
    String title(String name){return name.equals("calendar")?"听歌日历":name.equals("records")?"我的专辑":"播放与歌词";}
    private void update(Studio u){
        long now=System.currentTimeMillis();
        if(now<nextCheck&&revision==u.listening.revision)return;
        nextCheck=now+15000;revision=u.listening.revision;
        LocalDate day=LocalDate.now();
        if(selected.equals(today))selected=day;
        today=day;
        daily=Listening.time(u.listening.day(today));
        week=Listening.time(u.listening.range(today.minusDays(today.getDayOfWeek().getValue()-1),today));
        month=Listening.time(u.listening.range(today.withDayOfMonth(1),today));
    }
    String today(Studio u){update(u);return daily;}
    // Three bounded slots. Never walk a whole playlist from onDraw.
    float homeShelf(Studio u,float y,int shown){
        float w=u.w,side=(w-64)/3;
        int n=Math.min(3,u.lib.history.size());
        u.left(n>0?"接着听":"随心漫游",22,y,21,true,TEXT_PRIMARY,w-155);
        u.hit(14,y-22,108,44,"all","所有音乐");
        u.icon(SHUFFLE,w-142,y,18,1.8f,TEXT_SECONDARY);
        u.hit(w-164,y-22,44,44,"mix","随机播放");
        u.right("我的专辑",w-43,y,13,true,u.accent(),91);
        u.icon(RIGHT,w-28,y,12,1.8f,u.accent());
        u.hit(w-120,y-22,106,44,"records","打开我的专辑");
        y+=24;
        int filled=0;
        for(int i=0;filled<3&&i<n+4;i++){
            boolean recent=i<n;
            int id=recent?u.lib.history.get(i):(shown+1+i-n)%4;
            if(!recent&&u.lib.history.contains(id))continue;
            Song s=u.lib.songs.get(id);
            float x=22+filled++*(side+10);
            String action=(recent?"history:":"tile:")+id;
            Brush g=u.g;g.save();
            float scale=u.pressFactor(action);
            g.scale(scale,scale,x+side/2,y+side/2);
            g.art(s.art,x,y,side,side,17);
            g.edgeDiag(x+.4f,y+.4f,side-.8f,side-.8f,17,.8f,0x54ffffff,0x06ffffff);
            if(u.playing&&id==u.lib.current){
                g.fill(x+8,y+side-32,24,24,12,0x9c101017);
                u.icon(PAUSE,x+20,y+side-20,12,0,TEXT_PRIMARY);
            }
            u.left(s.name,x+1,y+side+18,14,true,TEXT_PRIMARY,side-2);
            u.left(s.artist,x+1,y+side+37,11.5f,false,TEXT_SECONDARY,side-2);
            g.restore();u.hit(x,y,side,side+46,action,s.name);
        }
        return y+side+78;
    }
    float recommend(Studio u,float y){
        float w=u.w;
        u.left("为你推荐",22,y,21,true,TEXT_PRIMARY,w-132);
        u.right("换一组",w-25,y,13,true,u.accent(),80);
        u.hit(w-105,y-20,90,40,"rotateFeed","切换推荐歌单");
        float size=(w-64)/3f;
        y+=24;
        for(int i=0;i<Math.min(3,u.feed.size());i++){
            RemotePlaylist p=u.feed.get(i);float x=22+i*(size+10);
            String action="extPl:feed:"+i;
            u.g.save();float scale=u.pressFactor(action);u.g.scale(scale,scale,x+size/2,y+size/2);
            boolean ne=p.platform==OnlineTrack.Platform.NETEASE;
            u.g.remoteArt(p.coverUrl,x,y,size,size,17,ne?0xff803c4f:0xff24605b,0xff161820,MUSIC);
            u.g.edgeDiag(x,y,size,size,17,.8f,0x54ffffff,0x04ffffff);
            u.left(p.name,x+1,y+size+18,13.5f,true,TEXT_PRIMARY,size-2);
            u.left(ne?"网易云":"QQ 音乐",x+1,y+size+37,11,false,TEXT_SECONDARY,size-2);
            u.g.restore();u.hit(x,y,size,size+46,action,p.name);
        }
        return y+size+78;
    }
    void banner(Studio u,float y){
        if(y-14>u.paintEnd()||y+55<u.upper)return;
        update(u);float w=u.w;
        u.glass(20,y-14,w-40,68,22,0x2058c2af,0x10195446);
        u.left("今日听歌",36,y+5,11.5f,true,TEXT_SECONDARY,118);
        u.left(daily,36,y+29,19,true,TEXT_PRIMARY,w-202);
        for(int i=0;i<21;i++){
            int c=Listening.shade(u.listening.day(today.minusDays(20-i)));
            u.g.fill(w-166+i/3*15,y+i%3*14,11,11,3.3f,RAMP[c]);
        }
        u.icon(RIGHT,w-40,y+20,13,1.8f,TEXT_SECONDARY);
        u.hit(20,y-14,w-40,68,"calendar","听歌日历");
    }
    void draw(Studio u,String name,float y,float foot){
        update(u);
        float height=name.equals("calendar")?523:name.equals("records")?(u.sleeves.isEmpty()?400:side(u)+Spring.lerp(u.sleeves.size()>1?253f:184f,224f,pull())+extra()):673;
        u.upper=y-8;u.lower=u.h-foot-12;
        u.sheetMax=Math.max(0,y+height-u.lower);
        u.g.save();u.g.clip(0,u.upper,u.w,Math.max(1,u.lower-u.upper),0);
        y-=Math.min(u.sheetMax,u.sheetScroll);
        if(name.equals("calendar"))calendar(u,y);
        else if(name.equals("records"))records(u,y,385);
        else options(u,y);
        u.g.restore();u.upper=0;u.lower=u.h;
    }
    private void calendar(Studio u,float y){
        float w=u.w,cell=(w-60)/7;
        u.glass(20,y,w-40,82,22,0x2856b9a9,0x12368171);
        String[] values={daily,week,month},labels={"今天","本周","本月"};
        for(int i=0;i<3;i++){
            float x=20+(w-40)/3*(i+.5f);
            u.center(labels[i],x,y+24,12,false,TEXT_SECONDARY,(w-44)/3);
            u.center(values[i],x,y+53,16,true,TEXT_PRIMARY,(w-48)/3);
        }
        y+=104;
        LocalDate start=selected.withDayOfMonth(1);int indent=start.getDayOfWeek().getValue()-1;
        u.left(start.getYear()+" 年 "+start.getMonthValue()+" 月",26,y+18,19,true,TEXT_PRIMARY,w-142);
        u.center("‹",w-91,y+16,30,false,TEXT_PRIMARY,40);u.hit(w-114,y-6,46,46,"month:-1","上月");
        boolean later=start.plusMonths(1).isAfter(today);
        u.center("›",w-40,y+16,30,false,later?TEXT_TERTIARY:TEXT_PRIMARY,40);
        if(!later)u.hit(w-63,y-6,46,46,"month:1","下月");
        y+=55;
        for(int c=0;c<7;c++)u.center(DAYS[c],30+(c+.5f)*cell,y,12,false,TEXT_TERTIARY,cell);
        y+=18;
        for(int i=0;i<start.lengthOfMonth();i++){
            LocalDate d=start.plusDays(i);int grid=indent+i;
            float x=30+grid%7*cell,top=y+grid/7*40;
            int level=Listening.shade(u.listening.day(d));boolean future=d.isAfter(today);
            u.g.fill(x+2,top+2,cell-4,36,11,future?0x07ffffff:RAMP[level]);
            if(d.equals(selected))u.g.edge(x+1,top+1,cell-2,38,12,1.3f,u.accent());
            u.center(Integer.toString(i+1),x+cell/2,top+20,13,d.equals(today),future?0x42ffffff:level>2?0xff0c1b1b:TEXT_PRIMARY,cell-3);
            if(!future)u.hit(x,top,cell,40,"day:"+(i+1),"查看当天时长");
        }
        y+=259;
        u.left(selected.getMonthValue()+" 月 "+selected.getDayOfMonth()+" 日",28,y,15,true,TEXT_PRIMARY,w/2);
        u.right(Listening.time(u.listening.day(selected)),w-28,y,18,true,u.accent(),w/2);
        u.left("少",28,y+39,11,false,TEXT_SECONDARY,20);
        for(int i=0;i<6;i++)u.g.fill(50+i*16,y+33,12,12,3,RAMP[i]);
        u.left("多",151,y+39,11,false,TEXT_SECONDARY,20);
        u.right("回到今天",w-28,y+39,12,true,u.accent(),116);
        u.hit(w-120,y+17,100,44,"today","回到今天");
    }
    final Spring drawer=Spring.fromResponse(0,.42f,.73f,.002f);
    final java.util.ArrayList<Integer> tracks=new java.util.ArrayList<>();
    private int slot=-1;
    private boolean dragging;
    private float origin,prior;
    boolean beginSleeve(Studio u,int id){
        int next=u.sleeves.indexOf(id);
        if(next<0)return false;
        if(slot!=next){
            openSleeve(u,id);
            drawer.snap(0);
        }
        origin=drawer.value;
        prior=drawer.target;
        dragging=true;
        return true;
    }
    void dragSleeve(float dx,float width){
        if(dragging)drawer.snap(Spring.clamp(origin+dx/Math.max(85,width*.32f),0,1));
    }
    void releaseSleeve(float vx,boolean cancel){
        if(!dragging)return;
        dragging=false;
        drawer.setTarget(cancel?prior:Math.abs(vx)>380?(vx>0?1:0):Math.round(drawer.value));
        drawer.velocity=cancel?0:Spring.clamp(vx/140,-4,4);
    }
    private float pull(){return Spring.clamp(drawer.value,0,1);}
    private float extra(){return (16+Math.max(1,tracks.size())*48)*pull();}
    private float side(Studio u){
        float available=u.tab==Navigation.SHELF?(u.mini-u.top-174)*.53f:(u.h-u.sheetY-80)*.415f;
        return Math.min(262,Math.min(u.w*.56f,Math.max(150,available)));
    }
    final Spring rack=Spring.fromResponse(0,.36f,1,.002f);
    private boolean browsing;
    private float rackStart,step;
    private int limit;
    void focus(Studio u,int at){
        if(at<0||at>=u.sleeves.size())return;
        closeDrawer();u.sheetScroll=0;if(u.tab==Navigation.SHELF)u.scroll=0;
        rack.settleCard(at,0);
        if(u.sound.reduceMotion)rack.snap(at);
    }
    void beginBrowse(Studio u){beginBrowse(u,u.sleeves.size());}
    void beginBrowse(Studio u,int count){
        closeDrawer();u.sheetScroll=0;if(u.tab==Navigation.SHELF)u.scroll=0;browsing=true;
        limit=count-1;rackStart=rack.value;step=Math.max(90,u.w*.38f);
    }
    void browse(float dx){
        float n=rackStart-dx/step;
        float bound=Spring.clamp(n,0,limit);
        rack.snap(bound+Spring.rubber(n-bound,.48f));
    }
    void finishBrowse(float vx,boolean cancelled){
        if(!browsing)return;
        browsing=false;
        float speed=Spring.clamp(-vx/step,-12,12);
        int end=Math.round(Spring.clamp(cancelled?rackStart:rack.value+speed*.16f,0,limit));
        rack.settleCard(end,cancelled?0:speed);
    }
    void closeDrawer(){
        dragging=false;drawer.snap(0);slot=-1;tracks.clear();
    }
    boolean stepDrawer(float dt,boolean reduce){
        boolean settling=false;
        if(!browsing&&!rack.settled()){
            if(reduce)rack.snap(rack.target);
            else settling=rack.step(dt);
        }
        if(slot<0||dragging)return settling;
        if(reduce)drawer.snap(drawer.target);
        boolean moving=drawer.step(dt);
        if(!moving&&drawer.target==0)closeDrawer();
        return moving||settling;
    }
    void openSleeve(Studio u,int id){
        int next=u.sleeves.indexOf(id);
        if(next<0)return;
        if(next==slot){
            drawer.setTarget(drawer.target==1?0:1);
            return;
        }
        u.sheetScroll=0;rack.snap(next);
        closeDrawer();
        slot=next;
        String title=key(u.lib.songs.get(id));
        for(int i=0;i<u.lib.songs.size();i++){
            Song s=u.lib.songs.get(i);
            if(s.playable()&&key(s).equals(title))tracks.add(i);
        }
        drawer.setTarget(1);
        if(u.sound.reduceMotion)drawer.snap(1);
    }
    void classic(Studio u,float y){
        float bottom=u.mini-8;
        float height=u.sleeves.isEmpty()?Math.min(385,Math.max(234,bottom-y)):side(u)+Spring.lerp(u.sleeves.size()>1?253f:184f,224f,pull())+extra();
        u.maxScroll=Math.max(0,y+height-bottom);
        u.scroll=Math.min(u.maxScroll,u.scroll);
        u.upper=y-8;u.lower=bottom;
        u.g.save();u.g.clip(0,u.upper,u.w,Math.max(1,u.paintEnd()-u.upper),0);
        records(u,y-u.scroll+u.overscrollY,height);
        u.g.restore();u.upper=0;u.lower=u.mini;
    }
    private void records(Studio u,float y,float height){
        float w=u.w;
        u.left("已收藏  /  "+u.sleeves.size()+" 张",24,y+11,12,true,TEXT_SECONDARY,w/2);
        boolean has=u.albums.contains(key(u.lib.now()));
        if(!u.sleeves.isEmpty())u.right(has?"当前专辑已收藏":"＋ 收藏当前专辑",w-24,y+11,13,true,u.accent(),148);
        if(!has&&!u.sleeves.isEmpty())u.hit(w-172,y-8,160,42,"saveAlbum","收藏当前专辑");
        if(u.sleeves.isEmpty()){
            float radius=Math.min(79,(height-146)/2);
            vinyl(u,w/2,y+height*.40f,radius,u.lib.now().art);
            u.center("第一张，留给正在听的歌",w/2,y+height-107,18,true,TEXT_PRIMARY,w-44);
            u.button(32,y+height-74,w-64,"收藏当前专辑","saveAlbum",true);return;
        }
        int count=u.sleeves.size();
        if(!browsing&&(rack.target>=count||rack.target<0))rack.snap(Spring.clamp(rack.target,0,count-1));
        int center=Math.max(0,Math.min(count-1,Math.round(rack.value)));
        int id=u.sleeves.get(center);
        Song song=u.lib.songs.get(id);
        float edge=side(u),stage=y+50,base=stage+edge,amount=slot==center?pull():0;
        Brush g=u.g;
        if(base+37>u.upper){
            int tint=Theme.COVER_GLOW[Studio.artIndex(song)];
            g.glow(w*.5f,stage+edge*.48f,edge*.95f,Spring.withAlpha(tint,.28f));
            g.gradient(0,base-14,w,47,0,0x1bffffff,0x00000000);
            g.fill(0,base+7,w,1,0,0x38ffffff);
            g.fill(0,base+9,w,2,0,0x81000000);
            // Back-to-front, independent of collection size. Mirror each jacket
            // briefly below the rail to ground it on the shelf.
            for(int dist=4;dist>=0;dist--){
                if(dist!=0&&center-dist>=0)jacket(u,center-dist,stage,edge,0);
                if(center+dist<count)jacket(u,center+dist,stage,edge,dist==0?amount:0);
            }
        }
        float textY=base+46;
        u.left(song.album.isEmpty()?song.name:song.album,26,textY,20,true,TEXT_PRIMARY,w-124);
        u.left(song.artist,26,textY+25,13,false,TEXT_SECONDARY,w-120);
        u.right((center+1)+" / "+count,w-26,textY,13,true,u.accent(),85);
        u.right("移出",w-25,textY+26,12,false,TEXT_SECONDARY,66);
        u.hit(w-86,textY+6,68,42,"unAlbum:"+id,"移出唱片架");
        float controls=base+98;
        if(amount>.5f){
            u.button(22,controls,w*.39f,"收回唱片","sleeve:"+id,false);
            if(!tracks.isEmpty())u.button(w*.39f+32,controls,w*.61f-54,"播放全部 · "+tracks.size(),"album:"+id,true);
        }else{
            u.center(count>1?"左右滑动浏览专辑，点封面抽出唱片":"点封面抽出唱片",w/2,controls+16,12,false,TEXT_TERTIARY,w-44);
            float stripTop=controls+42;
            if(count>1&&stripTop<u.paintEnd()){
                int visible=Math.min(count,(int)((w-40)/48));
                int start=Math.min(count-visible,Math.max(0,center-visible/2));
                float x=(w-visible*48)/2;
                for(int j=0;j<visible;j++){
                    int n=start+j,cover=u.sleeves.get(n);
                    Song item=u.lib.songs.get(cover);
                    if(item.art<0&&u.coverHook!=null)u.coverHook.needSong(cover);
                    float left=x+j*48,active=Spring.clamp(1-Math.abs(rack.value-n),0,1);
                    float size=33+6*active;
                    g.art(item.art,left+24-size/2,stripTop+24-size/2,size,size,6);
                    if(active>0)g.edge(left+3,stripTop+3,42,42,8,1.2f,Spring.withAlpha(u.accent(),active));
                    u.hit(left,stripTop,48,48,"focusAlbum:"+n,"定位 "+item.album);
                }
            }
            return;
        }
        float rows=controls+58;
        if(tracks.isEmpty())u.center("资料库中还没有可播放的曲目",w/2,rows+24,13,false,TEXT_SECONDARY,w-70);
        float start=Math.max(rows,u.upper),end=Math.min(u.paintEnd(),rows+tracks.size()*48);
        if(start>=end)return;
        g.saveAlpha(0,start,w,end-start,Studio.ramp(.5f,1,amount));
        g.translate(0,12*(1-amount));
        for(int j=Math.max(0,(int)((u.upper-rows)/48));j<tracks.size();j++){
            float line=rows+j*48;
            if(line>=u.paintEnd())break;
            int songId=tracks.get(j);Song t=u.lib.songs.get(songId);
            int color=songId==u.lib.current?u.accent():TEXT_PRIMARY;
            g.fill(26,line,w-52,.65f,0,0x22ffffff);
            if(songId==u.lib.current&&u.playing)u.wave(34,line+24,color);
            else u.center((j<9?"0":"")+(j+1),44,line+24,12,true,TEXT_SECONDARY,35);
            u.left(t.name,72,line+24,14,true,color,w-166);
            u.right(t.time>0?Library.clock(t.time):"—",w-28,line+24,12,false,TEXT_SECONDARY,65);
            if(amount>.9f)u.hit(24,line,w-48,48,"albumSong:"+songId,"从此曲播放专辑");
        }
        g.restore();
    }

    private void jacket(Studio u,int i,float y,float side,float amount){
        int id=u.sleeves.get(i);Song song=u.lib.songs.get(id);
        float d=i-rack.value,dist=Math.abs(d),tilt=Studio.ramp(0,1,dist);
        float sign=d<0?-1:1;
        float h=side*(1-.18f*tilt-.068f*Math.max(0,dist-1)-.06f*amount);
        float width=h*(1-.63f*tilt);
        float spread=Math.min(1,dist)*side*.64f+Math.max(0,dist-1)*side*.215f;
        float cx=u.w/2+sign*spread-side*.19f*amount,top=y+side-h-tilt*9;
        float x=cx-width/2;
        if(x>=u.w||x+width<=0)return;
        if(song.art<0&&u.coverHook!=null)u.coverHook.needSong(id);
        float depth=u.sound.reduceMotion?0:tilt*h*.095f;
        float left=sign<0?depth:0,right=sign>0?depth:0;
        Brush g=u.g;
        if(tilt>0){
            g.saveAlpha(Math.max(0,x-8),top-2,Math.min(u.w,x+width+9)-Math.max(0,x-8),h+38,1-.52f*pull()*tilt-.16f*tilt);
        }
        if(amount>0){
            float disc=cx+side*.43f*amount;
            g.save();g.rotate(u.sound.reduceMotion?0:amount*117,disc,top+h/2);
            vinyl(u,disc,top+h/2,h*.487f,song.art);g.restore();
            if(amount>.65f)u.hit(cx+width/2,top+h*.2f,side*.405f,h*.6f,"sleeve:"+id,"推回黑胶");
        }
        float thick=3+tilt*4,spine=sign>0?x-thick:x+width-1;
        int hue=Studio.SKY[Studio.artIndex(song)];
        g.gradientDiag(spine,top+1,thick+1,h-2,1,Spring.lerpColor(hue,0xffc6c5bd,.5f),0xff16181c);
        g.fill(spine+1,top+4,1,h-8,1,0x66ffffff);
        g.fill(spine+1,top+h*.79f,thick-1,8,1,0x8affffff);
        g.jacket(song.art,x,top,width,h,left,right);
        if(tilt<.75f){
            g.saveAlpha(x,top+h,width,30,.14f*(1-tilt));
            g.clip(x,top+h,width,30,0);g.scale(1,-1,cx,top+h);
            g.art(song.art,x,top,width,h,4);g.restore();
        }
        if(tilt>0)g.restore();
        boolean focused=i==Math.round(rack.value);
        u.hit(x,top,width,h,focused?"sleeve:"+id:"focusAlbum:"+i,focused?"抽出或收起唱片":"居中 "+song.album);
    }
    private void vinyl(Studio u,float x,float y,float r,int art){
        Brush g=u.g;g.gradientDiag(x-r,y-r,2*r,2*r,r,0xff373940,0xff030406);
        g.edgeDiag(x-r,y-r,2*r,2*r,r,1.25f,0x77ffffff,0x28ffffff);
        for(int i=0;i<10;i++){
            float a=r*(.96f-.057f*i);
            g.edge(x-a,y-a,a*2,a*2,a,.7f,i%3==0?0x30ffffff:0x13ffffff);
        }
        for(int k=0;k<2;k++){
            g.save();g.rotate(k*180+29,x,y);
            for(int i=-5;i<=5;i++){
                g.rotate(2,x,y);g.fill(x-1.1f,y-r*.93f,2.3f,r*.54f,1,(18-3*Math.abs(i))<<24|0xffffff);
            }
            g.restore();
        }
        g.art(art,x-r*.33f,y-r*.33f,r*.66f,r*.66f,r*.33f);g.fill(x-3,y-3,6,6,3,0xff121219);
    }
    private void options(Studio u,float y){
        float b=u.w-40;
        u.glass(20,y,b,150,20,SURFACE_CARD,0x14141420);
        u.toggleRow(20,y,b,"点歌直接播放",u.directPlay,"direct",true);
        u.settingsRow(20,y+50,b,"全局音源顺序",new String[]{"自动","网易云优先","QQ 优先","仅本地"}[u.globalSourceOrder],"cycleSourceOrder",true,true);
        u.settingsRow(20,y+100,b,"USB 独占请求",u.usb,"usb",false,true);
        y+=169;
        u.left("歌词",26,y+8,12,true,TEXT_SECONDARY,120);y+=26;
        u.glass(20,y,b,248,20,SURFACE_CARD,0x14141420);
        u.settingsRow(20,y,b,"自动沉浸",u.lyricDelay>0?u.lyricDelay/1000f+" 秒":"关闭","delay",true,true);
        u.settingsRow(20,y+50,b,"歌词字号",new String[]{"小","标准","大","特大"}[u.fontStep],"fontSize",true,true);
        u.toggleRow(20,y+100,b,"显示翻译",u.translation,"translation",true);
        u.left("本曲时间校准",36,y+178,14,true,TEXT_PRIMARY,b-145);
        u.right((u.lyricOffset>0?"+":"")+u.lyricOffset+" ms",u.w-36,y+178,14,true,u.accent(),120);
        String[] label={"推迟 0.1 秒","复位","提前 0.1 秒"};
        for(int i=0;i<3;i++){
            float x=28+(b-16)/3*(i+.5f);
            u.center(label[i],x,y+220,13,true,TEXT_PRIMARY,(b-16)/3);
            u.hit(x-(b-16)/6,y+198,(b-16)/3,44,"offset:"+(i-1),label[i]);
        }
        y+=268;
        u.glass(20,y,b,50,20,SURFACE_CARD,0x14141420);
        u.settingsRow(20,y,b,"桌面歌词","样式与悬浮窗","desktopLyrics",false,true);
        y+=58;
        u.glass(20,y,b,100,20,SURFACE_CARD,0x14141420);
        u.settingsRow(20,y,b,"离线音频上限",u.limit>0?u.limit/1073741824+" GB":"不限","cacheLimit",true,true);
        u.settingsRow(20,y+50,b,"离线歌曲",u.offlineCacheText,"offlineSongs",false,true);
        u.left("点击歌曲右侧「…」可单独选音源或缓存。",24,y+127,12,false,TEXT_SECONDARY,b);
    }
}
