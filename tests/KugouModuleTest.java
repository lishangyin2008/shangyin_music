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
import studio.flow.provider.PlatformModule.Playlist;
import studio.flow.provider.PlatformModule.Qr;
import studio.flow.provider.PlatformModule.Search;
import studio.flow.provider.PlatformModule.Sms;
import studio.flow.provider.PlatformModule.Status;
import studio.flow.provider.PlatformModule.Track;
import studio.flow.provider.PlatformRegistry;
import studio.flow.provider.kugou.KugouConfig;
import studio.flow.provider.kugou.KugouHttpTransport;
import studio.flow.provider.kugou.KugouModule;
import studio.flow.provider.kugou.KugouTransport;

/**
 * 酷狗音乐模块离线契约与边界测试（使用本地伪造 Transport，绝不打入正式包）。
 * 覆盖：未配置默认零能力、HTTPS 强校验、未登录、扫码/短信登录、不透明句柄、
 * 取消、过期、切号丢弃旧结果、空结果、重复 ID 与前导零保留、断网、试听拒绝。
 */
public final class KugouModuleTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static KugouConfig fullConfig() {
        return KugouConfig.builder("https://authorized.kugou.example")
                .appId("test-app")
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

    private static KugouConfig accountNoPlaybackConfig() {
        return KugouConfig.builder("https://authorized.kugou.example")
                .challengeTtlMs(60_000L)
                .allowSearch(true)
                .allowLibrary(true)
                .allowQr(true)
                .allowSms(true)
                .allowFavorites(true)
                .allowLyrics(true)
                .build();
    }

    public static void main(String[] args) throws Exception {
        // 1. 默认未配置实例：注册后不声明任何未授权能力
        PlatformModule uncfg = KugouModule.unconfigured();
        PlatformRegistry baseReg = new PlatformRegistry(uncfg);
        check(baseReg.find(Id.KUGOU, PlatformModule.class) == uncfg, "base module registered");
        check("酷狗音乐".equals(uncfg.displayName()), "display name");
        check(baseReg.find(Id.KUGOU, Search.class) == null, "unconfigured hides search");
        check(baseReg.find(Id.KUGOU, PlatformModule.Library.class) == null, "unconfigured hides library");
        check(baseReg.find(Id.KUGOU, Qr.class) == null, "unconfigured hides qr");
        check(baseReg.find(Id.KUGOU, Sms.class) == null, "unconfigured hides sms");
        check(baseReg.find(Id.KUGOU, Favorites.class) == null, "unconfigured hides favorites");
        check(baseReg.find(Id.KUGOU, PlatformModule.Lyrics.class) == null, "unconfigured hides lyrics");
        check(baseReg.find(Id.KUGOU, PlatformModule.Playback.class) == null, "unconfigured hides playback");

        // 2. 强制 HTTPS 配置校验与脱敏 toString
        try {
            KugouConfig.builder("http://insecure.example").allowSearch(true).allowLibrary(true).build();
            throw new AssertionError("http must be rejected");
        } catch (IllegalArgumentException expected) {}
        check(!fullConfig().toString().contains("test-app"), "appId redacted in toString");
        KugouHttpTransport realHttp = new KugouHttpTransport();
        try {
            realHttp.execute(new KugouTransport.Request("GET", "http://insecure.example/v1/search",
                    null, null, 1000, 1000, 1024, new AtomicBoolean(false)));
            throw new AssertionError("http transport must reject cleartext");
        } catch (IOException expected) {}

        // 3. 登录不代表有播放权限
        PlatformModule noPb = KugouModule.create(accountNoPlaybackConfig(), req -> {
            throw new AssertionError("constructor or unused path must not hit network");
        }, () -> 1000L);
        PlatformRegistry noPbReg = new PlatformRegistry(noPb);
        check(noPbReg.find(Id.KUGOU, Qr.class) != null, "qr enabled");
        check(noPbReg.find(Id.KUGOU, Sms.class) != null, "sms enabled");
        check(noPbReg.find(Id.KUGOU, PlatformModule.Playback.class) == null, "playback remains disabled without explicit grant");

        // 4. 完整授权模块：构造不发网、未登录拦截、空结果、重复 ID 与前导零保留
        AtomicLong now = new AtomicLong(10_000L);
        AtomicReference<KugouTransport> handler = new AtomicReference<>(req -> {
            throw new AssertionError("must not execute network in constructor");
        });
        PlatformModule full = KugouModule.create(fullConfig(), req -> handler.get().execute(req), now::get);
        PlatformRegistry reg = new PlatformRegistry(full);
        Qr qr = reg.find(Id.KUGOU, Qr.class);
        Sms sms = reg.find(Id.KUGOU, Sms.class);
        Search search = reg.find(Id.KUGOU, Search.class);
        PlatformModule.Library lib = reg.find(Id.KUGOU, PlatformModule.Library.class);
        Favorites fav = reg.find(Id.KUGOU, Favorites.class);
        PlatformModule.Lyrics lyrics = reg.find(Id.KUGOU, PlatformModule.Lyrics.class);
        PlatformModule.Playback playback = reg.find(Id.KUGOU, PlatformModule.Playback.class);

        check(qr.accountName() == null, "initially signed out");
        try {
            lib.playlists();
            throw new AssertionError("playlists requires login");
        } catch (IOException expected) {}
        try {
            fav.favorites();
            throw new AssertionError("favorites requires login");
        } catch (IOException expected) {}
        try {
            playback.authorizedStream("0001:abc", "lossless");
            throw new AssertionError("playback requires login");
        } catch (IOException expected) {}

        // 空查询直接返回空集合，不触发网络
        check(search.search("   ", 10).isEmpty(), "blank search empty without net");

        // 空结果与重复 ID + 前导零
        handler.set(req -> new KugouTransport.Response(200, "{\"tracks\":[]}"));
        check(search.search("nothing", 10).isEmpty(), "empty search response");

        handler.set(req -> new KugouTransport.Response(200,
                "{\"tracks\":["
                        + "{\"id\":\"0001:abc\",\"title\":\"A\",\"artist\":\"X\",\"album\":\"Al\",\"cover\":\"\",\"durationMs\":123000},"
                        + "{\"id\":\"0001:abc\",\"title\":\"Dup\",\"artist\":\"Y\",\"album\":\"Al\",\"cover\":\"\",\"durationMs\":999},"
                        + "{\"id\":\"0099\",\"title\":\"B\",\"artist\":\"Z\",\"album\":\"\",\"cover\":\"\",\"durationMs\":-5}"
                        + "]}"));
        List<Track> found = search.search("test", 10);
        check(found.size() == 2, "duplicate IDs deduplicated");
        check("0001:abc".equals(found.get(0).id) && "A".equals(found.get(0).title), "leading zeros and first item kept");
        check("0099".equals(found.get(1).id) && found.get(1).durationMs == 0L, "negative duration clamped");

        // 5. 扫码登录：不透明句柄、取消、过期、确认登录
        handler.set(req -> new KugouTransport.Response(200,
                "{\"ref\":\"secret-remote-ref\",\"payload\":\"kgqr://opaque-test\",\"expiresAtMs\":50000}"));
        String qrHandle = qr.startQr();
        check(qrHandle.startsWith("kgc_") && !qrHandle.contains("secret-remote-ref") && !qrHandle.contains("kgqr://"),
                "qr handle must be opaque");
        check("kgqr://opaque-test".equals(qr.qrPayload(qrHandle)), "qr payload accessible before expiry");
        qr.cancel(qrHandle);
        check(qr.poll(qrHandle) == Status.CANCELLED, "cancelled qr stays cancelled");

        String expHandle = qr.startQr();
        now.set(50_000L);
        check(qr.poll(expHandle) == Status.EXPIRED, "expired qr returns EXPIRED");
        check(qr.accountName() == null, "expired qr must not sign in");

        // 正常扫码确认
        now.set(10_000L);
        String okQr = qr.startQr();
        handler.set(req -> {
            check(req.url.contains("ref=secret-remote-ref"), "poll uses remote ref internally");
            return new KugouTransport.Response(200,
                    "{\"status\":\"CONFIRMED\",\"token\":\"tok-secret\",\"accountName\":\"示例账号\"}");
        });
        check(qr.poll(okQr) == Status.CONFIRMED, "qr confirmed");
        check("示例账号".equals(reg.find(Id.KUGOU, Account.class).accountName()), "signed in name");

        // 6. 登录后歌单（前导零 + 去重）、收藏、歌词、播放授权与试听拒绝
        handler.set(req -> new KugouTransport.Response(200,
                "{\"playlists\":["
                        + "{\"id\":\"00042\",\"name\":\"List A\",\"cover\":\"\",\"subscribed\":false},"
                        + "{\"id\":\"00042\",\"name\":\"Dup\",\"cover\":\"\",\"subscribed\":true}"
                        + "]}"));
        List<Playlist> pls = lib.playlists();
        check(pls.size() == 1 && "00042".equals(pls.get(0).id), "playlist leading zero and dedup");

        handler.set(req -> new KugouTransport.Response(200, "{\"lrc\":\"[00:01.00]行一\"}"));
        check("[00:01.00]行一".equals(lyrics.lrc("0001:abc")), "lyrics returned");

        handler.set(req -> {
            check("POST".equals(req.method) && req.body.contains("\"0001:abc\""), "favorite payload preserves id");
            return new KugouTransport.Response(200, "{}");
        });
        fav.favorite("0001:abc", true);

        handler.set(req -> new KugouTransport.Response(200,
                "{\"authorized\":true,\"preview\":true,\"url\":\"https://cdn.example/clip.mp3\",\"level\":\"std\",\"ext\":\"mp3\",\"br\":128}"));
        try {
            playback.authorizedStream("0001:abc", "std");
            throw new AssertionError("preview stream must be rejected");
        } catch (IOException expected) {}

        handler.set(req -> new KugouTransport.Response(200,
                "{\"authorized\":false,\"preview\":false,\"url\":\"https://cdn.example/full.flac\"}"));
        try {
            playback.authorizedStream("0001:abc", "lossless");
            throw new AssertionError("unauthorized stream must be rejected");
        } catch (IOException expected) {}

        handler.set(req -> new KugouTransport.Response(200,
                "{\"authorized\":true,\"preview\":false,\"url\":\"https://cdn.example/full.flac\",\"level\":\"lossless\",\"ext\":\"flac\",\"br\":900,\"fellBack\":false}"));
        MusicProvider.StreamSource src = playback.authorizedStream("0001:abc", "lossless");
        check("flac".equals(src.ext) && src.br == 900 && !src.fellBack, "authorized full stream accepted");

        // 7. 切号/退出时丢弃旧在途结果
        handler.set(req -> {
            qr.logout(); // 模拟请求返回前发生退出/切号
            return new KugouTransport.Response(200, "{\"tracks\":[{\"id\":\"007\",\"title\":\"stale\"}]}");
        });
        try {
            search.search("race", 5);
            throw new AssertionError("stale response after logout must be discarded");
        } catch (IOException expected) {}

        // 8. 短信登录：句柄不含手机号、取消与错误不回显验证码
        handler.set(req -> new KugouTransport.Response(200, "{\"ref\":\"sms-ref\",\"expiresAtMs\":90000}"));
        String smsHandle = sms.requestCode("13800138000");
        check(smsHandle.startsWith("kgc_") && !smsHandle.contains("13800138000") && !smsHandle.contains("sms-ref"),
                "sms handle must be opaque");
        handler.set(req -> {
            sms.cancel(smsHandle); // 模拟并发取消
            return new KugouTransport.Response(200, "{\"status\":\"CONFIRMED\",\"token\":\"late-tok\",\"accountName\":\"Late\"}");
        });
        check(sms.confirm(smsHandle, "123456") == Status.CANCELLED, "late sms confirm after cancel discarded");
        check(sms.accountName() == null, "cancelled sms must not sign in");

        // 9. 断网异常不泄露敏感参数
        handler.set(req -> { throw new IOException("网络请求失败"); });
        try {
            search.search("offline", 5);
            throw new AssertionError("offline must throw IOException");
        } catch (IOException expected) {
            check(!expected.getMessage().contains("tok-secret"), "error must not leak token");
        }

        // 10. 非法能力组合拒绝注册
        try {
            KugouConfig bad = KugouConfig.builder("https://authorized.kugou.example")
                    .allowPlayback(true)
                    .build();
            KugouModule.create(bad, req -> new KugouTransport.Response(200, "{}"), now::get);
            throw new AssertionError("partial playback combo must fail loudly");
        } catch (IllegalArgumentException expected) {}

        System.out.println("KugouModuleTest OK");
    }
}
