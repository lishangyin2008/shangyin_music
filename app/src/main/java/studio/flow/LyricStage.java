package studio.flow;

import java.util.ArrayList;
import static studio.flow.Spring.*;

/** Measured lines, inertial browsing and track-following are independent of the audio clock. */
final class LyricStage {
    private final Spring scroll=Spring.fromResponse(0,.52f,.91f,.08f);
    private final Spring focus=Spring.fromResponse(0,.39f,1,.002f);
    private Lyrics.Sheet sheet;
    private float width,font,pitch,max,hold,velocity;
    float top,bottom;
    private boolean dragging,reset=true;
    private static final class Run {
        String text;
        int start;
        float width;
        Run(String s,int offset,float w){text=s;start=offset;width=w;}
    }
    private static final class Row {
        ArrayList<Run> primary,translation;
        float start,center,height;
    }
    private Row[] rows={};
    boolean has(float y){return rows.length>0&&y>=top&&y<bottom;}
    float offset(){return scroll.value;}
    boolean browsing(){return dragging||hold>0;}
    void follow(){hold=velocity=0;dragging=false;}
    void jump(){follow();reset=true;}
    void move(float start,float dy){dragging=true;hold=3.6f;velocity=0;scroll.snap(clamp(start-dy,0,max));}
    void release(float vy){dragging=false;velocity=clamp(-vy,-2300,2300);}
    boolean step(float dt,boolean reduced){
        if(!dragging&&hold>0){
            hold=Math.max(0,hold-dt);
            if(!reduced&&Math.abs(velocity)>1){
                scroll.snap(clamp(scroll.value+dt*velocity,0,max));velocity*=Math.exp(-6*dt);
            }
        }
        if(reduced){scroll.snap(scroll.target);focus.snap(focus.target);}
        return scroll.step(dt)|focus.step(dt)|(hold>0&&!dragging);
    }
    private ArrayList<Run> wrap(Brush g,String text,float size,boolean bold){
        ArrayList<Run> list=new ArrayList<>();
        for(int off=0;off<text.length();){
            int end=off,space=-1;
            while(end<text.length()){
                int next=end+Character.charCount(text.codePointAt(end));
                if(g.measure(text.substring(off,next),size,bold)>width-4&&end>off)break;
                end=next;if(Character.isWhitespace(text.charAt(end-1)))space=end;
            }
            if(end<text.length()&&space>off+(end-off)/2&&Character.isLetter(text.charAt(end))&&text.charAt(end)<128)end=space;
            String s=text.substring(off,end);
            list.add(new Run(s,off,g.measure(s,size,bold)));
            off=end;
        }
        return list;
    }
    private void layout(Studio u,float w){
        sheet=u.lyricsSheet;width=w;reset=true;follow();
        font=clamp(w*.085f,23,u.w>u.h?26:32);pitch=font*1.32f;
        rows=new Row[sheet.lines.size()];float pos=0;
        for(int i=0;i<rows.length;i++){
            Lyrics.Line line=sheet.lines.get(i);
            Row r=rows[i]=new Row();r.start=pos;
            r.primary=wrap(u.g,line.text,font,true);r.translation=wrap(u.g,line.trans,16,false);
            r.height=Math.max(pitch,r.primary.size()*pitch)+r.translation.size()*23+24;
            r.center=pos+r.height/2;pos+=r.height;
        }
        max=rows.length==0?0:rows[rows.length-1].center-rows[0].center;
    }
    void draw(Studio u,float x,float y,float w,float height){
        Brush g=u.g;top=y;bottom=y+height;
        if(sheet!=u.lyricsSheet||width!=w)layout(u,w);
        if(rows.length==0){
            u.center("暂无歌词",(x+w/2),y+height*.43f,23,true,0xeaffffff,w);
            u.glass((x+w/2)-65,y+height*.43f+28,130,42,21,0x36ffffff,0x14ffffff);
            u.center("导入本地歌词",(x+w/2),y+height*.43f+49,14,true,0xffffffff,124);
            u.hit((x+w/2)-72,y+height*.43f+24,144,52,"importLyrics","导入歌词");return;
        }
        int active=sheet.synced?sheet.indexAt(u.position):-1;
        int idx=Math.max(0,active);
        float target=rows[idx].center-rows[0].center;
        if(sheet.synced&&!browsing())scroll.setTarget(target);
        focus.setTarget(active);
        if(reset||(u.scrubbing&&sheet.synced)||u.sound.reduceMotion||Math.abs(scroll.target-scroll.value)>height*1.5f){
            scroll.snap(scroll.target);focus.snap(active);reset=false;
        }
        float base=y+height*(sheet.synced?.395f:.15f)-scroll.value-rows[0].center;
        int lo=0,hi=rows.length;
        while(lo<hi){int mid=(lo+hi)>>>1;if(rows[mid].start+rows[mid].height+base<y-36)lo=mid+1;else hi=mid;}
        g.save();g.clip(0,y,u.w,height,0);
        for(int i=lo;i<rows.length&&base+rows[i].start<bottom+36;i++){
            Row row=rows[i];Lyrics.Line line=sheet.lines.get(i);
            float dist=i-focus.value;
            float wave=clamp(scroll.target-scroll.value,-64,64)*clamp(dist*.09f,-.14f,.26f);
            float cy=base+row.center+wave;
            float near=sheet.synced?Math.max(0,1-Math.abs(dist)):1;
            float edge=clamp(Math.min(cy-y,bottom-cy)/52,.05f,1);
            float alpha=edge*(sheet.synced?(browsing()?.60f:.32f)+near*(browsing()?.4f:.68f):.87f);
            float scale=sheet.synced?.916f+.084f*near:.89f;
            float ty=cy-row.height/2+12;
            boolean word=i==active&&line.marks!=null;
            float cursor=word?line.cursor(u.position,i+1<rows.length?sheet.lines.get(i+1).timeMs:u.length):0;
            g.save();g.scale(scale,scale,x,cy);
            for(Run run:row.primary){
                int color=withAlpha(0xffffffff,word?alpha*.52f:alpha);
                u.left(run.text,x,ty+pitch/2,font,true,color,w+1);
                if(word&&cursor>run.start){
                    float progress=clamp((cursor-run.start)/Math.max(1,run.text.length()),0,1);
                    g.save();g.clip(x-1,ty,run.width*progress+2,pitch,0);
                    u.left(run.text,x,ty+pitch/2,font,true,withAlpha(0xffffffff,edge),w+1);g.restore();
                }
                ty+=pitch;
            }
            for(Run t:row.translation){
                u.left(t.text,x,ty+13,16,false,withAlpha(0xffffffff,alpha*.77f),w+1);ty+=23;
            }
            g.restore();
            if(sheet.synced){
                float a=Math.max(y,cy-row.height/2),b=Math.min(bottom,cy+row.height/2);
                if(b>a)u.hit(x-10,a,w+20,b-a,"lyric:"+line.timeMs,"跳到 "+Library.clock(line.timeMs));
            }
        }
        g.restore();
        if(browsing()&&sheet.synced){
            int i=lo;
            while(i+1<rows.length&&rows[i].center-rows[0].center<scroll.value-20)i++;
            String txt=Library.clock(sheet.lines.get(Math.min(i,rows.length-1)).timeMs)+"   回到当前";
            u.glass(x+w-140,bottom-46,140,40,20,0xec354457,0xf0121722,true);
            u.center(txt,x+w-70,bottom-26,13,true,0xffffffff,134);
            u.hit(x+w-144,bottom-50,150,49,"follow","回到当前");
        }
    }
}
