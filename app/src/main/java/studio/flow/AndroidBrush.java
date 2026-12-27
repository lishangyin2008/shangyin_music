package studio.flow;
import android.graphics.*;
import android.text.*;
import android.content.Context;
import android.util.LruCache;
import java.util.HashMap;
import java.io.*;

final class AndroidBrush extends Brush {
    Canvas cv;
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final TextPaint tp=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    final HashMap<String,Path> cache=new HashMap<>();
    final LruCache<Bitmap,BitmapShader> shaderCache=new LruCache<>(24);
    final Path clipper=new Path();
    final Bitmap covers;
    final BitmapShader shader;
    final Matrix matrix=new Matrix();
    final Library lib;
    AndroidBrush(Context ctx,Library l){
        lib=l;
        try(InputStream in=ctx.getAssets().open("covers.png")){covers=BitmapFactory.decodeStream(in);}
        catch(IOException e){throw new IllegalStateException(e);}
        shader=new BitmapShader(covers,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    void save(){cv.save();}
    void saveAlpha(float x,float y,float w,float h,float alpha){
        int a=Math.max(0,Math.min(255,Math.round(alpha*255f)));
        if(a>=253){cv.save();return;}
        cv.saveLayerAlpha(x,y,x+w,y+h,a);
    }
    void restore(){cv.restore();}
    void translate(float dx,float dy){cv.translate(dx,dy);}
    void scale(float sx,float sy,float cx,float cy){cv.scale(sx,sy,cx,cy);}
    void rotate(float d,float x,float y){cv.rotate(d,x,y);}
    void clip(float x,float y,float w,float h,float r){
        if(r<=0){cv.clipRect(x,y,x+w,y+h);return;}
        clipper.rewind();clipper.addRoundRect(x,y,x+w,y+h,r,r,Path.Direction.CW);cv.clipPath(clipper);
    }
    void paint(int c,float weight){
        p.setColor(c);p.setShader(null);
        p.setStyle(weight==0?Paint.Style.FILL:Paint.Style.STROKE);p.setStrokeWidth(weight);
    }
    void fill(float x,float y,float w,float h,float r,int c){paint(c,0);cv.drawRoundRect(x,y,x+w,y+h,r,r,p);}
    void edge(float x,float y,float w,float h,float r,float t,int c){paint(c,t);cv.drawRoundRect(x,y,x+w,y+h,r,r,p);}
    void edgeDiag(float x,float y,float w,float h,float r,float t,int a,int b){
        if(w<=0||h<=0)return;
        paint(-1,t);p.setShader(new LinearGradient(x,y,x+w,y+h,a,b,Shader.TileMode.CLAMP));
        cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void glow(float x,float y,float r,int c){
        if(r<=0||(c>>>24)==0)return;
        paint(-1,0);p.setShader(new RadialGradient(x,y,r,c,c&0xffffff,Shader.TileMode.CLAMP));cv.drawCircle(x,y,r,p);
    }
    void gradient(float x,float y,float w,float h,float r,int a,int b){
        if(w<=0||h<=0)return;
        paint(-1,0);p.setShader(new LinearGradient(x,y,x,y+h,a,b,Shader.TileMode.CLAMP));
        cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void gradientDiag(float x,float y,float w,float h,float r,int a,int b){
        if(w<=0||h<=0)return;
        paint(-1,0);p.setShader(new LinearGradient(x,y,x+w,y+h,a,b,Shader.TileMode.CLAMP));
        cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void art(int id,float x,float y,float w,float h,float r){
        BitmapShader image=shader;
        if(id<0){
            Bitmap b=Files.art.get(lib.songs.get(-id-1));
            if(b==null){
                gradient(x,y,w,h,r,0xff39548d,0xff202245);
                float size=Math.min(w,h)*.36f;path(Icons.MUSIC,x+(w-size)/2,y+(h-size)/2,size,Math.max(1.6f,size/12),-1);return;
            }
            float factor=Math.max(w/b.getWidth(),h/b.getHeight());
            matrix.setScale(factor,factor);matrix.postTranslate(x+(w-b.getWidth()*factor)/2,y+(h-b.getHeight()*factor)/2);
            BitmapShader cached=shaderCache.get(b);
            if(cached==null){cached=new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);shaderCache.put(b,cached);}
            image=cached;
        }else{
            float half=covers.getWidth()/2f,k=Math.max(w,h)/(half-6f);
            matrix.setScale(k,k);matrix.postTranslate(x+w/2-k*half*(id%2+.5f),y+h/2-k*half*(id/2+.5f));
        }
        image.setLocalMatrix(matrix);paint(-1,0);p.setShader(image);cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void path(String d,float x,float y,float size,float t,int color){
        Path shape=cache.get(d);
        if(shape==null){
            Path path=new Path();
            Brush.trace(d,new Pen(){
                public void move(float x,float y){path.moveTo(x,y);}
                public void line(float x,float y){path.lineTo(x,y);}
                public void cubic(float a,float b,float c,float d,float e,float f){path.cubicTo(a,b,c,d,e,f);}
                public void close(){path.close();}
            });
            shape=path;cache.put(d,shape);
        }
        save();cv.translate(x,y);cv.scale(size/24,size/24);
        paint(color,t*24/size);cv.drawPath(shape,p);restore();
    }
    void text(String s,float x,float y,float size,boolean bold,int c,int align,float width){
        if(width<1||(c>>>24)==0)return;
        tp.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);tp.setTextSize(size);tp.setColor(c);
        tp.setTextAlign(align==0?Paint.Align.LEFT:align==1?Paint.Align.CENTER:Paint.Align.RIGHT);
        CharSequence text=TextUtils.ellipsize(s,tp,width,TextUtils.TruncateAt.END);
        cv.drawText(text.toString(),x,y-(tp.ascent()+tp.descent())*.5f,tp);
    }
}
