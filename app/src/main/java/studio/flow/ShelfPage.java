package studio.flow;

import java.util.*;
import java.time.LocalDate;
import studio.flow.Library.Song;
import studio.flow.Library.Playlist;
import studio.flow.provider.RemotePlaylist;
import static studio.flow.Theme.*;
import static studio.flow.Icons.*;

/** Browsing state for the top-level shelf. CollectionView owns the original LP mechanics. */
final class ShelfPage {
    private static final int GOLD=0xffd8c5a6, INK=0xfff4f0e9, MUTED=0xff94a4bb;
    private static final String[] SECTIONS={"专辑","歌单","今天听点啥"};
    static final String[] MODES={"经典","陈列","平面"};
    private static final String[] FILTERS={"全部歌单","自建","收藏","网易云","QQ 音乐"};
    private static final String[] SORT={"收藏专辑","按歌手","按专辑名"};
    int category,filter,sort;
    final Spring underline=Spring.fromResponse(0,.29f,.84f,.002f);
    final int[] modes={0,0};
    private final int[] selection={0,0};
    private final float[] offsets=new float[3];
    final CollectionView cdRack=new CollectionView();
    final DailyMix mix=new DailyMix();
    private LocalDate date;
    private long nextDateCheck;
    private int count;
    private final int[] groups=new int[6];
    private int group,index;
    CollectionView rack(Studio u){return category==1?cdRack:u.collection;}
    int mode(){return category==2?-1:modes[category];}
    int count(Studio u){return category==0?u.sleeves.size():count;}
    boolean onRack(Studio u){return u.tab==Navigation.SHELF&&category!=2&&mode()!=2;}
    void change(Studio u,int next){
        if(category==next)return;
        preview=-1;offsets[category]=u.scroll;
        category=next;u.scroll=offsets[next];
        if(next==2){mix.invalidate();nextDateCheck=0;}
        if(u.sound.reduceMotion)underline.snap(next);else underline.setTarget(next);
    }
    void select(Studio u,int pos){
        selection[category]=pos;
        rack(u).rack.snap(pos);
    }
    void setMode(Studio u,int next){
        if(category==2)return;
        CollectionView r=rack(u);
        if(mode()!=2)selection[category]=Math.max(0,Math.round(r.rack.target));
        r.closeDrawer();
        modes[category]=next;
        r.rack.snap(selection[category]);
        u.scroll=next==2?(selection[category]/columns(u))*stride(u):0;
    }
    void sortAlbums(Studio u){
        if(sort==0)return;
        u.sleeves.sort(Comparator.comparing(i->{
            Song s=u.lib.songs.get(i);
            return sort==1?s.artist:s.album;
        }));
    }
    private static int columns(Studio u){return Math.max(2,Math.min(5,(int)((u.w-28)/102)));}
    private static float stride(Studio u){return (u.w-28)/columns(u)+30;}
    private void refresh(Studio u){
        count=0;
        for(int i=0;i<6;i++){
            boolean include=filter==0||filter==1&&(i==0||i==1||i==3)||filter==2&&(i==2||i==4||i==5)
                ||filter==3&&(i==1||i==2)||filter==4&&(i==3||i==4);
            groups[i]=include?u.groupCount(i):0;
            count+=groups[i];
        }
    }
    private void locate(int pos){
        index=pos;group=0;
        while(group<5&&index>=groups[group])index-=groups[group++];
    }
    private String name(Studio u,int pos){
        if(category==0){
            Song s=u.lib.songs.get(u.sleeves.get(pos));return s.album.isEmpty()?s.name:s.album;
        }
        locate(pos);
        return group==0?u.lib.playlists.get(index).name:u.groupLists(group).get(index).name;
    }
    String action(Studio u,int pos){
        if(category==0)return "sleeve:"+u.sleeves.get(pos);
        locate(pos);
        return group==0?"pl:"+u.lib.playlists.get(index).id:"extPl:"+Studio.GROUP_KEYS[group]+":"+index;
    }
    private void art(Studio u,int pos,float x,float y,float a){
        Brush g=u.g;int id=-1;String url="";
        if(category==0)id=u.sleeves.get(pos);
        else{
            locate(pos);
            if(group==0){
                Playlist p=u.lib.playlists.get(index);
                if(!p.songIds.isEmpty())id=p.songIds.get(0);
            }else url=u.groupLists(group).get(index).coverUrl;
        }
        if(id>=0&&id<u.lib.songs.size()){
            Song s=u.lib.songs.get(id);
            if(s.art<0&&u.coverHook!=null)u.coverHook.needSong(id);
            g.art(s.art,x,y,a,a,4);
        }else g.remoteArt(url,x,y,a,a,4,0xff404d66,0xff192130,MUSIC);
        if(category==1){
            g.gradientDiag(x,y,a,a,4,0x35ffffff,0x05000000);
            g.fill(x,y,a*.066f,a,2,0x88090e16);
            g.fill(x+a*.066f,y,1,a,0,0x6affffff);
            g.edgeDiag(x,y,a,a,4,1,0xaaffffff,0x3cffffff);
        }
    }
    private void mediaIcon(Brush g,int i,float x,float y,int c){
        if(i==2){
            g.edge(x-9,y-8,18,17,4,1.5f,c);
            g.fill(x-9,y-3,18,1.5f,.75f,c);
            g.fill(x-5,y-10,2,5,1,c);g.fill(x+3,y-10,2,5,1,c);
            g.fill(x-5,y,4,4,1,c);
        }else{
            g.edge(x-9,y-9,18,18,9,1.4f,c);
            if(i==0)g.edge(x-6,y-6,12,12,6,1,c);
            g.edge(x-2.6f,y-2.6f,5.2f,5.2f,2.6f,1.5f,c);
        }
    }
    // While dragging, keep the real rack still. Only a cache-only preview follows the finger.
    int preview=-1;
    private int dragCount;
    void scrub(Studio u,float x){
        if(preview<0)dragCount=count;
        preview=Math.round(Spring.clamp((x-78)/Math.max(1,u.w-156),0,1)*Math.max(0,dragCount-1));
    }
    void release(Studio u,boolean cancel){
        int pos=preview;preview=-1;
        if(!cancel&&count==dragCount)jump(u,pos);
    }
    void center(Studio u,int pos){
        if(category!=1||pos<0||pos>=count)return;
        if(u.sound.reduceMotion){jump(u,pos);return;}
        u.scroll=0;selection[1]=pos;cdRack.rack.settleCard(pos,0);
    }
    void jump(Studio u,int pos){
        if(category!=1||u.tab!=Navigation.SHELF||pos<0||pos>=count||!u.sheet.isEmpty())return;
        select(u,pos);
        u.scroll=mode()==2?(pos/columns(u))*stride(u):0;
        u.overscrollY=0;
    }
    // Keep only a snapshot of local metadata. A refresh can reorder the list while the dialog is open.
    static final class Match {
        final int group;
        final String id,label;
        Match(int group,String id,String label){this.group=group;this.id=id;this.label=label;}
        @Override public String toString(){return label;}
    }
    private String playlistId(Studio u){
        if(group==0)return u.lib.playlists.get(index).id;
        RemotePlaylist p=u.groupLists(group).get(index);
        return p.platform.name()+":"+p.id;
    }
    List<Match> find(Studio u,String text){
        List<Match> results=new ArrayList<>();
        if(category!=1)return results;
        refresh(u);
        String query=text.trim().toLowerCase(Locale.ROOT);
        for(int i=0;i<count;i++){
            String title=name(u,i);
            if(title.toLowerCase(Locale.ROOT).contains(query))
                results.add(new Match(group,playlistId(u),(i+1)+"  ·  "+title));
        }
        return results;
    }
    boolean focusMatch(Studio u,Match match){
        if(category!=1||u.tab!=Navigation.SHELF||!u.sheet.isEmpty())return false;
        refresh(u);
        for(int i=0;i<count;i++){
            locate(i);
            if(group==match.group&&playlistId(u).equals(match.id)){
                jump(u,i);return true;
            }
        }
        return false;
    }
    private void locator(Studio u,float y){
        float w=u.w;
        if(preview>=count||dragCount!=count)preview=-1;
        int pos=preview>=0?preview:Math.max(0,Math.min(count-1,
            mode()==2?selection[1]:Math.round(cdRack.rack.value)));
        float x=78+(w-156)*pos/(count-1f);
        Brush g=u.g;
        u.center("首",41,y+20,14,true,GOLD,42);
        u.center("尾",w-41,y+20,14,true,GOLD,42);
        g.fill(78,y+29,w-156,3,1.5f,0x45ffffff);
        if(x>78)g.fill(78,y+29,x-78,3,1.5f,GOLD);
        g.fill(x-6,y+24,12,12,6,INK);
        u.right((pos+1)+" / "+count,w-76,y+9,11,true,GOLD,78);
        String title=name(u,pos);
        if(preview>=0){
            String url=group==0?"":u.groupLists(group).get(index).coverUrl;
            g.cachedThumb(url,76,y-1,20);
        }
        u.left(title,preview<0?76:101,y+9,12,false,INK,w-(preview<0?231:256));
        u.hit(18,y-3,46,46,"shelfFirst","首个歌单");
        u.hit(64,y-3,w-128,46,"shelfSeek","拖动定位歌单");
        u.hit(w-64,y-3,46,46,"shelfLast","末个歌单");
    }
    void draw(Studio u){
        u.header("唱片架",false);
        float y=u.top+85,w=u.w;
        for(int i=0;i<3;i++){
            float x=20+(w-40)*i*.30f,span=(w-40)*(i==2?.4f:.30f);
            boolean active=i==category;
            mediaIcon(u.g,i,x+11,y,active?GOLD:MUTED);
            u.left(SECTIONS[i],x+29,y,w<360?14:16,active,active?INK:MUTED,span-29);

            u.hit(x-4,y-23,span,48,"section:"+i,SECTIONS[i]);
        }
        u.g.fill(21+(w-40)*.30f*underline.value,y+20,30,2.5f,1.25f,GOLD);
        y+=52;
        if(category==2){today(u,y);return;}
        if(category==1)refresh(u);
        int n=count(u);
        String label=category==0?SORT[sort]:FILTERS[filter];
        u.left(label,22,y,13,false,MUTED,w/2-40);
        u.icon(DOWN,92,y,14,1.6f,MUTED);
        u.hit(16,y-23,category==1?104:w/2-16,46,"shelfFilter",label);
        if(category==1&&n>0){
            u.icon(FIND,w/2-31,y,16,1.7f,GOLD);
            u.left("查找",w/2-16,y,13,false,GOLD,48);
            u.hit(w/2-44,y-23,88,46,"shelfFind","按名称定位当前分组歌单");
        }
        u.right(MODES[mode()],w-46,y,13,false,MUTED,68);
        miniature(u.g,mode(),w-39,y-9,18,MUTED);
        u.hit(w-110,y-23,98,46,"shelfMode","切换展示模式");
        y+=33;
        if(category==0&&mode()==0){u.collection.classic(u,y);return;}
        if(n==0){
            u.maxScroll=u.scroll=0;
            float mid=y+Math.max(42,(u.mini-y)*.4f);
            u.center(category==0?"还没有收藏专辑":"这个分组还没有歌单",w/2,mid,17,true,INK,w-40);
            u.button(42,mid+32,w-84,category==0?"收藏当前专辑":"管理歌单",category==0?"saveAlbum":"moreLists",false);
            return;
        }
        if(category==1&&n>1){
            if(mode()==2){
                int cols=columns(u);
                float step=stride(u),row=(selection[1]/cols)*step-u.scroll;
                if(selection[1]>=n||row+step<=0||row>=u.mini-y-62)
                    selection[1]=Math.max(0,Math.min(n-1,(int)Math.ceil(u.scroll/step)*cols));
            }
            locator(u,y);y+=54;
        }
        u.upper=y-6;u.lower=u.mini-8;
        u.g.save();u.g.clip(0,u.upper,w,Math.max(1,u.paintEnd()-u.upper),0);
        if(mode()==2)grid(u,n,y);
        else display(u,n,y);
        u.g.restore();u.upper=0;u.lower=u.mini;
    }
    private void grid(Studio u,int n,float y){
        int cols=columns(u);float cell=(u.w-28)/cols,a=cell-12,step=stride(u);
        u.maxScroll=Math.max(0,y+((n+cols-1)/cols)*step-u.lower+10);
        u.scroll=Math.min(u.maxScroll,u.scroll);
        float start=y-u.scroll+u.overscrollY;
        for(int i=(int)(u.scroll/step)*cols;i<n;i++){
            float x=20+(i%cols)*cell,t=start+(i/cols)*step;
            if(t>=u.paintEnd())break;
            art(u,i,x,t,a);
            String label=name(u,i);
            u.left(label,x,t+a+17,12,false,i==selection[category]?GOLD:INK,a);
            u.hit(x,t,a,a+30,"shelfPick:"+i,label);
        }
    }
    private void display(Studio u,int n,float y){
        CollectionView r=rack(u);
        if(r.rack.target>=n)r.rack.snap(n-1);
        float at=r.rack.value,w=u.w;
        int selected=Math.max(0,Math.min(n-1,Math.round(at)));
        boolean dense=mode()==1;
        float a=Math.min(w*(dense?.42f:.57f),238),rise=category==1?(dense?48:31):(dense?48:22);
        u.maxScroll=Math.max(0,y+a+rise+(category==1&&n>1?117:149)-u.lower);
        u.scroll=Math.min(u.maxScroll,u.scroll);
        y+=30-u.scroll+u.overscrollY;
        float base=y+rise+a;
        Brush g=u.g;
        g.glow(w/2,base-a*.46f,w*.70f,0x333d577a);
        g.gradient(10,base+3,w-20,10,3,0x28ffffff,0x00182531);
        for(int distance=dense?12:3;distance>=0;distance--){
            int left=selected-distance,right=selected+distance;
            if(left>=0)box(u,left,at,a,base,rise,dense,selected);
            if(right<n&&left!=right)box(u,right,at,a,base,rise,dense,selected);
        }
        u.center(name(u,selected),w/2,base+42,20,true,INK,w-42);
        String detail;
        if(category==0)detail=u.lib.songs.get(u.sleeves.get(selected)).artist;
        else{
            locate(selected);
            if(group==0)detail="自建 · "+u.lib.playlists.get(index).songIds.size()+" 首";
            else{
                RemotePlaylist p=u.groupLists(group).get(index);
                detail=p.platform.label+(p.trackCount>0?" · "+p.trackCount+" 首":"");
            }
        }
        u.center(detail,w/2,base+70,13,false,MUTED,w-44);
        if(category==0||n==1)u.center((selected+1)+" / "+n,w/2,base+102,12,false,GOLD,w-44);
    }
    // Draw far to near. The exposed part of each case is smaller than its projected width.
    private void cdCase(Studio u,int pos,float at,float a,float base,float rise,boolean dense,int selected){
        float d=pos-at,z=Math.abs(d),turn=Math.min(1,z),depth=Math.min(3,Math.max(0,z-1));
        float lift=1-turn*turn*(3-2*turn);
        float side=dense?58:a*.58f,step=dense?30:a*.225f;
        float offset=turn*(a*.5f+step-side*.5f)+Math.max(0,z-1)*step;
        float w=Spring.lerp(a,side,turn),h=a*(1-.07f*turn-.05f*depth);
        float x=u.w/2+Math.copySign(offset,d)-w/2;
        if(x>u.w+10||x+w< -10)return;
        float y=base-h-rise*lift-4*depth;
        float taper=h*turn*(dense?.043f:.065f),lip=6+3*turn;
        boolean left=d<0;
        Brush g=u.g;
        // Recessed clear plastic rear shell, contact shadow and front face.
        g.fill(x-6,y+8,w+12,h+6,7,0x40000000);
        g.fill(x-3,y+5,w+6,h+6,5,0x66000000);
        g.save();
        g.projectCase(x,y,w,h,left?taper:0,left?0:taper);
        float back=left?lip*(2*lift-1):lip;
        g.gradientDiag(back,-2,w,h+8,4,0xff788597,0xff202634);
        g.edgeDiag(back,-2,w,h+8,4,1,0xa7dbe6f4,0x8a718099);
        g.fill(Math.min(0,back),h+1,w+lip,3,1,0xff151b28);
        float edge=back<0?back:w;
        g.gradientDiag(edge,0,Math.abs(back),h+3,2,0xff687682,0xff171d29);
        g.fill(edge+lip*.45f,2,1,h-2,0,0x80dbeafa);
        g.fill(-2,-2,w+4,h+4,3,0xff202634);
        g.save();g.clip(0,0,w,h,2);
        // Request only a thumbnail for receding faces, never a large hidden cover.
        float artSize=turn>.85f?Math.min(h,112):h;
        g.save();g.scale(w/artSize,h/artSize,0,0);
        art(u,pos,0,0,artSize);g.restore();
        g.fill(0,0,w,h,0,Spring.withAlpha(0xff061124,turn*(dense?.51f:.23f)+.065f*depth));
        float strip=Math.min(12,w*.18f);
        float hinge=left?0:(w-strip)*(1-lift);
        g.fill(hinge,0,strip,h,1,0x85070c14);
        g.fill(hinge+2,2,1,h-4,0,0x80d4dae2);
        g.fill(hinge+strip-2,2,1,h-4,0,0x65f9ffff);
        g.gradientDiag(0,0,w,h,2,0x21ffffff,0x02000000);
        if(dense&&turn>.9f){
            float cx=left?step*.43f:w-step*.43f;
            g.fill(cx-10,4,20,h-8,2,0x880c101a);
            String title=name(u,pos);
            for(int i=0,k=0;i<8&&k<title.length()&&i*15<h-24;i++){
                int end=title.offsetByCodePoints(k,1);
                u.center(title.substring(k,end),cx,17+i*15,11,false,INK,18);
                k=end;
            }
        }
        g.restore();
        g.edgeDiag(0,0,w,h,2,1.2f,0xafffffff,0x5fadbbca);
        g.restore();
        // Later hits own the overlapping area, just as the front case owns the pixels.
        u.hit(x,y+taper,w,h-2*taper,(pos==selected?"shelfPick:":"shelfCenter:")+pos,name(u,pos));
    }
    private void box(Studio u,int pos,float at,float a,float base,float rise,boolean dense,int selected){
        if(category==1){cdCase(u,pos,at,a,base,rise,dense,selected);return;}
        float d=pos-at,f=Math.min(1,Math.abs(d)),spine=dense?24:a*.45f;
        float x=u.w/2+Spring.clamp(d,-1,1)*(a/2+spine/2+5)+(d-Spring.clamp(d,-1,1))*(spine+3);
        float lift=1-f*f*(3-2*f);
        float width=Spring.lerp(a,spine,f),h=a*(1-.12f*f),top=base-h-rise*lift;
        x-=width/2;
        if(x>=u.w||x+width<0)return;
        Brush g=u.g;
        // A narrow lip separates neighbouring spines. Keep the original LP scene intact.
        if(dense){
            g.gradient(x+3,top+4,width+2,h+4,3,0x36000000,0x80000000);
            g.fill(x-2,top-4,width+4,5,2,0xff49505b);
        }
        g.fill(x-2,top-2,width+4,h+5,3,0xff283341);
        g.save();g.clip(x,top,width,h,2);
        art(u,pos,x+(width-h)/2,top,h);
        g.fill(x,top,width,h,1,Spring.withAlpha(0xff091221,f*(dense?.72f:.3f)));
        if(dense&&f>.8f){
            String s=name(u,pos);
            for(int i=0,k=0;i<8&&k<s.length()&&i*15<h-26;i++){
                int end=s.offsetByCodePoints(k,1);
                u.center(s.substring(k,end),x+width/2,top+17+i*15,11,false,INK,width-3);
                k=end;
            }
        }
        g.restore();
        g.edgeDiag(x,top,width,h,2,1,0x70ffffff,0x12ffffff);
        u.hit(x,top,width,h,(pos==selected?"shelfPick:":"shelfCenter:")+pos,name(u,pos));
    }
    private void today(Studio u,float top){
        long now=System.currentTimeMillis();
        if(date==null||now>=nextDateCheck||nextDateCheck-now>30000){
            date=LocalDate.now();nextDateCheck=now+30000;
        }
        if(mix.day!=date.toEpochDay())u.scroll=0;
        mix.update(u,date.toEpochDay(),false);
        int count=mix.ids.size();
        float w=u.w,b=w-40;
        u.upper=top-16;
        u.maxScroll=Math.max(0,top+50+(count==0?184:176+66*count)-u.lower);
        u.scroll=Math.min(u.scroll,u.maxScroll);
        Brush g=u.g;g.save();g.clip(0,u.upper,w,Math.max(1,u.paintEnd()-u.upper),0);
        float y=top-4-u.scroll+u.overscrollY;
        if(y+44>u.upper){
            u.left(mix.title,22,y+22,16,true,INK,b-128);
            u.right("切换歌单",w-46,y+22,14,true,GOLD,90);
            u.icon(DOWN,w-32,y+22,14,1.6f,GOLD);
            u.hit(20,y,b,44,"dailyOptions","切换智能歌单");
        }
        y+=50;
        if(count==0){
            u.center("还没有可播放的歌单曲目",w/2,y+32,17,true,INK,b);
            u.center("将本地音乐加入歌单，或为收藏曲目匹配本地文件",w/2,y+65,12,false,MUTED,b);
            u.button(38,y+98,w-76,"查看歌单","dailyBrowse",false);
        }else{
            if(y+145>u.upper){
                u.glass(20,y,b,94,18,0x292c4862,0x151f2f47);
                for(int i=0;i<4;i++){
                    float x=30+i%2*38,t=y+10+i/2*38;
                    if(i<count){
                        int id=mix.ids.get(i);
                        Song s=u.lib.songs.get(id);
                        if(s.art<0&&u.coverHook!=null)u.coverHook.needSong(id);
                        g.art(s.art,x,t,36,36,5);
                    }else g.fill(x,t,36,36,5,0x14ffffff);
                }
                u.left(date.getMonthValue()+" 月 "+date.getDayOfMonth()+" 日  ·  星期"+
                    "一二三四五六日".charAt(date.getDayOfWeek().getValue()-1),120,y+21,12,false,GOLD,w-156);
                u.left("今天听点啥",120,y+46,20,true,INK,w-156);
                u.left("本机播放  ·  "+count+" 首",120,y+72,12,false,TEXT_SECONDARY,w-156);
                float first=(b-10)*.57f;
                u.button(20,y+104,first,"播放全部","dailyPlay",true);
                if(count>1)u.button(30+first,y+104,b-first-10,"换一组","dailyRefresh",false);
                else u.center("仅此一首",30+first+(b-first-10)/2,y+126,13,false,MUTED,b-first-10);
            }
            y+=160;
            for(int i=Math.max(0,(int)((u.upper-y)/66));i<count&&y+i*66<u.paintEnd();i++)
                u.row(mix.ids.get(i),y+i*66,"dailySong",false,i+1<count);
        }
        g.restore();u.upper=0;
    }
    boolean isPanel(String name){return name.equals("shelfTools")||name.equals("shelfMode")||name.equals("shelfFilter");}
    String title(String name){return name.equals("shelfMode")?"展示模式":name.equals("shelfFilter")?(category==0?"专辑排序":"歌单分组"):"唱片架";}
    float panelHeight(String name){return name.equals("shelfMode")?218:name.equals("shelfFilter")&&category==1?354:258;}
    private void miniature(Brush g,int m,float x,float y,float size,int c){
        float a=size/18;
        if(m==0){
            g.edge(x+4*a,y+4*a,10*a,10*a,a,a,c);
            for(int k=0;k<2;k++)g.fill(x+k*16*a,y+6*a,2*a,6*a,a,c);
        }else if(m==1){
            for(int k=0;k<5;k++)g.fill(x+1+a*k*3.5f,y+(k==2?1:5)*a,2*a,(k==2?15:11)*a,a/2,c);
        }else for(int k=0;k<4;k++)g.fill(x+(k%2)*9*a,y+(k/2)*9*a,7*a,7*a,a,c);
    }
    void panel(Studio u,String name,float y,float foot){
        u.sheetMax=0;
        if(name.equals("shelfMode")){
            float cell=(u.w-36)/3;
            for(int i=0;i<3;i++){
                float x=18+i*cell;
                boolean active=i==mode();
                u.g.fill(x+4,y,cell-8,98,16,active?0x33d8c5a6:0x0fffffff);
                miniature(u.g,i,x+cell/2-20,y+14,40,active?GOLD:MUTED);
                if(active)u.icon(CHECK,x+cell-20,y+16,13,2,GOLD);
                u.center(MODES[i],x+cell/2,y+75,14,active,active?GOLD:INK,cell);
                u.hit(x+4,y,cell-8,98,"shelfView:"+i,MODES[i]);
            }
            return;
        }
        boolean tools=name.equals("shelfTools");
        String[] names=tools?new String[]{"收藏当前专辑","管理歌单","播放队列"}:category==0?SORT:FILTERS;
        String[] keys={"saveAlbum","moreLists","queue"};
        for(int i=0;i<names.length;i++){
            boolean selected=!tools&&(category==0?sort:filter)==i;
            u.settingsRow(20,y+i*50,u.w-40,names[i],selected?"已选":"",tools?keys[i]:"shelfGroup:"+i,i<names.length-1,tools);
        }
    }
}
