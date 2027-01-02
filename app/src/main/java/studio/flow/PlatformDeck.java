package studio.flow;

/** Horizontal playlist selector. Offset is in pages, independent of display density. */
final class PlatformDeck {
    static final String[] NAMES={"全部歌单","本机","网易云音乐","QQ 音乐"};
    private static final int[] TINT={0xff394966,0xff405568,0xff763743,0xff225849};
    private final float[] positions=new float[NAMES.length];
    final Spring offset=Spring.fromResponse(0,.32f,.87f,.001f);

    private static float pitch(float width){return width-96;}
    static int wrap(int n){return Math.floorMod(n,NAMES.length);}

    void drag(float distance,float width){
        offset.snap(Spring.clamp(distance/pitch(width),-1,1));
    }
    int destination(int current,float distance,float velocity,float width){
        float projected=distance+Spring.clamp(velocity*.09f,-width*.28f,width*.28f);
        return Math.abs(projected)<pitch(width)*.26f ? current : wrap(current+(projected<0?1:-1));
    }
    void select(Studio u,int next){
        int old=u.playlistPlatform;
        if(next<0||next>=NAMES.length)return;
        if(next!=old){
            positions[old]=u.scroll;
            u.scroll=positions[next];
            u.playlistPlatform=next;
            if(next==wrap(old+1))offset.snap(offset.value+1);
            else if(next==wrap(old-1))offset.snap(offset.value-1);
            else offset.snap(0);
        }
        release(u.sound.reduceMotion);
    }
    void release(boolean reduced){
        if(reduced)offset.snap(0);
        else offset.setTarget(0);
    }
    private String summary(Studio u,int index){
        if(index==2&&!u.neteaseBound || index==3&&!u.qqBound)return "未绑定";
        int n=0;
        for(int i=0;i<Studio.GROUP_KEYS.length;i++)
            if(index==0||Studio.groupPlatform(i)==index)n+=u.groupCount(i);
        return n+" 个歌单";
    }
    void draw(Studio u,float y,float height){
        float step=pitch(u.w),width=step-10;
        Brush g=u.g;
        g.save();
        g.clip(0,y,u.w,height,0);
        for(int i=-2;i<=2;i++){
            float page=i+offset.value;
            float x=(u.w-width)/2+step*page;
            if(x>=u.w||x+width<=0)continue;
            int index=wrap(u.playlistPlatform+i);
            float inset=Math.min(1,Math.abs(page))*5;
            float top=y+inset,h=height-inset*2;
            String key="plPlatform:"+index;
            g.gradientDiag(x,top,width,h,18,TINT[index],0xff141c29);
            g.edge(x+.5f,top+.5f,width-1,h-1,18,1,0x32ffffff);
            InteractionKit.highlight(u,key,x,top,width,h);
            float mid=y+height/2;
            if(Math.abs(page)>.55f){
                u.icon(page<0?"M 15 4 L 7 12 L 15 20":Icons.RIGHT,page<0?x+width-20:x+20,mid,16,2,Theme.TEXT_PRIMARY);
            }else{
                boolean compact=height<72;
                u.left(NAMES[index],x+16,mid-(compact?0:11),compact?15:18,true,Theme.TEXT_PRIMARY,width-94);
                if(!compact)u.left(summary(u,index),x+16,mid+14,12,false,0xccffffff,width-94);
                String action=u.allCollapsed()?"展开":"收起";
                u.right(action,x+width-14,mid,13,true,Theme.TEXT_PRIMARY,50);
            }
        }
        g.restore();
        int current=u.playlistPlatform;
        for(int i=-1;i<=1;i++){
            int p=wrap(current+i);
            u.hit(i<0?0:i==0?48:u.w-48,y,i==0?u.w-96:48,height,"plPlatform:"+p,NAMES[p]);
        }
        u.hit(u.w-115,y,62,height,"foldGroups",u.allCollapsed()?"展开当前分组":"收起当前分组");
    }
}
