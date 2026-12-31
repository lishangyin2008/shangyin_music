package studio.flow;

import studio.flow.probe.CoverFixtures;
import static studio.flow.CoverMist.N;

final class CoverMistTest {
    static int[] grid(int id){
        int[] data=CoverFixtures.image(id),g=new int[N*N];
        for(int y=0;y<N;y++)for(int x=0;x<N;x++)
            g[y*N+x]=data[(2*y+1)*400/(2*N)*400+(2*x+1)*400/(2*N)];
        return g;
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    public static void main(String[] args){
        for(int id=0;id<8;id++){
            int[] g=grid(id%4);
            if(id>=4)for(int i=0;i<g.length;i++)g[i]=id==4?0xffffffff:id==5?0:
                id==6?(i%N<N/2?0xffe13529:0xff2476ff):((i%N+i/N)%2==0?-1:0xff000000);
            int[] m=CoverMist.soften(g);
            for(int c:m){
                double lum=PerceptualPalette.luminance(c);
                check(lum<.081 && (1.05/(lum+.05))>7);
                check((PerceptualPalette.luminance(Theme.PLAYER_IDLE)+.05)/(lum+.05)>3);
            }
            if(id==6)check((m[4*N]>>16&255)>(m[4*N]&255)+40 && (m[5*N-1]&255)>(m[5*N-1]>>16&255)+40);
            if(id==7)check(Math.abs((m[12*N+10]&255)-(m[12*N+11]&255))<4);
        }
        for(int hz:new int[]{60,90,120}){
            CoverMist<String> f=new CoverMist<>();
            f.bind("A",true);f.bind("B",false);
            for(int i=0;i<hz/5;i++)f.step(1f/hz);
            float a=f.weight(0);
            check(a>.4&&a<.8);
            f.bind("C",false);
            check(a==f.weight(0));
            for(int i=0;i<hz;i++)f.step(1f/hz);
            check(!f.moving() && "C".equals(f.layer(2)) && f.weight(2)==1);
            f.bind(null,false);f.step(.1f);check(f.weight(2)<1);
            f.bind("D",true);check(!f.moving() && f.weight(0)==1);
            f.bind(null,true);check(f.layer(0)==null);
        }
        System.out.println("PASS mist spatial split, detail suppression, 8 contrast fields, interrupted fades, missing and reduced motion");
    }
}
