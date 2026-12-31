package studio.flow.probe;

/** Original synthetic record sleeves for desktop proofs and disposable device tests. */
public final class CoverFixtures {
    public static final int SIZE = 400;
    private static final int[][] PAINT = {
        {0x10273e,0x52b6b0,0xbe3529,0x286378,0x164855,0x0c3042,0x051b29},
        {0x502340,0xff9873,0xffeac0,0xbe5052,0x7d2f40,0x451e39,0x261933},
        {0x19212d,0xa2aed0,0xfff2da,0x605f94,0x363565,0x202442,0x101729},
        {0x232323,0xe0e0e0,0xffffff,0x929292,0x585858,0x333333,0x171717}
    };
    public static int[] image(int id) {
        int[] data=new int[SIZE*SIZE], p=PAINT[id];
        java.util.Random grain=new java.util.Random(829 + id);
        for(int j=0;j<SIZE;j++) for(int i=0;i<SIZE;i++) {
            double x=i/(double)SIZE,y=j/(double)SIZE;
            int c=mix(p[0],p[1],Math.min(1,y*1.75));
            if(Math.hypot(x-.70,y-.30)<.081)c=p[2];
            if(y<.24 && grain.nextDouble()<.0012)c=0xffede0;
            for(int k=0;k<4;k++){
                double ridge=.51+.102*k+.081*Math.sin(6*x+2*k+id)+.037*Math.cos(14*x-k)
                    +.009*Math.sin(51*x+4*k)+.003*Math.cos(120*x);
                if(y>ridge)c=mix(p[3+k],p[1],.10*Math.min(1,(y-ridge)*8));
            }
            if(y>.82)c=mix(p[6],p[3],(.13+.36*Math.exp(-Math.abs(x-.68)*14))*grain.nextDouble());
            int noise=grain.nextInt(9)-4;
            data[j*SIZE+i]=0xff000000 | channel(c>>16,noise)<<16 | channel(c>>8,noise)<<8 | channel(c,noise);
        }
        return data;
    }
    private static int channel(int c,int delta){return Math.min(255,Math.max(0,(c&255)+delta));}
    private static int mix(int a,int b,double t){
        int c=0;
        for(int s=0;s<24;s+=8)c|=(int)(((a>>s)&255)*(1-t)+((b>>s)&255)*t)<<s;
        return c;
    }
}
