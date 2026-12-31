package studio.flow;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.view.*;

/** A non-interactive overlay, never a splash Activity or a condition on first draw. */
final class LaunchMark extends View {
    static final int DURATION=460;
    private static boolean seen;
    private final Drawable wave,eyes;
    private final Paint pen=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final PathMeasure length;
    private final Path segment=new Path(),reveal=new Path();
    private long first=-1,elapsed;
    private int draws;
    private boolean done;
    private final Runnable remove=()->{
        if(getParent() instanceof ViewGroup)((ViewGroup)getParent()).removeView(this);
    };

    static LaunchMark attach(Main owner,Bundle state){
        boolean cold=!seen;
        seen=true;
        Intent launch=owner.getIntent();
        if(!cold||state!=null||launch==null||!Intent.ACTION_MAIN.equals(launch.getAction())
            ||!launch.hasCategory(Intent.CATEGORY_LAUNCHER)||!ValueAnimator.areAnimatorsEnabled()
            ||owner.getSharedPreferences("sound-v1",0).getBoolean("reduce",false))return null;
        LaunchMark mark=new LaunchMark(owner);
        owner.root.addView(mark);
        if(Build.VERSION.SDK_INT>=31)Api31.exit(owner,mark);
        return mark;
    }
    private static final class Api31 {
        static void exit(Main activity,LaunchMark mark){
            activity.getSplashScreen().setOnExitAnimationListener(v->{
                v.remove();
                activity.getSplashScreen().clearOnExitAnimationListener();
                mark.postInvalidateOnAnimation();
            });
        }
    }
    private Drawable asset(String name){
        int id=getResources().getIdentifier(name,"drawable",getContext().getPackageName());
        Drawable d=getContext().getDrawable(id).mutate();
        d.setBounds(0,0,1254,1254);return d;
    }
    LaunchMark(Main owner){
        super(owner);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        wave=asset("mark_wave");eyes=asset("mark_eyes");
        // This centreline only controls the moving reveal mask. The actual
        // outline and eyes come from the same traced paths as the launcher.
        Path p=new Path();
        p.moveTo(133,714);p.lineTo(247,714);
        p.cubicTo(304,709,313,823,339,878);
        p.cubicTo(351,883,349,570,410,401);
        p.cubicTo(438,296,448,409,520,532);
        p.cubicTo(560,596,591,466,627,466);
        p.cubicTo(662,466,694,596,733,532);
        p.cubicTo(804,409,816,296,844,401);
        p.cubicTo(905,570,903,883,915,878);
        p.cubicTo(941,823,950,709,1007,714);p.lineTo(1120,714);
        length=new PathMeasure(p,false);
        pen.setStyle(Paint.Style.STROKE);pen.setStrokeWidth(92);
        pen.setStrokeCap(Paint.Cap.ROUND);pen.setStrokeJoin(Paint.Join.ROUND);
    }
    private static float smooth(float f){
        f=Math.max(0,Math.min(1,f));return f*f*(3-2*f);
    }
    // The instrumentation renders deterministic samples through this same path.
    void render(Canvas c,int w,int h,float density,long t){
        int alpha=Math.round(255*(1-smooth((t-345)/115f)));
        if(alpha<=0)return;
        c.drawColor((alpha<<24)|0x00020f);
        float scale=Math.min(128*density,Math.min(w,h)*.48f)/1254f;
        c.save();c.translate(w*.5f,h*.5f);c.scale(scale,scale);c.translate(-627,-627);
        if(t<215){
            wave.setAlpha(48);wave.draw(c);
            segment.rewind();reveal.rewind();
            length.getSegment(0,length.getLength()*smooth(t/215f),segment,true);
            pen.getFillPath(segment,reveal);
            c.save();c.clipPath(reveal);wave.setAlpha(255);wave.draw(c);c.restore();
        }else{wave.setAlpha(alpha);wave.draw(c);}
        if(t>176){
            float appear=smooth((t-176)/60f);
            float blink=smooth((t-250)/38f)-smooth((t-288)/55f);
            c.scale(1,Math.max(.05f,appear*(1-.85f*blink)),627,711.5f);
            eyes.setAlpha(Math.round(appear*alpha));eyes.draw(c);
        }
        c.restore();
    }
    @Override protected void onDraw(Canvas c){
        if(done)return;
        // The first frame timestamp can predate service binding, layout and
        // shader compilation by hundreds of milliseconds. Let the home view
        // submit its first frame before spending the short reveal interval.
        Main owner=(Main)getContext();
        if(first<0){
            render(c,getWidth(),getHeight(),getResources().getDisplayMetrics().density,0);
            if(owner.canvas!=null&&owner.canvas.isLaidOut()){
                postOnAnimation(()->{
                    if(done||first>=0)return;
                    first=SystemClock.uptimeMillis();
                    invalidate();
                });
            }
            return;
        }
        long t=Math.max(0,getDrawingTime()-first);
        elapsed=t;draws++;
        if(t>=DURATION||!ValueAnimator.areAnimatorsEnabled()){finish();return;}
        render(c,getWidth(),getHeight(),getResources().getDisplayMetrics().density,t);
        postInvalidateOnAnimation();
    }
    void finish(){
        if(done)return;
        done=true;
        setVisibility(GONE);
        post(remove);
    }
    @Override public boolean onTouchEvent(MotionEvent e){finish();return false;}
}
