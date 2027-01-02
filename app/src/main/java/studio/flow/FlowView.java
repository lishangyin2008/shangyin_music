package studio.flow;
import android.graphics.*;
import android.view.*;
import android.widget.OverScroller;
import android.os.Build;

/**
 * 动态刷新率 Choreographer vsync 物理弹簧视图（零长按、直接丝滑滑动、卡片式跃入展开、全按钮 Q 弹反馈）：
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
    private static final int TAB_DRAG=10,SLEEVE_DRAG=11,RACK_DRAG=12,FOLDER_DRAG=13,SHELF_SEEK=14,PLATFORM_DRAG=15;
    private int hovered;
    private float lastTabX,dragSpeed;
    private long lastTabTime;
    private final Spring transport=Spring.fromResponse(0,.24f,.8f,.002f);
    private final Spring tabLift=Spring.fromResponse(0,.25f,.63f,.002f);
    String key;
    boolean seeking,touchDown,longPressFired,choreographerActive,insetsReady;
    long lastFrameNanos;
    VelocityTracker velocity;

    private final Runnable longPressTask=new Runnable(){
        @Override public void run(){
            if(!touchDown||gesture!=0||!"deck".equals(key))return;
            if(!ui.sheet.isEmpty()||ui.player||ui.tab!=0)return;
            longPressFired=true;
            touchDown=false;
            gesture=0;
            cardScaleSpring.setResponse(0.24f,0.62f);
            cardScaleSpring.setTarget(1f);
            pulse(HapticFeedbackConstants.LONG_PRESS);
            activity.act("custom");
            ensureAnimating();
        }
    };

    private final Rect visibleFrame=new Rect();
    private final Spring deckPosSpring=Spring.fromResponse(0f,.39f,1f,.001f);
    private final Spring cardScaleSpring=Spring.fromResponse(1f,0.20f,0.62f,0.001f); // Q 弹回弹
    private final Spring cardTiltSpring=Spring.fromResponse(0f,0.22f,0.86f,0.02f);
    private final Spring playerSpring=Spring.fromResponse(0f,.56f,1f,.001f);
    private final Spring sheetSpring=Spring.fromResponse(0f,0.37f,0.71f,0.002f);
    private final Spring tabSpring=Spring.fromResponse(0f,0.31f,0.64f,0.002f);
    private final Spring filterSpring=Spring.fromResponse(0f,0.29f,0.67f,0.002f);
    private final Spring coverSpring=Spring.fromResponse(0.93f,0.38f,0.85f,0.001f);
    private final Spring trackSlideSpring=Spring.fromResponse(0f,0.24f,0.88f,0.004f); // 切歌干脆归零
    private final Spring toastSpring=Spring.fromResponse(0f,0.24f,0.86f,0.004f);
    private final Spring pressSpring=Spring.fromResponse(1f,0.19f,0.58f,0.0015f); // 全按钮弹性回弹
    private long sampleAt;
    private int samplePos;
    private boolean suspended;
    private final Spring lyrics=Spring.fromResponse(0,.38f,.78f,.001f);
    private final Spring lyricFocus=Spring.fromResponse(0,.42f,.81f,.001f);
    private long lyricIdle;
    private int dragRow=-1;
    private Library.Song lastSong;
    private final Spring knob=Spring.fromResponse(0,.21f,.82f,.001f);
    private final Spring overscrollSpring=Spring.fromResponse(0f,0.32f,0.88f,0.08f);

    private final Choreographer.FrameCallback frameCallback=new Choreographer.FrameCallback(){
        @Override public void doFrame(long frameTimeNanos){
            choreographerActive=false;
            if(suspended)return;
            if(lastFrameNanos==0&&getDisplay()!=null)displayHz=getDisplay().getRefreshRate();
            float dt=Spring.frameSeconds(lastFrameNanos,frameTimeNanos,displayHz);
            lastFrameNanos=frameTimeNanos;
            boolean active=stepSprings(dt);
            pushToStudio();
            invalidate();
            if(active)ensureAnimating();
            else if(!ui.player||!ui.playing)lastFrameNanos=0L;
        }
    };

    FlowView(Main context,Studio state){
        super(context);activity=context;ui=state;
        brush=new AndroidBrush(context,ui.lib);
        brush.mist=new AndroidMist(this::postInvalidateOnAnimation);
        ui.coverHook=songIdx->{
            if(songIdx>=0&&songIdx<ui.lib.songs.size()){
                CoverLoader.requestSongCover(ui.lib.songs.get(songIdx));
            }
        };
        scroller=new OverScroller(context);
        ViewConfiguration vc=ViewConfiguration.get(context);
        touchSlop=Math.max(5f,vc.getScaledTouchSlop());
        setClickable(true);
        setOnApplyWindowInsetsListener((v,ins)->{updateSafeArea();invalidate();return ins;});
        deckPosSpring.snap(ui.index);
        ui.light.source=CoverLoader::palette;
        pushToStudio();
    }

    private int wrapDeck(int i){
        int n=ui.lib.deck.size();
        return n<=0?0:((i%n)+n)%n;
    }

    private void syncDeckIndexFromPos(){
        int n=ui.lib.deck.size();
        if(n>0)ui.index=wrapDeck(Math.round(deckPosSpring.target));
    }

    /** 触发切歌横向丝滑齿轮入场动画（dir = +1 下一首从右咔哒落位，-1 上一首从左咔哒落位）。 */
    void animateTrackSwitch(int dir){
        trackSlideSpring.setResponse(0.24f,0.88f);
        trackSlideSpring.snap(dir>0?0.62f:-0.62f);
        trackSlideSpring.setTarget(0f);
        trackSlideSpring.velocity=dir>0?-2.2f:2.2f;
        ensureAnimating();
    }

    private float displayHz=60,requestedHz;
    private long lastPulse;
    private final Runnable idleRate=this::releaseRate;

    // Only ask for a seamless alternative of this mode. Older screens keep
    // their system-selected cadence. Never switch resolution or pin idle audio.
    private void interact(){
        if(suspended||!activity.resumed||!hasWindowFocus()||ui.sound.reduceMotion||Build.VERSION.SDK_INT<31)return;
        removeCallbacks(idleRate);
        if(requestedHz==0&&getDisplay()!=null){
            Window window=activity.getWindow();
            WindowManager.LayoutParams lp=window.getAttributes();
            if(lp.preferredRefreshRate!=0||lp.preferredDisplayModeId!=0)return;
            android.os.PowerManager power=activity.getSystemService(android.os.PowerManager.class);
            if(power==null||power.isPowerSaveMode())return;
            Display.Mode mode=getDisplay().getMode();
            float best=mode.getRefreshRate();
            for(float hz:mode.getAlternativeRefreshRates())best=Math.max(best,hz);
            if(best<=mode.getRefreshRate()+1)return;
            requestedHz=lp.preferredRefreshRate=best;
            window.setAttributes(lp);
        }
        if(requestedHz>0)postDelayed(idleRate,750);
    }
    private void releaseRate(){
        removeCallbacks(idleRate);
        if(requestedHz==0)return;
        Window window=activity.getWindow();
        WindowManager.LayoutParams lp=window.getAttributes();
        if(lp.preferredRefreshRate==requestedHz){
            lp.preferredRefreshRate=0;
            window.setAttributes(lp);
        }
        requestedHz=0;
    }
    // Called only from deliberate touch paths. No override flags or vibrator service.
    private void pulse(int kind){
        if(suspended||!activity.resumed||!hasWindowFocus()||!isAttachedToWindow()
            ||!ui.hapticsEnabled||!isHapticFeedbackEnabled())return;
        long now=android.os.SystemClock.uptimeMillis();
        if(now-lastPulse<70)return;
        if(android.provider.Settings.System.getInt(activity.getContentResolver(),
            android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED,1)==0)return;
        lastPulse=now;
        performHapticFeedback(kind);
    }
    private void tickHaptic(){pulse(HapticFeedbackConstants.CLOCK_TICK);}

    private void clearPress(){
        ui.clearPress();
        pressSpring.snap(1f);
    }

    private int audioValue(){
        if(key.equals("balance"))return ui.sound.balance;
        if(key.equals("crossfade"))return ui.sound.crossfade;
        if(key.equals("crossfeed"))return ui.sound.crossfeed;
        return ui.sound.gains[Integer.parseInt(key.substring(3))];
    }
    private void adjustAudio(float x,float y){
        int before=audioValue();
        ui.audio.drag(ui.sound,key,x,y);
        if(InteractionKit.detent(key,before,audioValue()))tickHaptic();
    }

    private CollectionView dragRack;
    void freeze(boolean stop){
        suspended=stop;
        if(stop){
            clearPress();
            releaseRate();
            removeCallbacks(ambientTick);
            Choreographer.getInstance().removeFrameCallback(frameCallback);
            choreographerActive=false;lastFrameNanos=0;removeCallbacks(longPressTask);
        }else syncTargets();
    }
    private void setOrientation(int wanted){
        if(activity.getRequestedOrientation()!=wanted)activity.setRequestedOrientation(wanted);
    }
    void syncTargets(){
        if(activity.media!=null)ui.desktopMode=activity.media.desktop.state();
        sampleAt=0;
        int wanted=ui.player?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        // Avoid a window reconfiguration on the first frame of a portrait transition.
        if(ui.w>ui.h||ui.sound.reduceMotion)
            setOrientation(wanted);
        lyrics.setTarget(ui.lyricsOpen?1:0);
        if(!ui.lyricsOpen||!ui.player||!ui.sheet.isEmpty()){
            lyricIdle=0;
            lyricFocus.setTarget(0f);
        }
        if(gesture!=5){
            playerSpring.settlePlayer(ui.player);
            if(playerSpring.settled())setOrientation(wanted);
        }
        if(!ui.sheet.isEmpty()){
            ui.renderSheet=ui.sheet;
            sheetSpring.setTarget(1f);
        }else{
            sheetSpring.setTarget(0f);
        }
        ui.navigation.arrive(ui);
        if(gesture!=TAB_DRAG)tabSpring.setTarget(ui.navSlot());
        filterSpring.setTarget(ui.filter);
        coverSpring.setTarget(activity.media!=null&&activity.media.isPlaying()?1f:0.91f);
        toastSpring.setTarget(ui.status.isEmpty()?0f:1f);
        int n=ui.lib.deck.size();
        boolean holdDeck=touchDown&&gesture==1;
        if(n>0&&!holdDeck&&wrapDeck(Math.round(deckPosSpring.target))!=wrapDeck(ui.index)){
            int cur=Math.round(deckPosSpring.target);
            int curMod=wrapDeck(cur);
            int diff=wrapDeck(ui.index)-curMod;
            if(diff>n/2)diff-=n;
            if(diff<-n/2)diff+=n;
            deckPosSpring.setTarget(cur+diff);
        }
        ensureAnimating();
    }

    private final Runnable ambientTick=this::wakePlayer;
    private final Spring folderSlide=Spring.fromResponse(0,.3f,.86f,.03f);
    private final Spring wideFade=Spring.fromResponse(1,.42f,1f,.003f);
    private boolean wideActive;
    private final Runnable hideWide=()->{
        if(wideActive&&!touchDown){wideFade.setTarget(0);ensureAnimating();}
    };
    private void resetWide(){
        removeCallbacks(hideWide);
        wideFade.setTarget(1);
        if(wideActive){postDelayed(hideWide,4000);ensureAnimating();}
    }

    private void wakePlayer(){
        if(!suspended&&ui.player&&activity.media!=null&&activity.media.isPlaying())ensureAnimating();
    };
    private void ensureAnimating(){
        if(!choreographerActive&&!suspended){
            removeCallbacks(ambientTick);
            choreographerActive=true;
            Choreographer.getInstance().postFrameCallback(frameCallback);
        }
    }

    private boolean stepSprings(float dt){
        boolean active=false;
        active|=ui.navigation.step(ui,dt);
        if(ui.sound.reduceMotion)ui.platformDeck.offset.snap(0);
        active|=ui.platformDeck.offset.step(dt);
        if(ui.sound.reduceMotion)folderSlide.snap(0);
        active|=folderSlide.step(dt,ui.sheetFx);ui.folderShift=folderSlide.value;
        if(ui.sound.reduceMotion)wideFade.snap(wideFade.target);
        active|=wideFade.step(dt,ui.playerFx);
        ui.wideTools=wideFade.value;
        transport.setTarget(activity.media!=null&&activity.media.isPlaying()?1:0);
        knob.setTarget(seeking?1:0);
        if(ui.sound.reduceMotion){
            if(!touchDown){
                for(Spring a:new Spring[]{lyrics,lyricFocus,knob,deckPosSpring,cardScaleSpring,cardTiltSpring,playerSpring,sheetSpring,
                    transport,tabLift,tabSpring,filterSpring,coverSpring,trackSlideSpring,toastSpring,pressSpring,overscrollSpring})a.snap(a.target);
            }
        }
        if("records".equals(ui.sheet)||ui.tab==Navigation.SHELF){
            active|=ui.collection.stepDrawer(dt,ui.sound.reduceMotion);
            if(ui.sound.reduceMotion)ui.shelf.underline.snap(ui.shelf.category);
            else active|=ui.shelf.underline.step(dt);
            active|=ui.shelf.cdRack.stepDrawer(dt,ui.sound.reduceMotion);
        }
        active|=lyrics.step(dt,ui.playerFx)|knob.step(dt,ui.playerFx);
        boolean canZen=!ui.sound.reduceMotion&&ui.player&&ui.lyricsOpen&&ui.sheet.isEmpty()
            &&!touchDown&&!seeking&&!ui.stage.browsing()&&ui.w<=ui.h&&activity.media!=null&&activity.media.playing&&ui.lyricDelay>0&&!ui.lyricsSheet.isEmpty();
        if(canZen){
            long now=android.os.SystemClock.uptimeMillis();
            if(lyricIdle==0)lyricIdle=now;
            if(now-lyricIdle>=ui.lyricDelay)lyricFocus.setTarget(1f);
            else active=true;
        }else{
            lyricIdle=0;
            lyricFocus.setTarget(0f);
        }
        active|=lyricFocus.step(dt,ui.playerFx);
        ui.lyricMix=lyrics.value;ui.lyricFocus=lyricFocus.value;ui.seekMix=knob.value;
        if((ui.lyricsOpen||ui.w>ui.h)&&ui.player)active|=ui.stage.step(dt,ui.sound.reduceMotion);
        boolean holdDeck=touchDown&&gesture==1;
        boolean holdScroll=touchDown&&gesture==2;
        boolean holdTrack=touchDown&&gesture==4;
        boolean holdDismiss=touchDown&&gesture==5;
        if(!holdDeck){
            active|=deckPosSpring.step(dt,ui.homeFx);
            syncDeckIndexFromPos();
        }
        active|=cardScaleSpring.step(dt,ui.homeFx);
        active|=cardTiltSpring.step(dt,ui.homeFx);
        if(!holdDismiss){
            boolean moving=!playerSpring.settled();
            active|=playerSpring.step(dt,ui.playerFx);
            if(moving&&playerSpring.settled())
                setOrientation(ui.player?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_USER:android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
            active|=sheetSpring.step(dt,ui.sheetFx);
        }
        active|=ui.scene.landing.advance(playerSpring.value,ui.player,holdDismiss,dt,ui.playerFx,ui.sound.reduceMotion);
        if(!holdTrack){
            active|=trackSlideSpring.step(dt,ui.playerFx);
        }
        if(ui.sheet.isEmpty()&&sheetSpring.settled()&&sheetSpring.value<0.01f){
            ui.renderSheet="";
        }
        active|=transport.step(dt,ui.playerFx);
        active|=tabLift.step(dt,ui.homeFx);
        if(gesture!=TAB_DRAG)active|=tabSpring.step(dt,ui.homeFx);
        active|=filterSpring.step(dt,ui.homeFx);
        active|=ui.searchPage.animate(ui,dt);
        active|=coverSpring.step(dt,ui.playerFx);
        active|=ui.light.step(dt,ui);
        active|=brush.mist.fade.step(dt*ui.playerFx.speed());
        active|=toastSpring.step(dt,ui.sheetFx);
        active|=pressSpring.step(dt);
        if(!touchDown&&pressSpring.settled()&&!ui.pressedKey.isEmpty()){
            ui.pressedKey="";
        }
        if(!holdScroll){
            active|=overscrollSpring.step(dt);
        }
        if(!ui.sound.reduceMotion&&ui.sheet.isEmpty()&&ui.player&&activity.media!=null&&activity.media.isPlaying()){
            if(ui.sound.vinyl&&playerSpring.settled()&&lyrics.settled())ui.spin=(ui.spin+dt*12)%360;
            ui.ambientPhase+=dt*0.35f;
            if(ui.ambientPhase>Math.PI*20)ui.ambientPhase=0f;
            if(!active&&!touchDown)postOnAnimationDelayed(ambientTick,16);
        }
        return active;
    }

    private void pushToStudio(){
        int n=ui.lib.deck.size();
        ui.deckPos=n>0?deckPosSpring.value:0f;
        ui.drag=0f;
        ui.cardScale=1+(cardScaleSpring.value-1)*ui.homeFx.shape();
        ui.cardTilt=cardTiltSpring.value*ui.homeFx.shape();
        ui.playerOpen=playerSpring.value;
        ui.sheetOpen=sheetSpring.value;
        ui.tabPill=tabSpring.value;
        ui.playAmount=transport.value;
        ui.tabLift=tabLift.value;
        ui.tabStretch=(gesture==TAB_DRAG?dragSpeed:tabSpring.velocity*.85f)*ui.homeFx.shape();
        ui.filterPill=filterSpring.value;
        ui.coverBreath=coverSpring.value;
        ui.trackSlide=trackSlideSpring.value;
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
        deckPosSpring.settleCard(cur+diff,deckPosSpring.velocity);
        ui.index=targetIndex;
        ensureAnimating();
    }

    void settle(int delta,float velocityX){
        int n=ui.lib.deck.size();
        if(n<2){
            deckPosSpring.setTarget(Math.round(deckPosSpring.target));
            ensureAnimating();
            return;
        }
        int target=Math.round(deckPosSpring.target)+delta;
        deckPosSpring.settleCard(target,-velocityX/Math.max(150f,ui.coverW*.62f));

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
        if(getWidth()>getHeight())scale=Math.min(density,(getHeight()-head-foot)/410f);
        boolean wide=getWidth()>getHeight()&&ui.player&&ui.sheet.isEmpty();
        if(wide!=wideActive){wideActive=wide;resetWide();}
        cv.save();cv.scale(scale,scale);brush.cv=cv;
        Playback media=activity.media;
        ui.playing=media.isPlaying();ui.scrubbing=seeking;
        long now=android.os.SystemClock.uptimeMillis();
        if(!seeking){
            if(sampleAt==0||now-sampleAt>=140){
                ui.length=media.duration();samplePos=media.pos();sampleAt=now;
            }
            ui.position=Math.min(ui.length,samplePos+(media.playing?(int)(now-sampleAt):0));
        }
        ui.details=media.actualDetails;ui.actualTier=media.actualTier;ui.togetherPending=media.handoff.togetherPending();
        ui.together=media.player instanceof TogetherPlayer;
        ui.switching=media.switching && !ui.togetherPending;ui.guide=media.guide;
        ui.effects=media.rack.info;
        ui.sourceLabel=activity.media.activeSourceLabel;
        ui.lyricsSheet=activity.media.activeLyrics;
        ui.downloadRunning=DownloadService.running;
        ui.downloadPaused=DownloadService.paused;
        ui.downloadQueue=Prefs.get(activity).downloadQueue;
        Library.Song cur=ui.lib.now();
        ui.currentLocal=cur.demo()||!cur.files.isEmpty();
        ui.currentCached=!ui.currentLocal&&StreamCache.isCached(activity,cur);
        ui.currentCaching=media.downloads.busy(cur);
        ui.usb=media.usb.status;ui.lyricsLoading=media.lyricsLoading;
        if(lastSong!=cur){
            lastSong=cur;ui.lyricOffset=media.rack.sp.getInt("offset:"+cur.uid,0);
            lyricIdle=0;lyricFocus.setTarget(0f);ui.stage.jump();
        }

        ui.keyboardHeight=0;
        if(ui.tab==Navigation.SEARCH){
            WindowInsets insets=getRootWindowInsets();
            if(Build.VERSION.SDK_INT>=30&&insets!=null){
                ui.keyboardHeight=insets.getInsets(WindowInsets.Type.ime()).bottom/scale;
            }else{
                getWindowVisibleDisplayFrame(visibleFrame);
                ui.keyboardHeight=Math.max(0,getHeight()-visibleFrame.bottom)/scale;
            }
        }
        if(ui.resolvedPlayer()<=0 && !wide)brush.mist.hide();
        ui.draw(brush,getWidth()/scale,getHeight()/scale,head/scale,foot/scale);
        cv.restore();brush.cv=null;
        if(ui.light.moving() || brush.mist.fade.moving() || brush.artChanged)ensureAnimating();
        brush.artChanged=false;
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
        releaseRate();removeCallbacks(ambientTick);lastFrameNanos=0;
        removeCallbacks(longPressTask);
        removeCallbacks(hideWide);wideActive=false;
        tabLift.snap(0);tabSpring.snap(ui.navSlot());playerSpring.snap(ui.player?1:0);
        if(gesture==SLEEVE_DRAG)ui.collection.releaseSleeve(0,true);
        if(gesture==RACK_DRAG)dragRack.finishBrowse(0,true);
        if(gesture==SHELF_SEEK)ui.shelf.release(ui,true);
        clearPress();
        touchDown=false;gesture=0;seeking=false;longPressFired=false;
        if(choreographerActive){
            removeCallbacks(ambientTick);
            Choreographer.getInstance().removeFrameCallback(frameCallback);
            choreographerActive=false;
        }
        if(velocity!=null){velocity.recycle();velocity=null;}
        super.onDetachedFromWindow();
    }

    private void finishQueueMove(){
        dragRow=-1;
        if(activity.media!=null){
            activity.media.store();
            if(activity.media.ready&&!activity.media.switching){
                activity.media.handoff.cancel();activity.media.handoff.preload();
            }
        }
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(velocity==null)velocity=VelocityTracker.obtain();
        velocity.addMovement(event);
        float slopDp=Math.max(5f,touchSlop/Math.max(0.5f,scale));
        float x=event.getX()/scale,y=event.getY()/scale,dx=x-x0,dy=y-y0;
        boolean overlay=!ui.sheet.isEmpty();

        if(wideActive&&event.getActionMasked()!=MotionEvent.ACTION_MOVE)resetWide();
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                clearPress();
                ui.pressX=x;ui.pressY=y;
                interact();
                removeCallbacks(longPressTask);
                scroller.forceFinished(true);
                lyricIdle=0;
                lyricFocus.setTarget(0f);
                x0=x;y0=y;start=overlay?ui.sheetScroll:ui.scroll;key=ui.at(x,y);
                touchDown=true;
                longPressFired=false;
                gesture=0;
                // 以当前目标整数齿位为基准，确保连续快速滑动像齿轮一格格咬合绝不残留半张
                dragStartCard=Math.round(deckPosSpring.target);
                dragStartPos=deckPosSpring.value;
                if(key.startsWith("tab:")&&!overlay){
                    tabLift.setTarget(1);
                    lastTabX=x;lastTabTime=event.getEventTime();hovered=ui.navSlot();dragSpeed=0;
                }
                if("shelfSeek".equals(key)&&!overlay&&!ui.player){
                    gesture=SHELF_SEEK;ui.shelf.scrub(ui,x);invalidate();
                }else if(key.startsWith("moveQueue:")){
                    dragRow=Integer.parseInt(key.substring(10));gesture=9;
                    tickHaptic();
                }else if(key.startsWith("eq:")||key.equals("balance")||key.equals("crossfade")||key.equals("crossfeed")){
                    gesture=8;
                    adjustAudio(x,y);invalidate();
                }else if(key.equals("seek")){
                    ui.stage.jump();
                    gesture=3;seeking=true;
                    ui.position=(int)(ui.length*clamp((x-ui.seekStart)/Math.max(1,ui.seekEnd-ui.seekStart),1));
                    ensureAnimating();
                }else if("deck".equals(key)&&!overlay&&!ui.player&&ui.tab==0){
                    // 按下轻缩并启动零拖拽阻滞的长按换卡计时（一旦移动立刻取消，丝滑划卡）
                    ui.shimmerX=Spring.clamp((x-21)/Math.max(1f,ui.coverW),0f,1f);
                    cardScaleSpring.setResponse(0.18f,0.68f);
                    cardScaleSpring.setTarget(.974f);
                    postDelayed(longPressTask,460L);
                    ensureAnimating();
                }else if(!key.isEmpty()&&!key.equals("dismiss")){
                    // 所有按钮按压微缩
                    ui.pressedKey=key;
                    pressSpring.setResponse(0.15f,0.72f);
                    pressSpring.setTarget(ui.sound.reduceMotion?1f:"full".equals(key)?.985f:.93f);
                    invalidate();
                    ensureAnimating();
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if(requestedHz>0){removeCallbacks(idleRate);postDelayed(idleRate,750);}
                if(gesture==SHELF_SEEK){
                    ui.shelf.scrub(ui,x);invalidate();return true;
                }
                if(longPressFired)return true;
                if(gesture==0&&(Math.abs(dx)>slopDp||Math.abs(dy)>slopDp)){
                    removeCallbacks(longPressTask);
                    boolean onMiniBar=!overlay&&!ui.player&&y0>=ui.mini&&y0<ui.nav;
                    if("folder".equals(key))gesture=FOLDER_DRAG;
                    else if(Math.abs(dx)>Math.abs(dy)*(onMiniBar?0.72f:1.0f)){
                        if(!overlay&&(key.startsWith("plPlatform:")||key.equals("foldGroups")))gesture=PLATFORM_DRAG;
                        else if(!overlay&&key.startsWith("tab:"))gesture=TAB_DRAG;
                        else if(!overlay&&!ui.player&&ui.shelf.onRack(ui)&&ui.shelf.count(ui)>1
                                &&(key.startsWith("shelfCenter:")||key.startsWith("shelfPick:"))){
                            gesture=RACK_DRAG;dragRack=ui.shelf.rack(ui);dragRack.beginBrowse(ui,ui.shelf.count(ui));
                        }else if((overlay?"records".equals(ui.sheet):ui.tab==Navigation.SHELF&&!ui.player)&&ui.sleeves.size()>1
                                &&(key.startsWith("focusAlbum:")||key.startsWith("sleeve:")&&ui.collection.drawer.value<.1f)){
                            gesture=RACK_DRAG;dragRack=ui.collection;dragRack.beginBrowse(ui);
                        }else if((overlay?"records".equals(ui.sheet):ui.tab==Navigation.SHELF&&!ui.player)&&key.startsWith("sleeve:")
                                &&ui.collection.beginSleeve(ui,Integer.parseInt(key.substring(7))))gesture=SLEEVE_DRAG;
                        else if(!overlay&&!ui.player&&playerSpring.value<=.005f&&ui.tab==0&&y0>=ui.deckY-ui.scroll&&y0<ui.deckY+ui.coverH-ui.scroll&&y0<ui.mini&&y0>ui.top+58&&ui.lib.deck.size()>1){
                            gesture=1;
                            dragStartPos=deckPosSpring.value;
                            cardScaleSpring.setResponse(0.22f,0.78f);
                            cardScaleSpring.setTarget(0.985f);
                        }else if(!overlay&&(ui.player||onMiniBar)){
                            gesture=4;
                        }else gesture=6;
                    }else if(!overlay&&ui.player&&(ui.lyricsOpen||ui.w>ui.h)&&ui.stage.has(y0)&&(ui.w<=ui.h||x0>ui.w*.44f)){
                        gesture=7;start=ui.stage.offset();
                    }else if((!overlay&&(ui.player||onMiniBar||playerSpring.value>.005f))||(overlay&&!"settings".equals(ui.sheet)&&y0<ui.sheetY+80)){
                        gesture=5;
                        start=overlay?sheetSpring.value:playerSpring.value;
                    }else if(overlay||y0<ui.mini){
                        gesture=2;
                    }else gesture=6;
                    if(gesture!=0)clearPress();
                }
                if(gesture==PLATFORM_DRAG&&!ui.sound.reduceMotion)ui.platformDeck.drag(dx,ui.w);
                if(gesture==FOLDER_DRAG&&!ui.sound.reduceMotion)
                    folderSlide.snap(Spring.clamp((Math.abs(dx)>Math.abs(dy)?dx:dy)*.4f,-30,30));
                if(gesture==1){
                    // 灵敏齿轮棘轮跟手（0.62 卡片宽即满一齿，软钳制在 [-1, 1] 绝不乱叠）
                    float span=Math.max(150f,ui.coverW*0.62f);
                    float deltaCards=Spring.clamp(-dx/span,-1.0f,1.0f);
                    float nextPos=dragStartPos+deltaCards;
                    deckPosSpring.snap(nextPos);
                    ui.deckPos=nextPos;
                    ui.shimmerX=Spring.clamp(0.5f+dx/Math.max(1f,ui.coverW)*0.6f,0f,1f);
                    cardTiltSpring.setTarget(Spring.clamp(dx*0.014f,-3.2f,3.2f));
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
                    float slide=Spring.clamp(dx/Math.max(120f,ui.w*0.44f),-1f,1f);
                    trackSlideSpring.snap(slide);
                }
                if(gesture==TAB_DRAG){
                    float at=Studio.tabAt(x,ui.w);
                    long now=event.getEventTime();
                    float speed=(x-lastTabX)*1000/(Math.max(1,now-lastTabTime)*Navigation.span(ui.w));
                    dragSpeed=Spring.lerp(dragSpeed,Spring.clamp(speed,-14,14),.54f);
                    lastTabX=x;lastTabTime=now;
                    tabSpring.snap(at);
                    if(hovered!=Math.round(at)){
                        hovered=Math.round(at);
                        tickHaptic();
                    }
                }
                if(gesture==RACK_DRAG){
                    int before=Math.round(dragRack.rack.value);
                    dragRack.browse(dx);
                    if(Math.round(dragRack.rack.value)!=before)tickHaptic();
                }
                if(gesture==SLEEVE_DRAG)ui.collection.dragSleeve(dx,ui.w);
                if(gesture==5){
                    if(!overlay){
                        float prog=Spring.clamp(start-dy/Math.max(1,ui.h*.61f),0,1);
                        playerSpring.snap(prog);
                    }else if(overlay){
                        float prog=Spring.clamp(start-Math.max(-24f,dy)/320f,0.02f,1.05f);
                        sheetSpring.snap(prog);
                    }
                }
                if(gesture==9&&dragRow>=0&&dragRow<ui.lib.queue.size()){
                    int to=Math.max(0,Math.min(ui.lib.queue.size()-1,dragRow+Math.round(dy/66)));
                    if(to!=dragRow){
                        ui.lib.queue.add(to,ui.lib.queue.remove(dragRow));ui.lib.queueVersion++;
                        if(activity.media!=null&&activity.media.playing&&!activity.media.switching)activity.media.handoff.cancel();
                        y0+=(to-dragRow)*66;dragRow=to;
                        tickHaptic();
                        invalidate();
                    }
                }
                if(gesture==7)ui.stage.move(start,dy);
                if(gesture==8)adjustAudio(x,y);
                if(seeking)ui.position=(int)(ui.length*clamp((x-ui.seekStart)/Math.max(1,ui.seekEnd-ui.seekStart),1));
                ensureAnimating();
                return true;

            case MotionEvent.ACTION_UP:{
                removeCallbacks(longPressTask);
                if(longPressFired){longPressFired=false;if(velocity!=null)velocity.clear();return true;}
                if(key==null||!key.equals(ui.at(x,y)))clearPress();
                ui.pressReleased=true;
                invalidate();
                final int finishedGesture=gesture;
                final boolean wasSeeking=seeking;
                // 必须在派发任何动作前立刻释放 touchDown 与 gesture，防止弹簧在松手后被锁死卡在半路
                touchDown=false;
                gesture=0;
                seeking=false;

                velocity.computeCurrentVelocity(1000);
                float vxDp=velocity.getXVelocity()/Math.max(0.5f,scale);
                float vyDp=velocity.getYVelocity()/Math.max(0.5f,scale);
                velocity.clear();

                // 卡片松手 Q 弹回弹（缩一下 → 弹一下）
                cardScaleSpring.setResponse(.31f,.93f);
                cardScaleSpring.setTarget(1f);
                cardTiltSpring.setTarget(0f);

                // 按钮松手 Q 弹回弹
                pressSpring.setResponse(0.20f,0.56f);
                pressSpring.setTarget(1f);

                tabLift.setTarget(0);
                if(finishedGesture==PLATFORM_DRAG){
                    int destination=ui.platformDeck.destination(ui.playlistPlatform,dx,vxDp,ui.w);
                    ui.platformDeck.release(ui.sound.reduceMotion);
                    if(destination!=ui.playlistPlatform){
                        activity.act("plPlatform:"+destination);
                        tickHaptic();
                    }
                }
                if(finishedGesture==FOLDER_DRAG){
                    float distance=Math.abs(dx)>Math.abs(dy)?dx:dy;
                    if(Math.abs(distance)>=24){
                        activity.act(distance<0?"cycleFolder:1":"cycleFolder:-1");
                        folderSlide.snap(distance<0?20:-20);
                        tickHaptic();
                    }
                    folderSlide.setTarget(0);
                }
                if(finishedGesture==TAB_DRAG){
                    int target=Math.round(Studio.tabAt(x,ui.w));
                    tabSpring.velocity=Spring.clamp(vxDp/Navigation.span(ui.w),-7,7);
                    if(!overlay&&(target!=ui.navSlot()||ui.tab==1||ui.tab==3))activity.act("tab:"+target);
                    tabSpring.setTarget(ui.navSlot());
                }
                if(finishedGesture==SHELF_SEEK){
                    if(ui.shelf.preview>=0)ui.shelf.scrub(ui,x);
                    ui.shelf.release(ui,Math.abs(dy)>64||overlay||ui.player);
                    invalidate();
                }
                if(finishedGesture==RACK_DRAG)dragRack.finishBrowse(vxDp,false);
                if(finishedGesture==SLEEVE_DRAG)ui.collection.releaseSleeve(vxDp,false);
                if(finishedGesture==0&&key!=null&&key.equals(ui.at(x,y))){
                    performClick();
                    boolean tick=InteractionKit.tickForTap(ui,key);
                    activity.act(key);
                    if(tick)tickHaptic();
                }
                if(finishedGesture==1){
                    int step=Spring.gearStep(dx,vxDp,28f,180f);
                    int targetCard=dragStartCard+step;
                    deckPosSpring.settleCard(targetCard,-vxDp/Math.max(150f,ui.coverW*.62f));
                    if(step!=0)tickHaptic();
                    ui.index=wrapDeck(targetCard);
                }
                if(finishedGesture==2){
                    overscrollSpring.setTarget(0f);
                    int maxS=(int)(overlay?ui.sheetMax:ui.maxScroll);
                    int curS=(int)(overlay?ui.sheetScroll:ui.scroll);
                    int vyClamped=(int)Spring.clamp(-vyDp,-3400f,3400f);
                    if(Math.abs(vyClamped)>180)scroller.fling(0,curS,0,vyClamped,0,0,0,maxS);
                }
                if(finishedGesture==9)finishQueueMove();
                if(finishedGesture==7)ui.stage.release(vyDp);
                if(finishedGesture==8&&activity.media!=null)activity.media.soundChanged();
                if(wasSeeking&&activity.media!=null){ui.stage.jump();activity.media.seek(ui.position);sampleAt=0;}
                if(finishedGesture==4){
                    int step=Spring.gearStep(dx,vxDp,26f,180f);
                    if(step!=0){
                        tickHaptic();
                        activity.act(step>0?"next":"prev");
                    }else{
                        trackSlideSpring.setResponse(0.24f,0.88f);
                        trackSlideSpring.setTarget(0f);
                    }
                }
                if(finishedGesture==5){
                    if(overlay){
                        if(dy>72f||vyDp>480f)activity.handleBack();
                    }else{
                        boolean expand=Studio.expand(playerSpring.value,dy,vyDp);
                        if(ui.player!=expand)tickHaptic();
                        ui.player=expand;
                        playerSpring.velocity=Spring.clamp(-vyDp/Math.max(1,ui.h*.61f),-4,4);
                    }
                    syncTargets();
                }
                ensureAnimating();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                clearPress();
                invalidate();
                if(gesture==PLATFORM_DRAG)ui.platformDeck.release(ui.sound.reduceMotion);
                if(gesture==SHELF_SEEK)ui.shelf.release(ui,true);
                folderSlide.setTarget(0);
                tabLift.setTarget(0);
                if(gesture==SLEEVE_DRAG)ui.collection.releaseSleeve(0,true);
                if(gesture==RACK_DRAG)dragRack.finishBrowse(0,true);
                if(gesture==9)finishQueueMove();
                if(gesture==7)ui.stage.release(0);
                if(gesture==8&&activity.media!=null)activity.media.soundChanged();
                removeCallbacks(longPressTask);
                longPressFired=false;
                touchDown=false;
                gesture=0;
                seeking=false;
                if(velocity!=null)velocity.clear();
                pressSpring.setResponse(0.20f,0.58f);
                pressSpring.setTarget(1f);
                cardScaleSpring.setTarget(1f);
                cardTiltSpring.setTarget(0f);
                trackSlideSpring.setTarget(0f);
                overscrollSpring.setTarget(0f);
                deckPosSpring.settleCard(dragStartCard,0);
                ui.index=wrapDeck(dragStartCard);
                syncTargets();
                return true;
            default:return true;
        }
    }
}
