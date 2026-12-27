package studio.flow;
import android.graphics.*;
import android.view.*;
import android.widget.OverScroller;
import android.os.Build;

/**
 * 120Hz Choreographer vsync 物理弹簧视图（零长按、直接丝滑滑动、卡片式跃入展开、全按钮 Q 弹反馈）：
 * - 按下主卡轻缩一下，手指移动零等待直接丝滑划卡，松手按投影速度优雅回弹归位；
 * - 迷你播放器与全屏播放页左右滑换歌具备连续横向滑动与淡入过渡动画；
 * - 点击底部迷你播放栏以共享封面卡片形态跃入展开为全屏播放页；
 * - 所有按钮均带按压微缩 + 松手弹性过冲动效。
 */
final class FlowView extends View {
    final Studio ui;
    final Main activity;
    final AndroidBrush brush;
    final OverScroller scroller;
    final float touchSlop;

    float scale=1,x0,y0,start,head,foot,dragStartPos;
    int gesture,dragStartCard;
    String key;
    boolean seeking,choreographerActive,insetsReady;
    long lastFrameNanos;
    int lastPalette=-1;
    VelocityTracker velocity;

    private final Rect visibleFrame=new Rect();
    private final Spring deckPosSpring=Spring.fromResponse(0f,0.34f,0.88f,0.0012f);
    private final Spring cardScaleSpring=Spring.fromResponse(1f,0.20f,0.62f,0.001f); // Q 弹回弹
    private final Spring cardTiltSpring=Spring.fromResponse(0f,0.26f,0.82f,0.02f);
    private final Spring playerSpring=Spring.fromResponse(0f,0.38f,0.88f,0.0018f);
    private final Spring sheetSpring=Spring.fromResponse(0f,0.36f,0.88f,0.0018f);
    private final Spring tabSpring=Spring.fromResponse(0f,0.30f,0.82f,0.0018f);
    private final Spring filterSpring=Spring.fromResponse(0f,0.28f,0.84f,0.0018f);
    private final Spring coverSpring=Spring.fromResponse(0.93f,0.40f,0.84f,0.001f);
    private final Spring trackSlideSpring=Spring.fromResponse(0f,0.32f,0.84f,0.002f);
    private final Spring bgSpring=Spring.fromResponse(1f,0.44f,1.0f,0.002f);
    private final Spring toastSpring=Spring.fromResponse(0f,0.26f,0.84f,0.004f);
    private final Spring pressSpring=Spring.fromResponse(1f,0.19f,0.58f,0.0015f); // 全按钮弹性回弹
    private final Spring overscrollSpring=Spring.fromResponse(0f,0.34f,0.88f,0.08f);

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
        touchSlop=Math.max(5f,vc.getScaledTouchSlop());
        setClickable(true);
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

    /** 触发切歌横向丝滑入场动画（dir = +1 下一首从右滑入，-1 上一首从左滑入）。 */
    void animateTrackSwitch(int dir){
        trackSlideSpring.snap(dir>0?0.72f:-0.72f);
        trackSlideSpring.setTarget(0f);
        trackSlideSpring.velocity=dir>0?-1.8f:1.8f;
        syncPalette(false);
        ensureAnimating();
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
        active|=cardTiltSpring.step(dt);
        if(gesture!=5){
            active|=playerSpring.step(dt);
            active|=sheetSpring.step(dt);
        }
        if(gesture!=4){
            active|=trackSlideSpring.step(dt);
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
        if(pressSpring.settled()&&!ui.pressedKey.isEmpty()&&gesture!=0){
            ui.pressedKey="";
        }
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
        ui.cardTilt=cardTiltSpring.value;
        ui.playerOpen=playerSpring.value;
        ui.sheetOpen=sheetSpring.value;
        ui.tabPill=tabSpring.value;
        ui.tabStretch=tabSpring.velocity*0.75f;
        ui.filterPill=filterSpring.value;
        ui.coverBreath=coverSpring.value;
        ui.trackSlide=trackSlideSpring.value;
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
        ui.sourceLabel=activity.media.activeSourceLabel;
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
        float slopDp=Math.max(5f,touchSlop/Math.max(0.5f,scale));
        float x=event.getX()/scale,y=event.getY()/scale,dx=x-x0,dy=y-y0;
        boolean overlay=!ui.sheet.isEmpty();

        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                x0=x;y0=y;start=overlay?ui.sheetScroll:ui.scroll;key=ui.at(x,y);
                gesture=0;
                dragStartPos=deckPosSpring.value;
                dragStartCard=Math.round(dragStartPos);
                if(key.equals("seek")){
                    gesture=3;seeking=true;
                    ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));
                    ensureAnimating();
                }else if("deck".equals(key)&&!overlay&&!ui.player&&ui.tab==0){
                    // 纯粹轻快的按压缩一下（无长按阻滞！）
                    ui.shimmerX=Spring.clamp((x-21)/Math.max(1f,ui.coverW),0f,1f);
                    cardScaleSpring.setResponse(0.18f,0.68f);
                    cardScaleSpring.setTarget(0.955f);
                    ensureAnimating();
                }else if(!key.isEmpty()&&!key.equals("dismiss")){
                    // 所有按钮按压微缩
                    ui.pressedKey=key;
                    pressSpring.setResponse(0.15f,0.72f);
                    pressSpring.setTarget(0.91f);
                    ensureAnimating();
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if(gesture==0&&(Math.abs(dx)>slopDp||Math.abs(dy)>slopDp)){
                    if(Math.abs(dx)>Math.abs(dy)){
                        if(!overlay&&!ui.player&&ui.tab==0&&y0>=ui.deckY-ui.scroll&&y0<ui.deckY+ui.coverH-ui.scroll&&y0<ui.mini&&y0>ui.top+58&&ui.lib.deck.size()>1){
                            gesture=1;
                            cardScaleSpring.setResponse(0.22f,0.78f);
                            cardScaleSpring.setTarget(0.985f);
                        }else if(!overlay&&(ui.player||y0>=ui.mini&&y0<ui.nav)){
                            gesture=4;
                        }else gesture=6;
                    }else if(!overlay&&ui.player||overlay&&y0<ui.sheetY+80){
                        gesture=5;
                    }else if(overlay||y0<ui.mini){
                        gesture=2;
                    }else gesture=6;
                    if(gesture!=0){
                        pressSpring.setResponse(0.20f,0.58f);
                        pressSpring.setTarget(1f);
                    }
                }
                if(gesture==1){
                    float deltaCards=-dx/Math.max(180f,ui.coverW*.82f);
                    float nextPos=dragStartPos+deltaCards;
                    deckPosSpring.snap(nextPos);
                    ui.deckPos=nextPos;
                    ui.shimmerX=Spring.clamp(0.5f+dx/Math.max(1f,ui.coverW)*0.6f,0f,1f);
                    cardTiltSpring.setTarget(Spring.clamp(dx*0.011f,-2.8f,2.8f));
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
                if(gesture==4){
                    // 迷你栏/全屏播放器左滑右滑切歌 1:1 跟手过渡
                    float slide=Spring.clamp(dx/Math.max(160f,ui.w*0.58f),-1f,1f);
                    trackSlideSpring.snap(slide);
                }
                if(gesture==5){
                    if(!overlay&&ui.player){
                        float prog=Spring.clamp(1f-Math.max(-36f,dy)/(ui.h*0.68f),0.08f,1.04f);
                        playerSpring.snap(prog);
                    }else if(overlay){
                        float prog=Spring.clamp(1f-Math.max(-24f,dy)/320f,0.02f,1.05f);
                        sheetSpring.snap(prog);
                    }
                }
                if(seeking)ui.position=(int)(ui.length*clamp((x-32)/(ui.w-64),1));
                ensureAnimating();
                return true;

            case MotionEvent.ACTION_UP:{
                velocity.computeCurrentVelocity(1000);
                float vxDp=velocity.getXVelocity()/Math.max(0.5f,scale);
                float vyDp=velocity.getYVelocity()/Math.max(0.5f,scale);
                velocity.clear();

                // 卡片松手 Q 弹回弹（缩一下 → 弹一下）
                cardScaleSpring.setResponse(0.24f,0.60f);
                cardScaleSpring.setTarget(1f);
                cardTiltSpring.setTarget(0f);

                // 按钮松手 Q 弹回弹
                pressSpring.setResponse(0.20f,0.56f);
                pressSpring.setTarget(1f);

                if(gesture==0&&key!=null&&key.equals(ui.at(x,y))){
                    performClick();
                    activity.act(key);
                }
                if(gesture==1){
                    float span=Math.max(180f,ui.coverW*0.82f);
                    float vCards=-vxDp/span;
                    float projected=deckPosSpring.value+vCards*0.20f;
                    int targetCard=Math.round(projected);
                    targetCard=Math.max(dragStartCard-1,Math.min(dragStartCard+1,targetCard));
                    deckPosSpring.setResponse(0.34f,0.88f);
                    deckPosSpring.setTarget(targetCard);
                    deckPosSpring.velocity=Spring.clamp(vCards,-8.5f,8.5f);
                    ui.index=wrapDeck(targetCard);
                }
                if(gesture==2){
                    overscrollSpring.setTarget(0f);
                    int maxS=(int)(overlay?ui.sheetMax:ui.maxScroll);
                    int curS=(int)(overlay?ui.sheetScroll:ui.scroll);
                    int vyClamped=(int)Spring.clamp(-vyDp,-3400f,3400f);
                    if(Math.abs(vyClamped)>180)scroller.fling(0,curS,0,vyClamped,0,0,0,maxS);
                }
                if(seeking&&activity.media!=null)activity.media.seek(ui.position);
                if(gesture==4){
                    if(Math.abs(dx)>52f||Math.abs(vxDp)>460f){
                        int dir=(dx<0||vxDp<-460f)?1:-1;
                        activity.act(dir>0?"next":"prev");
                    }else{
                        trackSlideSpring.setTarget(0f);
                    }
                }
                if(gesture==5){
                    if(dy>72f||vyDp>480f)activity.handleBack();
                    else syncTargets();
                }
                seeking=false;
                ensureAnimating();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if(velocity!=null)velocity.clear();
                seeking=false;
                pressSpring.setResponse(0.20f,0.58f);
                pressSpring.setTarget(1f);
                cardScaleSpring.setTarget(1f);
                cardTiltSpring.setTarget(0f);
                trackSlideSpring.setTarget(0f);
                overscrollSpring.setTarget(0f);
                deckPosSpring.setTarget(Math.round(deckPosSpring.value));
                syncTargets();
                return true;
            default:return true;
        }
    }
}
