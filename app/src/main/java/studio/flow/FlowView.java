package studio.flow;
import android.graphics.*;
import android.view.*;
import android.widget.OverScroller;
import android.os.Build;

/**
 * 原生手势与 120Hz Choreographer vsync 物理弹簧视图：
 * - 使用纳秒级 Choreographer.FrameCallback 对齐屏幕刷新，消除毫秒量化抖动与撕裂；
 * - 卡片使用连续浮点游标 deckPosSpring，双向滑卡、甩动连翻、半途反悔与背景色温实时融合均为 C^∞ 连续；
 * - 缓存 WindowInsets 安全区，避免每帧查询系统服务；
 * - 全部弹簧静止后自动停止 Choreographer 回调，零额外耗电。
 */
final class FlowView extends View {
    final Studio ui;
    final Main activity;
    final AndroidBrush brush;
    final OverScroller scroller;
    final float touchSlop;
    final int longPressMs;

    float scale=1,x0,y0,start,head,foot,dragStartPos;
    int gesture,dragStartCard;
    String key;
    boolean seeking,longPressed,choreographerActive,insetsReady;
    long lastFrameNanos;
    int lastPalette=-1;
    VelocityTracker velocity;

    private final Rect visibleFrame=new Rect();
    // Apple Fluid 弹簧参数（SwiftUI response / dampingRatio）
    private final Spring deckPosSpring=Spring.fromResponse(0f,0.34f,0.88f,0.0012f);
    private final Spring cardScaleSpring=Spring.fromResponse(1f,0.22f,0.78f,0.001f);
    private final Spring cardLiftSpring=Spring.fromResponse(0f,0.28f,0.84f,0.05f);
    private final Spring cardTiltSpring=Spring.fromResponse(0f,0.26f,0.82f,0.02f);
    private final Spring playerSpring=Spring.fromResponse(0f,0.38f,0.90f,0.0018f);
    private final Spring sheetSpring=Spring.fromResponse(0f,0.36f,0.88f,0.0018f);
    private final Spring tabSpring=Spring.fromResponse(0f,0.30f,0.82f,0.0018f);
    private final Spring filterSpring=Spring.fromResponse(0f,0.28f,0.84f,0.0018f);
    private final Spring coverSpring=Spring.fromResponse(0.93f,0.42f,0.86f,0.001f);
    private final Spring bgSpring=Spring.fromResponse(1f,0.45f,1.0f,0.002f);
    private final Spring toastSpring=Spring.fromResponse(0f,0.26f,0.86f,0.004f);
    private final Spring pressSpring=Spring.fromResponse(1f,0.18f,0.76f,0.0015f);
    private final Spring overscrollSpring=Spring.fromResponse(0f,0.34f,0.88f,0.08f);

    private final Runnable longPressTask=new Runnable(){
        @Override public void run(){
            if(gesture==0&&"deck".equals(key)&&!ui.player&&ui.sheet.isEmpty()&&ui.tab==0){
                longPressed=true;
                ui.cardLifted=true;
                cardScaleSpring.setResponse(0.24f,0.74f);
                cardScaleSpring.setTarget(1.038f);
                cardLiftSpring.setTarget(-6f);
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                ensureAnimating();
            }
        }
    };

    private final Choreographer.FrameCallback frameCallback=new Choreographer.FrameCallback(){
        @Override public void doFrame(long frameTimeNanos){
            choreographerActive=false;
            float dt=lastFrameNanos==0L?1f/60f
                :Math.max(0.001f,Math.min(0.025f,(frameTimeNanos-lastFrameNanos)/1_000_000_000f));
            lastFrameNanos=frameTimeNanos;
            boolean active=stepSprings(dt);
            pushToStudio();
            invalidate();
            if(active)ensureAnimating();
            else lastFrameNanos=0L;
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
        setOnApplyWindowInsetsListener((v,ins)->{updateSafeArea();invalidate();return ins;});
        deckPosSpring.snap(ui.index);
        syncPalette(true);
        pushToStudio();
    }

    private int wrapDeck(int i){
        int n=ui.lib.deck.size();
        return n<=0?0:((i%n)+n)%n;
    }

    private void syncDeckIndexFromPos(){
        int n=ui.lib.deck.size();
        if(n>0)ui.index=wrapDeck(Math.round(deckPosSpring.value));
    }

    private void syncPalette(boolean instant){
        if(ui.lib.deck.isEmpty())return;
        int idx=wrapDeck(Math.round(deckPosSpring.value));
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
        // 若外部修改了 ui.index（例如添加新卡片），对齐 deckPosSpring 到最近等价整数
        int n=ui.lib.deck.size();
        if(n>0&&gesture!=1&&wrapDeck(Math.round(deckPosSpring.target))!=wrapDeck(ui.index)){
            int cur=Math.round(deckPosSpring.target);
            int curMod=wrapDeck(cur);
            int diff=wrapDeck(ui.index)-curMod;
            if(diff>n/2)diff-=n;
            if(diff<-n/2)diff+=n;
            deckPosSpring.setTarget(cur+diff);
        }
        syncPalette(false);
        ensureAnimating();
    }

    private void ensureAnimating(){
        if(!choreographerActive){
            choreographerActive=true;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        }
    }

    private boolean stepSprings(float dt){
        boolean active=false;
        if(gesture!=1){
            active|=deckPosSpring.step(dt);
            syncDeckIndexFromPos();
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
        int n=ui.lib.deck.size();
        ui.deckPos=n>0?deckPosSpring.value:0f;
        ui.drag=0f;
        ui.cardScale=cardScaleSpring.value;
        ui.cardLiftY=cardLiftSpring.value;
        ui.cardTilt=cardTiltSpring.value;
        ui.playerOpen=playerSpring.value;
        ui.sheetOpen=sheetSpring.value;
        ui.tabPill=tabSpring.value;
        ui.tabStretch=tabSpring.velocity*0.75f;
        ui.filterPill=filterSpring.value;
        ui.coverBreath=coverSpring.value;
        ui.bgMix=bgSpring.value;
        ui.toastAlpha=toastSpring.value;
        ui.pressScale=pressSpring.value;
        ui.overscrollY=overscrollSpring.value;
    }

    void jumpCard(int targetIndex){
        int n=ui.lib.deck.size();
        if(n==0)return;
        int cur=Math.round(deckPosSpring.target);
        int curMod=wrapDeck(cur);
        if(targetIndex==curMod)return;
        int diff=targetIndex-curMod;
        if(diff>n/2)diff-=n;
        if(diff<-n/2)diff+=n;
        deckPosSpring.setResponse(0.36f,0.88f);
        deckPosSpring.setTarget(cur+diff);
        ui.index=targetIndex;
        ensureAnimating();
    }

    void settle(int delta,float velocityX){
        int n=ui.lib.deck.size();
        if(n<2){
            deckPosSpring.setTarget(Math.round(deckPosSpring.value));
            ensureAnimating();
            return;
        }
        int target=Math.round(deckPosSpring.target)+delta;
        deckPosSpring.setResponse(0.34f,0.88f);
        deckPosSpring.setTarget(target);
        if(Math.abs(velocityX)>10f){
            float vCards=-velocityX/Math.max(180f,ui.coverW*0.82f);
            deckPosSpring.velocity=Spring.clamp(vCards,-9f,9f);
        }
        ui.index=wrapDeck(target);
        ensureAnimating();
    }

    private void releaseCardVisual(){
        longPressed=false;
        ui.cardLifted=false;
        cardScaleSpring.setResponse(0.28f,0.82f);
        cardScaleSpring.setTarget(1f);
        cardLiftSpring.setTarget(0f);
        cardTiltSpring.setTarget(0f);
        ensureAnimating();
    }

    private void updateSafeArea(){
        WindowInsets root=getRootWindowInsets();
        if(root!=null&&Build.VERSION.SDK_INT>=30){
            Insets bars=root.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            head=bars.top;foot=bars.bottom;
            insetsReady=true;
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
            insetsReady=root!=null;
        }
    }

    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        updateSafeArea();
    }

    @Override protected void onDraw(Canvas cv){
        super.onDraw(cv);if(activity.media==null)return;
        if(!insetsReady)updateSafeArea();
        float density=getResources().getDisplayMetrics().density;
        scale=Math.max(getWidth()/490f,Math.min(density,getWidth()/350f));
        if((getHeight()-head-foot)/scale<600)scale=Math.max(getWidth()/610f,(getHeight()-head-foot)/600);
        cv.save();cv.scale(scale,scale);brush.cv=cv;
        ui.playing=activity.media.isPlaying();ui.length=activity.media.duration();
        if(!seeking)ui.position=activity.media.pos();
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
        if(choreographerActive){
            Choreographer.getInstance().removeFrameCallback(frameCallback);
            choreographerActive=false;
        }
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
                x0=x;y0=y;start=overlay?ui.sheetScroll:ui.scroll;key=ui.at(x,y);
                gesture=0;longPressed=false;ui.cardLifted=false;
                // 记录抓手时的连续游标，支持在半途中无缝接住卡片继续滑
                dragStartPos=deckPosSpring.value;
                dragStartCard=Math.round(dragStartPos);
                if(key.equals("seek")){
                    gesture=3;seeking=true;
                    ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));
                    ensureAnimating();
                }else if("deck".equals(key)&&!overlay&&!ui.player&&ui.tab==0){
                    ui.shimmerX=Spring.clamp((x-21)/Math.max(1f,ui.coverW),0f,1f);
                    cardScaleSpring.setResponse(0.20f,0.78f);
                    cardScaleSpring.setTarget(0.962f);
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
                if(longPressed&&gesture==0&&(Math.abs(dx)>slopDp*0.45f||Math.abs(dy)>slopDp*0.45f)){
                    if(ui.lib.deck.size()>1)gesture=1;
                }else if(gesture==0&&(Math.abs(dx)>slopDp||Math.abs(dy)>slopDp)){
                    removeCallbacks(longPressTask);
                    if(Math.abs(dx)>Math.abs(dy)){
                        if(!overlay&&!ui.player&&ui.tab==0&&y0>=ui.deckY-ui.scroll&&y0<ui.deckY+ui.coverH-ui.scroll&&y0<ui.mini&&y0>ui.top+58&&ui.lib.deck.size()>1){
                            gesture=1;
                            cardScaleSpring.setResponse(0.26f,0.82f);
                            cardScaleSpring.setTarget(1.012f);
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
                    // 1:1 连续跟手拖拽，完全无死区、无截断跳变；由 Choreographer 按 vsync 帧同步渲染
                    float deltaCards=-dx/Math.max(180f,ui.coverW*.82f);
                    float nextPos=dragStartPos+deltaCards;
                    deckPosSpring.snap(nextPos);
                    ui.deckPos=nextPos;
                    ui.shimmerX=Spring.clamp(0.5f+dx/Math.max(1f,ui.coverW)*0.6f,0f,1f);
                    cardTiltSpring.setTarget(Spring.clamp(dx*0.011f,-2.8f,2.8f));
                    if(longPressed){
                        cardLiftSpring.setTarget(-6f+Spring.rubber(dy,42f));
                    }
                }
                if(gesture==2){
                    if(overlay){
                        ui.sheetScroll=clamp(start-dy,ui.sheetMax);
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
                    }else if(overlay){
                        float prog=Spring.clamp(1f-Math.max(-24f,dy)/320f,0.02f,1.05f);
                        sheetSpring.snap(prog);
                    }
                }
                if(seeking)ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));
                // 统一交给 Choreographer vsync 对齐绘制，避免 ACTION_MOVE 抢画造成帧间隔抖动
                ensureAnimating();
                return true;

            case MotionEvent.ACTION_UP:{
                removeCallbacks(longPressTask);
                velocity.computeCurrentVelocity(1000);
                float vxDp=velocity.getXVelocity()/Math.max(0.5f,scale);
                float vyDp=velocity.getYVelocity()/Math.max(0.5f,scale);
                velocity.clear();

                if(gesture==0){
                    if(longPressed){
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
                    // Apple UIScrollView 投影目标公式：结合实时速度平滑吸附最近卡片
                    float span=Math.max(180f,ui.coverW*0.82f);
                    float vCards=-vxDp/span;
                    float projected=deckPosSpring.value+vCards*0.20f;
                    int targetCard=Math.round(projected);
                    targetCard=Math.max(dragStartCard-1,Math.min(dragStartCard+1,targetCard));
                    deckPosSpring.setResponse(0.34f,0.88f);
                    deckPosSpring.setTarget(targetCard);
                    deckPosSpring.velocity=Spring.clamp(vCards,-8.5f,8.5f);
                    ui.index=wrapDeck(targetCard);
                    releaseCardVisual();
                }
                if(gesture==2){
                    overscrollSpring.setTarget(0f);
                    int maxS=(int)(overlay?ui.sheetMax:ui.maxScroll);
                    int curS=(int)(overlay?ui.sheetScroll:ui.scroll);
                    int vyClamped=(int)Spring.clamp(-vyDp,-3400f,3400f);
                    if(Math.abs(vyClamped)>180)scroller.fling(0,curS,0,vyClamped,0,0,0,maxS);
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
                deckPosSpring.setTarget(Math.round(deckPosSpring.value));
                syncTargets();
                return true;
            default:return true;
        }
    }
}
