package studio.flow;

/** Both renderers use the same logical dp coordinates and the same hit regions. */
abstract class Brush {
    void mist(Studio u,float opacity){}
    boolean profileArt(boolean cover,float x,float y,float w,float h,float r){return false;}
    float dockBlur=1,panelBlur=1;
    boolean beginDock(float w,float h,float mini){return false;}
    boolean lensHighlightsLimited(){return false;}
    void endDock(){}
    boolean beginBackdrop(float w,float h){return false;}
    void endBackdrop(){}
    abstract void glow(float x,float y,float r,int c);
    abstract void fill(float x,float y,float w,float h,float r,int color);
    abstract void edge(float x,float y,float w,float h,float r,float thick,int color);
    abstract void gradient(float x,float y,float w,float h,float r,int top,int bottom);
    abstract void gradientDiag(float x,float y,float w,float h,float r,int topLeft,int bottomRight);
    abstract void edgeDiag(float x,float y,float w,float h,float r,float thick,int topLeft,int bottomRight);
    // The headless renderer approximates the projected face by its mean height.
    void projectCase(float x,float y,float w,float h,float left,float right){
        translate(x,y+(left+right)/2);
        scale(1,1-(left+right)/h,0,0);
    }
    // Left and right inset describe the tapered vertical edges of a jacket.
    void jacket(int art,float x,float y,float w,float h,float left,float right){
        // The desktop proof approximates the projection with thin vertical strips.
        int strips=(left+right<.01f)?1:Math.max(1,(int)Math.ceil(w/2));
        for(int i=0;i<strips;i++){
            float inset=Spring.lerp(left,right,(i+.5f)/strips);
            save();
            clip(x+i*w/strips,y,w/strips+.3f,h,0);
            translate(x,y+inset);
            scale(w/h,1-2*inset/h,0,0);
            jacketFace(art,h);
            restore();
        }
    }
    final void jacketFace(int id,float side){
        art(id,0,0,side,side,side*.024f);
        gradientDiag(0,0,side,side,side*.024f,0x19ffffff,0x19000000);
        edgeDiag(.5f,.5f,side-1,side-1,side*.024f,1,0x99ffffff,0x27ffffff);
        fill(side*.028f,2,2,side-4,.8f,0x42000000);
        fill(side*.028f+2,2,1,side-4,.5f,0x55ffffff);
    }
    abstract void art(int cover,float x,float y,float w,float h,float r);
    /** 可选异步网络封面绘制（未加载完成时回退到柔和渐变与音符占位）。 */
    void cachedThumb(String url,float x,float y,float a){
        gradient(x,y,a,a,4,0xff536581,0xff25344c);
        path(Icons.MUSIC,x+4,y+4,a-8,1.5f,Theme.TEXT_PRIMARY);
    }
    void remoteArt(String url,float x,float y,float w,float h,float r,int topCol,int botCol,String icon){
        gradient(x,y,w,h,r,topCol,botCol);
        float sz=Math.min(w,h)*.40f;
        path(icon,x+(w-sz)/2,y+(h-sz)/2,sz,1.75f,0xd8ffffff);
    }
    abstract void responsePath(float x,float step,float[] y,float baseline,int stroke,int fill);
    abstract void path(String d,float x,float y,float size,float stroke,int color);
    float measure(String s,float size,boolean bold){return s.length()*size;}
    abstract void text(String s,float x,float y,float size,boolean bold,int c,int align,float width);
    abstract void save();
    abstract void saveAlpha(float x,float y,float w,float h,float alpha);
    abstract void restore();
    abstract void translate(float dx,float dy);
    abstract void scale(float sx,float sy,float cx,float cy);
    abstract void rotate(float degree,float x,float y);
    abstract void clip(float x,float y,float w,float h,float r);
    // Shared cubic contour. The leading edge expands first, the heel follows.
    void clipPlayer(float l,float t,float r,float b,float inset,float crown,float heel) {
        clip(l,t,r-l,b-t,crown);
    }
    static void playerContour(Pen path,float l,float t,float r,float b,float inset,float crown,float heel) {
        float mid=(b+t)*.5f, k=.552285f;
        path.move(l+crown,t);
        path.line(r-crown,t);
        path.cubic(r-crown+k*crown,t,r,t+crown-k*crown,r,t+crown);
        path.cubic(r,mid,r-inset,mid,r-inset,b-heel);
        path.cubic(r-inset,b-heel+k*heel,r-inset-heel+k*heel,b,r-inset-heel,b);
        path.line(l+inset+heel,b);
        path.cubic(l+inset+heel-k*heel,b,l+inset,b-heel+k*heel,l+inset,b-heel);
        path.cubic(l+inset,mid,l,mid,l,t+crown);
        path.cubic(l,t+crown-k*crown,l+crown-k*crown,t,l+crown,t);
        path.close();
    }
    interface Pen {
        void move(float x,float y); void line(float x,float y);
        void cubic(float a,float b,float c,float d,float e,float f); void close();
    }
    static void trace(String d,Pen pen){
        String[] z=d.split(" ");
        for(int i=0;i<z.length;){
            switch(z[i++]){
                case "M":pen.move(Float.parseFloat(z[i++]),Float.parseFloat(z[i++]));break;
                case "L":pen.line(Float.parseFloat(z[i++]),Float.parseFloat(z[i++]));break;
                case "C":pen.cubic(Float.parseFloat(z[i++]),Float.parseFloat(z[i++]),Float.parseFloat(z[i++]),Float.parseFloat(z[i++]),Float.parseFloat(z[i++]),Float.parseFloat(z[i++]));break;
                case "Z":pen.close();break;
                default:throw new IllegalArgumentException(d);
            }
        }
    }
}
