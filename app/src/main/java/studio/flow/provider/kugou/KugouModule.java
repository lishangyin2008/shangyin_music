package studio.flow.provider.kugou;

import java.io.IOException;
import java.util.List;
import java.util.function.LongSupplier;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.PlatformModule;

/**
 * 酷狗音乐独立平台模块入口（Java 8 SPI）。
 *
 * 默认 {@link #unconfigured()} 不声明任何未获授权的能力，避免正式包暴露不可用或未经授权的接口。
 * 宿主取得官方授权网关配置与安全存储后，可通过 {@link #create(KugouConfig, SessionStore)}
 * 或 {@link #create(KugouConfig, KugouTransport, LongSupplier, SessionStore)} 按真实授权范围创建最小能力集实例。
 */
public final class KugouModule {
    public static final String DISPLAY_NAME = "酷狗音乐";

    private KugouModule() {}

    /** 未配置官方授权网关时使用的占位模块：仅声明平台身份，不注册任何可操作能力。 */
    public static PlatformModule unconfigured() {
        return new Unconfigured();
    }

    /** 使用默认 HTTPS 传输与内存会话构造授权模块。 */
    public static PlatformModule create(KugouConfig config) {
        return create(config, new KugouHttpTransport(), System::currentTimeMillis, null);
    }

    /** 使用默认 HTTPS 传输与宿主加密会话存储构造授权模块。 */
    public static PlatformModule create(KugouConfig config, PlatformModule.SessionStore store) {
        return create(config, new KugouHttpTransport(), System::currentTimeMillis, store);
    }

    public static PlatformModule create(KugouConfig config, KugouTransport transport, LongSupplier clockMs) {
        return create(config, transport, clockMs, null);
    }

    /**
     * 按配置中的授权位严格返回对应能力接口集合。
     * 未支持的能力组合会抛出异常，杜绝过度声明未获授权的接口。
     */
    public static PlatformModule create(KugouConfig config, KugouTransport transport,
                                        LongSupplier clockMs, PlatformModule.SessionStore store) {
        if (config == null) throw new IllegalArgumentException("missing config");
        if (config.playbackAuthorized) {
            if (!config.searchAuthorized || !config.libraryAuthorized
                    || !config.qrAuthorized || !config.smsAuthorized
                    || !config.favoritesAuthorized || !config.lyricsAuthorized) {
                throw new IllegalArgumentException("unsupported Kugou capability combination for playback");
            }
            return new FullAuthorized(new KugouClient(config, transport, clockMs, store));
        }
        boolean anyAccount = config.qrAuthorized || config.smsAuthorized;
        if (anyAccount) {
            if (!config.searchAuthorized || !config.libraryAuthorized
                    || !config.favoritesAuthorized || !config.lyricsAuthorized) {
                throw new IllegalArgumentException("unsupported Kugou account capability combination");
            }
            if (config.qrAuthorized && config.smsAuthorized) {
                return new AccountCatalog(new KugouClient(config, transport, clockMs, store));
            }
            if (config.qrAuthorized) {
                return new QrCatalog(new KugouClient(config, transport, clockMs, store));
            }
            return new SmsCatalog(new KugouClient(config, transport, clockMs, store));
        }
        if (config.favoritesAuthorized || config.lyricsAuthorized) {
            throw new IllegalArgumentException("favorites and lyrics require authorized account capabilities");
        }
        if (config.searchAuthorized && config.libraryAuthorized) {
            return new CatalogOnly(new KugouClient(config, transport, clockMs, store));
        }
        if (!config.searchAuthorized && !config.libraryAuthorized) {
            return unconfigured();
        }
        throw new IllegalArgumentException("unsupported Kugou catalog capability combination");
    }

    private static final class Unconfigured implements PlatformModule {
        @Override public Id id() { return Id.KUGOU; }
        @Override public String displayName() { return DISPLAY_NAME; }
    }

    private static class CatalogOnly implements PlatformModule.PagedSearch, PlatformModule.PagedLibrary {
        final KugouClient client;
        CatalogOnly(KugouClient client) { this.client = client; }
        @Override public Id id() { return Id.KUGOU; }
        @Override public String displayName() { return DISPLAY_NAME; }
        @Override public List<Track> search(String query, int limit) throws IOException { return client.search(query, limit); }
        @Override public Page<Track> searchPage(String query, String cursor, int limit, CancellationToken cancel) throws IOException {
            return client.searchPage(query, cursor, limit, cancel);
        }
        @Override public List<Playlist> playlists() throws IOException { return client.playlists(); }
        @Override public List<Track> tracks(String playlistId) throws IOException { return client.tracks(playlistId); }
        @Override public Page<PlaylistSummary> playlistSummaries(String cursor, int limit, CancellationToken cancel) throws IOException {
            return client.playlistSummaries(cursor, limit, cancel);
        }
        @Override public Page<Track> playlistTrackPage(String playlistId, String cursor, int limit, CancellationToken cancel) throws IOException {
            return client.playlistTrackPage(playlistId, cursor, limit, cancel);
        }
    }

    private static class QrCatalog extends CatalogOnly
            implements PlatformModule.Qr, PlatformModule.DetailedAccount,
            PlatformModule.AccountProfileReader, PlatformModule.Favorites, PlatformModule.Lyrics {
        QrCatalog(KugouClient client) { super(client); }
        @Override public String accountName() { return client.accountName(); }
        @Override public String accountScope() { return client.accountScope(); }
        @Override public long sessionEpoch() { return client.sessionEpoch(); }
        @Override public void logout() { client.logout(); }
        @Override public void cancel(String handle) { client.cancel(handle); }
        @Override public String startQr() throws IOException { return client.startQr(); }
        @Override public String qrPayload(String handle) throws IOException { return client.qrPayload(handle); }
        @Override public Status poll(String handle) throws IOException { return client.poll(handle); }
        @Override public AuthState pollState(String handle) throws IOException { return client.pollState(handle); }
        @Override public AccountProfile profile() throws IOException { return client.profile(); }
        @Override public List<Track> favorites() throws IOException { return client.favorites(); }
        @Override public void favorite(String trackId, boolean selected) throws IOException { client.favorite(trackId, selected); }
        @Override public String lrc(String trackId) throws IOException { return client.lrc(trackId); }
    }

    private static class SmsCatalog extends CatalogOnly
            implements PlatformModule.Sms, PlatformModule.DetailedAccount,
            PlatformModule.AccountProfileReader, PlatformModule.Favorites, PlatformModule.Lyrics {
        SmsCatalog(KugouClient client) { super(client); }
        @Override public String accountName() { return client.accountName(); }
        @Override public String accountScope() { return client.accountScope(); }
        @Override public long sessionEpoch() { return client.sessionEpoch(); }
        @Override public void logout() { client.logout(); }
        @Override public void cancel(String handle) { client.cancel(handle); }
        @Override public String requestCode(String phone) throws IOException { return client.requestCode(phone); }
        @Override public Status confirm(String handle, String code) throws IOException { return client.confirm(handle, code); }
        @Override public AuthState pollState(String handle) throws IOException { return client.pollState(handle); }
        @Override public AccountProfile profile() throws IOException { return client.profile(); }
        @Override public List<Track> favorites() throws IOException { return client.favorites(); }
        @Override public void favorite(String trackId, boolean selected) throws IOException { client.favorite(trackId, selected); }
        @Override public String lrc(String trackId) throws IOException { return client.lrc(trackId); }
    }

    private static class AccountCatalog extends QrCatalog implements PlatformModule.Sms {
        AccountCatalog(KugouClient client) { super(client); }
        @Override public String requestCode(String phone) throws IOException { return client.requestCode(phone); }
        @Override public Status confirm(String handle, String code) throws IOException { return client.confirm(handle, code); }
    }

    private static final class FullAuthorized extends AccountCatalog implements PlatformModule.GrantedPlayback {
        FullAuthorized(KugouClient client) { super(client); }
        @Override public MusicProvider.StreamSource authorizedStream(String trackId, String quality) throws IOException {
            return client.authorizedStream(trackId, quality);
        }
        @Override public StreamGrant authorizedGrant(String trackId, String quality, CancellationToken cancel) throws IOException {
            return client.authorizedGrant(trackId, quality, cancel);
        }
    }
}
