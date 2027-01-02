package studio.flow;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import studio.flow.provider.*;
import studio.flow.provider.PlatformModule.*;

public final class PlatformModuleTest {
    static final class Fake implements Search, Qr, PlatformModule.Library,
            DetailedAccount, AccountProfileReader, PagedSearch, PagedLibrary, GrantedPlayback {
        private boolean signedIn;
        private long epoch = 1L;
        private String scope = "";
        public Id id(){ return Id.KUGOU; }
        public String displayName(){ return "Fake"; }
        public String startQr(){ return "challenge"; }
        public String qrPayload(String h){ return "fixture"; }
        public Status poll(String h){ signedIn=true; epoch++; scope="scope-1"; return Status.CONFIRMED; }
        public AuthState pollState(String h){ return signedIn ? AuthState.CONFIRMED : AuthState.SCANNED; }
        public String accountScope(){ return scope; }
        public long sessionEpoch(){ return epoch; }
        public AccountProfile profile(){ return new AccountProfile("10001","昵称","https://cdn.example/a.png","dy001","普通"); }
        public String accountName(){ return signedIn ? "test" : null; }
        public void logout(){ signedIn=false; epoch++; scope=""; }
        public void cancel(String h){}
        public List<Playlist> playlists(){ return Collections.singletonList(new Playlist("001","Demo","",false)); }
        public List<Track> tracks(String id){ return search(id,1); }
        public Page<PlaylistSummary> playlistSummaries(String cursor, int limit, CancellationToken cancel) throws java.io.IOException {
            cancel.throwIfCancelled();
            return new Page<>(Collections.singletonList(
                    new PlaylistSummary("001","g001","Demo","","owner",-1,false,true,Boolean.TRUE)), -1, "", false);
        }
        public Page<Track> playlistTrackPage(String playlistId, String cursor, int limit, CancellationToken cancel) throws java.io.IOException {
            cancel.throwIfCancelled();
            return new Page<>(tracks(playlistId), 1, "", false);
        }
        public List<Track> search(String query,int limit){
            return Collections.singletonList(new Track(id(),"0001:abc",query,"Artist","","",1000));
        }
        public Page<Track> searchPage(String query, String cursor, int limit, CancellationToken cancel) throws java.io.IOException {
            cancel.throwIfCancelled();
            return new Page<>(search(query, limit), 1, "", false);
        }
        public MusicProvider.StreamSource authorizedStream(String trackId, String quality) {
            return new MusicProvider.StreamSource("https://cdn.example/a.flac","lossless","flac",900,false);
        }
        public StreamGrant authorizedGrant(String trackId, String quality, CancellationToken cancel) throws java.io.IOException {
            cancel.throwIfCancelled();
            return new StreamGrant(authorizedStream(trackId, quality), 999999L, false, false, "ok");
        }
    }
    public static void main(String[] args) throws Exception {
        Fake fake=new Fake();
        PlatformRegistry registry=new PlatformRegistry(fake);
        Id id=Id.KUGOU;
        assert registry.find(Id.QISHUI,Search.class)==null;
        assert registry.find(id,Sms.class)==null && registry.find(id,Playback.class)!=null;
        assert registry.installedIds().size()==1 && registry.installedIds().get(0)==Id.KUGOU;
        assert registry.modules().size()==1;
        Set<String> caps=registry.capabilitiesOf(id);
        assert caps.contains("search") && caps.contains("paged_search") && caps.contains("paged_library")
                && caps.contains("qr") && caps.contains("profile") && caps.contains("detailed_account")
                && caps.contains("granted_playback") && !caps.contains("sms");
        assert registry.hasCapability(id, PagedLibrary.class);
        assert !registry.hasCapability(Id.QISHUI, Search.class);

        Qr qr=registry.find(id,Qr.class);
        assert qr.accountName()==null;
        assert registry.find(id, DetailedAccount.class).pollState("c")==AuthState.SCANNED;
        assert AuthState.SCANNED.toLegacyStatus()==Status.WAITING;
        assert AuthState.RISK_REQUIRED.toLegacyStatus()==Status.DENIED;
        assert qr.poll(qr.startQr())==Status.CONFIRMED;
        assert "test".equals(registry.find(id,Account.class).accountName());
        assert "scope-1".equals(registry.find(id,DetailedAccount.class).accountScope());

        // 脱敏 toString 校验
        AccountProfile profile=registry.find(id, AccountProfileReader.class).profile();
        assert !profile.toString().contains("10001") && !profile.toString().contains("昵称");
        StoredSession ss=new StoredSession("s1","secret-token","987654","name",1000L,500L);
        assert ss.usable() && !ss.toString().contains("secret-token") && !ss.toString().contains("987654");

        // 取消令牌与未知总数 (-1 vs 0)
        CancellationToken cancel=new CancellationToken();
        cancel.cancel();
        try { registry.find(id, PagedLibrary.class).playlistSummaries("",10,cancel); throw new AssertionError(); }
        catch (PlatformException expected) { assert expected.code==ErrorCode.CANCELLED; }
        Page<PlaylistSummary> p=registry.find(id, PagedLibrary.class).playlistSummaries("",10,CancellationToken.NONE);
        assert p.totalCount==-1 && p.items.get(0).songCount==-1 && "001".equals(p.items.get(0).toLegacy().id);

        PlatformModule.Library lib=registry.find(id,PlatformModule.Library.class);
        Track t=lib.tracks(lib.playlists().get(0).id).get(0);
        assert t.id.equals("0001:abc") && t.source==id;
        assert registry.find(id,Search.class).search("query",1).get(0).title.equals("query");
        qr.logout();
        assert qr.accountName()==null && registry.find(id,DetailedAccount.class).accountScope().isEmpty();
        try { new PlatformRegistry(fake,fake); throw new AssertionError(); }
        catch(IllegalArgumentException expected){}

        // 核验默认 InstalledModules 仅声明平台身份，不暴露未授权能力
        PlatformRegistry installed=InstalledModules.create();
        assert installed.installedIds().size()==2;
        for (Id pid : new Id[]{Id.KUGOU, Id.QISHUI}) {
            assert installed.find(pid,PlatformModule.class)!=null;
            assert installed.capabilitiesOf(pid).isEmpty();
            assert installed.find(pid,Search.class)==null;
            assert installed.find(pid,PlatformModule.Library.class)==null;
            assert installed.find(pid,Qr.class)==null;
            assert installed.find(pid,Sms.class)==null;
            assert installed.find(pid,Favorites.class)==null;
            assert installed.find(pid,PlatformModule.Lyrics.class)==null;
            assert installed.find(pid,PlatformModule.Playback.class)==null;
        }
        // 核验注入工厂保留缺失平台的未配置占位
        PlatformRegistry partial=InstalledModules.create(fake);
        assert partial.hasCapability(Id.KUGOU, Qr.class);
        assert partial.capabilitiesOf(Id.QISHUI).isEmpty();
        System.out.println("PlatformModuleTest OK");
    }
}
