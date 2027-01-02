package studio.flow.provider.kugou;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.Playlist;
import studio.flow.provider.PlatformModule.Status;
import studio.flow.provider.PlatformModule.Track;

/**
 * 酷狗音乐授权网关核心适配器。
 * 构造时不发起任何网络请求；所有网络方法为阻塞调用，须在工作线程执行。
 * 仅对接经官方授权的网关契约，不包含逆向参数或模拟响应。
 */
final class KugouClient {
    private static final int MAX_SEARCH_LIMIT = 50;

    private final KugouConfig config;
    private final KugouTransport transport;
    private final KugouSession session;

    KugouClient(KugouConfig config, KugouTransport transport, LongSupplier clockMs) {
        if (config == null) throw new IllegalArgumentException("missing config");
        if (transport == null) throw new IllegalArgumentException("missing transport");
        this.config = config;
        this.transport = transport;
        this.session = new KugouSession(clockMs, config.challengeTtlMs);
    }

    String accountName() {
        return session.accountName();
    }

    void logout() {
        session.logout();
    }

    void cancel(String handle) {
        session.cancel(handle);
    }

    String startQr() throws IOException {
        KugouSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("POST", "/v1/auth/qr/start", "{}", snap, false);
        ensureEpoch(snap);
        String remoteRef = KugouJson.str(root, "ref");
        String qrPayload = KugouJson.str(root, "payload");
        if (remoteRef.trim().isEmpty() || qrPayload.trim().isEmpty()) {
            throw new IOException("二维码挑战返回不完整");
        }
        long expiresAt = KugouJson.longVal(root, "expiresAtMs", 0L);
        return session.createChallenge(KugouSession.ChallengeType.QR, remoteRef, qrPayload, expiresAt).handle;
    }

    String qrPayload(String handle) throws IOException {
        KugouSession.Challenge c = session.getChallenge(handle, KugouSession.ChallengeType.QR);
        if (c == null || c.cancelled.get()) {
            throw new IOException("二维码挑战无效或已取消");
        }
        if (session.isExpired(c)) {
            session.finalizeFailure(handle, Status.EXPIRED);
            throw new IOException("二维码已过期");
        }
        return c.qrPayload;
    }

    Status poll(String handle) throws IOException {
        KugouSession.Challenge c = session.getChallenge(handle, KugouSession.ChallengeType.QR);
        if (c == null || c.cancelled.get()) return Status.CANCELLED;
        if (session.isExpired(c)) return session.finalizeFailure(handle, Status.EXPIRED);
        KugouSession.Snapshot snap = new KugouSession.Snapshot(c.epochAtStart, null, null, c.cancelled);
        Map<String, Object> root = sendJson("GET", "/v1/auth/qr/poll?ref=" + enc(c.remoteRef), null, snap, false);
        if (c.cancelled.get() || !session.isEpochCurrent(c.epochAtStart)) {
            return session.finalizeFailure(handle, Status.CANCELLED);
        }
        if (session.isExpired(c)) {
            return session.finalizeFailure(handle, Status.EXPIRED);
        }
        return resolveAuthStatus(c, root);
    }

    String requestCode(String phone) throws IOException {
        String normalized = normalizePhone(phone);
        KugouSession.Snapshot snap = session.snapshot();
        String body = "{\"phone\":" + KugouJson.quote(normalized) + "}";
        Map<String, Object> root = sendJson("POST", "/v1/auth/sms/request", body, snap, false);
        ensureEpoch(snap);
        String remoteRef = KugouJson.str(root, "ref");
        if (remoteRef.trim().isEmpty()) {
            throw new IOException("短信验证挑战返回不完整");
        }
        long expiresAt = KugouJson.longVal(root, "expiresAtMs", 0L);
        return session.createChallenge(KugouSession.ChallengeType.SMS, remoteRef, "", expiresAt).handle;
    }

    Status confirm(String handle, String code) throws IOException {
        KugouSession.Challenge c = session.getChallenge(handle, KugouSession.ChallengeType.SMS);
        if (c == null || c.cancelled.get()) return Status.CANCELLED;
        if (session.isExpired(c)) return session.finalizeFailure(handle, Status.EXPIRED);
        if (code == null || !code.trim().matches("\\d{4,8}")) {
            throw new IOException("验证码格式无效");
        }
        KugouSession.Snapshot snap = new KugouSession.Snapshot(c.epochAtStart, null, null, c.cancelled);
        String body = "{\"ref\":" + KugouJson.quote(c.remoteRef) + ",\"code\":" + KugouJson.quote(code.trim()) + "}";
        Map<String, Object> root = sendJson("POST", "/v1/auth/sms/confirm", body, snap, false);
        if (c.cancelled.get() || !session.isEpochCurrent(c.epochAtStart)) {
            return session.finalizeFailure(handle, Status.CANCELLED);
        }
        if (session.isExpired(c)) {
            return session.finalizeFailure(handle, Status.EXPIRED);
        }
        return resolveAuthStatus(c, root);
    }

    List<Track> search(String query, int limit) throws IOException {
        String q = query == null ? "" : query.trim();
        if (q.isEmpty() || limit <= 0) {
            return Collections.emptyList();
        }
        int capped = Math.min(MAX_SEARCH_LIMIT, limit);
        KugouSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/search?q=" + enc(q) + "&limit=" + capped, null, snap, false);
        ensureEpoch(snap);
        return parseTracks(root.get("tracks"));
    }

    List<Playlist> playlists() throws IOException {
        KugouSession.Snapshot snap = requireSignedIn();
        Map<String, Object> root = sendJson("GET", "/v1/me/playlists", null, snap, true);
        ensureEpoch(snap);
        return parsePlaylists(root.get("playlists"));
    }

    List<Track> tracks(String playlistId) throws IOException {
        if (playlistId == null || playlistId.trim().isEmpty()) {
            throw new IOException("缺少歌单 ID");
        }
        KugouSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/playlists/" + enc(playlistId) + "/tracks", null, snap, snap.signedIn());
        ensureEpoch(snap);
        return parseTracks(root.get("tracks"));
    }

    List<Track> favorites() throws IOException {
        KugouSession.Snapshot snap = requireSignedIn();
        Map<String, Object> root = sendJson("GET", "/v1/me/favorites", null, snap, true);
        ensureEpoch(snap);
        return parseTracks(root.get("tracks"));
    }

    void favorite(String trackId, boolean selected) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new IOException("缺少曲目 ID");
        }
        KugouSession.Snapshot snap = requireSignedIn();
        String body = "{\"trackId\":" + KugouJson.quote(trackId) + ",\"selected\":" + selected + "}";
        sendJson("POST", "/v1/me/favorites", body, snap, true);
        ensureEpoch(snap);
    }

    String lrc(String trackId) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new IOException("缺少曲目 ID");
        }
        KugouSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/tracks/" + enc(trackId) + "/lyrics", null, snap, snap.signedIn());
        ensureEpoch(snap);
        return KugouJson.str(root, "lrc");
    }

    MusicProvider.StreamSource authorizedStream(String trackId, String quality) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new IOException("缺少曲目 ID");
        }
        KugouSession.Snapshot snap = requireSignedIn();
        String q = (quality == null || quality.trim().isEmpty()) ? "standard" : quality.trim();
        Map<String, Object> root = sendJson("GET",
                "/v1/tracks/" + enc(trackId) + "/stream?quality=" + enc(q), null, snap, true);
        ensureEpoch(snap);
        boolean authorized = KugouJson.bool(root, "authorized", false);
        boolean preview = KugouJson.bool(root, "preview", true);
        String streamUrl = KugouJson.str(root, "url");
        if (!authorized) {
            throw new IOException("未授权播放该曲目");
        }
        if (preview) {
            throw new IOException("仅提供试听预览，不可作为完整播放音源");
        }
        validateHttpsStreamUrl(streamUrl);
        String level = KugouJson.str(root, "level");
        String ext = KugouJson.str(root, "ext");
        int br = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, KugouJson.longVal(root, "br", 0L)));
        boolean fellBack = KugouJson.bool(root, "fellBack", false);
        return new MusicProvider.StreamSource(streamUrl, level, ext, br, fellBack);
    }

    private Status resolveAuthStatus(KugouSession.Challenge c, Map<String, Object> root) {
        String state = KugouJson.str(root, "status").toUpperCase(Locale.ROOT);
        switch (state) {
            case "WAITING":
                return Status.WAITING;
            case "CONFIRMED":
                return session.commitLogin(c, KugouJson.str(root, "token"), KugouJson.str(root, "accountName"));
            case "EXPIRED":
                return session.finalizeFailure(c.handle, Status.EXPIRED);
            case "DENIED":
                return session.finalizeFailure(c.handle, Status.DENIED);
            case "CANCELLED":
                return session.finalizeFailure(c.handle, Status.CANCELLED);
            default:
                return session.finalizeFailure(c.handle, Status.DENIED);
        }
    }

    private List<Track> parseTracks(Object arrayObj) {
        List<Object> raw = KugouJson.asArray(arrayObj);
        if (raw.isEmpty()) return Collections.emptyList();
        // 按原始字符串 ID（保留前导零）去重并维持返回顺序
        LinkedHashMap<String, Track> unique = new LinkedHashMap<>();
        for (Object item : raw) {
            Map<String, Object> m = KugouJson.asObject(item);
            String id = KugouJson.idStr(m, "id");
            if (id.trim().isEmpty()) continue;
            if (unique.containsKey(id)) continue;
            long duration = Math.max(0L, KugouJson.longVal(m, "durationMs", 0L));
            unique.put(id, new Track(
                    Id.KUGOU,
                    id,
                    KugouJson.str(m, "title"),
                    KugouJson.str(m, "artist"),
                    KugouJson.str(m, "album"),
                    KugouJson.str(m, "cover"),
                    duration
            ));
        }
        return unique.isEmpty() ? Collections.<Track>emptyList() : new ArrayList<>(unique.values());
    }

    private List<Playlist> parsePlaylists(Object arrayObj) {
        List<Object> raw = KugouJson.asArray(arrayObj);
        if (raw.isEmpty()) return Collections.emptyList();
        LinkedHashMap<String, Playlist> unique = new LinkedHashMap<>();
        for (Object item : raw) {
            Map<String, Object> m = KugouJson.asObject(item);
            String id = KugouJson.idStr(m, "id");
            if (id.trim().isEmpty() || unique.containsKey(id)) continue;
            unique.put(id, new Playlist(
                    id,
                    KugouJson.str(m, "name"),
                    KugouJson.str(m, "cover"),
                    KugouJson.bool(m, "subscribed", false)
            ));
        }
        return unique.isEmpty() ? Collections.<Playlist>emptyList() : new ArrayList<>(unique.values());
    }

    private KugouSession.Snapshot requireSignedIn() throws IOException {
        KugouSession.Snapshot snap = session.snapshot();
        if (!snap.signedIn()) {
            throw new IOException("未登录酷狗音乐账号");
        }
        return snap;
    }

    private void ensureEpoch(KugouSession.Snapshot snap) throws IOException {
        if (snap.cancelFlag.get() || !session.isEpochCurrent(snap.epoch)) {
            throw new IOException("账号已切换，已丢弃过期请求结果");
        }
    }

    private Map<String, Object> sendJson(String method, String pathAndQuery, String body,
                                         KugouSession.Snapshot snap, boolean sendAuth) throws IOException {
        if (snap.cancelFlag.get()) {
            throw new IOException("请求已取消");
        }
        LinkedHashMap<String, String> headers = new LinkedHashMap<>();
        if (!config.appId.isEmpty()) {
            headers.put("X-App-Id", config.appId);
        }
        if (sendAuth && snap.signedIn()) {
            headers.put("Authorization", "Bearer " + snap.token);
        }
        KugouTransport.Request req = new KugouTransport.Request(
                method,
                config.baseUrl + pathAndQuery,
                headers,
                body,
                config.connectTimeoutMs,
                config.readTimeoutMs,
                config.maxResponseBytes,
                snap.cancelFlag
        );
        KugouTransport.Response resp = transport.execute(req);
        if (resp == null) {
            throw new IOException("网络响应为空");
        }
        if (resp.statusCode == 401 || resp.statusCode == 403) {
            throw new IOException("酷狗授权无效或权限不足 (" + resp.statusCode + ")");
        }
        if (resp.statusCode < 200 || resp.statusCode >= 300) {
            throw new IOException("酷狗服务请求失败 (" + resp.statusCode + ")");
        }
        return KugouJson.asObject(KugouJson.parse(resp.body));
    }

    private static String normalizePhone(String phone) throws IOException {
        if (phone == null) throw new IOException("手机号为空");
        String digits = phone.trim().replace(" ", "").replace("-", "");
        if (!digits.matches("\\+?\\d{6,16}")) {
            throw new IOException("手机号格式无效");
        }
        return digits;
    }

    private static void validateHttpsStreamUrl(String url) throws IOException {
        if (url == null || url.trim().isEmpty()) {
            throw new IOException("授权播放地址为空");
        }
        try {
            URI uri = URI.create(url.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getHost().isEmpty()) {
                throw new IOException("授权播放地址必须为有效 HTTPS 链接");
            }
        } catch (IllegalArgumentException e) {
            throw new IOException("授权播放地址格式无效");
        }
    }

    private static String enc(String raw) {
        try {
            return URLEncoder.encode(raw, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 unavailable", e);
        }
    }
}
