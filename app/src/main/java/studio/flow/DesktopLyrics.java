package studio.flow;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.WindowManager.LayoutParams;
import android.widget.*;
import android.text.TextUtils;

/** A single service-owned, line-scheduled overlay. No independent player or lyric fetch. */
final class DesktopLyrics implements SharedPreferences.OnSharedPreferenceChangeListener {
    final Playback host;
    final SharedPreferences prefs;
    private final WindowManager wm;
    private final LayoutParams params=new LayoutParams(LayoutParams.WRAP_CONTENT,LayoutParams.WRAP_CONTENT,
        LayoutParams.TYPE_APPLICATION_OVERLAY,LayoutParams.FLAG_NOT_FOCUSABLE|LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT);
    private final Runnable tick=this::sync;
    private boolean inside=true,closed,watching;
    LinearLayout panel;
    Caption caption;
    LinearLayout controls;
    private final Runnable collapse=()->{if(controls!=null)controls.setVisibility(View.GONE);};
    private final AppOpsManager.OnOpChangedListener permission;
    private final BroadcastReceiver screen=new BroadcastReceiver(){
        public void onReceive(Context c,Intent i){sync();}
    };
    DesktopLyrics(Playback p){
        host=p;wm=p.getSystemService(WindowManager.class);prefs=p.getSharedPreferences("desktopLyrics",0);
        params.gravity=Gravity.TOP|Gravity.LEFT;
        permission=(op,pkg)->p.main.post(()->{
            if(closed)return;
            if(!Settings.canDrawOverlays(p))prefs.edit().putBoolean("enabled",false).putBoolean("locked",false).apply();
            sync();
        });
        if(!Settings.canDrawOverlays(p))prefs.edit().putBoolean("enabled",false).putBoolean("locked",false).apply();
        prefs.registerOnSharedPreferenceChangeListener(this);
        watch();
    }
    private void watch(){
        boolean on=prefs.getBoolean("enabled",false)&&!closed;
        if(watching==on)return;
        watching=on;
        AppOpsManager ops=host.getSystemService(AppOpsManager.class);
        if(on){
            IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_OFF);
            filter.addAction(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_USER_PRESENT);
            if(Build.VERSION.SDK_INT>=33)host.registerReceiver(screen,filter,Context.RECEIVER_NOT_EXPORTED);
            else host.registerReceiver(screen,filter);
            ops.startWatchingMode(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,host.getPackageName(),permission);
        }else{
            host.unregisterReceiver(screen);ops.stopWatchingMode(permission);
        }
    }
    public void onSharedPreferenceChanged(SharedPreferences p,String k){
        if("x".equals(k)||"y".equals(k))return;
        watch();hide();sync();
        if(k==null||"enabled".equals(k)||"locked".equals(k)){
            needsPermission=false;
            host.lyricStateChanged();
        }
    }
    static final String ACTION="studio.flow.action.DESKTOP_LYRICS";
    boolean needsPermission;
    int state(){
        return !prefs.getBoolean("enabled",false)?0:
            prefs.getBoolean("locked",false)?2:1;
    }
    void toggle(boolean fromCard){
        int before=state();
        if(before==0&&!Settings.canDrawOverlays(host)){
            needsPermission=true;
            host.tip("请点播放卡片打开商隐音乐，允许显示在其他应用上层");
            host.refresh();
            return;
        }
        needsPermission=false;
        boolean enable=before==0||(fromCard&&before==2);
        prefs.edit().putBoolean("enabled",enable).putBoolean("locked",false).apply();
    }
    void lock(){
        if(state()!=0)prefs.edit().putBoolean("locked",state()!=2).apply();
    }
    void inside(boolean visible){inside=visible;sync();}
    void close(){closed=true;prefs.unregisterOnSharedPreferenceChangeListener(this);watch();hide();}
    private void hide(){
        host.main.removeCallbacks(tick);host.main.removeCallbacks(collapse);
        if(panel!=null)try{wm.removeViewImmediate(panel);}catch(RuntimeException ignored){}
        panel=null;caption=null;controls=null;
    }
    void sync(){
        host.main.removeCallbacks(tick);
        Lyrics.Sheet sheet=host.activeLyrics;
        if(closed||inside||!watching||!host.ready||host.guide||sheet.isEmpty()||!sheet.synced
            ||!Settings.canDrawOverlays(host)||!host.getSystemService(PowerManager.class).isInteractive()
            ||host.getSystemService(KeyguardManager.class).isKeyguardLocked()){hide();return;}
        int ms=host.pos()+host.rack.sp.getInt("offset:"+host.lib.now().uid,0);
        int i=sheet.indexAt(ms);
        if(i<0||sheet.lines.get(i).text.trim().isEmpty())hide();
        else try{
            if(panel==null)create();
            caption.show(sheet.lines.get(i).text,i+1<sheet.lines.size()?sheet.lines.get(i+1).text:"",host.playing);
        }catch(RuntimeException unavailable){hide();return;}
        if(host.playing&&!host.buffering&&i+1<sheet.lines.size())
            host.main.postDelayed(tick,Math.max(60L,(long)sheet.lines.get(i+1).timeMs-ms));
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private Point size(){Point p=new Point();wm.getDefaultDisplay().getSize(p);return p;}
    private void place(){
        if(panel==null)return;
        Point p=size();
        params.width=Math.min(dp(420),(int)(p.x*.89f));
        params.x=Math.round(Math.max(0,p.x-params.width)*prefs.getFloat("x",.5f));
        params.y=Math.round(Math.max(0,p.y-dp(162))*prefs.getFloat("y",.28f));
        try{wm.updateViewLayout(panel,params);}catch(RuntimeException denied){hide();}
    }
    private void create(){
        panel=new LinearLayout(host){
            @Override protected void onConfigurationChanged(android.content.res.Configuration c){
                super.onConfigurationChanged(c);post(DesktopLyrics.this::place);
            }
        };
        panel.setOrientation(LinearLayout.VERTICAL);
        caption=new Caption(host,prefs);panel.addView(caption,-1,-2);
        controls=new LinearLayout(host);controls.setGravity(Gravity.CENTER);
        panel.addView(controls,-1,dp(44));controls.setVisibility(View.GONE);
        for(String label:new String[]{"拖动歌词","锁定","关闭"}){
            TextView button=new TextView(host);button.setGravity(Gravity.CENTER);button.setText(label);
            button.setTextColor(Color.WHITE);button.setBackgroundColor(0x990e151f);
            controls.addView(button,new LinearLayout.LayoutParams(0,-1,1));
            if(label.equals("锁定"))button.setOnClickListener(v->{
                Toast.makeText(host,"已锁定，点媒体卡片的「词」或播放菜单解锁",Toast.LENGTH_SHORT).show();
                prefs.edit().putBoolean("locked",true).apply();
            });
            if(label.equals("关闭"))button.setOnClickListener(v->prefs.edit().putBoolean("enabled",false).apply());
        }
        View.OnTouchListener drag=new View.OnTouchListener(){
            float x,y;int startX,startY;boolean moved;
            public boolean onTouch(View v,MotionEvent e){
                float dx=e.getRawX()-x,dy=e.getRawY()-y;
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:
                        x=e.getRawX();y=e.getRawY();startX=params.x;startY=params.y;moved=false;
                        host.main.removeCallbacks(collapse);break;
                    case MotionEvent.ACTION_MOVE:
                        if(!moved&&Math.hypot(dx,dy)<dp(5))break;
                        moved=true;Point p=size();
                        params.x=Lyrics.clampOverlay(startX+Math.round(dx),p.x-params.width);
                        params.y=Lyrics.clampOverlay(startY+Math.round(dy),p.y-dp(162));
                        if(panel!=null)try{wm.updateViewLayout(panel,params);}catch(RuntimeException denied){hide();}
                        break;
                    case MotionEvent.ACTION_UP:
                        if(moved){
                            Point bounds=size();
                            prefs.edit().putFloat("x",params.x/(float)Math.max(1,bounds.x-params.width))
                                .putFloat("y",params.y/(float)Math.max(1,bounds.y-dp(162))).apply();
                        }else if(controls!=null)controls.setVisibility(View.VISIBLE);
                        host.main.postDelayed(collapse,3000);break;
                    case MotionEvent.ACTION_CANCEL:host.main.post(collapse);break;
                }
                return true;
            }
        };
        caption.setOnTouchListener(drag);controls.getChildAt(0).setOnTouchListener(drag);
        boolean locked=prefs.getBoolean("locked",false);
        params.flags=LayoutParams.FLAG_NOT_FOCUSABLE|LayoutParams.FLAG_NOT_TOUCH_MODAL|
            (locked?LayoutParams.FLAG_NOT_TOUCHABLE:0);
        params.alpha=locked?.75f:1f;
        wm.addView(panel,params);place();
    }

    static final class Caption extends View {
        private final SharedPreferences sp;
        private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
        private String current="",next="";
        private final float density;
        Caption(Context c,SharedPreferences p){super(c);sp=p;density=getResources().getDisplayMetrics().density;}
        void show(String a,String b,boolean animate){
            if(current.equals(a)&&next.equals(b))return;
            current=a;next=b;setContentDescription(a);invalidate();
            if(animate&&android.animation.ValueAnimator.areAnimatorsEnabled()){
                animate().cancel();setAlpha(.58f);setTranslationY(3*density);
                animate().alpha(1).translationY(0).setDuration(155).start();
            }
        }
        private float font(){return density*sp.getInt("size",20);}
        @Override protected void onMeasure(int w,int h){
            setMeasuredDimension(MeasureSpec.getSize(w),Math.round(font()*(sp.getBoolean("two",true)?2.55f:1.42f)+10*density));
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight(),f=font();
            ink.reset();ink.setAntiAlias(true);
            ink.setColor(Color.argb(sp.getInt("background",4)*255/100,8,14,24));
            c.drawRoundRect(0,0,w,h,14*density,14*density,ink);
            ink.setTextAlign(Paint.Align.CENTER);
            ink.setTypeface(Typeface.create(Typeface.SANS_SERIF,sp.getInt("weight",600),false));
            boolean two=sp.getBoolean("two",true);
            drawLine(c,current,w/2,two?h*.35f:h/2,f,true);
            if(two)drawLine(c,next,w/2,h*.76f,f*.79f,false);
        }
        private void drawLine(Canvas c,String s,float x,float y,float f,boolean primary){
            ink.setTextSize(f);ink.setShader(null);ink.clearShadowLayer();
            float width=Math.max(1,getWidth()-20*density);
            if(ink.measureText(s)>width)ink.setTextSize(Math.max(12*density,f*width/ink.measureText(s)));
            String line=TextUtils.ellipsize(s,new android.text.TextPaint(ink),width,TextUtils.TruncateAt.END).toString();
            float baseline=y-(ink.ascent()+ink.descent())*.5f;
            if(sp.getBoolean("stroke",false)){
                ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(2*density);ink.setColor(0xaa000000);
                c.drawText(line,x,baseline,ink);
            }
            ink.setStyle(Paint.Style.FILL);
            ink.setColor(primary?sp.getInt("color",Color.WHITE):0xbfd7dce4);
            if(primary&&sp.getBoolean("gradient",false))ink.setShader(new LinearGradient(0,0,getWidth(),0,
                ink.getColor(),sp.getInt("end",0xff99cafa),Shader.TileMode.CLAMP));
            if(sp.getBoolean("shadow",true))ink.setShadowLayer(2*density,0,density,0xaa000000);
            c.drawText(line,x,baseline,ink);
        }
    }
}
