package studio.flow;
public final class MediaProgressTest {
    public static void main(String[] args){
        MediaProgress p=new MediaProgress(false,false,true,false,1,-1);
        assert p.waiting&&!p.advancing&&!p.canSeek&&p.position==0&&p.length==-1;
        p=new MediaProgress(true,true,false,true,90000,8200);
        assert p.waiting&&!p.advancing&&p.position==8200&&!p.drifted(0,5000);
        p=new MediaProgress(true,false,false,false,90000,92500);
        assert !p.waiting&&!p.advancing&&p.canSeek&&p.position==90000;
        p=new MediaProgress(true,true,false,false,90000,12000);
        assert p.advancing&&!p.waiting&&p.canSeek&&!p.drifted(7000,5000)&&p.drifted(11000,5000);
        assert MediaProgress.bound(Long.MAX_VALUE,50000)==50000;
        assert MediaProgress.bound(Long.MIN_VALUE,50000)==0;
        assert MediaProgress.bound(3000,-1)==3000;
        System.out.println("PASS media controls: prepare, pause, stall, timeline bounds, drift");
    }
}
