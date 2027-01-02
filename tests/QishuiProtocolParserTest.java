package studio.flow.provider.qishui;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import studio.flow.provider.PlatformModule;
import studio.flow.provider.PlatformModule.AccountProfile;
import studio.flow.provider.PlatformModule.CancellationToken;
import studio.flow.provider.PlatformModule.ErrorCode;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.PlatformException;
import studio.flow.provider.PlatformModule.PlaylistSummary;
import studio.flow.provider.PlatformModule.SessionStore;
import studio.flow.provider.PlatformModule.StoredSession;
import studio.flow.provider.PlatformModule.Track;
import studio.flow.provider.internal.SafeJson;

/**
 * 汽水协议解析器与增强会话/游标离线测试（同包访问 package-private QishuiResponseParser）。
 */
public final class QishuiProtocolParserTest {
    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static Map<String, Object> obj(String json) throws Exception {
        return SafeJson.asObject(SafeJson.parse(json));
    }

    public static void main(String[] args) throws Exception {
        // 1. 歌单 ID 严格数字校验（保留 19 位雪花与前导零，拒绝非数字与全零）
        check("0007312345678901234".equals(QishuiResponseParser.validatePlaylistId("0007312345678901234")),
                "leading zeros and snowflake digits preserved");
        for (String bad : new String[]{"", "0", "000", "abc", "12-34"}) {
            try {
                QishuiResponseParser.validatePlaylistId(bad);
                throw new AssertionError("expected invalid id: " + bad);
            } catch (PlatformException expected) {
                check(expected.code == ErrorCode.INVALID_RESPONSE, "bad id error code");
            }
        }

        // 2. 账号资料解析（含嵌套 my_info、avatar_larger 与 19 位雪花 UID）
        AccountProfile prof = QishuiResponseParser.parseProfile(obj(
                "{\"data\":{\"my_info\":{\"user_id\":7398765432109876543,\"nickname\":\"<i>汽水昵称</i>\",\"douyin_id\":\"dy_x\",\"is_vip\":1,"
                        + "\"avatar_larger\":{\"url_list\":[\"http://p3.example/av.png\"]}}}}"));
        check("7398765432109876543".equals(prof.uid), "19-digit uid preserved");
        check("汽水昵称".equals(prof.nickname), "html stripped");
        check("https://p3.example/av.png".equals(prof.avatarUrl), "avatar upgraded to https");
        check("VIP".equals(prof.vipHint), "vip hint parsed");

        // 3. 车机/混合收藏歌单解析（resource_cnt.track_cnt、type=1 我喜欢、isExplicitlyPublic、封面模板）
        List<PlaylistSummary> pls = QishuiResponseParser.parsePlaylists(obj(
                "{\"data\":{\"mixed_collections\":["
                        + "{\"entity\":{\"playlist\":{\"base_info\":{\"id\":7300000000000000001,\"title\":\"我喜欢的音乐\",\"type\":1,\"is_private\":false},"
                        + "\"resource_cnt\":{\"track_cnt\":128},"
                        + "\"display_info\":{\"url_cover\":{\"uri\":\"tos-cn/abc\",\"template_prefix\":\"tplv-luna\",\"urls\":[\"https://p3-luna.douyinpic.com/img/\"]}},"
                        + "\"relation_info\":{\"owner\":{\"nickname\":\"我自己\"}}}}},"
                        + "{\"playlist\":{\"base_info\":{\"id\":\"00042\",\"title\":\"公开合集\",\"is_private\":false},\"resource_cnt\":{\"track_cnt\":9}}}"
                        + "]}}"), true);
        check(pls.size() == 2, "both collections parsed");
        check("7300000000000000001".equals(pls.get(0).id) && pls.get(0).isDefault && !pls.get(0).subscribed
                && pls.get(0).songCount == 128 && !QishuiResponseParser.isExplicitlyPublic(pls.get(0)),
                "liked playlist is default and not anonymous public");
        check(pls.get(0).cover.contains("tos-cn/abc~tplv-luna-image.image"), "car cover template applied");
        check("00042".equals(pls.get(1).id) && pls.get(1).subscribed
                && QishuiResponseParser.isExplicitlyPublic(pls.get(1)),
                "collected public playlist keeps leading zero and public flag");

        // 4. 曲目解析与 bit_rates 脱敏（剔除 player_info 播放 URL/token）
        Map<String, Object> searchTrackJson = obj(
                "{\"base_info\":{\"id\":7412345678901234567,\"name\":\"雪花&amp;夜曲\",\"duration_ms\":215000},"
                        + "\"related_info\":{\"artist_links\":[{\"name\":\"甲\"},{\"name\":\"乙\"}],\"album_link\":{\"name\":\"冬夜\"}},"
                        + "\"display_info\":{\"cover_url\":{\"uri\":\"u1\",\"template_prefix\":\"tplv-1\"}},"
                        + "\"player_info\":{\"full\":{\"url\":\"https://secret.example/audio?token=leaked\",\"bit_rates\":[{\"br\":320000,\"size\":5000,\"quality\":\"higher\"}]}}}");
        Track t = QishuiResponseParser.parseTrack(searchTrackJson);
        check("7412345678901234567".equals(t.id) && "雪花&夜曲".equals(t.title)
                && "甲 / 乙".equals(t.artist) && t.durationMs == 215_000L, "search track mapped");
        check(t.cover.startsWith("https://p3-luna.douyinpic.com/img/u1~tplv-1"), "cover template built");
        List<QishuiResponseParser.BitRateInfo> brs = QishuiResponseParser.sanitizeBitRates(searchTrackJson);
        check(brs.size() == 1 && brs.get(0).br == 320000L && "higher".equals(brs.get(0).quality), "bit_rates extracted cleanly");

        // 5. 游标前进防死循环 & 正计数空结果告警
        try {
            QishuiResponseParser.parsePlaylistTracks(obj(
                    "{\"data\":{\"media_entities\":[{\"track\":{\"id\":\"0099\",\"name\":\"A\",\"duration\":1000}}],"
                            + "\"has_more\":true,\"next_cursor\":\"10\"}}"), "10", true, 1);
            throw new AssertionError("stuck cursor must throw");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.INVALID_RESPONSE, "non-advancing cursor caught");
        }
        try {
            QishuiResponseParser.parsePlaylistTracks(obj(
                    "{\"data\":{\"media_resources\":[],\"has_more\":false}}"), "", false, 5);
            throw new AssertionError("empty first page with positive expected count must fail");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.INVALID_RESPONSE, "empty non-empty playlist caught");
        }

        // 6. 业务错误脱敏分类（会话失效、限流、风控 2046、SMS 关闭 16）
        int[] codes = {28001003, 1000016, 7, 2046, 16};
        ErrorCode[] expectedCodes = {
                ErrorCode.SESSION_EXPIRED, ErrorCode.SESSION_EXPIRED,
                ErrorCode.RATE_LIMITED, ErrorCode.RISK_VERIFICATION_REQUIRED, ErrorCode.UNAUTHORIZED
        };
        for (int i = 0; i < codes.length; i++) {
            try {
                QishuiResponseParser.ensureBusinessSuccess(obj("{\"err_no\":" + codes[i] + ",\"message\":\"leak-secret\"}"));
                throw new AssertionError("code must throw: " + codes[i]);
            } catch (PlatformException e) {
                check(e.code == expectedCodes[i] && !e.getMessage().contains("leak-secret"),
                        "classified code " + codes[i]);
            }
        }

        // 7. 公开歌单请求不带个人 Authorization 头 & SessionStore 401 清理
        AtomicReference<StoredSession> box = new AtomicReference<>();
        SessionStore store = new SessionStore() {
            @Override public StoredSession read(Id id) { return box.get(); }
            @Override public boolean write(Id id, StoredSession s) { box.set(s); return true; }
            @Override public void clear(Id id) { box.set(null); }
        };
        store.write(Id.QISHUI, new StoredSession("qs-sc-1", "qs-tok-secret", "7398765432109876543", "汽水号", 0L, 1000L));
        AtomicBoolean sawAuthHeader = new AtomicBoolean(false);
        QishuiConfig cfg = QishuiConfig.builder("https://auth.qishui.example")
                .allowSearch(true).allowLibrary(true).allowQr(true).allowSms(true)
                .allowFavorites(true).allowLyrics(true).allowPlayback(true).build();
        PlatformModule mod = QishuiModule.create(cfg, req -> {
            if (req.url.contains("/v1/me/playlists")) {
                return new QishuiTransport.Response(200,
                        "{\"data\":{\"playlists\":[{\"base_info\":{\"id\":\"00042\",\"title\":\"公开\",\"is_private\":false},\"resource_cnt\":{\"track_cnt\":1}}]}}");
            }
            if (req.url.contains("/v1/playlists/00042/tracks")) {
                sawAuthHeader.set(req.headers.containsKey("Authorization"));
                return new QishuiTransport.Response(200,
                        "{\"data\":{\"media_resources\":[{\"track\":{\"id\":\"001\",\"name\":\"Song\",\"duration\":2000}}],\"has_more\":false}}");
            }
            return new QishuiTransport.Response(401, "{}");
        }, () -> 2000L, store);
        PlatformModule.PagedLibrary lib = (PlatformModule.PagedLibrary) mod;
        check(lib.playlistSummaries("", 50, CancellationToken.NONE).items.size() == 1, "playlists loaded");
        check(lib.playlistTrackPage("00042", "", 50, CancellationToken.NONE).items.size() == 1, "tracks loaded");
        check(!sawAuthHeader.get(), "explicitly public playlist omits bearer token");
        try {
            ((PlatformModule.Favorites) mod).favorites();
            throw new AssertionError("401 must expire session");
        } catch (PlatformException expected) {
            check(expected.code == ErrorCode.SESSION_EXPIRED, "401 -> SESSION_EXPIRED");
        }
        check(box.get() == null, "401 clears stored session");

        System.out.println("QishuiProtocolParserTest OK");
    }
}
