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
        if(y>u.contentBottom()||y+55<u.upper)return;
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
        float height=name.equals("calendar")?523:name.equals("records")?Math.max(400,107+u.sleeves.size()*108+extra()):615;
        u.upper=y-8;u.lower=u.h-foot-12;
        u.sheetMax=Math.max(0,y+height-u.lower);
        u.g.save();u.g.clip(0,u.upper,u.w,Math.max(1,u.lower-u.upper),0);
        y-=Math.min(u.sheetMax,u.sheetScroll);
        if(name.equals("calendar"))calendar(u,y);
        else if(name.equals("records"))records(u,y);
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
    private float extra(){return (68+Math.max(1,tracks.size())*48)*pull();}
    void closeDrawer(){
        dragging=false;drawer.snap(0);slot=-1;tracks.clear();
    }
    boolean stepDrawer(float dt,boolean reduce){
        if(slot<0||dragging)return false;
        if(reduce)drawer.snap(drawer.target);
        boolean moving=drawer.step(dt);
        if(!moving&&drawer.target==0)closeDrawer();
        return moving;
    }
    void openSleeve(Studio u,int id){
        int next=u.sleeves.indexOf(id);
        if(next<0)return;
        if(next==slot){
            drawer.setTarget(drawer.target==1?0:1);
            return;
        }
        if(slot>=0&&next>slot)u.sheetScroll=Math.max(0,u.sheetScroll-extra());
        closeDrawer();
        slot=next;
        String title=key(u.lib.songs.get(id));
        for(int i=0;i<u.lib.songs.size();i++){
            Song s=u.lib.songs.get(i);
            if(s.playable()&&key(s).equals(title))tracks.add(i);
        }
        // Keep both the jacket and first track in reach at the bottom of the rack.
        float top=47+slot*108;
        float room=Math.max(234,u.h-u.sheetY-150);
        u.sheetScroll=Math.max(0,Math.min(top,Math.max(u.sheetScroll,top+228-room)));
        drawer.setTarget(1);
        if(u.sound.reduceMotion)drawer.snap(1);
    }
    private void records(Studio u,float y){
        float w=u.w;
        u.left("已收藏  /  "+u.sleeves.size()+" 张",24,y+11,12,true,TEXT_SECONDARY,w/2);
        boolean has=u.albums.contains(key(u.lib.now()));
        u.right(has?"当前专辑已收藏":"＋ 收藏当前专辑",w-24,y+11,13,true,u.accent(),148);
        if(!has)u.hit(w-172,y-8,160,42,"saveAlbum","收藏当前专辑");
        if(u.sleeves.isEmpty()){
            vinyl(u,w/2,y+152,79,u.lib.now().art);
            u.center("第一张，留给正在听的歌",w/2,y+278,18,true,TEXT_PRIMARY,w-44);
            u.button(32,y+311,w-64,"收藏当前专辑","saveAlbum",true);return;
        }
        y+=47;
        float progress=Spring.clamp(u.resolvedSheet(),0,1);
        float extra=extra(),skip=u.upper-y-148;
        if(slot>=0&&skip>slot*108)skip=Math.max(slot*108,skip-extra);
        for(int i=Math.max(0,(int)(skip/108));i<u.sleeves.size();i++){
            int id=u.sleeves.get(i);Song s=u.lib.songs.get(id);
            float top=y+i*108+(slot>=0&&i>slot?extra:0)+(1-progress)*(i%5)*17;
            if(top>=u.lower)break;
            boolean selected=i==slot;
            float a=selected?pull():0,depth=selected?extra:0;
            float pressed=1-u.pressFactor("sleeve:"+id);
            float height=146+depth;
            float fit=Math.min(1,(w-40)/366);
            float side=(110+21*a)*fit;
            float mid=top+67+17*a;
            float labelX=34+(160+44*a)*fit;
            Brush g=u.g;
            g.save();g.translate(0,-pressed*55);
            int hue=Studio.SKY[Studio.artIndex(s)];
            u.softShadow(20,top,w-40,Math.min(height,200),21,0xff000000,.55f);
            g.gradientDiag(20,top,w-40,height,21,Spring.lerpColor(hue,0xff4e6174,.18f),0xff101015);
            g.edgeDiag(20,top,w-40,height,21,1,0x68ffffff,0x14ffffff);
            g.save();g.clip(21,top+1,w-42,height-2,20);
            if(top+165>u.upper){
                float cx=34+(78+9*progress+39*a+pressed*55)*fit;
                g.save();g.rotate(148*(selected?drawer.value:0)+pressed*44,cx,mid);
                vinyl(u,cx,mid,side*.49f,s.art);
                g.restore();
                float x=35,cy=mid-side/2;
                g.save();g.rotate(-4.5f+6*a+pressed*24,x+side/2,mid);
                u.softShadow(x,cy,side,side,6,0xff000000,.65f);
                g.art(s.art,x,cy,side,side,5);
                g.edgeDiag(x,cy,side,side,5,1,0x85ffffff,0x13ffffff);
                g.fill(x+4,cy+2,1,side-4,0,0x38ffffff);
                g.restore();
                u.left("LP   /   "+(i<9?"0":"")+(i+1),labelX,top+22,10,true,u.accent(),w-labelX-65);
                u.left(s.album.isEmpty()?s.name:s.album,labelX,top+51,16,true,TEXT_PRIMARY,w-labelX-33);
                u.left(s.artist,labelX,top+76,12,false,TEXT_SECONDARY,w-labelX-33);
                u.icon(X,w-45,top+23,13,1.6f,TEXT_SECONDARY);
                if(a>.4f&&!tracks.isEmpty()){
                    float bw=w-labelX-35,py=top+100;
                    g.saveAlpha(labelX,py,bw,40,Spring.clamp((a-.4f)/.6f,0,1));
                    g.fill(labelX,py,bw,38,19,u.accent());
                    u.icon(PLAY,labelX+17,py+19,13,0,Theme.onAccent(u.accent()));
                    u.center("播放 "+tracks.size()+" 首",labelX+bw/2+8,py+19,12,true,Theme.onAccent(u.accent()),bw-32);
                    g.restore();
                }
            }
            u.hit(20,top,w-40,108+54*a,"sleeve:"+id,a>.5f?"收起专辑":"展开专辑曲目");
            u.hit(w-68,top,48,44,"unAlbum:"+id,"移出唱片架");
            if(a>.8f&&!tracks.isEmpty())u.hit(labelX-3,top+96,w-labelX-30,46,"album:"+id,"播放整张专辑");
            if(selected&&depth>54){
                float rows=top+165,end=top+108+depth;
                g.save();g.clip(22,rows,w-44,Math.max(0,end-rows),0);
                if(tracks.isEmpty())u.center("资料库中还没有可播放的曲目",w/2,rows+24,13,false,TEXT_SECONDARY,w-70);
                for(int j=Math.max(0,(int)((u.upper-rows)/48));j<tracks.size();j++){
                    float line=rows+j*48;
                    if(line>=u.lower||line>=end)break;
                    int songId=tracks.get(j);Song t=u.lib.songs.get(songId);
                    boolean current=songId==u.lib.current;
                    int color=current?u.accent():TEXT_PRIMARY;
                    g.fill(37,line,w-74,.65f,0,0x22ffffff);
                    if(current&&u.playing)u.wave(40,line+24,color);
                    else u.center((j<9?"0":"")+(j+1),51,line+24,12,true,TEXT_SECONDARY,35);
                    u.left(t.name,78,line+24,14,true,color,w-178);
                    u.right(t.time>0?Library.clock(t.time):"—",w-39,line+24,12,false,TEXT_SECONDARY,57);
                    if(line+43<=end)u.hit(26,line,w-52,48,"albumSong:"+songId,"从此曲播放专辑");
                }
                g.restore();
            }
            g.restore();g.restore();
        }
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
        u.glass(20,y,b,100,20,SURFACE_CARD,0x14141420);
        u.settingsRow(20,y,b,"离线音频上限",u.limit>0?u.limit/1073741824+" GB":"不限","cacheLimit",true,true);
        u.settingsRow(20,y+50,b,"离线歌曲",u.offlineCacheText,"offlineSongs",false,true);
        u.left("点击歌曲右侧「…」可单独选音源或缓存。",24,y+127,12,false,TEXT_SECONDARY,b);
    }
}
