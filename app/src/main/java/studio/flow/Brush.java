package studio.flow;

/** Both renderers use the same logical dp coordinates and the same hit regions. */
abstract class Brush {
    abstract void glow(float x,float y,float r,int c);
    abstract void fill(float x,float y,float w,float h,float r,int color);
    abstract void edge(float x,float y,float w,float h,float r,float thick,int color);
    abstract void gradient(float x,float y,float w,float h,float r,int top,int bottom);
    abstract void gradientDiag(float x,float y,float w,float h,float r,int topLeft,int bottomRight);
    abstract void edgeDiag(float x,float y,float w,float h,float r,float thick,int topLeft,int bottomRight);
    abstract void art(int cover,float x,float y,float w,float h,float r);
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
