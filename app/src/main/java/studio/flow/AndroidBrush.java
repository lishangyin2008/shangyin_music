package studio.flow;
import android.graphics.*;
import android.text.*;
import android.content.Context;
import android.util.LruCache;
import java.util.HashMap;
import java.io.*;

final class AndroidBrush extends Brush {
    Canvas cv;
    AndroidMist mist;
    @Override void mist(Studio u,float opacity){
        Library.Song s=lib.now();
        mist.draw(cv,s.art<0?Files.art.get(s):covers,Math.max(-1,s.art),u.sound.reduceMotion,opacity,u.w,u.h);
    }
    boolean artChanged;
    private Dock31 dock;
    @Override boolean beginDock(float w,float h,float mini){
        if(dockBlur<=0||android.os.Build.VERSION.SDK_INT<31||!cv.isHardwareAccelerated()||mini<12)return false;
        if(dock==null||dock.amount!=dockBlur)dock=new Dock31(dockBlur);
        cv=dock.begin(cv,w,h,mini);
        return true;
    }
    @Override boolean lensHighlightsLimited(){return dock!=null && dock.limited;}
    @Override void endDock(){
        if(android.os.Build.VERSION.SDK_INT>=31)cv=dock.finish();
    }

    // Replay one vector display list. Only the band behind the two controls needs an effect layer.
    private static final class Dock31 {
        boolean limited;
        final float amount;
        Dock31(float amount){this.amount=amount;}
        private final RenderNode scene=new RenderNode("Page"),band=new RenderNode("Dock");
        private final Path mask=new Path();
        private Canvas parent;
        private float width,offset;
        Canvas begin(Canvas canvas,float w,float h,float mini){
            parent=canvas;
            offset=mini-12;
            int cols=(int)Math.ceil(w);
            if(w!=width){
                width=w;
                mask.reset();
                mask.addRoundRect(14,12,w-14,72,26,26,Path.Direction.CW);
                mask.addRoundRect(14,83,w-14,145,31,31,Path.Direction.CW);
                band.setPosition(0,0,cols,158);
                RenderEffect blur=RenderEffect.createBlurEffect(5*amount,5*amount,Shader.TileMode.CLAMP);
                RenderEffect effect=blur;
                limited=false;
                if(android.os.Build.VERSION.SDK_INT>=33){
                    try { effect=Lens33.create(w,blur); limited=true; }
                    catch(RuntimeException unavailable){android.util.Log.w("FlowGlass","Using blur fallback");}
                }
                band.setRenderEffect(effect);
            }
            scene.setPosition(0,0,cols,(int)Math.ceil(h));
            return scene.beginRecording();
        }
        Canvas finish(){
            scene.endRecording();
            Canvas canvas=parent;parent=null;
            canvas.drawRenderNode(scene);
            Canvas strip=band.beginRecording();
            strip.translate(0,-offset);strip.drawRenderNode(scene);
            band.endRecording();
            canvas.save();canvas.translate(0,offset);canvas.clipPath(mask);
            canvas.drawRenderNode(band);
            canvas.restore();
            return canvas;
        }
    }
    private static final class Lens33 {
        // True rounded-rect SDF refraction + subtle normal-weighted chromatic dispersion + rim highlight.
        // Inspired by QWEA0/Liquid-Glass-Android (MIT) and Apple HIG material restraint; keeps "AGSL ready" log.
        private static final String LENS=
            "uniform shader src;uniform float width;"+
            "float sdRoundBox(float2 p,float2 b,float r){"+
            "float2 q=abs(p)-b+r;return length(max(q,0.0))+min(max(q.x,q.y),0.0)-r;}"+
            "half4 main(float2 p){"+
            "bool top=p.y<77.0;"+
            "float r=top?26.0:31.0;"+
            "float2 center=float2(width*0.5,top?42.0:114.0);"+
            "float2 halfSize=float2(max(20.0,width*0.5-14.0),top?30.0:31.0);"+
            "float2 rel=p-center;"+
            "float d=sdRoundBox(rel,halfSize,r);"+
            "float2 e=float2(1.0,0.0);"+
            "float2 grad=float2(sdRoundBox(rel+e.xy,halfSize,r)-sdRoundBox(rel-e.xy,halfSize,r),"+
            "sdRoundBox(rel+e.yx,halfSize,r)-sdRoundBox(rel-e.yx,halfSize,r));"+
            "float2 n=grad/max(length(grad),0.001);"+
            "float rim=smoothstep(-16.0,0.0,d);"+
            "float2 ray=n*rim;"+
            "float2 uv=p-ray*9.5;"+
            "half4 c=src.eval(uv);"+
            "c.r=src.eval(uv-ray*1.25).r;"+
            "c.b=src.eval(uv+ray*1.25).b;"+
            "float topLight=pow(max(0.0,dot(n,float2(-0.45,-0.89))),3.0)*smoothstep(-8.0,0.0,d);"+
            "float botRim=pow(max(0.0,dot(n,float2(0.45,0.89))),4.0)*smoothstep(-6.0,0.0,d);"+
            "half luma=dot(c.rgb,half3(0.2126,0.7152,0.0722));"+
            "half3 tint=c.rgb/(1.0+1.45*luma*luma);"+
            "return half4(tint+half3(topLight*0.18+botRim*0.09),1.0);}";
        static RenderEffect create(float w,RenderEffect blur){
            RuntimeShader shader=new RuntimeShader(LENS);
            shader.setFloatUniform("width",w);
            RenderEffect result=RenderEffect.createChainEffect(RenderEffect.createRuntimeShaderEffect(shader,"src"),blur);
            android.util.Log.i("FlowGlass","AGSL ready");
            return result;
        }
    }
    private Frost frost;
    @Override boolean beginBackdrop(float w,float h){
        if(panelBlur<=0||android.os.Build.VERSION.SDK_INT<31||!cv.isHardwareAccelerated())return false;
        if(frost==null||frost.amount!=panelBlur)frost=new Frost(panelBlur);
        cv=frost.begin(cv,w,h);
        return true;
    }
    @Override void endBackdrop(){if(android.os.Build.VERSION.SDK_INT>=31&&frost!=null)cv=frost.finish();}
    // Record only the background with a logical-pixel surface. Text in the sheet stays sharp.
    private static final class Frost {
        private final RenderNode node=new RenderNode("Shangyin backdrop");
        private Canvas parent;
        final float amount;
        Frost(float amount){this.amount=amount;node.setRenderEffect(RenderEffect.createBlurEffect(14*amount,14*amount,Shader.TileMode.CLAMP));}
        Canvas begin(Canvas canvas,float w,float h){
            parent=canvas;node.setPosition(0,0,(int)Math.ceil(w),(int)Math.ceil(h));
            return node.beginRecording();
        }
        Canvas finish(){
            node.endRecording();Canvas canvas=parent;parent=null;
            canvas.drawRenderNode(node);return canvas;
        }
    }
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final TextPaint tp=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
    final HashMap<String,Path> cache=new HashMap<>();
    final LruCache<Bitmap,BitmapShader> shaderCache=new LruCache<Bitmap,BitmapShader>(6*1024){
        @Override protected int sizeOf(Bitmap b,BitmapShader v){return Math.max(64,b.getByteCount()/1024);}
    };
    // One viewport of small artwork remains drawable even during background eviction.
    private final LruCache<String,Bitmap> visibleArt=new LruCache<String,Bitmap>(4*1024){
        @Override protected int sizeOf(String url,Bitmap b){return Math.max(128,b.getByteCount()/1024);}
    };
    final Path clipper=new Path();
    // Reuse a bounded palette of shaders. Move gradients via their local transform.
    private final LinearGradient[] ramps=new LinearGradient[128];
    private final int[] colorA=new int[128],colorB=new int[128];
    private final RadialGradient[] halos=new RadialGradient[24];
    private final int[] colors=new int[24];
    private final int[] rampAge=new int[ramps.length], haloAge=new int[halos.length];
    private int use;
    // Several translucent rims have the same low hash bits. Keep hot neighbours
    // instead of evicting the same two gradients on every frame.
    private int rampSlot(int a,int b){
        int key=a*31+b, first=(key^(key>>>16))&127, oldest=first;
        for(int n=0;n<4;n++){
            int i=(first+n)&127;
            if(ramps[i]==null || (colorA[i]==a && colorB[i]==b))return i;
            if(rampAge[i]<rampAge[oldest])oldest=i;
        }
        return oldest;
    }
    private int haloSlot(int c){
        int first=((c^(c>>>16))&0x7fffffff)%halos.length, oldest=first;
        for(int n=0;n<4;n++){
            int i=(first+n)%halos.length;
            if(halos[i]==null || colors[i]==c)return i;
            if(haloAge[i]<haloAge[oldest])oldest=i;
        }
        return oldest;
    }
    private final Matrix transform=new Matrix();
    private final float[] coords={0,0,0,0,0,0,0,0,1};
    private LinearGradient ramp(float x,float y,float dx,float dy,int a,int b){
        int i=rampSlot(a,b);rampAge[i]=++use;
        if(ramps[i]==null||colorA[i]!=a||colorB[i]!=b){
            ramps[i]=new LinearGradient(0,0,1,0,a,b,Shader.TileMode.CLAMP);colorA[i]=a;colorB[i]=b;
        }
        coords[0]=coords[4]=dx;coords[1]=-dy;coords[3]=dy;coords[2]=x;coords[5]=y;
        transform.setValues(coords);ramps[i].setLocalMatrix(transform);
        return ramps[i];
    }
    private RadialGradient halo(float x,float y,float radius,int c){
        int i=haloSlot(c);haloAge[i]=++use;
        if(halos[i]==null||colors[i]!=c){
            halos[i]=new RadialGradient(0,0,1,c,c&0xffffff,Shader.TileMode.CLAMP);colors[i]=c;
        }
        transform.setScale(radius,radius);transform.postTranslate(x,y);halos[i].setLocalMatrix(transform);
        return halos[i];
    }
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
    private final Pen panelPen = new Pen() {
        public void move(float x,float y){clipper.moveTo(x,y);}
        public void line(float x,float y){clipper.lineTo(x,y);}
        public void cubic(float a,float b,float c,float d,float e,float f){clipper.cubicTo(a,b,c,d,e,f);}
        public void close(){clipper.close();}
    };
    @Override void clipPlayer(float l,float t,float r,float b,float inset,float crown,float heel){
        clipper.rewind();
        playerContour(panelPen,l,t,r,b,inset,crown,heel);
        cv.clipPath(clipper);
    }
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
        paint(-1,t);p.setShader(ramp(x,y,w,h,a,b));
        cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void glow(float x,float y,float r,int c){
        if(r<=0||(c>>>24)==0)return;
        paint(-1,0);p.setShader(halo(x,y,r,c));cv.drawCircle(x,y,r,p);
    }
    void gradient(float x,float y,float w,float h,float r,int a,int b){
        if(w<=0||h<=0)return;
        paint(-1,0);p.setShader(ramp(x,y,0,h,a,b));
        cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    void gradientDiag(float x,float y,float w,float h,float r,int a,int b){
        if(w<=0||h<=0)return;
        paint(-1,0);p.setShader(ramp(x,y,w,h,a,b));
        cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    Bitmap avatarPhoto,backgroundPhoto;
    @Override boolean profileArt(boolean cover,float x,float y,float w,float h,float r){
        Bitmap image=cover?backgroundPhoto:avatarPhoto;
        if(image==null)return false;
        drawBitmap(image,x,y,w,h,r);return true;
    }
    private void drawBitmap(Bitmap b,float x,float y,float w,float h,float r){
        float factor=Math.max(w/b.getWidth(),h/b.getHeight());
        matrix.setScale(factor,factor);
        matrix.postTranslate(x+(w-b.getWidth()*factor)/2,y+(h-b.getHeight()*factor)/2);
        BitmapShader cached=shaderCache.get(b);
        if(cached==null){cached=new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);shaderCache.put(b,cached);}
        cached.setLocalMatrix(matrix);
        paint(-1,0);p.setShader(cached);
        cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    private final Matrix jacketTransform=new Matrix();
    private final float[] square=new float[8],quad=new float[8];
    @Override void projectCase(float x,float y,float w,float h,float left,float right){
        projectFace(x,y,w,h,left,right,w);
    }
    @Override void jacket(int id,float x,float y,float w,float h,float left,float right){
        cv.save();
        if(projectFace(x,y,w,h,left,right,h))jacketFace(id,h);
        cv.restore();
    }
    private boolean projectFace(float x,float y,float w,float h,float left,float right,float sourceWidth){
        square[2]=square[4]=sourceWidth;square[5]=square[7]=h;
        quad[0]=quad[6]=x;quad[2]=quad[4]=x+w;
        quad[1]=y+left;quad[3]=y+right;quad[5]=y+h-right;quad[7]=y+h-left;
        if(!jacketTransform.setPolyToPoly(square,0,quad,0,4)){cv.translate(x,y);return false;}
        cv.concat(jacketTransform);return true;
    }
    void art(int id,float x,float y,float w,float h,float r){
        BitmapShader image=shader;
        if(id<0){
            Library.Song song=lib.songs.get(-id-1);
            Bitmap b=Files.art.get(song);
            boolean large=Math.max(w,h)>=160f;
            if((b==null||large&&b.getWidth()<350&&song.files.isEmpty())&&!song.coverUrl.isEmpty()){
                Bitmap better=CoverLoader.peekOrLoad(song.coverUrl,large);
                if(better!=null&&better!=b){b=better;Files.art.put(song,b);if(large||song==lib.now())artChanged=true;}
            }
            if(b==null){
                CoverLoader.requestSongCover(song);
                gradient(x,y,w,h,r,0xff2b3244,0xff151720);
                float size=Math.min(w,h)*.36f;path(Icons.MUSIC,x+(w-size)/2,y+(h-size)/2,size,Math.max(1.6f,size/12),0xd8ffffff);return;
            }
            drawBitmap(b,x,y,w,h,r);return;
        }else{
            float half=covers.getWidth()/2f,k=Math.max(w,h)/(half-6f);
            matrix.setScale(k,k);matrix.postTranslate(x+w/2-k*half*(id%2+.5f),y+h/2-k*half*(id/2+.5f));
        }
        image.setLocalMatrix(matrix);paint(-1,0);p.setShader(image);cv.drawRoundRect(x,y,x+w,y+h,r,r,p);
    }
    @Override void cachedThumb(String url,float x,float y,float a){
        Bitmap b=url==null||url.isEmpty()?null:CoverLoader.peek(url);
        if(b==null)super.cachedThumb(url,x,y,a);
        else drawBitmap(b,x,y,a,a,4);
    }
    @Override void remoteArt(String url,float x,float y,float w,float h,float r,int topCol,int botCol,String icon){
        if(url!=null&&!url.isEmpty()){
            boolean big=Math.max(w,h)>=160f;
            Bitmap b=big?null:visibleArt.get(url);
            if(b==null){
                b=CoverLoader.peekOrLoad(url,big);
                if(b!=null&&!big&&b.getByteCount()<=256*1024)visibleArt.put(url,b);
            }
            if(b!=null){drawBitmap(b,x,y,w,h,r);return;}
        }
        gradient(x,y,w,h,r,topCol,botCol);
        float sz=Math.min(w,h)*.38f;
        path(icon,x+(w-sz)/2,y+(h-sz)/2,sz,Math.max(1.5f,sz/11),0xd8ffffff);
    }
    private final Path response=new Path();
    void responsePath(float x,float step,float[] y,float baseline,int stroke,int fill){
        response.rewind();
        response.moveTo(x,y[0]);
        for(int i=1;i<y.length;i++)response.lineTo(x+i*step,y[i]);
        paint(stroke,2.2f);
        cv.drawPath(response,p);
        if((fill>>>24)!=0){
            response.lineTo(x+(y.length-1)*step,baseline);
            response.lineTo(x,baseline);
            response.close();
            paint(fill,0);
            cv.drawPath(response,p);
        }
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
    float measure(String s,float size,boolean bold){
        tp.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);tp.setTextSize(size);return tp.measureText(s);
    }
    void text(String s,float x,float y,float size,boolean bold,int c,int align,float width){
        if(width<1||(c>>>24)==0)return;
        tp.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);tp.setTextSize(size);tp.setColor(c);
        tp.setTextAlign(align==0?Paint.Align.LEFT:align==1?Paint.Align.CENTER:Paint.Align.RIGHT);
        CharSequence text=tp.measureText(s)<=width?s:TextUtils.ellipsize(s,tp,width,TextUtils.TruncateAt.END);
        cv.drawText(text.toString(),x,y-(tp.ascent()+tp.descent())*.5f,tp);
    }
}
