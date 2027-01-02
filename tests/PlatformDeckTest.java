package studio.flow;

import studio.flow.provider.RemotePlaylist;

public final class PlatformDeckTest {
    public static void main(String[] args) {
        Preview.covers=new java.awt.image.BufferedImage(256,256,1);
        Studio u=new Studio(new Library());
        PlatformDeck deck=u.platformDeck;
        u.tab=2;u.filter=2;u.neteaseBound=u.qqBound=true;
        for(int i=0;i<2200;i++)u.neteaseCreated.add(new RemotePlaylist());
        u.qqPlaylists.add(new RemotePlaylist());
        for(int w:new int[]{320,360,412,480}){
            assert deck.destination(0,90,0,w)==(w>442?0:3);
            assert deck.destination(3,-160,0,w)==0;
            assert deck.destination(1,12,0,w)==1;
            assert deck.destination(1,-20,-1500,w)==2;
            deck.select(u,2);
            u.scroll=64000;
            Preview.screen(u,w,820,1);
            assert u.scroll==64000;
            deck.drag(-120,w);
            deck.select(u,3);
            Preview.screen(u,w,820,1);
            assert u.scroll==0;
            assert u.hits.stream().anyMatch(h->h.key.equals("extPl:qq:0"));
            deck.select(u,2);
            Preview.screen(u,w,820,1);
            assert u.scroll==64000;
            deck.drag(40,w);
            deck.release(false);
            for(int i=0;i<120;i++)deck.offset.step(1f/60);
            assert deck.offset.settled() && deck.offset.value==0;
            deck.drag(30,w);
            deck.release(true);
            assert deck.offset.value==0;
        }
        System.out.println("PASS PlatformDeck scroll, bounds, wrap, flick, cancellation");
    }
}
