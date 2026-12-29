package studio.flow;

import static studio.flow.Icons.*;
import static studio.flow.Theme.*;

/** Local profile data stays separate from platform sign-in state. */
final class ProfilePage {
    private static final int CONTENT_HEIGHT=536;
    static final int HEIGHT=CONTENT_HEIGHT+96;
    String nickname="";
    static String cleanName(String raw){
        String s=raw==null?"":raw.replaceAll("[\\p{Cc}\\p{Zl}\\p{Zp}]"," ").trim();
        if(s.codePointCount(0,s.length())>20)s=s.substring(0,s.offsetByCodePoints(0,20)).trim();
        return s;
    }
    private String name(){return nickname.isEmpty()?"我的音乐":nickname;}
    private void portrait(Studio u,float x,float y,float side){
        Brush g=u.g;
        if(!g.profileArt(false,x,y,side,side,side/2)){
            g.gradientDiag(x,y,side,side,side/2,0xff495673,0xff1e2334);
            if(nickname.isEmpty())u.icon(MUSIC,x+side/2,y+side/2,side*.51f,1.8f,0xfff1dac0);
            else u.center(nickname.substring(0,nickname.offsetByCodePoints(0,1)),x+side/2,y+side/2,side*.43f,true,TEXT_PRIMARY,side*.84f);
        }
        g.edge(x+.5f,y+.5f,side-1,side-1,side/2,1,0x66ffffff);
    }
    private void sky(Studio u,float x,float y,float w,float h,float radius){
        Brush g=u.g;
        g.save();g.clip(x,y,w,h,radius);
        g.gradientDiag(x,y,w,h,0,0xff26344b,0xff0c1220);
        if(g.profileArt(true,x,y,w,h,0))g.fill(x,y,w,h,0,0x73040712);
        else{
            float cx=x+w*.78f,cy=y+h*.38f;
            g.glow(cx,cy,w*.5f,0x46c99778);
            if(radius>0){
                g.fill(cx-16,cy-16,32,32,16,0xfff2d5ae);
                g.fill(cx-22,cy-21,32,32,16,0xff364055);
            }
            for(int i=0;i<3;i++){
                float r=w*(.67f+i*.18f);
                g.edge(cx-r,cy-r*1.35f,r*2,r*1.65f,r*.82f,1,0x24fbe2bc);
            }
        }
        g.gradient(x,y,w,h,0,0x22070a0f,0xee080b11);
        g.restore();
    }
    void header(Studio u,float y){
        sky(u,0,0,u.w,u.top+150,0);
        portrait(u,20,y-21,42);
        u.left(name(),74,y-9,17,true,TEXT_PRIMARY,u.w-238);
        u.left("个人主页  ›",74,y+12,11,false,TEXT_SECONDARY,u.w-238);
        u.hit(14,y-25,u.w-174,50,"profile","个人主页、编辑资料与管理平台账号");
    }
    void draw(Studio u,float y,float foot){
        float b=u.w-40;
        u.upper=y;u.lower=u.h-foot-10;
        u.sheetMax=Math.max(0,y+CONTENT_HEIGHT-u.lower);
        u.g.save();u.g.clip(0,y,u.w,Math.max(1,u.lower-y),0);
        y-=Math.min(u.sheetScroll,u.sheetMax);
        sky(u,20,y,b,188,22);
        portrait(u,38,y+24,66);
        u.hit(32,y+18,78,78,"profileAvatar","更换头像");
        u.left(name(),118,y+45,20,true,TEXT_PRIMARY,b-112);
        u.left("本机资料 · 编辑昵称",118,y+72,12,false,TEXT_SECONDARY,b-108);
        u.hit(112,y+20,b-92,76,"profileName","编辑昵称");
        float third=b/3;
        stat(u,20+third*.5f,y+131,u.albums.size()+" 张","收藏专辑",third);
        stat(u,20+third*1.5f,y+131,u.lib.playlists.size()+" 个","自建歌单",third);
        stat(u,20+third*2.5f,y+131,u.collection.today(u),"今日聆听",third);
        y+=202;
        u.glass(20,y,b,150,20,SURFACE_CARD,0x10141418);
        u.settingsRow(20,y,b,"昵称",nickname.isEmpty()?"未设置":nickname,"profileName",true,true);
        u.settingsRow(20,y+50,b,"头像","选择图片","profileAvatar",true,true);
        u.settingsRow(20,y+100,b,"主页背景","选择图片","profileCover",false,true);
        u.center("头像、昵称和背景仅保存在本机",u.w/2,y+171,11,false,TEXT_SECONDARY,b);
        y+=205;
        u.left("连接平台",24,y,15,true,TEXT_PRIMARY,b/2);
        if(u.globalSourceOrder==3)u.right("仅本地模式",u.w-24,y,12,false,TEXT_SECONDARY,b/2);
        y+=22;
        u.glass(20,y,b,100,20,SURFACE_CARD,0x10141418);
        platform(u,y,"网易云音乐","profileNetease",u.neteaseBound,true);
        platform(u,y+50,"QQ 音乐","profileQq",u.qqBound,false);
        u.g.restore();u.upper=0;u.lower=u.h;
    }
    private void platform(Studio u,float y,String name,String key,boolean bound,boolean divider){
        String status=bound?"已绑定":"未绑定";
        float w=u.w,mid=y+25;
        u.g.save();
        float scale=u.pressFactor(key);
        u.g.scale(scale,scale,w/2,mid);
        u.left(name,36,mid,14.5f,false,TEXT_PRIMARY,w-172);
        u.g.fill(w-106,mid-3,6,6,3,bound?SUCCESS:TEXT_TERTIARY);
        u.right(status,w-52,mid,12.5f,false,bound?TEXT_PRIMARY:TEXT_SECONDARY,46);
        u.icon(RIGHT,w-39,mid,13,1.9f,TEXT_TERTIARY);
        u.g.restore();
        if(divider)u.hairline(36,y+49.4f,w-72);
        u.hit(20,y,w-40,50,key,name+"，"+status+"，管理账号");
    }
    private void stat(Studio u,float x,float y,String value,String label,float width){
        u.center(value,x,y,15,true,TEXT_PRIMARY,width-4);
        u.center(label,x,y+23,11,false,TEXT_SECONDARY,width-4);
    }
}
