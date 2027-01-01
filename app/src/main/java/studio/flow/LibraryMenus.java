package studio.flow;

import static studio.flow.Icons.*;
import static studio.flow.Theme.*;

/** Entry points kept separate from the scrollable collection and playback controls. */
final class LibraryMenus {
    private static final String CLOCK="M 21 12 C 21 24 3 24 3 12 C 3 0 21 0 21 12 M 12 7 L 12 12 L 16 14";
    private static final String GRID="M 3 3 L 10 3 L 10 10 L 3 10 Z M 14 3 L 21 3 L 21 10 L 14 10 Z M 3 14 L 10 14 L 10 21 L 3 21 Z M 14 14 L 21 14 L 21 21 L 14 21 Z";
    private static final String[] ACTIONS={"recent","queue","downloads","tools"};
    private static final String[] ICONS={CLOCK,LIST,ADD,GRID};
    private static final String[] NAMES={"最近播放","播放队列","下载管理","工具箱"};
    private String parent="";
    void transition(String from,String to){
        if(from.equals(to))return;
        if(from.equals("import")&&to.equals("importList"))parent="import";
        else if(from.equals("tools")&&(to.equals("calendar")||to.equals("custom")))parent="tools";
        else parent="";
    }
    boolean back(Studio u){
        if(parent.isEmpty())return false;
        u.sheet=u.renderSheet=parent;parent="";u.sheetScroll=u.sheetMax=0;
        return true;
    }
    void shortcuts(Studio u,float y){
        float cell=(u.w-40)/4;
        for(int i=0;i<4;i++){
            float x=20+i*cell;
            u.icon(ICONS[i],x+cell/2,y+14,20,1.8f,TEXT_PRIMARY);
            u.center(NAMES[i],x+cell/2,y+40,12,false,TEXT_SECONDARY,cell-2);
            u.hit(x,y-4,cell,56,ACTIONS[i],NAMES[i]);
        }
    }
    String title(String name){
        switch(name){
            case "tools":return "工具箱";
            case "importList":return "导入歌单";
            case "recent":return "最近播放";
            case "import":return "添加与导入";
            default:return null;
        }
    }
    float height(Studio u,String name){
        switch(name){
            case "recent":return 120+66*Math.max(1,u.lib.history.size());
            case "tools":return 304;
            case "importList":return 254;
            default:return 310;
        }
    }
    void draw(Studio u,String name,float y,float foot){
        float b=u.w-40;
        u.upper=y;u.lower=u.h-foot-10;
        u.sheetMax=Math.max(0,y+height(u,name)-94-u.lower);
        u.g.save();u.g.clip(0,y,u.w,Math.max(1,u.lower-y),0);
        y-=Math.min(u.sheetMax,u.sheetScroll);
        switch(name){
            case "tools":
                u.glass(20,y,b,200,20,SURFACE_CARD,0x10141418);
                u.settingsRow(20,y,b,"听歌日历","今日 "+u.collection.today(u),"calendar",true,true);
                u.settingsRow(20,y+50,b,"设备与传输","","devices",true,true);
                u.settingsRow(20,y+100,b,"首页卡片",u.lib.deck.size()+" 张","custom",true,true);
                u.settingsRow(20,y+150,b,"智能音乐库","曲目与重复项","recordings",false,true);
                break;
            case "importList":
                u.glass(20,y,b,150,20,SURFACE_CARD,0x10141418);
                u.settingsRow(20,y,b,"粘贴歌单链接","网易云 / QQ","playlist",true,true);
                u.settingsRow(20,y+50,b,"网易云音乐","CSV 文件","netease",true,true);
                u.settingsRow(20,y+100,b,"QQ 音乐","CSV 文件","qq",false,true);
                break;
            case "import":
                float a=(b-10)/2;
                u.bentoTile(20,y,a,98,MUSIC,"本地音频","可多选",0x20ffffff,"audio",true);
                u.bentoTile(30+a,y,a,98,LIST,"导入歌单","链接或 CSV",0x22ffffff,"importList",false);
                u.bentoTile(20,y+108,a,98,LIB,"导入歌词","关联当前歌曲",0x22ffffff,"importLyrics",false);
                u.bentoTile(30+a,y+108,a,98,PLUS,"新建歌单","创建本机歌单",0x22ffffff,"newPlaylist",false);
                break;
            case "recent":
                int count=u.lib.history.size();
                if(count==0)u.center("听过的歌曲会出现在这里",u.w/2,y+38,14,false,TEXT_SECONDARY,b);
                for(int i=Math.max(0,(int)((u.upper-y)/66));i<count&&y+i*66<u.lower;i++)
                    u.row(u.lib.history.get(i),y+66*i,"history",false,i<count-1);
                break;
        }
        u.g.restore();u.upper=0;u.lower=u.h;
    }
}
