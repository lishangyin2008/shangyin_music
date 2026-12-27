package studio.flow;
import android.animation.*;
import android.graphics.*;
import android.view.*;
import android.view.animation.*;
import android.widget.OverScroller;
import android.os.Build;

/** A horizontal drag belongs to the touched region and never changes the selected tab. */
final class FlowView extends View {
    final Studio ui;
    final Main activity;
    final AndroidBrush brush;
    final OverScroller scroller;
    float scale=1,x0,y0,start,head,foot;
    int gesture;
    String key;
    ValueAnimator animation;
    boolean seeking;
    private final Rect visibleFrame=new Rect();
    FlowView(Main context,Studio state){
        super(context);activity=context;ui=state;
        brush=new AndroidBrush(context,ui.lib);
        scroller=new OverScroller(context);
        setClickable(true);
        setOnApplyWindowInsetsListener((v,ins)->{invalidate();return ins;});
    }
    private void safeArea(){
        // A View added after the playback service binds can miss the first insets
        // dispatch. Use unconsumed root insets, independent of the parent view.
        WindowInsets root=getRootWindowInsets();
        if(root!=null&&Build.VERSION.SDK_INT>=30){
            Insets bars=root.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            head=bars.top;foot=bars.bottom;
        }else{
            float density=getResources().getDisplayMetrics().density;
            int limit=(int)(density*96);
            int top=root==null?0:Math.max(root.getStableInsetTop(),root.getSystemWindowInsetTop());
            int bottom=root==null?0:root.getStableInsetBottom();
            if(root!=null&&root.getSystemWindowInsetBottom()<=limit)bottom=Math.max(bottom,root.getSystemWindowInsetBottom());
            if(top==0||bottom==0){
                getWindowVisibleDisplayFrame(visibleFrame);
                if(visibleFrame.top<=limit)top=Math.max(top,visibleFrame.top);
                int obscured=getHeight()-visibleFrame.bottom;
                if(obscured<=limit)bottom=Math.max(bottom,obscured);
            }
            head=top>0?top:24*density;
            foot=bottom>0?bottom:(Build.VERSION.SDK_INT==28?48:16)*density;
        }
    }
    @Override protected void onDraw(Canvas cv){
        super.onDraw(cv);if(activity.media==null)return;
        safeArea();
        float density=getResources().getDisplayMetrics().density;
        scale=Math.max(getWidth()/490f,Math.min(density,getWidth()/350f));
        if((getHeight()-head-foot)/scale<600)scale=Math.max(getWidth()/610f,(getHeight()-head-foot)/600);
        cv.save();cv.scale(scale,scale);brush.cv=cv;
        ui.playing=activity.media.isPlaying();ui.length=activity.media.duration();
        if(!seeking)ui.position=activity.media.pos();
        ui.draw(brush,getWidth()/scale,getHeight()/scale,head/scale,foot/scale);
        cv.restore();brush.cv=null;
    }
    void settle(int delta){
        if(ui.lib.deck.size()<2){ui.drag=0;invalidate();return;}
        if(animation!=null)animation.cancel();
        animation=ValueAnimator.ofFloat(ui.drag,delta);
        animation.setDuration((long)(140+100*Math.abs(ui.drag-delta)));
        animation.setInterpolator(new DecelerateInterpolator(1.6f));
        animation.addUpdateListener(v->{ui.drag=(Float)v.getAnimatedValue();invalidate();});
        animation.addListener(new AnimatorListenerAdapter(){
            boolean canceled;
            @Override public void onAnimationCancel(Animator a){canceled=true;}
            @Override public void onAnimationEnd(Animator a){
                if(canceled)return;
                int n=ui.lib.deck.size();
                ui.index=(ui.index+n+delta)%n;ui.drag=0;invalidate();
            }
        });animation.start();
    }
    float clamp(float f,float max){return Math.max(0,Math.min(f,max));}
    @Override public boolean performClick(){super.performClick();return true;}
    @Override public void computeScroll(){
        if(scroller.computeScrollOffset()){
            if(ui.sheet.isEmpty())ui.scroll=clamp(scroller.getCurrY(),ui.maxScroll);
            else ui.sheetScroll=clamp(scroller.getCurrY(),ui.sheetMax);
            postInvalidateOnAnimation();
        }
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        float x=event.getX()/scale,y=event.getY()/scale,dx=x-x0,dy=y-y0;
        boolean overlay=!ui.sheet.isEmpty();
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                if(animation!=null&&animation.isRunning())animation.end();
                x0=x;y0=y;start=overlay?ui.sheetScroll:ui.scroll;key=ui.at(x,y);gesture=0;
                if(key.equals("seek")){gesture=3;seeking=true;ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));invalidate();}
                return true;
            case MotionEvent.ACTION_MOVE:
                if(gesture==0&&(Math.abs(dx)>7||Math.abs(dy)>7)){
                    if(Math.abs(dx)>Math.abs(dy)){
                        if(!overlay&&!ui.player&&ui.tab==0&&y0>=ui.deckY-ui.scroll&&y0<ui.deckY+ui.coverH-ui.scroll&&y0<ui.mini&&y0>ui.top+58&&ui.lib.deck.size()>1)gesture=1;
                        else if(!overlay&&(ui.player||y0>=ui.mini&&y0<ui.nav))gesture=4;
                        else gesture=6;
                    }else if(!overlay&&ui.player||overlay&&y0<ui.sheetY+80)gesture=5;
                    else if(overlay||y0<ui.mini)gesture=2;
                    else gesture=6;
                }
                if(gesture==1)ui.drag=Math.max(-1,Math.min(1,-dx/(ui.coverW*.88f)));
                if(gesture==2){
                    if(overlay)ui.sheetScroll=clamp(start-dy,ui.sheetMax);
                    else ui.scroll=clamp(start-dy,ui.maxScroll);
                }
                if(seeking)ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));
                invalidate();return true;
            case MotionEvent.ACTION_UP:
                if(gesture==0&&key!=null&&key.equals(ui.at(x,y))){performClick();activity.act(key);}
                if(gesture==1)settle(Math.abs(dx)>ui.coverW*.14f?(dx<0?1:-1):0);
                if(gesture==2){
                    float time=Math.max(1,event.getEventTime()-event.getDownTime());
                    int speed=(int)Math.max(-2600,Math.min(2600,-dy*700/time));
                    if(Math.abs(speed)>100)scroller.fling(0,(int)(overlay?ui.sheetScroll:ui.scroll),0,speed,0,0,0,(int)(overlay?ui.sheetMax:ui.maxScroll));
                }
                if(seeking&&activity.media!=null)activity.media.seek(ui.position);
                if(gesture==4&&Math.abs(dx)>55)activity.act(dx<0?"next":"prev");
                if(gesture==5&&dy>60)activity.onBackPressed();
                seeking=false;invalidate();return true;
            case MotionEvent.ACTION_CANCEL:
                seeking=false;settle(0);return true;
            default:return true;
        }
    }
}
