package studio.flow;

public final class ListenMeterTest {
    static long heard;
    static int plays,ends,skips,repeats;
    public static void main(String[] args){
        ListenMeter m=new ListenMeter((id,ms,p,e,s,r)->{
            assert id.equals("a");
            heard+=ms;plays+=p;ends+=e;skips+=s;repeats+=r;
        });
        m.start("a",0,60000,0);
        m.sample(5000,5000,false);
        m.sample(5000,10000,true); // stall
        m.sample(45000,15000,false); // suspended seek
        m.start("a",45000,60000,16000);
        m.sample(47000,18100,true);
        m.start("a",47000,60000,90000);
        m.end(60000,103000,true); // scrub to near end, insufficient actual listening
        assert heard==20000&&plays==0&&ends==0;
        m.start("a",0,60000,104000);
        for(int i=1;i<=6;i++)m.sample(i*5000,104000+i*5000,false);
        assert plays==1&&repeats==0;
        m.sample(30000,134000,true);
        m.start("a",30000,60000,140000); // same attempt after hot switch
        m.end(60000,170000,true);
        assert plays==1&&ends==1&&heard==80000&&repeats==0;
        m.start("a",0,60000,170000);m.sample(31000,201000,true);
        assert plays==2&&repeats==1;
        m.leave(true);assert skips==0;
        m.start("a",0,60000,210000);m.sample(1500,211500,true);m.leave(true);
        assert skips==1;
        m.start("a",0,60000,220000);m.sample(35000,221000,false);m.leave(true);
        m.start("a",0,60000,230000);m.sample(3000,233000,true);m.leave(false);
        m.start("a",0,60000,240000);m.reset();m.sample(31000,271000,false);
        assert skips==1&&heard==115500;
        m.start("a",0,8000,0);m.end(8000,8000,false);
        assert plays==3&&ends==2&&repeats==1;
        m.start("a",0,180000,0);m.end(40000,40000,true);
        assert plays==4&&ends==2;
        System.out.println("PASS timed playback, seek, pause, stalls, single repeat, manual skip, error, reset");
    }
}
