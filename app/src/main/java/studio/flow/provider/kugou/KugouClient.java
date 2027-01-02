package studio.flow.provider.kugou;

import java.io.IOException;
import java.io.UnsupportedEncodingException;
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
import studio.flow.provider.PlatformModule.AccountProfile;
import studio.flow.provider.PlatformModule.AuthState;
import studio.flow.provider.PlatformModule.CancellationToken;
import studio.flow.provider.PlatformModule.ErrorCode;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.Page;
import studio.flow.provider.PlatformModule.PlatformException;
import studio.flow.provider.PlatformModule.Playlist;
import studio.flow.provider.PlatformModule.PlaylistSummary;
import studio.flow.provider.PlatformModule.SessionStore;
import studio.flow.provider.PlatformModule.Status;
import studio.flow.provider.PlatformModule.StreamGrant;
import studio.flow.provider.PlatformModule.Track;
import studio.flow.provider.internal.SafeJson;
import studio.flow.provider.internal.SafeSessionState;
import studio.flow.provider.internal.SafeSessionState.Challenge;
import studio.flow.provider.internal.SafeSessionState.ChallengeType;
import studio.flow.provider.internal.SafeSessionState.Snapshot;

/**
 * 酷狗音乐授权网关核心适配器。
 * 构造时不发起任何网络请求；所有网络方法为阻塞调用，须在工作线程执行。
 * 仅对接经官方授权的 HTTPS 网关契约，不包含逆向参数、风险注册、每日领 VIP 或模拟响应。
 */
final class KugouClient {
    private static final int MAX_SEARCH_LIMIT = 50;

    private final KugouConfig config;
    private final KugouTransport transport;
    private final SafeSessionState session;
    private final Map<String, PlaylistSummary> scopedPlaylistCache = new LinkedHashMap<>();
    private String cachedScope = "";

    KugouClient(KugouConfig config, KugouTransport transport, LongSupplier clockMs, SessionStore store) {
        if (config == null) throw new IllegalArgumentException("missing config");
        if (transport == null) throw new IllegalArgumentException("missing transport");
        this.config = config;
        this.transport = transport;
        this.session = new SafeSessionState(Id.KUGOU, "kgc_", "酷狗用户", clockMs, config.challengeTtlMs, store);
    }

    String accountName() { return session.accountName(); }
    String accountScope() { return session.accountScope(); }
    long sessionEpoch() { return session.sessionEpoch(); }

    void logout() {
        clearScopedCache();
        session.logout();
    }

    void cancel(String handle) {
        session.cancel(handle);
    }

    private synchronized void syncCacheScope(String currentScope) {
        if (currentScope == null || currentScope.isEmpty() || !currentScope.equals(cachedScope)) {
            scopedPlaylistCache.clear();
            cachedScope = currentScope == null ? "" : currentScope;
        }
    }

    private synchronized void clearScopedCache() {
        scopedPlaylistCache.clear();
        cachedScope = "";
    }

    private synchronized void cachePlaylists(String scope, List<PlaylistSummary> items) {
        if (!session.isScopeActive(scope)) return;
        syncCacheScope(scope);
        for (PlaylistSummary item : items) {
            scopedPlaylistCache.put(item.id, item);
        }
    }

    String startQr() throws IOException {
        Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("POST", "/v1/auth/qr/start", "{}", snap, false, CancellationToken.NONE);
        ensureEpoch(snap, CancellationToken.NONE);
        String remoteRef = SafeJson.str(root, "ref");
        String qrPayload = SafeJson.str(root, "payload");
        if (remoteRef.trim().isEmpty() || qrPayload.trim().isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "二维码挑战返回不完整");
        }
        long expiresAt = SafeJson.longVal(root, "expiresAtMs", 0L);
        return session.createChallenge(ChallengeType.QR, remoteRef, qrPayload, expiresAt).handle;
    }

    String qrPayload(String handle) throws IOException {
        Challenge c = session.getChallenge(handle, ChallengeType.QR);
        if (c == null || c.cancelled.get()) {
            throw new PlatformException(ErrorCode.CANCELLED, "二维码挑战无效或已取消");
        }
        if (session.isExpired(c)) {
            session.finalizeFailure(handle, AuthState.EXPIRED);
            throw new PlatformException(ErrorCode.SESSION_EXPIRED, "二维码已过期");
        }
        return c.qrPayload;
    }

    Status poll(String handle) throws IOException {
        return pollState(handle).toLegacyStatus();
    }

    AuthState pollState(String handle) throws IOException {
        Challenge c = session.getChallenge(handle, ChallengeType.QR);
        if (c == null || c.cancelled.get()) return AuthState.CANCELLED;
        if (session.isExpired(c)) return session.finalizeFailure(handle, AuthState.EXPIRED);
        Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/auth/qr/poll?ref=" + enc(c.remoteRef),
                null, snap, false, new CancellationToken(), c.cancelled);
        if (c.cancelled.get() || !session.isEpochCurrent(c.epochAtStart)) {
            return session.finalizeFailure(handle, AuthState.CANCELLED);
        }
        if (session.isExpired(c)) {
            return session.finalizeFailure(handle, AuthState.EXPIRED);
        }
        return resolveAuthState(c, root);
    }

    String requestCode(String phone) throws IOException {
        String normalized = normalizePhone(phone);
        Snapshot snap = session.snapshot();
        String body = "{\"phone\":" + SafeJson.quote(normalized) + "}";
        Map<String, Object> root = sendJson("POST", "/v1/auth/sms/request", body, snap, false, CancellationToken.NONE);
        ensureEpoch(snap, CancellationToken.NONE);
        String remoteRef = SafeJson.str(root, "ref");
        if (remoteRef.trim().isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "短信验证挑战返回不完整");
        }
        long expiresAt = SafeJson.longVal(root, "expiresAtMs", 0L);
        return session.createChallenge(ChallengeType.SMS, remoteRef, "", expiresAt).handle;
    }

    Status confirm(String handle, String code) throws IOException {
        Challenge c = session.getChallenge(handle, ChallengeType.SMS);
        if (c == null || c.cancelled.get()) return Status.CANCELLED;
        if (session.isExpired(c)) return session.finalizeFailure(handle, AuthState.EXPIRED).toLegacyStatus();
        if (code == null || !code.trim().matches("\\d{4,8}")) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "验证码格式无效");
        }
        Snapshot snap = session.snapshot();
        String body = "{\"ref\":" + SafeJson.quote(c.remoteRef) + ",\"code\":" + SafeJson.quote(code.trim()) + "}";
        Map<String, Object> root = sendJson("POST", "/v1/auth/sms/confirm", body, snap,
                false, CancellationToken.NONE, c.cancelled);
        if (c.cancelled.get() || !session.isEpochCurrent(c.epochAtStart)) {
            return session.finalizeFailure(handle, AuthState.CANCELLED).toLegacyStatus();
        }
        if (session.isExpired(c)) {
            return session.finalizeFailure(handle, AuthState.EXPIRED).toLegacyStatus();
        }
        return resolveAuthState(c, root).toLegacyStatus();
    }

    AccountProfile profile() throws IOException {
        Snapshot snap = requireSignedIn();
        Map<String, Object> root = sendJson("GET", "/v1/me/profile", null, snap, true, CancellationToken.NONE);
        ensureEpoch(snap, CancellationToken.NONE);
        AccountProfile p = KugouResponseParser.parseProfile(root);
        session.updateProfileSummary(snap.epoch, p.uid, p.nickname);
        return p;
    }

    List<Track> search(String query, int limit) throws IOException {
        return searchPage(query, "", limit, CancellationToken.NONE).items;
    }

    Page<Track> searchPage(String query, String cursor, int limit, CancellationToken cancel) throws IOException {
        CancellationToken token = cancel == null ? CancellationToken.NONE : cancel;
        token.throwIfCancelled();
        String q = query == null ? "" : query.trim();
        if (q.isEmpty() || limit <= 0) {
            return new Page<>(Collections.<Track>emptyList(), 0, "", false);
        }
        int capped = Math.min(MAX_SEARCH_LIMIT, limit);
        Snapshot snap = session.snapshot();
        String path = "/v1/search?q=" + enc(q) + "&limit=" + capped
                + ((cursor != null && !cursor.trim().isEmpty()) ? "&cursor=" + enc(cursor.trim()) : "");
        Map<String, Object> root = sendJson("GET", path, null, snap, false, token);
        ensureEpoch(snap, token);
        List<Track> items = parseTracks(root.get("tracks"));
        int total = (int) Math.max(-1L, Math.min(Integer.MAX_VALUE, SafeJson.longVal(root, "totalCount", -1L)));
        String next = SafeJson.str(root, "nextCursor");
        boolean hasMore = SafeJson.bool(root, "hasMore", false) && !next.isEmpty();
        return new Page<>(items, total, hasMore ? next : "", hasMore);
    }

    List<Playlist> playlists() throws IOException {
        Page<PlaylistSummary> page = playlistSummaries("", KugouResponseParser.PAGE_SIZE, CancellationToken.NONE);
        List<Playlist> out = new ArrayList<>(page.items.size());
        for (PlaylistSummary s : page.items) out.add(s.toLegacy());
        return out;
    }

    Page<PlaylistSummary> playlistSummaries(String cursor, int limit, CancellationToken cancel) throws IOException {
        CancellationToken token = cancel == null ? CancellationToken.NONE : cancel;
        token.throwIfCancelled();
        Snapshot snap = requireSignedIn();
        syncCacheScope(snap.accountScope);
        StringBuilder path = new StringBuilder("/v1/me/playlists");
        String sep = "?";
        if (cursor != null && !cursor.trim().isEmpty()) {
            path.append(sep).append("cursor=").append(enc(cursor.trim()));
            sep = "&";
        }
        if (limit > 0) {
            path.append(sep).append("limit=").append(Math.min(KugouResponseParser.PAGE_SIZE, limit));
        }
        Map<String, Object> root = sendJson("GET", path.toString(), null, snap, true, token);
        ensureEpoch(snap, token);
        KugouResponseParser.AccountPage<PlaylistSummary> parsed =
                KugouResponseParser.parseAccountPlaylists(root, snap.uid);
        List<PlaylistSummary> items = parsed.items;
        // 收藏歌单列表行的计数可能是副本计数（常为 0），可按需请求批量详情补全真实曲目总数
        if (needsDetailCounts(items)) {
            try {
                Map<String, Integer> counts = fetchDetailCounts(items, snap, token);
                ensureEpoch(snap, token);
                items = KugouResponseParser.applyDetailCounts(items, counts);
            } catch (PlatformException e) {
                if (e.code == ErrorCode.SESSION_EXPIRED || e.code == ErrorCode.CANCELLED) throw e;
                // 补数失败不拖垮歌单列表主流程
            } catch (IOException ignored) {
            }
        }
        cachePlaylists(snap.accountScope, items);
        int total = parsed.total == null ? -1 : (int) Math.min(Integer.MAX_VALUE, parsed.total.longValue());
        String next = SafeJson.str(root, "nextCursor");
        boolean hasMore = SafeJson.bool(root, "hasMore", false) && !next.isEmpty();
        return new Page<>(items, total, hasMore ? next : "", hasMore);
    }

    private boolean needsDetailCounts(List<PlaylistSummary> items) {
        for (PlaylistSummary item : items) {
            if (!item.globalId.isEmpty() && (item.subscribed || item.songCount <= 0)) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Integer> fetchDetailCounts(List<PlaylistSummary> items, Snapshot snap,
                                                   CancellationToken token) throws IOException {
        List<String> gids = new ArrayList<>();
        for (PlaylistSummary item : items) {
            if (!item.globalId.isEmpty() && (item.subscribed || item.songCount <= 0) && !gids.contains(item.globalId)) {
                gids.add(item.globalId);
            }
        }
        if (gids.isEmpty()) return Collections.emptyMap();
        StringBuilder body = new StringBuilder("{\"globalIds\":[");
        for (int i = 0; i < gids.size(); i++) {
            if (i > 0) body.append(',');
            body.append(SafeJson.quote(gids.get(i)));
        }
        body.append("]}");
        Map<String, Object> root = sendJson("POST", "/v1/playlists/counts", body.toString(), snap, true, token);
        return KugouResponseParser.parseDetailCounts(root);
    }

    List<Track> tracks(String playlistId) throws IOException {
        return playlistTrackPage(playlistId, "", KugouResponseParser.PAGE_SIZE, CancellationToken.NONE).items;
    }

    Page<Track> playlistTrackPage(String playlistId, String cursor, int limit, CancellationToken cancel) throws IOException {
        CancellationToken token = cancel == null ? CancellationToken.NONE : cancel;
        token.throwIfCancelled();
        if (playlistId == null || playlistId.trim().isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "缺少歌单 ID");
        }
        Snapshot snap = session.snapshot();
        StringBuilder path = new StringBuilder("/v1/playlists/").append(enc(playlistId)).append("/tracks");
        String sep = "?";
        if (cursor != null && !cursor.trim().isEmpty()) {
            path.append(sep).append("cursor=").append(enc(cursor.trim()));
            sep = "&";
        }
        if (limit > 0) {
            path.append(sep).append("limit=").append(Math.min(KugouResponseParser.PAGE_SIZE, limit));
        }
        Map<String, Object> root = sendJson("GET", path.toString(), null, snap, snap.signedIn(), token);
        ensureEpoch(snap, token);
        KugouResponseParser.AccountPage<KugouResponseParser.OrderedTrack> page =
                KugouResponseParser.parseAccountSongs(root);
        List<Track> ordered = KugouResponseParser.inPlaylistOrder(page.items);
        int total = page.total == null ? -1 : (int) Math.min(Integer.MAX_VALUE, page.total.longValue());
        String next = SafeJson.str(root, "nextCursor");
        boolean hasMore = SafeJson.bool(root, "hasMore", false) && !next.isEmpty();
        return new Page<>(ordered, total, hasMore ? next : "", hasMore);
    }

    List<Track> favorites() throws IOException {
        Snapshot snap = requireSignedIn();
        Map<String, Object> root = sendJson("GET", "/v1/me/favorites", null, snap, true, CancellationToken.NONE);
        ensureEpoch(snap, CancellationToken.NONE);
        return parseTracks(root.get("tracks"));
    }

    void favorite(String trackId, boolean selected) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "缺少曲目 ID");
        }
        Snapshot snap = requireSignedIn();
        String body = "{\"trackId\":" + SafeJson.quote(trackId) + ",\"selected\":" + selected + "}";
        sendJson("POST", "/v1/me/favorites", body, snap, true, CancellationToken.NONE);
        ensureEpoch(snap, CancellationToken.NONE);
    }

    String lrc(String trackId) throws IOException {
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "缺少曲目 ID");
        }
        Snapshot snap = session.snapshot();
        Map<String, Object> root = sendJson("GET", "/v1/tracks/" + enc(trackId) + "/lyrics",
                null, snap, snap.signedIn(), CancellationToken.NONE);
        ensureEpoch(snap, CancellationToken.NONE);
        return KugouResponseParser.decodeLyricsContent(root);
    }

    MusicProvider.StreamSource authorizedStream(String trackId, String quality) throws IOException {
        return authorizedGrant(trackId, quality, CancellationToken.NONE).source;
    }

    StreamGrant authorizedGrant(String trackId, String quality, CancellationToken cancel) throws IOException {
        CancellationToken token = cancel == null ? CancellationToken.NONE : cancel;
        token.throwIfCancelled();
        if (trackId == null || trackId.trim().isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "缺少曲目 ID");
        }
        Snapshot snap = requireSignedIn();
        String q = (quality == null || quality.trim().isEmpty()) ? "standard" : quality.trim();
        Map<String, Object> root = sendJson("GET",
                "/v1/tracks/" + enc(trackId) + "/stream?quality=" + enc(q), null, snap, true, token);
        ensureEpoch(snap, token);
        boolean authorized = SafeJson.bool(root, "authorized", false);
        KugouResponseParser.PlaybackAccess access = KugouResponseParser.parsePlaybackAccess(root);
        if (!authorized) {
            throw new PlatformException(ErrorCode.UNAUTHORIZED, "未授权播放该曲目");
        }
        if (access == KugouResponseParser.PlaybackAccess.PREVIEW) {
            throw new PlatformException(ErrorCode.PREVIEW_ONLY, "仅提供试听预览，不可作为完整播放音源");
        }
        List<String> urls = KugouResponseParser.validateMediaUrls(root, true);
        if (urls.isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "授权播放地址无效或非 HTTPS");
        }
        String level = SafeJson.str(root, "level");
        String ext = SafeJson.str(root, "ext");
        int br = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, SafeJson.longVal(root, "br", 0L)));
        boolean fellBack = SafeJson.bool(root, "fellBack", false);
        long expiresAtMs = Math.max(0L, SafeJson.longVal(root, "expiresAtMs", 0L));
        String licenseNote = SafeJson.str(root, "licenseNote");
        MusicProvider.StreamSource source = new MusicProvider.StreamSource(urls.get(0), level, ext, br, fellBack);
        return new StreamGrant(source, expiresAtMs, false, false, licenseNote);
    }

    private AuthState resolveAuthState(Challenge c, Map<String, Object> root) {
        String state = SafeJson.str(root, "status").toUpperCase(Locale.ROOT);
        switch (state) {
            case "WAITING":
                return AuthState.WAITING;
            case "SCANNED":
                return AuthState.SCANNED;
            case "RISK_REQUIRED":
                return session.finalizeFailure(c.handle, AuthState.RISK_REQUIRED);
            case "CONFIRMED":
                clearScopedCache();
                long expiresAt = Math.max(0L, SafeJson.longVal(root, "tokenExpiresAtMs", 0L));
                String uid = SafeJson.firstIdStr(root, "uid", "userid", "user_id");
                return session.commitLogin(c, SafeJson.str(root, "token"), uid,
                        SafeJson.str(root, "accountName"), expiresAt);
            case "EXPIRED":
                return session.finalizeFailure(c.handle, AuthState.EXPIRED);
            case "DENIED":
                return session.finalizeFailure(c.handle, AuthState.DENIED);
            case "CANCELLED":
                return session.finalizeFailure(c.handle, AuthState.CANCELLED);
            default:
                return session.finalizeFailure(c.handle, AuthState.DENIED);
        }
    }

    private List<Track> parseTracks(Object arrayObj) {
        List<Object> raw = SafeJson.asArray(arrayObj);
        if (raw.isEmpty()) return Collections.emptyList();
        LinkedHashMap<String, Track> unique = new LinkedHashMap<>();
        for (Object item : raw) {
            Track track = KugouResponseParser.parseGatewayTrack(SafeJson.asObject(item));
            if (track == null || unique.containsKey(track.id)) continue;
            unique.put(track.id, track);
        }
        return unique.isEmpty() ? Collections.<Track>emptyList() : new ArrayList<>(unique.values());
    }

    private Snapshot requireSignedIn() throws PlatformException {
        Snapshot snap = session.snapshot();
        if (!snap.signedIn()) {
            throw new PlatformException(ErrorCode.UNAUTHENTICATED, "未登录酷狗音乐账号");
        }
        return snap;
    }

    private void ensureEpoch(Snapshot snap, CancellationToken cancel) throws PlatformException {
        if (cancel.isCancelled() || snap.cancelFlag.get() || !session.isEpochCurrent(snap.epoch)) {
            throw new PlatformException(ErrorCode.CANCELLED, "账号已切换，已丢弃过期请求结果");
        }
    }

    private Map<String, Object> sendJson(String method, String pathAndQuery, String body,
                                         Snapshot snap, boolean sendAuth,
                                         CancellationToken token) throws IOException {
        return sendJson(method, pathAndQuery, body, snap, sendAuth, token, snap.cancelFlag);
    }

    private Map<String, Object> sendJson(String method, String pathAndQuery, String body,
                                         Snapshot snap, boolean sendAuth,
                                         CancellationToken token, AtomicBoolean scopedCancel) throws IOException {
        if (token.isCancelled() || scopedCancel.get()) {
            throw new PlatformException(ErrorCode.CANCELLED, "请求已取消");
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
                scopedCancel
        );
        KugouTransport.Response resp = transport.execute(req);
        if (resp == null) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "网络响应为空");
        }
        if (resp.statusCode == 401) {
            if (sendAuth) {
                clearScopedCache();
                session.markExpired(snap.epoch);
            }
            throw new PlatformException(ErrorCode.SESSION_EXPIRED, 401, "", "酷狗登录已失效，请重新登录");
        }
        if (resp.statusCode == 403) {
            throw new PlatformException(ErrorCode.UNAUTHORIZED, 403, "", "酷狗授权无效或权限不足");
        }
        if (resp.statusCode == 429) {
            throw new PlatformException(ErrorCode.RATE_LIMITED, 429, "", "酷狗请求过于频繁，请稍后再试");
        }
        if (resp.statusCode < 200 || resp.statusCode >= 300) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, resp.statusCode, "",
                    "酷狗服务请求失败 (" + resp.statusCode + ")");
        }
        Map<String, Object> parsed = SafeJson.asObject(SafeJson.parse(resp.body));
        KugouResponseParser.ensureBusinessSuccess(parsed);
        return parsed;
    }

    private static String normalizePhone(String phone) throws PlatformException {
        if (phone == null) throw new PlatformException(ErrorCode.INVALID_RESPONSE, "手机号为空");
        String digits = phone.trim().replace(" ", "").replace("-", "");
        if (!digits.matches("\\+?\\d{6,16}")) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "手机号格式无效");
        }
        return digits;
    }

    private static String enc(String raw) {
        try {
            return URLEncoder.encode(raw, "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException("UTF-8 unavailable", e);
        }
    }
}
