package studio.flow.provider.qishui;

import java.io.IOException;
import java.util.List;
import java.util.function.LongSupplier;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.PlatformModule;

/**
 * 汽水音乐独立平台模块入口（Java 8 SPI）。
 *
 * 默认 {@link #unconfigured()} 不声明任何未获授权的能力，避免正式包暴露未接入官方授权的接口。
 * 宿主取得官方授权网关与安全存储后，可通过 {@link #create(QishuiConfig, QishuiTransport, LongSupplier)}
 * 按真实授权位构建最小能力集。
 */
public final class QishuiModule {
    public static final String DISPLAY_NAME = "汽水音乐";

    private QishuiModule() {}

    public static PlatformModule unconfigured() {
        return new Unconfigured();
    }

    public static PlatformModule create(QishuiConfig config) {
        return create(config, new QishuiHttpTransport(), System::currentTimeMillis);
    }

    public static PlatformModule create(QishuiConfig config, QishuiTransport transport, LongSupplier clockMs) {
        if (config == null) throw new IllegalArgumentException("missing config");
        if (config.playbackAuthorized) {
            if (!config.searchAuthorized || !config.libraryAuthorized
                    || !config.qrAuthorized || !config.smsAuthorized
                    || !config.favoritesAuthorized || !config.lyricsAuthorized) {
                throw new IllegalArgumentException("unsupported Qishui capability combination for playback");
            }
            return new FullAuthorized(new QishuiClient(config, transport, clockMs));
        }
        boolean anyAccount = config.qrAuthorized || config.smsAuthorized;
        if (anyAccount) {
            if (!config.searchAuthorized || !config.libraryAuthorized
                    || !config.favoritesAuthorized || !config.lyricsAuthorized) {
                throw new IllegalArgumentException("unsupported Qishui account capability combination");
            }
            if (config.qrAuthorized && config.smsAuthorized) {
                return new AccountCatalog(new QishuiClient(config, transport, clockMs));
            }
            if (config.qrAuthorized) {
                return new QrCatalog(new QishuiClient(config, transport, clockMs));
            }
            return new SmsCatalog(new QishuiClient(config, transport, clockMs));
        }
        if (config.favoritesAuthorized || config.lyricsAuthorized) {
            throw new IllegalArgumentException("favorites and lyrics require authorized account capabilities");
        }
        if (config.searchAuthorized && config.libraryAuthorized) {
            return new CatalogOnly(new QishuiClient(config, transport, clockMs));
        }
        if (!config.searchAuthorized && !config.libraryAuthorized) {
            return unconfigured();
        }
        throw new IllegalArgumentException("unsupported Qishui catalog capability combination");
    }

    private static final class Unconfigured implements PlatformModule {
        @Override public Id id() { return Id.QISHUI; }
        @Override public String displayName() { return DISPLAY_NAME; }
    }

    private static class CatalogOnly implements PlatformModule.Search, PlatformModule.Library {
        final QishuiClient client;
        CatalogOnly(QishuiClient client) { this.client = client; }
        @Override public Id id() { return Id.QISHUI; }
        @Override public String displayName() { return DISPLAY_NAME; }
        @Override public List<Track> search(String query, int limit) throws IOException { return client.search(query, limit); }
        @Override public List<Playlist> playlists() throws IOException { return client.playlists(); }
        @Override public List<Track> tracks(String playlistId) throws IOException { return client.tracks(playlistId); }
    }

    private static class QrCatalog extends CatalogOnly
            implements PlatformModule.Qr, PlatformModule.Favorites, PlatformModule.Lyrics {
        QrCatalog(QishuiClient client) { super(client); }
        @Override public String accountName() { return client.accountName(); }
        @Override public void logout() { client.logout(); }
        @Override public void cancel(String handle) { client.cancel(handle); }
        @Override public String startQr() throws IOException { return client.startQr(); }
        @Override public String qrPayload(String handle) throws IOException { return client.qrPayload(handle); }
        @Override public Status poll(String handle) throws IOException { return client.poll(handle); }
        @Override public List<Track> favorites() throws IOException { return client.favorites(); }
        @Override public void favorite(String trackId, boolean selected) throws IOException { client.favorite(trackId, selected); }
        @Override public String lrc(String trackId) throws IOException { return client.lrc(trackId); }
    }

    private static class SmsCatalog extends CatalogOnly
            implements PlatformModule.Sms, PlatformModule.Favorites, PlatformModule.Lyrics {
        SmsCatalog(QishuiClient client) { super(client); }
        @Override public String accountName() { return client.accountName(); }
        @Override public void logout() { client.logout(); }
        @Override public void cancel(String handle) { client.cancel(handle); }
        @Override public String requestCode(String phone) throws IOException { return client.requestCode(phone); }
        @Override public Status confirm(String handle, String code) throws IOException { return client.confirm(handle, code); }
        @Override public List<Track> favorites() throws IOException { return client.favorites(); }
        @Override public void favorite(String trackId, boolean selected) throws IOException { client.favorite(trackId, selected); }
        @Override public String lrc(String trackId) throws IOException { return client.lrc(trackId); }
    }

    private static class AccountCatalog extends QrCatalog implements PlatformModule.Sms {
        AccountCatalog(QishuiClient client) { super(client); }
        @Override public String requestCode(String phone) throws IOException { return client.requestCode(phone); }
        @Override public Status confirm(String handle, String code) throws IOException { return client.confirm(handle, code); }
    }

    private static final class FullAuthorized extends AccountCatalog implements PlatformModule.Playback {
        FullAuthorized(QishuiClient client) { super(client); }
        @Override public MusicProvider.StreamSource authorizedStream(String trackId, String quality) throws IOException {
            return client.authorizedStream(trackId, quality);
        }
    }
}
