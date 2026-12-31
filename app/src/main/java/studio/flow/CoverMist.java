package studio.flow;

/** Tiny, deliberately unrecognisable colour field for the full player only. */
final class CoverMist<T> {
    static final int N=24;

    // Decode worker only. Three separable box passes approximate a Gaussian
    // with sigma ~15% of the sleeve width. Never blur a screen-sized bitmap.
    static int[] soften(int[] grid) {
        int[] tmp=new int[N*N];
        for(int i=0;i<grid.length;i++){
            int c=grid[i];
            grid[i]=Spring.lerpColor(0xff151d2a,c|0xff000000,(c>>>24)/255f);
        }
        for(int i=0;i<3;i++){
            blur(grid,tmp);
            blur(tmp,grid);
        }
        // Enlarge and bend the blurred field slightly to break up rigid edges.
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            float u=x/(N-1f),v=y/(N-1f);
            float sx=(.09f+.82f*u+.08f*(float)Math.sin(v*6.28f))*(N-1);
            float sy=(.10f+.80f*v+.09f*(float)Math.cos(u*4.7f+v*2))*(N-1);
            int i=(int)sy*N+(int)sx;
            int c=Spring.lerpColor(Spring.lerpColor(grid[i],grid[i+1],sx%1),
                Spring.lerpColor(grid[i+N],grid[i+N+1],sx%1),sy%1);
            float r=(c>>16)&255,g=(c>>8)&255,b=c&255;
            float l=.213f*r+.715f*g+.072f*b;
            float shade=(1-.46f*v*v);
            r=Math.max(0,l+1.52f*(r-l));
            g=Math.max(0,l+1.52f*(g-l));
            b=Math.max(0,l+1.52f*(b-l));
            float lo=0,hi=.52f,k=hi;
            int rgb=0xff0a0e16;
            for(int t=0;t<8;t++){
                int c2=0xff000000|((int)(10+r*k)<<16)|((int)(14+g*k)<<8)|(int)(22+b*k);
                if(PerceptualPalette.luminance(c2)<=.079){
                    rgb=c2;lo=k;
                    if(t==0)break;
                }else hi=k;
                k=(lo+hi)*.5f;
            }
            tmp[y*N+x]=Spring.lerpColor(0xff090d15,rgb,shade);
        }
        return tmp;
    }

    // Transpose on output so the next pass works along the other axis.
    private static void blur(int[] in,int[] out){
        for(int y=0;y<N;y++)for(int x=0;x<N;x++){
            int r=0,g=0,b=0;
            for(int dx=-3;dx<=3;dx++){
                int c=in[y*N+Math.min(N-1,Math.max(0,x+dx))];
                r+=c>>16&255;g+=c>>8&255;b+=c&255;
            }
            out[x*N+y]=0xff000000|((r+3)/7<<16)|((g+3)/7<<8)|(b+3)/7;
        }
    }

    // Keep the actual blend when a new cover interrupts a fade. The underlying
    // dev1 gradient carries any missing weight, including a missing cover.
    private final Object[] layers=new Object[4];
    private final float[] from=new float[4], weight=new float[4];
    private int target=-1;
    private float progress=1;
    boolean moving(){return progress<1;}
    @SuppressWarnings("unchecked") T layer(int i){return (T)layers[i];}
    float weight(int i){return weight[i];}
    void bind(T next,boolean snap){
        if((target<0?null:layers[target])!=next){
            int slot=0;
            for(int i=0;i<4;i++){
                if(layers[i]==next){slot=i;break;}
                if(weight[i]<weight[slot])slot=i;
            }
            target=next==null?-1:slot;
            if(next!=null && layers[slot]!=next){layers[slot]=next;weight[slot]=0;}
            System.arraycopy(weight,0,from,0,4);
            progress=0;
        }
        if(snap && moving())step(1);
    }
    boolean step(float dt){
        if(!moving())return false;
        progress=Math.min(1,progress+dt/.46f);
        float f=progress*progress*(3-2*progress);
        for(int i=0;i<4;i++){
            weight[i]=Spring.lerp(from[i],i==target?1:0,f);
            if(progress==1 && i!=target)layers[i]=null;
        }
        return moving();
    }
}
