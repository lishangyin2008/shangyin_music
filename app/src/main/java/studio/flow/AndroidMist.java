package studio.flow;

import android.graphics.*;
import android.os.*;
import java.lang.ref.WeakReference;
import java.util.concurrent.*;

/** One running and one pending sleeve, independent of network and audio pools. */
final class AndroidMist {
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(0,1,10,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(1),new ThreadPoolExecutor.DiscardOldestPolicy());
    private final Handler main=new Handler(Looper.getMainLooper());
    private final RectF dst=new RectF();
    private final Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    private final Runnable redraw;
    private static final class Entry extends WeakReference<Bitmap> {
        final int tile;
        Bitmap texture;
        Entry(Bitmap source,int tile){super(source);this.tile=tile;}
        boolean matches(Bitmap b,int id){return tile==id&&get()==b;}
    }
    private final Entry[] cache=new Entry[8];
    private int cursor;
    private Entry wanted;
    final CoverMist<Bitmap> fade=new CoverMist<>();

    AndroidMist(Runnable redraw){this.redraw=redraw;}
    private void request(Bitmap b,int id){
        if(b==null){wanted=null;return;}
        if(wanted!=null&&wanted.matches(b,id))return;
        for(Entry hit:cache)if(hit!=null&&hit.matches(b,id)){wanted=hit;return;}
        Entry job=new Entry(b,id);
        wanted=job;
        worker.execute(()->{
            Bitmap result=null;
            try{
                int n=CoverMist.N;
                int w=b.getWidth(),h=b.getHeight(),x0=0,y0=0;
                if(id>=0){w/=2;h/=2;x0=w*(id%2);y0=h*(id/2);}
                int[] pixels=new int[n*n];
                for(int y=0;y<n;y++)for(int x=0;x<n;x++)
                    pixels[y*n+x]=b.getPixel(x0+(2*x+1)*w/(2*n),y0+(2*y+1)*h/(2*n));
                result=Bitmap.createBitmap(CoverMist.soften(pixels),n,n,Bitmap.Config.ARGB_8888);
            }catch(IllegalArgumentException|IllegalStateException ignored){ /* unreadable art */ }
            Bitmap ready=result;
            main.post(()->{
                if(wanted!=job)return;
                job.texture=ready;
                if(ready!=null)cache[cursor++ & 7]=job;
                redraw.run();
            });
        });
    }
    void hide(){wanted=null;fade.bind(null,true);}
    void draw(Canvas cv,Bitmap source,int tile,boolean still,float alpha,float w,float h){
        request(source,tile);
        fade.bind(wanted==null?null:wanted.texture,still);
        dst.set(0,0,w,h);
        float remaining=1;
        // Convert desired weights to src-over alpha in reverse drawing order.
        float total=0;
        for(int i=0;i<4;i++)total+=fade.weight(i)*alpha;
        remaining-=total;
        for(int i=0;i<4;i++){
            float a=fade.weight(i)*alpha;
            remaining+=a;
            if(a<=0)continue;
            paint.setAlpha(Math.min(255,Math.round(255*a/remaining)));
            cv.drawBitmap(fade.layer(i),null,dst,paint);
        }
    }
}
