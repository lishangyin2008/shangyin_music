package studio.flow.provider;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/** Java 8 SPI. One instance per account. Run blocking operations off the UI thread.
 * Login handles are opaque, short-lived and local. Never expose cookies to views. */
public interface PlatformModule {
    enum Id { NETEASE, QQ, KUGOU, QISHUI }
    Id id();
    String displayName();

    enum ErrorCode {
        UNAUTHENTICATED,
        SESSION_EXPIRED,
        UNAUTHORIZED,
        PREVIEW_ONLY,
        ENCRYPTED_STREAM,
        RATE_LIMITED,
        RISK_VERIFICATION_REQUIRED,
        NETWORK_ERROR,
        CANCELLED,
        INVALID_RESPONSE
    }

    /** 结构化脱敏异常：严禁携带 Cookie、Token、手机号、验证码或完整请求 URL。 */
    final class PlatformException extends IOException {
        public final ErrorCode code;
        public final int httpStatus;
        public final String platformCode;

        public PlatformException(ErrorCode code, String safeMessage) {
            this(code, 0, "", safeMessage);
        }

        public PlatformException(ErrorCode code, int httpStatus, String platformCode, String safeMessage) {
            super(safeMessage == null || safeMessage.trim().isEmpty() ? code.name() : safeMessage);
            this.code = Objects.requireNonNull(code);
            this.httpStatus = httpStatus;
            this.platformCode = platformCode == null ? "" : platformCode;
        }

        @Override public String toString() {
            return "PlatformException{code=" + code
                    + (httpStatus > 0 ? ", http=" + httpStatus : "")
                    + (!platformCode.isEmpty() ? ", platformCode=" + platformCode : "")
                    + "}";
        }
    }

    /** 协作式请求取消令牌，供搜索、歌单、歌词及播放解析中断在途操作。 */
    final class CancellationToken {
        public static final CancellationToken NONE = new CancellationToken(false);
        private final AtomicBoolean flag = new AtomicBoolean(false);
        private final boolean cancellable;

        public CancellationToken() {
            this(true);
        }

        private CancellationToken(boolean cancellable) {
            this.cancellable = cancellable;
        }

        public void cancel() {
            if (cancellable) flag.set(true);
        }

        public boolean isCancelled() {
            return cancellable && flag.get();
        }

        public AtomicBoolean asFlag() {
            return flag;
        }

        public void throwIfCancelled() throws PlatformException {
            if (isCancelled()) {
                throw new PlatformException(ErrorCode.CANCELLED, "请求已取消");
            }
        }
    }

    final class Track {
        public final Id source;
        public final String id, title, artist, album, cover;
        public final long durationMs;
        public Track(Id source,String id,String title,String artist,String album,String cover,long durationMs) {
            this.source=Objects.requireNonNull(source);
            if(id==null || id.trim().isEmpty()) throw new IllegalArgumentException("missing id");
            this.id=id; this.title=title; this.artist=artist; this.album=album;
            this.cover=cover; this.durationMs=Math.max(0,durationMs);
        }
    }
    final class Playlist {
        public final String id, name, cover;
        public final boolean subscribed;
        public Playlist(String id,String name,String cover,boolean subscribed) {
            this.id=Objects.requireNonNull(id); this.name=name; this.cover=cover; this.subscribed=subscribed;
        }
    }

    /** 扩展歌单摘要：songCount=-1 表示平台未提供总数，避免与真实空歌单 0 混淆。 */
    final class PlaylistSummary {
        public final String id;
        public final String globalId;
        public final String name;
        public final String cover;
        public final String creator;
        public final int songCount;
        public final boolean subscribed;
        public final boolean isDefault;
        public final Boolean isPrivate;

        public PlaylistSummary(String id, String globalId, String name, String cover,
                               String creator, int songCount, boolean subscribed,
                               boolean isDefault, Boolean isPrivate) {
            this.id = Objects.requireNonNull(id);
            this.globalId = globalId == null ? "" : globalId;
            this.name = name == null ? "" : name;
            this.cover = cover == null ? "" : cover;
            this.creator = creator == null ? "" : creator;
            this.songCount = songCount < 0 ? -1 : songCount;
            this.subscribed = subscribed;
            this.isDefault = isDefault;
            this.isPrivate = isPrivate;
        }

        public Playlist toLegacy() {
            return new Playlist(id, name, cover, subscribed);
        }
    }

    /** 通用分页结果：totalCount=-1 表示未知总数，nextCursor 仅作不透明游标透传。 */
    final class Page<T> {
        public final List<T> items;
        public final int totalCount;
        public final String nextCursor;
        public final boolean hasMore;

        public Page(List<T> items, int totalCount, String nextCursor, boolean hasMore) {
            if (items == null || items.isEmpty()) {
                this.items = Collections.emptyList();
            } else {
                this.items = Collections.unmodifiableList(new ArrayList<>(items));
            }
            this.totalCount = totalCount < 0 ? -1 : totalCount;
            this.nextCursor = nextCursor == null ? "" : nextCursor;
            this.hasMore = hasMore;
        }
    }

    /** 脱敏账号资料快照，严禁携带 Cookie、Token、手机号或密钥。 */
    final class AccountProfile {
        public final String uid;
        public final String nickname;
        public final String avatarUrl;
        public final String secondaryId;
        public final String vipHint;

        public AccountProfile(String uid, String nickname, String avatarUrl, String secondaryId, String vipHint) {
            this.uid = uid == null ? "" : uid;
            this.nickname = nickname == null ? "" : nickname;
            this.avatarUrl = avatarUrl == null ? "" : avatarUrl;
            this.secondaryId = secondaryId == null ? "" : secondaryId;
            this.vipHint = vipHint == null ? "" : vipHint;
        }

        @Override public String toString() {
            return "AccountProfile{uid=" + (uid.isEmpty() ? "<none>" : "<redacted>")
                    + ", hasNick=" + !nickname.isEmpty()
                    + ", hasAvatar=" + !avatarUrl.isEmpty() + "}";
        }
    }

    /** 受权音频流元数据：明确区分试听、加密与有效期。 */
    final class StreamGrant {
        public final MusicProvider.StreamSource source;
        public final long expiresAtMs;
        public final boolean preview;
        public final boolean encrypted;
        public final String licenseNote;

        public StreamGrant(MusicProvider.StreamSource source, long expiresAtMs,
                           boolean preview, boolean encrypted, String licenseNote) {
            this.source = Objects.requireNonNull(source);
            this.expiresAtMs = Math.max(0L, expiresAtMs);
            this.preview = preview;
            this.encrypted = encrypted;
            this.licenseNote = licenseNote == null ? "" : licenseNote;
        }

        @Override public String toString() {
            return "StreamGrant{level=" + source.level + ", ext=" + source.ext
                    + ", br=" + source.br + ", preview=" + preview
                    + ", encrypted=" + encrypted + ", expiresAtMs=" + expiresAtMs + "}";
        }
    }

    /** 供安全存储桥接持久化的最小会话模型；toString 严格脱敏。 */
    final class StoredSession {
        public final String accountScope;
        public final String token;
        public final String uid;
        public final String accountName;
        public final long expiresAtMs;
        public final long savedAtMs;

        public StoredSession(String accountScope, String token, String uid,
                             String accountName, long expiresAtMs, long savedAtMs) {
            this.accountScope = accountScope == null ? "" : accountScope;
            this.token = token == null ? "" : token;
            this.uid = uid == null ? "" : uid;
            this.accountName = accountName == null ? "" : accountName;
            this.expiresAtMs = Math.max(0L, expiresAtMs);
            this.savedAtMs = Math.max(0L, savedAtMs);
        }

        public boolean usable() {
            return !token.trim().isEmpty() && !accountScope.trim().isEmpty();
        }

        @Override public String toString() {
            return "StoredSession{scope=" + (accountScope.isEmpty() ? "<none>" : "<present>")
                    + ", token=" + (token.isEmpty() ? "<none>" : "<redacted>")
                    + ", uid=" + (uid.isEmpty() ? "<none>" : "<redacted>")
                    + ", expiresAtMs=" + expiresAtMs + "}";
        }
    }

    /** 宿主提供的本机加密会话存储接口（纯 Java 8，避免 provider 依赖 android.*）。 */
    interface SessionStore {
        StoredSession read(Id id);
        boolean write(Id id, StoredSession session);
        void clear(Id id);
    }

    enum Status { WAITING, CONFIRMED, EXPIRED, DENIED, CANCELLED }

    /** 细粒度授权状态：补充已扫码待确认与风控二次验证挑战。 */
    enum AuthState {
        WAITING, SCANNED, CONFIRMED, EXPIRED, DENIED, CANCELLED, RISK_REQUIRED;

        public Status toLegacyStatus() {
            switch (this) {
                case CONFIRMED: return Status.CONFIRMED;
                case EXPIRED: return Status.EXPIRED;
                case DENIED:
                case RISK_REQUIRED: return Status.DENIED;
                case CANCELLED: return Status.CANCELLED;
                default: return Status.WAITING;
            }
        }
    }

    interface Account extends PlatformModule {
        String accountName() throws IOException; // null when signed out
        void logout() throws IOException;
        void cancel(String handle);
    }
    interface DetailedAccount extends Account {
        String accountScope();
        long sessionEpoch();
        AuthState pollState(String handle) throws IOException;
    }
    interface AccountProfileReader extends Account {
        AccountProfile profile() throws IOException;
    }
    interface Qr extends Account {
        String startQr() throws IOException;
        String qrPayload(String handle) throws IOException;
        Status poll(String handle) throws IOException;
    }
    interface Sms extends Account {
        String requestCode(String phone) throws IOException;
        Status confirm(String handle,String code) throws IOException;
    }
    interface Search extends PlatformModule {
        List<Track> search(String query,int limit) throws IOException;
    }
    interface PagedSearch extends Search {
        Page<Track> searchPage(String query, String cursor, int limit, CancellationToken cancel) throws IOException;
    }
    interface Library extends PlatformModule {
        List<Playlist> playlists() throws IOException;
        List<Track> tracks(String playlistId) throws IOException;
    }
    interface PagedLibrary extends Library {
        Page<PlaylistSummary> playlistSummaries(String cursor, int limit, CancellationToken cancel) throws IOException;
        Page<Track> playlistTrackPage(String playlistId, String cursor, int limit, CancellationToken cancel) throws IOException;
    }
    interface Favorites extends PlatformModule {
        List<Track> favorites() throws IOException;
        void favorite(String trackId,boolean selected) throws IOException;
    }
    interface Lyrics extends PlatformModule {
        String lrc(String trackId) throws IOException;
    }
    interface Playback extends PlatformModule {
        MusicProvider.StreamSource authorizedStream(String trackId,String quality) throws IOException;
    }
    interface GrantedPlayback extends Playback {
        StreamGrant authorizedGrant(String trackId, String quality, CancellationToken cancel) throws IOException;
    }
}
