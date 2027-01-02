package studio.flow;
public final class DesktopLyricsTest {
    public static void main(String[] args){
        Lyrics.Sheet a=Lyrics.parse("[00:00.00]纸船停在窗边\n[00:02.00]雨点敲了两遍\n[00:05.00]沿着晚风出发");
        assert a.indexAt(1999)==0&&a.indexAt(2000)==1;
        assert a.indexAt(5100)==2&&a.indexAt(1200)==0;
        assert Lyrics.parse("[00:01.00]一颗星落下").indexAt(500)==-1;
        assert Lyrics.EMPTY.indexAt(3000)==-1;
        for(int edge:new int[]{-40,0,200,900}){
            assert Lyrics.clampOverlay(-12,edge)==0;
            assert Lyrics.clampOverlay(1800,edge)==Math.max(0,edge);
        }
        System.out.println("PASS original timestamp boundaries, jump, change, empty and overlay bounds");
    }
}
