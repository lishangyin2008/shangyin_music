package studio.flow;
import android.graphics.*;
import android.view.*;
import android.widget.OverScroller;
import android.os.Build;
import android.os.SystemClock;

/**
 * 原生手势与 120Hz 物理弹簧驱动视图：
 * - 所有水平拖动均归属于触发区域，永不误切底部导航栏；
 * - 首页主卡支持按压弹性回缩、长按浮起拖拽切卡、以及高速甩动动量切卡；
 * - 全屏播放器、底部弹层、底栏液态胶囊、封面呼吸与背景色温均由二阶阻尼弹簧平滑过渡；
 * - 全部弹簧静止后自动停表，零额外耗电。
 */
final class FlowView extends View {
    final Studio ui;
    final Main activity;
    final AndroidBrush brush;
    final OverScroller scroller;
    final float touchSlop;
    final int longPressMs;

    float scale=1,x0,y0,start,head,foot;
    int gesture;
    String key;
    boolean seeking,longPressed,animLoopActive;
    long lastFrameNs;
    int lastPalette=-1;
    VelocityTracker velocity;

    private final Rect visibleFrame=new Rect();
    private final Spring dragSpring=new Spring(0f,Spring.STIFF_CARD,Spring.DAMP_CARD,0.002f);
    private final Spring cardScaleSpring=new Spring(1f,Spring.STIFF_PRESS,Spring.DAMP_PRESS,0.001f);
    private final Spring cardLiftSpring=new Spring(0f,Spring.STIFF_CARD,Spring.DAMP_CARD,0.05f);
    private final Spring cardTiltSpring=new Spring(0f,Spring.STIFF_CARD,Spring.DAMP_CARD,0.02f);
    private final Spring playerSpring=new Spring(0f,Spring.STIFF_SHEET,Spring.DAMP_SHEET,0.002f);
    private final Spring sheetSpring=new Spring(0f,Spring.STIFF_SHEET,Spring.DAMP_SHEET,0.002f);
    private final Spring tabSpring=new Spring(0f,Spring.STIFF_SNAPPY,Spring.DAMP_SNAPPY,0.002f);
    private final Spring filterSpring=new Spring(0f,Spring.STIFF_SNAPPY,Spring.DAMP_SNAPPY,0.002f);
    private final Spring coverSpring=new Spring(0.93f,Spring.STIFF_SMOOTH,Spring.DAMP_SMOOTH,0.001f);
    private final Spring bgSpring=new Spring(1f,Spring.STIFF_SMOOTH,Spring.DAMP_SMOOTH,0.002f);
    private final Spring toastSpring=new Spring(0f,Spring.STIFF_SNAPPY,Spring.DAMP_SNAPPY,0.004f);
    private final Spring pressSpring=new Spring(1f,Spring.STIFF_PRESS,Spring.DAMP_PRESS,0.002f);
    private final Spring overscrollSpring=new Spring(0f,Spring.STIFF_CARD,Spring.DAMP_CARD,0.08f);

    private int settlePendingDelta;
    private boolean settlingCard;

    private final Runnable longPressTask=new Runnable(){
        @Override public void run(){
            if(gesture==0&&"deck".equals(key)&&!ui.player&&ui.sheet.isEmpty()&&ui.tab==0){
                longPressed=true;
                ui.cardLifted=true;
                cardScaleSpring.configure(Spring.STIFF_CARD,Spring.DAMP_CARD);
                cardScaleSpring.setTarget(1.038f);
                cardLiftSpring.setTarget(-6f);
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                ensureAnimating();
            }
        }
    };

    private final Runnable frameTask=new Runnable(){
        @Override public void run(){
            animLoopActive=false;
            long now=SystemClock.uptimeMillis();
            float dt=lastFrameNs==0?1f/60f:Math.max(0.001f,Math.min(0.033f,(now-lastFrameNs)/1000f));
            lastFrameNs=now;
            boolean active=stepSprings(dt);
            pushToStudio();
            invalidate();
            if(active)ensureAnimating();
            else lastFrameNs=0;
        }
    };

    FlowView(Main context,Studio state){
        super(context);activity=context;ui=state;
        brush=new AndroidBrush(context,ui.lib);
        scroller=new OverScroller(context);
        ViewConfiguration vc=ViewConfiguration.get(context);
        touchSlop=Math.max(6f,vc.getScaledTouchSlop());
        longPressMs=Math.min(ViewConfiguration.getLongPressTimeout(),280);
        setClickable(true);
        setHapticFeedbackEnabled(true);
        setOnApplyWindowInsetsListener((v,ins)->{invalidate();return ins;});
        syncPalette(true);
        pushToStudio();
    }

    private void syncPalette(boolean instant){
        if(ui.lib.deck.isEmpty())return;
        int idx=Math.max(0,Math.min(ui.index,ui.lib.deck.size()-1));
        int p=Studio.artIndex(ui.lib.songs.get(ui.lib.deck.get(idx)));
        if(ui.player)p=Studio.artIndex(ui.lib.now());
        if(p==lastPalette&&!instant)return;
        if(lastPalette<0||instant){
            ui.bgFrom=ui.bgTo=Studio.SKY[p];
            ui.glowFrom=ui.glowTo=Studio.GLOW[p];
            bgSpring.snap(1f);
        }else{
            ui.bgFrom=ui.blendedSky(lastPalette);
            ui.glowFrom=ui.blendedGlow(lastPalette);
            ui.bgTo=Studio.SKY[p];
            ui.glowTo=Studio.GLOW[p];
            bgSpring.snap(0f);
            bgSpring.setTarget(1f);
        }
        lastPalette=p;
    }

    void syncTargets(){
        playerSpring.setTarget(ui.player?1f:0f);
        if(!ui.sheet.isEmpty()){
            ui.renderSheet=ui.sheet;
            sheetSpring.setTarget(1f);
        }else{
            sheetSpring.setTarget(0f);
        }
        tabSpring.setTarget(ui.tab);
        filterSpring.setTarget(ui.filter);
        coverSpring.setTarget(activity.media!=null&&activity.media.isPlaying()?1f:0.91f);
        toastSpring.setTarget(ui.status.isEmpty()?0f:1f);
        syncPalette(false);
        ensureAnimating();
        invalidate();
    }

    private void ensureAnimating(){
        if(!animLoopActive){
            animLoopActive=true;
            postOnAnimation(frameTask);
        }
    }

    private boolean stepSprings(float dt){
        boolean active=false;
        if(gesture!=1){
            active|=dragSpring.step(dt);
            if(settlingCard&&dragSpring.settled()){
                settlingCard=false;
                int delta=settlePendingDelta;
                settlePendingDelta=0;
                int n=ui.lib.deck.size();
                if(n>0&&delta!=0)ui.index=(ui.index+n+delta)%n;
                dragSpring.snap(0f);
                syncPalette(false);
            }
        }
        active|=cardScaleSpring.step(dt);
        active|=cardLiftSpring.step(dt);
        active|=cardTiltSpring.step(dt);
        if(gesture!=5){
            active|=playerSpring.step(dt);
            active|=sheetSpring.step(dt);
        }
        if(ui.sheet.isEmpty()&&sheetSpring.settled()&&sheetSpring.value<0.01f){
            ui.renderSheet="";
        }
        active|=tabSpring.step(dt);
        active|=filterSpring.step(dt);
        active|=coverSpring.step(dt);
        active|=bgSpring.step(dt);
        active|=toastSpring.step(dt);
        active|=pressSpring.step(dt);
        if(gesture!=2){
            active|=overscrollSpring.step(dt);
        }
        if(ui.player&&activity.media!=null&&activity.media.isPlaying()){
            ui.ambientPhase+=dt*0.35f;
            if(ui.ambientPhase>Math.PI*20)ui.ambientPhase=0f;
            active=true;
        }
        return active;
    }

    private void pushToStudio(){
        ui.drag=dragSpring.value;
        ui.cardScale=cardScaleSpring.value;
        ui.cardLiftY=cardLiftSpring.value;
        ui.cardTilt=cardTiltSpring.value;
        ui.playerOpen=playerSpring.value;
        ui.sheetOpen=sheetSpring.value;
        ui.tabPill=tabSpring.value;
        ui.tabStretch=tabSpring.velocity*0.9f;
        ui.filterPill=filterSpring.value;
        ui.coverBreath=coverSpring.value;
        ui.bgMix=bgSpring.value;
        ui.toastAlpha=toastSpring.value;
        ui.pressScale=pressSpring.value;
        ui.overscrollY=overscrollSpring.value;
    }

    void jumpCard(int targetIndex){
        int n=ui.lib.deck.size();
        if(n==0||targetIndex==ui.index)return;
        int dir=targetIndex>ui.index?1:-1;
        if(Math.abs(targetIndex-ui.index)==1){
            settle(dir,0f);
        }else{
            ui.index=targetIndex;
            dragSpring.snap(dir>0?-0.18f:0.18f);
            dragSpring.setTarget(0f);
            syncPalette(false);
            ensureAnimating();
        }
    }

    void settle(int delta,float velocityX){
        if(ui.lib.deck.size()<2){
            dragSpring.setTarget(0f);
            settlingCard=false;
            ensureAnimating();
            return;
        }
        settlingCard=true;
        settlePendingDelta=delta;
        dragSpring.configure(Spring.STIFF_CARD,Spring.DAMP_CARD);
        dragSpring.setTarget(delta);
        if(Math.abs(velocityX)>10f){
            float dragVel=-velocityX/Math.max(180f,ui.coverW*0.88f);
            dragSpring.impulse(Spring.clamp(dragVel,-6f,6f));
        }
        ensureAnimating();
    }

    private void releaseCardVisual(){
        longPressed=false;
        ui.cardLifted=false;
        cardScaleSpring.configure(Spring.STIFF_CARD,Spring.DAMP_CARD);
        cardScaleSpring.setTarget(1f);
        cardLiftSpring.setTarget(0f);
        cardTiltSpring.setTarget(0f);
        ensureAnimating();
    }

    private void safeArea(){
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
        syncPalette(false);
        ui.draw(brush,getWidth()/scale,getHeight()/scale,head/scale,foot/scale);
        cv.restore();brush.cv=null;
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

    @Override protected void onDetachedFromWindow(){
        removeCallbacks(longPressTask);
        removeCallbacks(frameTask);
        animLoopActive=false;
        if(velocity!=null){velocity.recycle();velocity=null;}
        super.onDetachedFromWindow();
    }

    @Override public boolean onTouchEvent(MotionEvent event){
        if(velocity==null)velocity=VelocityTracker.obtain();
        velocity.addMovement(event);
        float slopDp=Math.max(6f,touchSlop/Math.max(0.5f,scale));
        float x=event.getX()/scale,y=event.getY()/scale,dx=x-x0,dy=y-y0;
        boolean overlay=!ui.sheet.isEmpty();

        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                removeCallbacks(longPressTask);
                scroller.forceFinished(true);
                if(settlingCard){
                    settlingCard=false;
                    int n=ui.lib.deck.size();
                    if(n>0&&settlePendingDelta!=0)ui.index=(ui.index+n+settlePendingDelta)%n;
                    settlePendingDelta=0;
                    dragSpring.snap(0f);
                }
                x0=x;y0=y;start=overlay?ui.sheetScroll:ui.scroll;key=ui.at(x,y);
                gesture=0;longPressed=false;ui.cardLifted=false;
                if(key.equals("seek")){
                    gesture=3;seeking=true;
                    ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));
                    invalidate();
                }else if("deck".equals(key)&&!overlay&&!ui.player&&ui.tab==0){
                    // 卡片按压弹性回缩 + 高光定位 + 启动长按浮起计时
                    ui.shimmerX=Spring.clamp((x-21)/Math.max(1f,ui.coverW),0f,1f);
                    cardScaleSpring.configure(Spring.STIFF_PRESS,Spring.DAMP_PRESS);
                    cardScaleSpring.setTarget(0.955f);
                    postDelayed(longPressTask,longPressMs);
                    ensureAnimating();
                }else if(!key.isEmpty()&&!key.equals("dismiss")){
                    ui.pressedKey=key;
                    pressSpring.snap(1f);
                    pressSpring.setTarget(0.92f);
                    ensureAnimating();
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if(longPressed&&gesture==0&&(Math.abs(dx)>slopDp*0.55f||Math.abs(dy)>slopDp*0.55f)){
                    // 长按浮起状态下优先切入卡片拖拽，允许横向切卡与轻微垂直弹性浮动
                    if(ui.lib.deck.size()>1)gesture=1;
                }else if(gesture==0&&(Math.abs(dx)>slopDp||Math.abs(dy)>slopDp)){
                    removeCallbacks(longPressTask);
                    if(Math.abs(dx)>Math.abs(dy)){
                        if(!overlay&&!ui.player&&ui.tab==0&&y0>=ui.deckY-ui.scroll&&y0<ui.deckY+ui.coverH-ui.scroll&&y0<ui.mini&&y0>ui.top+58&&ui.lib.deck.size()>1){
                            gesture=1;
                            cardScaleSpring.configure(Spring.STIFF_CARD,Spring.DAMP_CARD);
                            cardScaleSpring.setTarget(1.015f);
                        }else if(!overlay&&(ui.player||y0>=ui.mini&&y0<ui.nav))gesture=4;
                        else gesture=6;
                    }else if(!overlay&&ui.player||overlay&&y0<ui.sheetY+80){
                        gesture=5;
                    }else if(overlay||y0<ui.mini){
                        gesture=2;
                    }else gesture=6;
                    if(gesture!=0){
                        ui.pressedKey="";
                        pressSpring.setTarget(1f);
                    }
                }
                if(gesture==1){
                    float rawDrag=-dx/Math.max(180f,ui.coverW*.88f);
                    dragSpring.snap(Math.max(-1.05f,Math.min(1.05f,rawDrag)));
                    ui.drag=dragSpring.value;
                    ui.shimmerX=Spring.clamp(0.5f+dx/Math.max(1f,ui.coverW)*0.6f,0f,1f);
                    cardTiltSpring.snap(Spring.clamp(dx*0.012f,-3.2f,3.2f));
                    if(longPressed){
                        cardLiftSpring.snap(-6f+Spring.rubber(dy,46f));
                    }
                }
                if(gesture==2){
                    if(overlay){
                        float raw=start-dy;
                        ui.sheetScroll=clamp(raw,ui.sheetMax);
                    }else{
                        float raw=start-dy;
                        ui.scroll=clamp(raw,ui.maxScroll);
                        float over=raw<0?-raw:(raw>ui.maxScroll?-(raw-ui.maxScroll):0f);
                        overscrollSpring.snap(Spring.rubber(over,88f));
                    }
                }
                if(gesture==5){
                    if(!overlay&&ui.player){
                        float prog=Spring.clamp(1f-Math.max(-36f,dy)/(ui.h*0.68f),0.15f,1.04f);
                        playerSpring.snap(prog);
                        ui.playerOpen=prog;
                    }else if(overlay){
                        float prog=Spring.clamp(1f-Math.max(-24f,dy)/320f,0.02f,1.05f);
                        sheetSpring.snap(prog);
                        ui.sheetOpen=prog;
                    }
                }
                if(seeking)ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));
                pushToStudio();
                invalidate();
                return true;

            case MotionEvent.ACTION_UP:{
                removeCallbacks(longPressTask);
                velocity.computeCurrentVelocity(1000);
                float vxDp=velocity.getXVelocity()/Math.max(0.5f,scale);
                float vyDp=velocity.getYVelocity()/Math.max(0.5f,scale);
                velocity.clear();

                if(gesture==0){
                    if(longPressed){
                        // 长按浮起后未拖拽：优雅回落，不误触发打开全屏
                        releaseCardVisual();
                    }else if(key!=null&&key.equals(ui.at(x,y))){
                        releaseCardVisual();
                        performClick();
                        activity.act(key);
                    }else{
                        releaseCardVisual();
                    }
                }
                if(gesture==1){
                    boolean byDist=Math.abs(dx)>ui.coverW*.14f;
                    boolean byVel=Math.abs(vxDp)>420f&&Math.signum(vxDp)==Math.signum(dx==0?vxDp:dx);
                    int delta=(byDist||byVel)?((dx<0||vxDp< -420f)?1:-1):0;
                    if(dx>ui.coverW*.05f&&vxDp<-420f)delta=0;
                    if(dx<-ui.coverW*.05f&&vxDp>420f)delta=0;
                    settle(delta,vxDp);
                    releaseCardVisual();
                }
                if(gesture==2){
                    overscrollSpring.setTarget(0f);
                    int maxS=(int)(overlay?ui.sheetMax:ui.maxScroll);
                    int curS=(int)(overlay?ui.sheetScroll:ui.scroll);
                    int vyClamped=(int)Spring.clamp(-vyDp,-3400f,3400f);
                    if(Math.abs(vyClamped)>180)scroller.fling(0,curS,0,vyClamped,0,0,0,maxS);
                    ensureAnimating();
                }
                if(seeking&&activity.media!=null)activity.media.seek(ui.position);
                if(gesture==4&&(Math.abs(dx)>55||Math.abs(vxDp)>520f)){
                    activity.act((dx<0||vxDp<-520f)?"next":"prev");
                }
                if(gesture==5){
                    if(dy>72f||vyDp>480f)activity.handleBack();
                    else syncTargets();
                }
                ui.pressedKey="";
                pressSpring.setTarget(1f);
                seeking=false;
                ensureAnimating();
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(longPressTask);
                if(velocity!=null)velocity.clear();
                seeking=false;
                ui.pressedKey="";
                pressSpring.setTarget(1f);
                overscrollSpring.setTarget(0f);
                releaseCardVisual();
                settle(0,0f);
                syncTargets();
                return true;
            default:return true;
        }
    }
}
