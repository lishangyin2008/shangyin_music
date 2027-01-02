package studio.flow;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.PlatformModule;
import studio.flow.provider.PlatformModule.Account;
import studio.flow.provider.PlatformModule.Favorites;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.Lyrics;
import studio.flow.provider.PlatformModule.Playback;
import studio.flow.provider.PlatformModule.Playlist;
import studio.flow.provider.PlatformModule.Qr;
import studio.flow.provider.PlatformModule.Search;
import studio.flow.provider.PlatformModule.Sms;
import studio.flow.provider.PlatformModule.Status;
import studio.flow.provider.PlatformModule.Track;
import studio.flow.provider.PlatformRegistry;
import studio.flow.provider.qishui.QishuiConfig;
import studio.flow.provider.qishui.QishuiHttpTransport;
import studio.flow.provider.qishui.QishuiModule;
import studio.flow.provider.qishui.QishuiTransport;

/**
 * 汽水音乐模块离线契约与边界测试（使用本地伪造 Transport，绝不打入正式包）。
 * 覆盖：默认零能力、HTTPS 校验、19 位雪花 ID 与前导零保留、未登录、
 * 扫码/短信、取消、过期、切号丢弃旧结果、空结果、重复 ID、断网、加密流/试听拒绝。
 */
public final class QishuiModuleTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static QishuiConfig fullConfig() {
        return QishuiConfig.builder("https://authorized.qishui.example")
                .appId("qs-test-app")
                .challengeTtlMs(60_000L)
                .allowSearch(true)
                .allowLibrary(true)
                .allowQr(true)
                .allowSms(true)
                .allowFavorites(true)
                .allowLyrics(true)
                .allowPlayback(true)
                .build();
    }

    public static void main(String[] args) throws Exception {
        // 1. 默认未配置实例零能力
        PlatformModule uncfg = QishuiModule.unconfigured();
        PlatformRegistry baseReg = new PlatformRegistry(uncfg);
        check(baseReg.find(Id.QISHUI, PlatformModule.class) == uncfg, "base module registered");
        check("汽水音乐".equals(uncfg.displayName()), "display name");
        check(baseReg.find(Id.QISHUI, Search.class) == null, "unconfigured hides search");
        check(baseReg.find(Id.QISHUI, Qr.class) == null, "unconfigured hides qr");
        check(baseReg.find(Id.QISHUI, Sms.class) == null, "unconfigured hides sms");
        check(baseReg.find(Id.QISHUI, Playback.class) == null, "unconfigured hides playback");

        // 2. HTTPS 强校验与脱敏
        try {
            QishuiConfig.builder("http://insecure.example").allowSearch(true).allowLibrary(true).build();
            throw new AssertionError("http must be rejected");
        } catch (IllegalArgumentException expected) {}
        check(!fullConfig().toString().contains("qs-test-app"), "appId redacted in toString");
        try {
            new QishuiHttpTransport().execute(new QishuiTransport.Request(
                    "GET", "http://insecure.example/v1/search", null, null, 1000, 1000, 1024, new AtomicBoolean(false)));
            throw new AssertionError("http transport must reject cleartext");
        } catch (IOException expected) {}

        // 3. 完整授权模块：仅保留 19 位雪花数字文本与前导零，并按 ID 去重
        AtomicLong now = new AtomicLong(10_000L);
        AtomicReference<QishuiTransport> handler = new AtomicReference<>(req -> {
            throw new AssertionError("must not call network in constructor");
        });
        PlatformModule full = QishuiModule.create(fullConfig(), req -> handler.get().execute(req), now::get);
        PlatformRegistry reg = new PlatformRegistry(full);
        Qr qr = reg.find(Id.QISHUI, Qr.class);
        Sms sms = reg.find(Id.QISHUI, Sms.class);
        Search search = reg.find(Id.QISHUI, Search.class);
        PlatformModule.Library lib = reg.find(Id.QISHUI, PlatformModule.Library.class);
        Favorites fav = reg.find(Id.QISHUI, Favorites.class);
        Lyrics lyrics = reg.find(Id.QISHUI, Lyrics.class);
        Playback playback = reg.find(Id.QISHUI, Playback.class);

        check(qr.accountName() == null, "initially signed out");
        try {
            lib.playlists();
            throw new AssertionError("playlists requires login");
        } catch (IOException expected) {}

        handler.set(req -> new QishuiTransport.Response(200, "{\"tracks\":[]}"));
        check(search.search("empty", 5).isEmpty(), "empty search result");

        // 未加引号的 19 位雪花 ID 与带前导零的字符串 ID 都应精确保持原样
        handler.set(req -> new QishuiTransport.Response(200,
                "{\"tracks\":["
                        + "{\"id\":7312345678901234567,\"title\":\"Snow\",\"artist\":\"A\",\"album\":\"\",\"cover\":\"\",\"durationMs\":180000},"
                        + "{\"id\":\"7312345678901234567\",\"title\":\"Dup\",\"artist\":\"B\",\"album\":\"\",\"cover\":\"\",\"durationMs\":100},"
                        + "{\"id\":\"00088\",\"title\":\"Zero\",\"artist\":\"C\",\"album\":\"\",\"cover\":\"\",\"durationMs\":2000}"
                        + "]}"));
        List<Track> tracks = search.search("snow", 10);
        check(tracks.size() == 2, "dedup across matching raw string ID");
        check("7312345678901234567".equals(tracks.get(0).id), "19-digit snowflake ID preserved without double loss");
        check("00088".equals(tracks.get(1).id), "leading zeros preserved");

        // 4. 扫码（含取消、过期、确认）
        handler.set(req -> new QishuiTransport.Response(200,
                "{\"ref\":\"qs-ref\",\"payload\":\"aweme://authorizedy?demo=1\",\"expiresAtMs\":40000}"));
        String hCancel = qr.startQr();
        check(hCancel.startsWith("qsc_") && !hCancel.contains("aweme://") && !hCancel.contains("qs-ref"),
                "qr handle opaque");
        qr.cancel(hCancel);
        check(qr.poll(hCancel) == Status.CANCELLED, "cancelled qr stays cancelled");

        String hExp = qr.startQr();
        now.set(40_000L);
        check(qr.poll(hExp) == Status.EXPIRED, "expired qr returns EXPIRED");

        now.set(10_000L);
        String hOk = qr.startQr();
        handler.set(req -> new QishuiTransport.Response(200,
                "{\"status\":\"CONFIRMED\",\"token\":\"qs-tok\",\"accountName\":\"示例汽水号\"}"));
        check(qr.poll(hOk) == Status.CONFIRMED, "qr confirmed");
        check("示例汽水号".equals(reg.find(Id.QISHUI, Account.class).accountName()), "signed in");

        // 5. 歌单、收藏、歌词与播放（拒绝加密流 / 试听流 / 未授权流）
        handler.set(req -> new QishuiTransport.Response(200,
                "{\"playlists\":[{\"id\":\"0077\",\"name\":\"QS List\",\"cover\":\"\",\"subscribed\":true}]}"));
        List<Playlist> pls = lib.playlists();
        check(pls.size() == 1 && "0077".equals(pls.get(0).id), "playlist leading zero preserved");

        handler.set(req -> new QishuiTransport.Response(200, "{\"lrc\":\"[00:02.50]汽水行\"}"));
        check("[00:02.50]汽水行".equals(lyrics.lrc("00088")), "lyrics ok");

        handler.set(req -> new QishuiTransport.Response(200, "{}"));
        fav.favorite("00088", true);

        handler.set(req -> new QishuiTransport.Response(200,
                "{\"authorized\":true,\"encrypted\":true,\"preview\":false,\"url\":\"https://cdn.example/enc.bin\"}"));
        try {
            playback.authorizedStream("00088", "lossless");
            throw new AssertionError("encrypted stream must be rejected without authorized decoder");
        } catch (IOException expected) {}

        handler.set(req -> new QishuiTransport.Response(200,
                "{\"authorized\":true,\"encrypted\":false,\"preview\":true,\"url\":\"https://cdn.example/clip.mp3\"}"));
        try {
            playback.authorizedStream("00088", "std");
            throw new AssertionError("preview stream must be rejected");
        } catch (IOException expected) {}

        handler.set(req -> new QishuiTransport.Response(200,
                "{\"authorized\":true,\"encrypted\":false,\"preview\":false,\"url\":\"https://cdn.example/ok.flac\",\"level\":\"lossless\",\"ext\":\"flac\",\"br\":950,\"fellBack\":false}"));
        MusicProvider.StreamSource src = playback.authorizedStream("00088", "lossless");
        check("flac".equals(src.ext) && src.br == 950, "authorized unencrypted stream accepted");

        // 6. 切号/退出丢弃旧请求
        handler.set(req -> {
            qr.logout();
            return new QishuiTransport.Response(200, "{\"tracks\":[{\"id\":\"00088\",\"title\":\"stale\"}]}");
        });
        try {
            search.search("race", 5);
            throw new AssertionError("stale response discarded");
        } catch (IOException expected) {}

        // 7. 短信登录：仅 QR 授权配置不得暴露 Sms 接口
        PlatformModule qrOnly = QishuiModule.create(
                QishuiConfig.builder("https://authorized.qishui.example")
                        .allowSearch(true).allowLibrary(true).allowQr(true)
                        .allowFavorites(true).allowLyrics(true).build(),
                req -> new QishuiTransport.Response(200, "{}"), now::get);
        PlatformRegistry qrReg = new PlatformRegistry(qrOnly);
        check(qrReg.find(Id.QISHUI, Qr.class) != null && qrReg.find(Id.QISHUI, Sms.class) == null,
                "qr-only module hides sms");

        // 8. 断网异常不泄露敏感信息
        handler.set(req -> { throw new IOException("网络请求失败"); });
        try {
            sms.requestCode("13800138000");
            throw new AssertionError("offline must fail");
        } catch (IOException expected) {
            check(!expected.getMessage().contains("13800138000"), "phone must not leak");
        }

        System.out.println("QishuiModuleTest OK");
    }
}
