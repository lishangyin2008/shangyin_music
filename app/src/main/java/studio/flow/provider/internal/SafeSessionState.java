package studio.flow.provider.internal;

import java.security.SecureRandom;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import studio.flow.provider.PlatformModule.AuthState;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.SessionStore;
import studio.flow.provider.PlatformModule.StoredSession;

/**
 * 通用线程安全会话与不透明登录挑战管理器（参考 AnhePlayer-Mobile 的 accountScope 与代次失效机制）。
 * 支持可选宿主 SessionStore 安全持久化：构造阶段零网络请求；退出、过期或切号立即递增代次、
 * 生成全新 accountScope、取消在途请求并清空持久化会话，杜绝串号。
 */
public final class SafeSessionState {
    public enum ChallengeType { QR, SMS }

    public static final class Snapshot {
        public final long epoch;
        public final String accountScope;
        public final String token;
        public final String uid;
        public final String accountName;
        public final long expiresAtMs;
        public final AtomicBoolean cancelFlag;

        Snapshot(long epoch, String accountScope, String token, String uid,
                 String accountName, long expiresAtMs, AtomicBoolean cancelFlag) {
            this.epoch = epoch;
            this.accountScope = accountScope == null ? "" : accountScope;
            this.token = token;
            this.uid = uid == null ? "" : uid;
            this.accountName = accountName;
            this.expiresAtMs = expiresAtMs;
            this.cancelFlag = cancelFlag;
        }

        public boolean signedIn() {
            return token != null && !token.isEmpty();
        }
    }

    public static final class Challenge {
        public final String handle;
        public final ChallengeType type;
        public final String remoteRef;
        public final String qrPayload;
        public final long expiresAtMs;
        public final long epochAtStart;
        public final AtomicBoolean cancelled = new AtomicBoolean(false);
        public AuthState terminal;

        Challenge(String handle, ChallengeType type, String remoteRef, String qrPayload,
                  long expiresAtMs, long epochAtStart) {
            this.handle = handle;
            this.type = type;
            this.remoteRef = remoteRef;
            this.qrPayload = qrPayload;
            this.expiresAtMs = expiresAtMs;
            this.epochAtStart = epochAtStart;
        }
    }

    private static final int MAX_CHALLENGES = 8;
    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private final Id platformId;
    private final String handlePrefix;
    private final String defaultDisplayName;
    private final SecureRandom random = new SecureRandom();
    private final LongSupplier clockMs;
    private final long defaultTtlMs;
    private final SessionStore store;
    private final LinkedHashMap<String, Challenge> challenges = new LinkedHashMap<>();

    private long epoch = 1L;
    private String accountScope = "";
    private String token;
    private String uid = "";
    private String accountName;
    private long expiresAtMs;
    private AtomicBoolean activeCancel = new AtomicBoolean(false);

    public SafeSessionState(Id platformId, String handlePrefix, String defaultDisplayName,
                            LongSupplier clockMs, long defaultTtlMs, SessionStore store) {
        this.platformId = platformId;
        this.handlePrefix = handlePrefix;
        this.defaultDisplayName = defaultDisplayName;
        this.clockMs = clockMs == null ? System::currentTimeMillis : clockMs;
        this.defaultTtlMs = defaultTtlMs;
        this.store = store;
        restoreFromStore();
    }

    private void restoreFromStore() {
        if (store == null) return;
        StoredSession saved = store.read(platformId);
        if (saved == null || !saved.usable()) {
            if (saved != null) store.clear(platformId);
            return;
        }
        long now = clockMs.getAsLong();
        if (saved.expiresAtMs > 0L && now >= saved.expiresAtMs) {
            store.clear(platformId);
            return;
        }
        this.accountScope = saved.accountScope;
        this.token = saved.token.trim();
        this.uid = saved.uid == null ? "" : saved.uid;
        this.accountName = saved.accountName == null || saved.accountName.trim().isEmpty()
                ? defaultDisplayName : saved.accountName.trim();
        this.expiresAtMs = saved.expiresAtMs;
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(epoch, accountScope, token, uid, accountName, expiresAtMs, activeCancel);
    }

    public synchronized String accountName() {
        return (token == null || token.isEmpty()) ? null : accountName;
    }

    public synchronized String accountScope() {
        return accountScope;
    }

    public synchronized long sessionEpoch() {
        return epoch;
    }

    public synchronized boolean isEpochCurrent(long capturedEpoch) {
        return epoch == capturedEpoch;
    }

    public synchronized boolean isScopeActive(String expectedScope) {
        return expectedScope != null && !expectedScope.isEmpty()
                && token != null && !token.isEmpty()
                && expectedScope.equals(accountScope);
    }

    public synchronized void logout() {
        epoch++;
        accountScope = "";
        token = null;
        uid = "";
        accountName = null;
        expiresAtMs = 0L;
        activeCancel.set(true);
        activeCancel = new AtomicBoolean(false);
        for (Challenge c : challenges.values()) {
            c.cancelled.set(true);
            c.terminal = AuthState.CANCELLED;
        }
        challenges.clear();
        if (store != null) store.clear(platformId);
    }

    /** 会话过期时撤销代次与持久化密文，防止重建或旧缓存重新生效。 */
    public synchronized void markExpired(long capturedEpoch) {
        if (epoch != capturedEpoch) return;
        logout();
    }

    public synchronized Challenge createChallenge(ChallengeType type, String remoteRef,
                                                    String qrPayload, long remoteExpiresAtMs) {
        pruneExpired(clockMs.getAsLong());
        while (challenges.size() >= MAX_CHALLENGES) {
            Iterator<Map.Entry<String, Challenge>> it = challenges.entrySet().iterator();
            if (it.hasNext()) {
                it.next().getValue().cancelled.set(true);
                it.remove();
            }
        }
        long now = clockMs.getAsLong();
        long localExpiry = now + defaultTtlMs;
        long expiresAt = remoteExpiresAtMs > 0 ? Math.min(remoteExpiresAtMs, localExpiry) : localExpiry;
        String handle = nextOpaqueHandle();
        Challenge c = new Challenge(handle, type, remoteRef == null ? "" : remoteRef,
                qrPayload == null ? "" : qrPayload, expiresAt, epoch);
        challenges.put(handle, c);
        return c;
    }

    public synchronized Challenge getChallenge(String handle, ChallengeType expectedType) {
        if (handle == null || handle.trim().isEmpty()) return null;
        Challenge c = challenges.get(handle);
        if (c == null || c.type != expectedType) return null;
        return c;
    }

    public synchronized boolean isExpired(Challenge c) {
        return c == null || clockMs.getAsLong() >= c.expiresAtMs;
    }

    public synchronized void cancel(String handle) {
        if (handle == null || handle.trim().isEmpty()) return;
        Challenge c = challenges.remove(handle);
        if (c != null) {
            c.cancelled.set(true);
            c.terminal = AuthState.CANCELLED;
        }
    }

    public synchronized AuthState finalizeFailure(String handle, AuthState state) {
        Challenge c = challenges.remove(handle);
        if (c != null) {
            c.terminal = state;
        }
        return state;
    }

    public synchronized AuthState commitLogin(Challenge c, String newToken, String newUid,
                                              String displayName, long tokenExpiresAtMs) {
        if (c == null || c.cancelled.get() || challenges.get(c.handle) != c) {
            return AuthState.CANCELLED;
        }
        long now = clockMs.getAsLong();
        if (now >= c.expiresAtMs) {
            challenges.remove(c.handle);
            c.terminal = AuthState.EXPIRED;
            return AuthState.EXPIRED;
        }
        if (epoch != c.epochAtStart) {
            challenges.remove(c.handle);
            c.terminal = AuthState.CANCELLED;
            return AuthState.CANCELLED;
        }
        if (newToken == null || newToken.trim().isEmpty()) {
            challenges.remove(c.handle);
            c.terminal = AuthState.DENIED;
            return AuthState.DENIED;
        }
        epoch++;
        activeCancel.set(true);
        activeCancel = new AtomicBoolean(false);
        accountScope = UUID.randomUUID().toString();
        token = newToken.trim();
        uid = newUid == null ? "" : newUid.trim();
        accountName = (displayName == null || displayName.trim().isEmpty())
                ? defaultDisplayName : displayName.trim();
        expiresAtMs = Math.max(0L, tokenExpiresAtMs);
        challenges.remove(c.handle);
        c.terminal = AuthState.CONFIRMED;
        if (store != null) {
            store.write(platformId, new StoredSession(accountScope, token, uid, accountName, expiresAtMs, now));
        }
        return AuthState.CONFIRMED;
    }

    public synchronized void updateProfileSummary(long capturedEpoch, String newUid, String newNickname) {
        if (epoch != capturedEpoch || token == null || token.isEmpty()) return;
        boolean changed = false;
        if (newUid != null && !newUid.trim().isEmpty() && !newUid.trim().equals(uid)) {
            uid = newUid.trim();
            changed = true;
        }
        if (newNickname != null && !newNickname.trim().isEmpty() && !newNickname.trim().equals(accountName)) {
            accountName = newNickname.trim();
            changed = true;
        }
        if (changed && store != null) {
            store.write(platformId, new StoredSession(accountScope, token, uid, accountName,
                    expiresAtMs, clockMs.getAsLong()));
        }
    }

    private void pruneExpired(long now) {
        Iterator<Map.Entry<String, Challenge>> it = challenges.entrySet().iterator();
        while (it.hasNext()) {
            Challenge c = it.next().getValue();
            if (c.cancelled.get() || now >= c.expiresAtMs) {
                it.remove();
            }
        }
    }

    private String nextOpaqueHandle() {
        byte[] bytes = new byte[16];
        random.nextBytes(bytes);
        int prefixLen = handlePrefix.length();
        char[] out = new char[prefixLen + bytes.length * 2];
        for (int idx = 0; idx < prefixLen; idx++) {
            out[idx] = handlePrefix.charAt(idx);
        }
        for (int idx = 0; idx < bytes.length; idx++) {
            int v = bytes[idx] & 0xFF;
            out[prefixLen + idx * 2] = HEX[v >>> 4];
            out[prefixLen + idx * 2 + 1] = HEX[v & 0x0F];
        }
        return new String(out);
    }
}
