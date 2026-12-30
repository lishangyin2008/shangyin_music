package studio.flow;

import static studio.flow.Icons.*;
import static studio.flow.Theme.*;
import studio.flow.provider.ArtistInfo;

/** Single settings directory. Only navigation state lives here. */
final class SettingsPage {
    private static final String[] TITLES={"设置","个人与平台","外观与交互","播放体验","文件与设备","备份与关于"};
    private static final String[] SYMBOLS={USER,STAR,HEAD,DEVICE,LIB};
    private static final String[] TIERS={"","HD","无损","Hi-Res"};
    private static final String BACK="M 15 4 L 7 12 L 15 20";
    private static final int[] HEIGHT={420,270,240,170,320,330};
    private int section;
    private float directoryScroll, detailScroll;
    private boolean child;

    void open(){
        section=0;
        directoryScroll=detailScroll=0;
        child=false;
    }
    void select(Studio u,int index){
        if(index<1||index>=TITLES.length)return;
        directoryScroll=u.sheetScroll;
        section=index;
        u.sheetScroll=0;
    }
    void transition(Studio u,String to){
        if(to.isEmpty()){child=false;return;}
        if("settings".equals(u.sheet)&&section!=0){
            detailScroll=u.sheetScroll;
            child="sound".equals(to)||"quality".equals(to)||"playOptions".equals(to)||"downloads".equals(to);
        }
    }
    boolean back(Studio u){
        if(child){
            child=false;
            u.renderSheet=u.sheet="settings";
            u.sheetScroll=detailScroll;
            return true;
        }
        if(!"settings".equals(u.sheet)||section==0)return false;
        section=0;
        u.sheetScroll=directoryScroll;
        return true;
    }
    private String summary(Studio u,int i){
        switch(i){
            case 1:return (u.neteaseBound&&u.qqBound?"双平台已绑定":u.neteaseBound?"已绑定网易云":u.qqBound?"已绑定 QQ 音乐":"尚未绑定")+" · "+Studio.sourceOrderLabel(u.globalSourceOrder);
            case 2:return Theme.accentLabel(u.accentMode)+" · "+(u.sound.reduceMotion?"减少动态效果":u.motionLabel());
            case 3:return tier(u)+" · "+(u.lyricDelay>0?"歌词自动沉浸":"手动查看歌词");
            case 4:return "离线音频 "+u.offlineCacheText+" · "+u.downloadQueue.items.size()+" 项下载";
            default:return "数据备份与恢复 · "+u.versionLabel;
        }
    }
    private String tier(Studio u){return TIERS[Math.max(1,Math.min(3,u.lib.prefer))];}

    void draw(Studio u,float open,float foot){
        Brush g=u.g;
        float w=u.w,h=u.h,y=u.top+30;
        u.sheetY=u.top;
        u.upper=0;
        g.save();
        g.translate(0,(1-open)*h);
        g.gradient(0,0,w,h,0,0xff111824,0xff080a0e);
        if(section==0){
            u.left(TITLES[0],22,y,28,true,TEXT_PRIMARY,w-90);
            u.icon(X,w-38,y,20,1.8f,TEXT_SECONDARY);
            u.hit(w-62,y-24,48,48,"dismiss","关闭设置");
        }else{
            u.icon(BACK,32,y,20,2,TEXT_PRIMARY);
            u.hit(8,y-24,48,48,"dismiss","返回设置");
            u.left(TITLES[section],62,y,22,true,TEXT_PRIMARY,w-(section==5?158:84));
            if (section == 5) {
                u.right("脱敏诊断", w-22, y, 13, false, TEXT_SECONDARY, 64);
                u.hit(w-92, y-24, 84, 48, "diagnostics", "查看脱敏诊断");
            }
        }
        u.upper=y+38;u.lower=h-foot-12;
        u.sheetMax=Math.max(0,u.upper+HEIGHT[section]-u.lower);
        u.sheetScroll=Spring.clamp(u.sheetScroll,0,u.sheetMax);
        g.clip(0,u.upper,w,Math.max(1,u.lower-u.upper),0);
        float t=u.upper+10-u.sheetScroll;
        if(section==0)directory(u,t);
        else detail(u,t);
        g.restore();u.upper=0;u.lower=h;
    }
    private void directory(Studio u,float y){
        float w=u.w;
        for(int i=1;i<TITLES.length;i++){
            if(i==1||i==4)u.glass(20,y,w-40,i==1?228:152,22,SURFACE_CARD,0x11161a22);
            String key="settingsSection:"+i;
            float mid=y+38;
            if(key.equals(u.pressedKey))u.g.fill(24,y+3,w-48,70,16,0x0effffff);
            u.g.fill(36,mid-18,36,36,12,0x14d8c5a6);
            u.icon(SYMBOLS[i-1],54,mid,19,1.7f,0xffdfcbaa);
            u.left(TITLES[i],86,mid-10,16,true,TEXT_PRIMARY,w-150);
            u.left(summary(u,i),86,mid+13,12,false,TEXT_SECONDARY,w-144);
            u.icon(RIGHT,w-42,mid,14,2,TEXT_TERTIARY);
            u.hit(20,y,w-40,76,key,TITLES[i]);
            y+=76;
            if(i==3)y+=16;
            else if(i!=5)u.hairline(86,y,w-124);
        }
    }
    private void detail(Studio u,float y){
        float b=u.w-40;
        if(section==2){
            u.glass(20,y,b,46,23,0x16ffffff,0x0cffffff);
            float sw=(b-6)/3;
            for(int i=0;i<3;i++){
                float x=23+i*sw;boolean active=i==u.accentMode;
                if(active)u.liquidCapsule(x,y+3,sw,40,20);
                u.center(Theme.ACCENT_LABELS[i],x+sw/2,y+23,13,active,active?u.accent():TEXT_SECONDARY,sw-8);
                u.hit(x,y,sw,46,"accent:"+i,Theme.ACCENT_LABELS[i]);
            }
            y+=64;
        }
        u.glass(20,y,b,section==2||section==3?150:section==4?300:250,20,SURFACE_CARD,0x10141418);
        switch(section){
            case 1:
                u.settingsRow(20,y,b,"网易云音乐",u.neteaseBound?"已绑定":"未绑定","accounts",true,true);
                u.settingsRow(20,y+50,b,"QQ 音乐",u.qqBound?"已绑定":"未绑定","accounts",true,true);
                u.toggleRow(20,y+100,b,"自动同步外部歌单",u.autoSyncPlaylists,"toggleAutoSync",true);
                u.settingsRow(20,y+150,b,"歌手介绍优先级",u.artistBioPriority==ArtistInfo.BIO_QQ_FIRST?"QQ 音乐优先":"网易云优先","cycleBioPriority",true,true);
                u.settingsRow(20,y+200,b,"全局音源顺序",Studio.sourceOrderLabel(u.globalSourceOrder),"cycleSourceOrder",false,true);
                break;
            case 2:
                u.settingsRow(20,y,b,"动效与玻璃",u.motionLabel(),"motion",true,true);
                u.toggleRow(20,y+50,b,"减少动态效果",u.sound.reduceMotion,"audioMotion",true);
                u.toggleRow(20,y+100,b,"触觉反馈",u.hapticsEnabled,"toggleHaptics",false);
                break;
            case 3:
                u.settingsRow(20,y,b,"音质偏好",tier(u),"quality",true,true);
                u.settingsRow(20,y+50,b,"播放与歌词",u.directPlay?"点歌即播":"点歌时询问","playOptions",true,true);
                u.settingsRow(20,y+100,b,"听感与输出",u.sound.bypass?"已旁路":u.sound.autoEqName.isEmpty()?"均衡器":u.sound.autoEqName,"sound",false,true);
                break;
            case 4:
                int active=u.downloadQueue.activeCount(),fail=u.downloadQueue.failedCount();
                u.settingsRow(20,y,b,"下载任务",active>0?active+" 进行中":fail>0?fail+" 失败":u.downloadQueue.items.size()+" 项","downloads",true,true);
                u.settingsRow(20,y+50,b,"默认下载音质",u.defaultQualityLabel,"downloadQuality",true,true);
                u.settingsRow(20,y+100,b,"默认输出格式",u.defaultFormatLabel,"downloadFormat",true,true);
                u.settingsRow(20,y+150,b,"设备与传输","","settingsDevice",true,true);
                u.settingsRow(20,y+200,b,"撤销最近合并",u.lib.mergeHistory.isEmpty()?"无记录":u.lib.mergeHistory.size()+" 条可撤销","undoMerge",true,true);
                u.settingsRow(20,y+250,b,"清理临时缓存",u.cacheSizeText,"clearCache",false,true);
                break;
            case 5:
                u.settingsRow(20,y,b,"导出备份","JSON","backupExport",true,true);
                u.settingsRow(20,y+50,b,"恢复备份","兼容 v1/v2","backupImport",true,true);
                u.settingsRow(20,y+100,b,"清空播放历史",u.lib.history.size()+" 条","clearHistory",true,true);
                u.settingsRow(20,y+150,b,"在 GitHub 查看更新","","updates",true,true);
                u.settingsRow(20,y+200,b,"检查本地安装包","签名与版本","verifyApp",false,true);
                u.center("ShangyinMusic  "+u.versionLabel,u.w/2,y+279,12,false,TEXT_SECONDARY,b);
                u.center(u.backupStatusText,u.w/2,y+300,12,false,TEXT_TERTIARY,b);
                break;
        }
    }
}
