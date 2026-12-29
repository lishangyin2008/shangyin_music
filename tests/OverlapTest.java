package studio.flow;
public final class OverlapTest {
    public static void main(String[] args) {
        assert Overlap.window(-1,90000,60000)==0;
        assert Overlap.window(13,90000,60000)==12000;
        assert Overlap.window(12,5000,9000)==2500;
        assert Overlap.window(12,9000,3000)==1500;
        assert Overlap.phase(5,0)==0;
        for(int seconds=1;seconds<=12;seconds++){
            float last=0;
            for(int ms=seconds*1000+1;ms>=-1;ms--){
                float x=Overlap.phase(ms,seconds*1000);
                float a=Overlap.gain(x),b=Overlap.gain(1-x);
                assert a>=last && a>=0 && b>=0 && Math.abs(a*a+b*b-1)<.000001;
                last=a;
            }
            assert last==1f;
        }
        System.out.println("PASS crossfade bounds and constant power, 0–12s");
    }
}
