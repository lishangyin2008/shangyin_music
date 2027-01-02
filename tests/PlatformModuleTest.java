package studio.flow;

import java.util.Collections;
import java.util.List;
import studio.flow.provider.*;
import studio.flow.provider.PlatformModule.*;

public final class PlatformModuleTest {
    static final class Fake implements Search, Qr, PlatformModule.Library {
        private boolean signedIn;
        public Id id(){ return Id.KUGOU; }
        public String displayName(){ return "Fake"; }
        public String startQr(){ return "challenge"; }
        public String qrPayload(String h){ return "fixture"; }
        public Status poll(String h){ signedIn=true; return Status.CONFIRMED; }
        public String accountName(){ return signedIn ? "test" : null; }
        public void logout(){ signedIn=false; }
        public void cancel(String h){}
        public List<Playlist> playlists(){ return Collections.singletonList(new Playlist("001","Demo","",false)); }
        public List<Track> tracks(String id){ return search(id,1); }
        public List<Track> search(String query,int limit){
            return Collections.singletonList(new Track(id(),"0001:abc",query,"Artist","","",1000));
        }
    }
    public static void main(String[] args) throws Exception {
        Fake fake=new Fake();
        PlatformRegistry registry=new PlatformRegistry(fake);
        Id id=Id.KUGOU;
        assert registry.find(Id.QISHUI,Search.class)==null;
        assert registry.find(id,Sms.class)==null && registry.find(id,Playback.class)==null;
        Qr qr=registry.find(id,Qr.class);
        assert qr.accountName()==null;
        assert qr.poll(qr.startQr())==Status.CONFIRMED;
        assert "test".equals(registry.find(id,Account.class).accountName());
        PlatformModule.Library lib=registry.find(id,PlatformModule.Library.class);
        Track t=lib.tracks(lib.playlists().get(0).id).get(0);
        assert t.id.equals("0001:abc") && t.source==id;
        assert registry.find(id,Search.class).search("query",1).get(0).title.equals("query");
        qr.logout();
        assert qr.accountName()==null;
        try { new PlatformRegistry(fake,fake); throw new AssertionError(); }
        catch(IllegalArgumentException expected){}

        // 核验默认 InstalledModules 仅声明平台身份，不暴露未授权能力
        PlatformRegistry installed=InstalledModules.create();
        for (Id pid : new Id[]{Id.KUGOU, Id.QISHUI}) {
            assert installed.find(pid,PlatformModule.class)!=null;
            assert installed.find(pid,Search.class)==null;
            assert installed.find(pid,PlatformModule.Library.class)==null;
            assert installed.find(pid,Qr.class)==null;
            assert installed.find(pid,Sms.class)==null;
            assert installed.find(pid,Favorites.class)==null;
            assert installed.find(pid,PlatformModule.Lyrics.class)==null;
            assert installed.find(pid,PlatformModule.Playback.class)==null;
        }
        System.out.println("PlatformModuleTest OK");
    }
}
