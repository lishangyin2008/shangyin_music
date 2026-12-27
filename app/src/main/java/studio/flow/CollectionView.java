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
        if(y>u.mini||y+55<u.upper)return;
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
        float height=name.equals("calendar")?523:name.equals("records")?Math.max(400,123+u.sleeves.size()*108):615;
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
        for(int i=Math.max(0,(int)((u.upper-y-220)/108));i<u.sleeves.size()&&y+i*108<u.lower;i++){
            int id=u.sleeves.get(i);Song s=u.lib.songs.get(id);
            float top=y+i*108+(1-progress)*(i%5)*17;
            float pressed=1-u.pressFactor("album:"+id);
            Brush g=u.g;
            g.save();g.translate(0,-pressed*80);
            u.softShadow(20,top,w-40,164,19,0xff000000,.6f);
            g.gradientDiag(20,top,w-40,164,19,Spring.lerpColor(Studio.SKY[Studio.artIndex(s)],0xff566575,.23f),0xff101015);
            g.edgeDiag(20,top,w-40,164,19,1,0x58ffffff,0x0fffffff);
            g.save();g.clip(21,top+1,w-42,162,18);
            vinyl(u,113+progress*18+pressed*100,top+79,65,s.art);
            g.save();g.rotate(-5f+pressed*36,85,top+79);
            g.art(s.art,34,top+12,125,125,6);
            g.edgeDiag(34,top+12,125,125,6,1,0x62ffffff,0x13ffffff);
            g.restore();g.restore();
            float x=207;
            u.left("LP   /   "+(i<9?"0":"")+(i+1),x,top+22,10,true,u.accent(),w-x-73);
            u.left(s.album.isEmpty()?s.name:s.album,x,top+52,16,true,TEXT_PRIMARY,w-x-30);
            u.left(s.artist,x,top+77,12,false,TEXT_SECONDARY,w-x-30);
            u.icon(X,w-45,top+23,13,1.6f,TEXT_SECONDARY);
            if(i==u.sleeves.size()-1)u.glass(24,top+131,w-48,31,14,0x32ffffff,0x30111116);
            g.restore();
            u.hit(20,top,w-40,i==u.sleeves.size()-1?155:108,"album:"+id,"播放资料库中的专辑曲目");
            u.hit(w-68,top,48,44,"unAlbum:"+id,"移出唱片架");
        }
    }
    private void vinyl(Studio u,float x,float y,float r,int art){
        Brush g=u.g;g.gradientDiag(x-r,y-r,2*r,2*r,r,0xff373940,0xff030406);
        for(int i=0;i<10;i++){
            float a=r*(.96f-.057f*i);
            g.edge(x-a,y-a,a*2,a*2,a,.7f,i%3==0?0x30ffffff:0x13ffffff);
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
