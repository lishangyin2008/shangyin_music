package studio.flow;

import static studio.flow.Icons.*;

/** Shared dimensions for drawing, hit testing and drag interpolation. */
final class Navigation {
    static final float INSET=22;
    static final int COUNT=3;
    static float barTop(float h,float foot){return h-foot-70;}
    static float miniTop(float nav){return nav-71;}
    static float span(float w){return Math.max(1,w-2*INSET)/COUNT;}
    static float tabAt(float x,float width){
        return Spring.clamp((x-INSET)/span(width)-.5f,0,COUNT-1);
    }
    // Existing search, library and device route ids are used by import and playlist flows.
    static final int HOME_PAGE=0, SEARCH=1, MINE=2, DEVICES=3, SHELF=4;
    private final float[] positions=new float[5];
    private final float[] libraryPositions=new float[5];
    void filter(Studio u,int next,boolean reset){
        go(u,MINE);
        libraryPositions[u.filter]=Math.max(0,u.scroll);
        u.filter=next;
        u.scroll=reset?0:libraryPositions[next];
        u.overscrollY=0;
    }
    // Keep the final row and active targets above both the floating dock and the IME.
    static float listEnd(float mini,float height,float ime){
        return Math.min(mini,height-ime)-8;
    }
    // Animate only the incoming page. Its touch regions move with it and the
    // glass samples this same draw, with no second surface or saved screenshot.
    final Spring arrival=Spring.fromResponse(0,.29f,.88f,.035f);
    private int shown=HOME_PAGE;
    void arrive(Studio u){
        if(shown==u.tab)return;
        int direction=Integer.signum(slot(u.tab)-slot(shown));
        shown=u.tab;
        float drift=Spring.clamp(arrival.value+direction*15,-18,18);
        arrival.snap(u.sound.reduceMotion||u.player?0:drift);
        arrival.setTarget(0);
    }
    boolean step(Studio u,float dt){
        if(u.sound.reduceMotion)arrival.snap(0);
        return arrival.step(dt,u.homeFx);
    }

    private int previous=HOME_PAGE;
    private int deviceOrigin=-1;
    private String deviceParent;
    void openToolsDevice(Studio u){
        deviceParent="tools";
        deviceOrigin=u.tab;
        go(u,DEVICES);
    }
    void openSettingsDevice(Studio u){
        deviceParent="settings";
        deviceOrigin=u.tab;
        go(u,DEVICES);
    }
    int slot(int page){
        if(page==SEARCH)page=previous;
        return page==HOME_PAGE?0:page==SHELF?1:2;
    }
    void go(Studio u,int page){
        if(page==u.tab)return;
        if(page==SHELF&&u.shelf.category==2)u.shelf.mix.invalidate();
        if(u.tab==DEVICES)deviceOrigin=-1;
        positions[u.tab]=Math.max(0,u.scroll);
        if(page==SEARCH)previous=u.tab;
        u.tab=page;
        u.scroll=page==SEARCH?0:positions[page];
        u.overscrollY=0;
    }
    void back(Studio u){
        if(u.tab==DEVICES&&deviceOrigin>=0){
            go(u,deviceOrigin);
            u.sheet=u.renderSheet=deviceParent;
            u.sheetScroll=0;
            return;
        }
        go(u,u.tab==SEARCH?previous:u.tab==DEVICES?MINE:HOME_PAGE);
    }
    static void header(Studio u,String name,boolean main){
        float y=u.top+30;
        if(main){
            u.wave(20,y,u.accent());
            u.left(Studio.BRAND,48,y,20.5f,true,Theme.TEXT_PRIMARY,u.w-174);
        }else if(u.tab==MINE)u.profile.header(u,y);
        else u.left(name,22,y,28,true,Theme.TEXT_PRIMARY,u.w-174);
        if(u.tab==SEARCH||u.tab==DEVICES){
            action(u,u.w-38,y,X,"back","返回");
            return;
        }
        action(u,u.w-86,y,FIND,"search","搜索音乐");
        if(u.tab==SHELF)action(u,u.w-38,y,MORE,"shelfTools","唱片架选项");
        else {
            action(u,u.w-38,y,USER,"settings","设置与账号");
            if(u.accountActive)u.g.fill(u.w-28,y-12,6,6,3,Theme.SUCCESS);
        }
        if(u.tab==MINE)action(u,u.w-134,y,PLUS,"import","添加与导入");
    }
    private static void action(Studio u,float x,float y,String path,String key,String label){
        float s=u.pressFactor(key);
        u.g.save();u.g.scale(s,s,x,y);
        u.icon(path,x,y,22,1.85f,Theme.TEXT_PRIMARY);
        u.g.restore();
        u.hit(x-24,y-24,48,48,key,label);
    }
}
