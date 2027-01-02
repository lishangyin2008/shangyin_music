package studio.flow.provider.kugou;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import studio.flow.provider.PlatformModule;
import studio.flow.provider.PlatformModule.AccountProfile;
import studio.flow.provider.PlatformModule.AuthState;
import studio.flow.provider.PlatformModule.CancellationToken;
import studio.flow.provider.PlatformModule.ErrorCode;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.Page;
import studio.flow.provider.PlatformModule.PlatformException;
import studio.flow.provider.PlatformModule.PlaylistSummary;
import studio.flow.provider.PlatformModule.SessionStore;
import studio.flow.provider.PlatformModule.StoredSession;
import studio.flow.provider.PlatformModule.Track;
import studio.flow.provider.internal.SafeJson;

/**
 * 酷狗协议解析器与增强会话/分页离线测试（同包访问 package-private KugouResponseParser）。
 */
public final class KugouProtocolParserTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> obj(String json) throws Exception {
        return SafeJson.asObject(SafeJson.parse(json));
    }

    public static void main(String[] args) throws Exception {
        // 1. 歌单：创建 vs 收藏（list_create_gid）、过滤专辑、songCount 多字段取最大与批量详情补全
        Map<String, Object> plBody = obj("{\"status\":1,\"data\":{\"userid\":\"100\",\"list_count\":4,\"info\":["
                + "{\"listid\":\"001\",\"name\":\"我喜欢\",\"is_def\":1,\"count\":0,\"global_collection_id\":\"gid_own\",\"list_create_userid\":\"100\",\"pic\":\"http://img.example/{size}/a.jpg\"},"
                + "{\"listid\":\"002\",\"name\":\"收藏精选\",\"type\":1,\"count\":0,\"m_count\":12,\"global_collection_id\":\"gid_copy\",\"list_create_gid\":\"gid_origin\",\"list_create_userid\":\"999\"},"
                + "{\"listid\":\"003\",\"name\":\"某专辑\",\"authors\":[{\"name\":\"A\"}],\"count\":8},"
                + "{\"listid\":\"004\",\"name\":\"未知计数\",\"global_collection_id\":\"gid_u\",\"list_create_userid\":\"100\"}"
                + "]}}");
        KugouResponseParser.AccountPage<PlaylistSummary> plPage = KugouResponseParser.parseAccountPlaylists(plBody, "100");
        check(plPage.rawCount == 4, "rawCount keeps filtered rows");
        check(plPage.items.size() == 3, "album row filtered out");
        PlaylistSummary def = plPage.items.get(0);
        check("001".equals(def.id) && def.isDefault && !def.subscribed && def.songCount == 0, "default playlist");
        check("https://img.example/480/a.jpg".equals(def.cover), "cover upgraded and sized");
        PlaylistSummary col = plPage.items.get(1);
        check(col.subscribed && "gid_origin".equals(col.globalId) && col.songCount == 12, "collected uses origin gid and max count");
        PlaylistSummary unk = plPage.items.get(2);
        check(unk.songCount == -1, "missing count represented as -1");

        Map<String, Integer> counts = KugouResponseParser.parseDetailCounts(obj(
                "{\"status\":1,\"data\":[{\"global_collection_id\":\"gid_origin\",\"audio_total\":42},{\"global_collection_id\":\"gid_u\",\"songcount\":7}]}"));
        List<PlaylistSummary> merged = KugouResponseParser.applyDetailCounts(plPage.items, counts);
        check(merged.get(1).songCount == 42, "collected playlist backfilled from detail count");
        check(merged.get(2).songCount == 7, "unknown count backfilled");

        // 账号不匹配直接拒绝
        try {
            KugouResponseParser.parseAccountPlaylists(plBody, "200");
            throw new AssertionError("mismatched userid must fail");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.INVALID_RESPONSE, "mismatch error code");
        }

        // 2. 曲目：relate_goods 按选中 hash 配对，保留重复歌单位置并按 sort 稳定排序
        String h1 = "0123456789abcdef0123456789abcdef";
        String h2 = "fedcba9876543210fedcba9876543210";
        Map<String, Object> songJson = obj("{\"status\":1,\"data\":{\"count\":2,\"songs\":["
                + "{\"hash\":\"" + h1 + "\",\"sort\":\"2\",\"relate_goods\":["
                + "{\"hash\":\"" + h2 + "\",\"songname\":\"错配标题\",\"albumname\":\"错配专辑\",\"info\":{\"duration\":999}},"
                + "{\"hash\":\"" + h1 + "\",\"songname\":\"<b>正确&amp;标题</b>\",\"albumname\":\"正确专辑\",\"info\":{\"duration\":180,\"image\":\"http://c.example/{size}.png\"}}"
                + "],\"singername\":\"歌手甲\"},"
                + "{\"hash\":\"" + h1 + "\",\"sort\":\"0\",\"songname\":\"重复位置\",\"singername\":\"歌手甲\",\"duration\":180},"
                + "{\"dead_row\":true}" // 缺有效 hash 的失效条目安全跳过
                + "]}}");
        KugouResponseParser.AccountPage<KugouResponseParser.OrderedTrack> songs = KugouResponseParser.parseAccountSongs(songJson);
        check(songs.rawCount == 3 && songs.items.size() == 2, "dead row skipped while rawCount kept");
        List<Track> ordered = KugouResponseParser.inPlaylistOrder(songs.items);
        check("重复位置".equals(ordered.get(0).title) && "正确&标题".equals(ordered.get(1).title), "stable sort keeps duplicates");
        check(ordered.get(1).durationMs == 180_000L && "正确专辑".equals(ordered.get(1).album), "relate_goods paired with hash");

        // 空对象 {} 必须判定损坏
        try {
            KugouResponseParser.parseAccountSongs(obj("{\"status\":1,\"data\":{\"songs\":[{}]}}"));
            throw new AssertionError("empty row object must fail");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.INVALID_RESPONSE, "empty row rejected");
        }

        // 3. 分页指纹防死循环与倒序探测
        KugouResponseParser.Pagination pg = new KugouResponseParser.Pagination();
        KugouResponseParser.AccountPage<String> p1 = new KugouResponseParser.AccountPage<>(
                java.util.Collections.singletonList("a"), 30, 60L, "fp1");
        pg = pg.advance(p1);
        check(pg.hasMore && pg.page == 1, "first full page continues");
        try {
            pg.advance(new KugouResponseParser.AccountPage<>(java.util.Collections.singletonList("a"), 30, 60L, "fp1"));
            throw new AssertionError("duplicate fingerprint must stop");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.INVALID_RESPONSE, "loop detected");
        }
        check(KugouResponseParser.pageCount(91L) == 4, "91 tracks -> 4 pages");

        // 4. 歌词 HTTP 200 状态 + Base64 严格 UTF-8 解码 + BOM 剔除
        String b64 = Base64.getEncoder().encodeToString("\uFEFF[00:01.00]酷狗歌词".getBytes(StandardCharsets.UTF_8));
        String lrc = KugouResponseParser.decodeLyricsContent(obj("{\"status\":200,\"errcode\":200,\"content\":\"" + b64 + "\"}"));
        check("[00:01.00]酷狗歌词".equals(lrc), "lyrics decoded cleanly");
        check(KugouResponseParser.parseLyricCandidate(obj("{\"status\":404}")) == null, "404 returns null candidate");

        // 5. 业务错误分类（风控 20028 与登录失效脱敏）
        try {
            KugouResponseParser.ensureBusinessSuccess(obj("{\"status\":0,\"error_code\":20028,\"error_msg\":\"secret token leak\"}"));
            throw new AssertionError("20028 must throw");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.RISK_VERIFICATION_REQUIRED && !expected.getMessage().contains("secret"), "20028 classified safely");
        }
        try {
            KugouResponseParser.ensureBusinessSuccess(obj("{\"status\":0,\"error_code\":20001,\"error_msg\":\"token expired tok123\"}"));
            throw new AssertionError("expired must throw");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.SESSION_EXPIRED && !expected.getMessage().contains("tok123"), "expired classified safely");
        }

        // 6. 媒体链接校验与试听/代次重试策略
        List<String> urls = KugouResponseParser.validateMediaUrls(obj(
                "{\"url\":\"https://cdn.example/a.mp3\",\"backupUrl\":[\"https://user:pass@bad.example/x\",\"javascript:alert(1)\",\"https://cdn.example/b.mp3\"]}"), true);
        check(urls.size() == 2 && urls.get(0).equals("https://cdn.example/a.mp3"), "media urls sanitized");
        check(KugouResponseParser.shouldTryStandardForPreview("320k", KugouResponseParser.PlaybackAccess.PREVIEW), "320k preview allows fallback flag");
        check(!KugouResponseParser.shouldTryStandardForPreview("128k", KugouResponseParser.PlaybackAccess.PREVIEW), "128k does not loop");
        check(KugouResponseParser.nextCandidateForRetry(0, 2, 5L, 6L) == -1, "stale session blocks retry URL");

        // 7. SessionStore 持久化、恢复、detailCounts 回填与 401 清理
        AtomicReference<StoredSession> box = new AtomicReference<>();
        SessionStore store = new SessionStore() {
            @Override public StoredSession read(Id id) { return box.get(); }
            @Override public boolean write(Id id, StoredSession s) { box.set(s); return true; }
            @Override public void clear(Id id) { box.set(null); }
        };
        store.write(Id.KUGOU, new StoredSession("sc-1", "tok-1", "100", "旧昵称", 0L, 1000L));
        KugouConfig cfg = KugouConfig.builder("https://auth.kugou.example")
                .allowSearch(true).allowLibrary(true).allowQr(true).allowSms(true)
                .allowFavorites(true).allowLyrics(true).allowPlayback(true).build();
        PlatformModule mod = KugouModule.create(cfg, req -> {
            if (req.url.contains("/v1/me/profile")) {
                return new KugouTransport.Response(200, "{\"data\":{\"userid\":\"100\",\"nickname\":\"新昵称\"}}");
            }
            if (req.url.contains("/v1/playlists/counts")) {
                return new KugouTransport.Response(200, "{\"status\":1,\"data\":[{\"global_collection_id\":\"gid_c\",\"songcount\":55}]}");
            }
            if (req.url.contains("/v1/me/playlists")) {
                return new KugouTransport.Response(200, "{\"status\":1,\"data\":{\"info\":[{\"listid\":\"09\",\"name\":\"收藏\",\"type\":1,\"count\":0,\"list_create_gid\":\"gid_c\"}]}}");
            }
            return new KugouTransport.Response(401, "{}");
        }, () -> 2000L, store);
        PlatformModule.AccountProfileReader pr = (PlatformModule.AccountProfileReader) mod;
        AccountProfile p = pr.profile();
        check("新昵称".equals(p.nickname) && "新昵称".equals(box.get().accountName), "profile synced to store");
        Page<PlaylistSummary> sum = ((PlatformModule.PagedLibrary) mod).playlistSummaries("", 30, CancellationToken.NONE);
        check(sum.items.size() == 1 && sum.items.get(0).songCount == 55, "detailCounts applied end-to-end");
        try {
            ((PlatformModule.Favorites) mod).favorites();
            throw new AssertionError("401 must fail");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.SESSION_EXPIRED, "401 maps to SESSION_EXPIRED");
        }
        check(box.get() == null && pr.accountName() == null, "401 wipes persisted session");

        // 8. SCANNED 状态直通
        PlatformModule qrMod = KugouModule.create(cfg, req -> {
            if (req.url.contains("/v1/auth/qr/start")) {
                return new KugouTransport.Response(200, "{\"ref\":\"r1\",\"payload\":\"qr://1\",\"expiresAtMs\":90000}");
            }
            return new KugouTransport.Response(200, "{\"status\":\"SCANNED\"}");
        }, () -> 2000L, null);
        String h = ((PlatformModule.Qr) qrMod).startQr();
        check(((PlatformModule.DetailedAccount) qrMod).pollState(h) == AuthState.SCANNED, "SCANNED surfaced");

        System.out.println("KugouProtocolParserTest OK");
    }
}
