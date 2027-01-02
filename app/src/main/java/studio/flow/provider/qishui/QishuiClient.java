package studio.flow.provider.qishui;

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
import java.util.function.LongSupplier;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.Playlist;
import studio.flow.provider.PlatformModule.Status;
import studio.flow.provider.PlatformModule.Track;

/**
 * 汽水音乐授权网关核心适配器。
 * 构造时不发起任何网络请求；所有网络方法为阻塞调用，须在工作线程执行。
 * 保留 19 位雪花 ID 与前导零；拒绝未授权、仅试听或未接入官方解码组件的加密流。
 */
final class QishuiClient {
    private static final int MAX_SEARCH_LIMIT = 50;

    private final QishuiConfig config;
    private final QishuiTransport transport;
    private final QishuiSession session;

    QishuiClient(QishuiConfig config, QishuiTransport transport, LongSupplier clockMs) {
        if (config == null) throw new IllegalArgumentException("missing config");
        if (transport == null) throw new IllegalArgumentException("missing transport");
        this.config = config;
        this.transport = transport;
        this.session = new QishuiSession(clockMs, config.challengeTtlMs);
    }

    String accountName() { return session.accountName(); }
    void logout() { session.logout(); }
    void cancel(String handle) { session.cancel(handle); }

    String startQr() throws IOException {
        QishuiSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("POST", "/v1/auth/qr/start", "{}", snap, false);
        ensureEpoch(snap);
        String remoteRef = QishuiJson.str(root, "ref");
        String qrPayload = QishuiJson.str(root, "payload");
        if (remoteRef.trim().isEmpty() || qrPayload.trim().isEmpty()) {
            throw new IOException("二维码挑战返回不完整");
        }
        long expiresAt = QishuiJson.longVal(root, "expiresAtMs", 0L);
        return session.createChallenge(QishuiSession.ChallengeType.QR, remoteRef, qrPayload, expiresAt).handle;
    }

    String qrPayload(String handle) throws IOException {
        QishuiSession.Challenge c = session.getChallenge(handle, QishuiSession.ChallengeType.QR);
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
        QishuiSession.Challenge c = session.getChallenge(handle, QishuiSession.ChallengeType.QR);
        if (c == null || c.cancelled.get()) return Status.CANCELLED;
        if (session.isExpired(c)) return session.finalizeFailure(handle, Status.EXPIRED);
        QishuiSession.Snapshot snap = new QishuiSession.Snapshot(c.epochAtStart, null, null, c.cancelled);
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
        QishuiSession.Snapshot snap = session.snapshot();
        String body = "{\"phone\":" + QishuiJson.quote(normalized) + "}";
        Map<String, Object> root = sendJson("POST", "/v1/auth/sms/request", body, snap, false);
        ensureEpoch(snap);
        String remoteRef = QishuiJson.str(root, "ref");
        if (remoteRef.trim().isEmpty()) {
            throw new IOException("短信验证挑战返回不完整");
        }
        long expiresAt = QishuiJson.longVal(root, "expiresAtMs", 0L);
        return session.createChallenge(QishuiSession.ChallengeType.SMS, remoteRef, "", expiresAt).handle;
    }

    Status confirm(String handle, String code) throws IOException {
        QishuiSession.Challenge c = session.getChallenge(handle, QishuiSession.ChallengeType.SMS);
        if (c == null || c.cancelled.get()) return Status.CANCELLED;
        if (session.isExpired(c)) return session.finalizeFailure(handle, Status.EXPIRED);
        if (code == null || !code.trim().matches("\\d{4,8}")) {
            throw new IOException("验证码格式无效");
        }
        QishuiSession.Snapshot snap = new QishuiSession.Snapshot(c.epochAtStart, null, null, c.cancelled);
        String body = "{\"ref\":" + QishuiJson.quote(c.remoteRef) + ",\"code\":" + QishuiJson.quote(code.trim()) + "}";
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
        if (q.isEmpty() || limit <= 0) return Collections.emptyList();
        int capped = Math.min(MAX_SEARCH_LIMIT, limit);
        QishuiSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/search?q=" + enc(q) + "&limit=" + capped, null, snap, false);
        ensureEpoch(snap);
        return parseTracks(root.get("tracks"));
    }

    List<Playlist> playlists() throws IOException {
        QishuiSession.Snapshot snap = requireSignedIn();
        Map<String, Object> root = sendJson("GET", "/v1/me/playlists", null, snap, true);
        ensureEpoch(snap);
        return parsePlaylists(root.get("playlists"));
    }

    List<Track> tracks(String playlistId) throws IOException {
        if (playlistId == null || playlistId.trim().isEmpty()) {
            throw new IOException("缺少歌单 ID");
        }
        QishuiSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/playlists/" + enc(playlistId) + "/tracks", null, snap, snap.signedIn());
        ensureEpoch(snap);
        return parseTracks(root.get("tracks"));
    }

    List<Track> favorites() throws IOException {
        QishuiSession.Snapshot snap = requireSignedIn();
        Map<String, Object> root = sendJson("GET", "/v1/me/favorites", null, snap, true);
        ensureEpoch(snap);
        return parseTracks(root.get("tracks"));
    }

    void favorite(String trackId, boolean selected) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new IOException("缺少曲目 ID");
        }
        QishuiSession.Snapshot snap = requireSignedIn();
        String body = "{\"trackId\":" + QishuiJson.quote(trackId) + ",\"selected\":" + selected + "}";
        sendJson("POST", "/v1/me/favorites", body, snap, true);
        ensureEpoch(snap);
    }

    String lrc(String trackId) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new IOException("缺少曲目 ID");
        }
        QishuiSession.Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/tracks/" + enc(trackId) + "/lyrics", null, snap, snap.signedIn());
        ensureEpoch(snap);
        return QishuiJson.str(root, "lrc");
    }

    MusicProvider.StreamSource authorizedStream(String trackId, String quality) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new IOException("缺少曲目 ID");
        }
        QishuiSession.Snapshot snap = requireSignedIn();
        String q = (quality == null || quality.trim().isEmpty()) ? "standard" : quality.trim();
        Map<String, Object> root = sendJson("GET",
                "/v1/tracks/" + enc(trackId) + "/stream?quality=" + enc(q), null, snap, true);
        ensureEpoch(snap);
        boolean authorized = QishuiJson.bool(root, "authorized", false);
        boolean preview = QishuiJson.bool(root, "preview", true);
        boolean encrypted = QishuiJson.bool(root, "encrypted", false);
        String streamUrl = QishuiJson.str(root, "url");
        if (!authorized) {
            throw new IOException("未授权播放该曲目");
        }
        if (encrypted) {
            throw new IOException("加密音频流需要官方授权解码组件");
        }
        if (preview) {
            throw new IOException("仅提供试听预览，不可作为完整播放音源");
        }
        validateHttpsStreamUrl(streamUrl);
        String level = QishuiJson.str(root, "level");
        String ext = QishuiJson.str(root, "ext");
        int br = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, QishuiJson.longVal(root, "br", 0L)));
        boolean fellBack = QishuiJson.bool(root, "fellBack", false);
        return new MusicProvider.StreamSource(streamUrl, level, ext, br, fellBack);
    }

    private Status resolveAuthStatus(QishuiSession.Challenge c, Map<String, Object> root) {
        String state = QishuiJson.str(root, "status").toUpperCase(Locale.ROOT);
        switch (state) {
            case "WAITING":
                return Status.WAITING;
            case "CONFIRMED":
                return session.commitLogin(c, QishuiJson.str(root, "token"), QishuiJson.str(root, "accountName"));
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
        List<Object> raw = QishuiJson.asArray(arrayObj);
        if (raw.isEmpty()) return Collections.emptyList();
        LinkedHashMap<String, Track> unique = new LinkedHashMap<>();
        for (Object item : raw) {
            Map<String, Object> m = QishuiJson.asObject(item);
            String id = QishuiJson.idStr(m, "id");
            if (id.trim().isEmpty() || unique.containsKey(id)) continue;
            long duration = Math.max(0L, QishuiJson.longVal(m, "durationMs", 0L));
            unique.put(id, new Track(
                    Id.QISHUI,
                    id,
                    QishuiJson.str(m, "title"),
                    QishuiJson.str(m, "artist"),
                    QishuiJson.str(m, "album"),
                    QishuiJson.str(m, "cover"),
                    duration
            ));
        }
        return unique.isEmpty() ? Collections.<Track>emptyList() : new ArrayList<>(unique.values());
    }

    private List<Playlist> parsePlaylists(Object arrayObj) {
        List<Object> raw = QishuiJson.asArray(arrayObj);
        if (raw.isEmpty()) return Collections.emptyList();
        LinkedHashMap<String, Playlist> unique = new LinkedHashMap<>();
        for (Object item : raw) {
            Map<String, Object> m = QishuiJson.asObject(item);
            String id = QishuiJson.idStr(m, "id");
            if (id.trim().isEmpty() || unique.containsKey(id)) continue;
            unique.put(id, new Playlist(
                    id,
                    QishuiJson.str(m, "name"),
                    QishuiJson.str(m, "cover"),
                    QishuiJson.bool(m, "subscribed", false)
            ));
        }
        return unique.isEmpty() ? Collections.<Playlist>emptyList() : new ArrayList<>(unique.values());
    }

    private QishuiSession.Snapshot requireSignedIn() throws IOException {
        QishuiSession.Snapshot snap = session.snapshot();
        if (!snap.signedIn()) {
            throw new IOException("未登录汽水音乐账号");
        }
        return snap;
    }

    private void ensureEpoch(QishuiSession.Snapshot snap) throws IOException {
        if (snap.cancelFlag.get() || !session.isEpochCurrent(snap.epoch)) {
            throw new IOException("账号已切换，已丢弃过期请求结果");
        }
    }

    private Map<String, Object> sendJson(String method, String pathAndQuery, String body,
                                         QishuiSession.Snapshot snap, boolean sendAuth) throws IOException {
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
        QishuiTransport.Request req = new QishuiTransport.Request(
                method,
                config.baseUrl + pathAndQuery,
                headers,
                body,
                config.connectTimeoutMs,
                config.readTimeoutMs,
                config.maxResponseBytes,
                snap.cancelFlag
        );
        QishuiTransport.Response resp = transport.execute(req);
        if (resp == null) {
            throw new IOException("网络响应为空");
        }
        if (resp.statusCode == 401 || resp.statusCode == 403) {
            throw new IOException("汽水授权无效或权限不足 (" + resp.statusCode + ")");
        }
        if (resp.statusCode < 200 || resp.statusCode >= 300) {
            throw new IOException("汽水服务请求失败 (" + resp.statusCode + ")");
        }
        return QishuiJson.asObject(QishuiJson.parse(resp.body));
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
