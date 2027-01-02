package studio.flow.provider.kugou;

import java.security.SecureRandom;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.LongSupplier;
import studio.flow.provider.PlatformModule.Status;

/**
 * 酷狗账号内存态会话与不透明登录挑战管理器。
 * 持久化须等宿主提供安全存储后通过独立桥接接入；本类不写磁盘、不记录敏感信息。
 */
final class KugouSession {
    enum ChallengeType { QR, SMS }

    static final class Snapshot {
        final long epoch;
        final String token;
        final String accountName;
        final AtomicBoolean cancelFlag;

        Snapshot(long epoch, String token, String accountName, AtomicBoolean cancelFlag) {
            this.epoch = epoch;
            this.token = token;
            this.accountName = accountName;
            this.cancelFlag = cancelFlag;
        }

        boolean signedIn() {
            return token != null && !token.isEmpty();
        }
    }

    static final class Challenge {
        final String handle;
        final ChallengeType type;
        final String remoteRef;
        final String qrPayload;
        final long expiresAtMs;
        final long epochAtStart;
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        Status terminal;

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

    private final SecureRandom random = new SecureRandom();
    private final LongSupplier clockMs;
    private final long defaultTtlMs;
    private final LinkedHashMap<String, Challenge> challenges = new LinkedHashMap<>();

    private long epoch = 1L;
    private String token;
    private String accountName;
    private AtomicBoolean activeCancel = new AtomicBoolean(false);

    KugouSession(LongSupplier clockMs, long defaultTtlMs) {
        this.clockMs = clockMs == null ? System::currentTimeMillis : clockMs;
        this.defaultTtlMs = defaultTtlMs;
    }

    synchronized Snapshot snapshot() {
        return new Snapshot(epoch, token, accountName, activeCancel);
    }

    synchronized String accountName() {
        return (token == null || token.isEmpty()) ? null : accountName;
    }

    synchronized boolean isEpochCurrent(long capturedEpoch) {
        return epoch == capturedEpoch;
    }

    synchronized void logout() {
        epoch++;
        token = null;
        accountName = null;
        activeCancel.set(true);
        activeCancel = new AtomicBoolean(false);
        for (Challenge c : challenges.values()) {
            c.cancelled.set(true);
            c.terminal = Status.CANCELLED;
        }
        challenges.clear();
    }

    synchronized Challenge createChallenge(ChallengeType type, String remoteRef, String qrPayload, long remoteExpiresAtMs) {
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

    synchronized Challenge getChallenge(String handle, ChallengeType expectedType) {
        if (handle == null || handle.trim().isEmpty()) return null;
        Challenge c = challenges.get(handle);
        if (c == null || c.type != expectedType) return null;
        return c;
    }

    synchronized boolean isExpired(Challenge c) {
        return c == null || clockMs.getAsLong() >= c.expiresAtMs;
    }

    synchronized void cancel(String handle) {
        if (handle == null || handle.trim().isEmpty()) return;
        Challenge c = challenges.remove(handle);
        if (c != null) {
            c.cancelled.set(true);
            c.terminal = Status.CANCELLED;
        }
    }

    synchronized Status finalizeFailure(String handle, Status status) {
        Challenge c = challenges.remove(handle);
        if (c != null) {
            c.terminal = status;
        }
        return status;
    }

    /**
     * 仅在挑战仍有效、未取消、未过期且会话代次未变更时提交登录态。
     * 否则丢弃远端返回的登录结果，避免切号或取消后旧响应串号。
     */
    synchronized Status commitLogin(Challenge c, String newToken, String displayName) {
        if (c == null || c.cancelled.get() || challenges.get(c.handle) != c) {
            return Status.CANCELLED;
        }
        if (clockMs.getAsLong() >= c.expiresAtMs) {
            challenges.remove(c.handle);
            c.terminal = Status.EXPIRED;
            return Status.EXPIRED;
        }
        if (epoch != c.epochAtStart) {
            challenges.remove(c.handle);
            c.terminal = Status.CANCELLED;
            return Status.CANCELLED;
        }
        if (newToken == null || newToken.trim().isEmpty()) {
            challenges.remove(c.handle);
            c.terminal = Status.DENIED;
            return Status.DENIED;
        }
        epoch++;
        activeCancel.set(true);
        activeCancel = new AtomicBoolean(false);
        token = newToken.trim();
        accountName = (displayName == null || displayName.trim().isEmpty()) ? "酷狗用户" : displayName.trim();
        challenges.remove(c.handle);
        c.terminal = Status.CONFIRMED;
        return Status.CONFIRMED;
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
        char[] out = new char[4 + bytes.length * 2];
        out[0] = 'k'; out[1] = 'g'; out[2] = 'c'; out[3] = '_';
        for (int idx = 0; idx < bytes.length; idx++) {
            int v = bytes[idx] & 0xFF;
            out[4 + idx * 2] = HEX[v >>> 4];
            out[5 + idx * 2] = HEX[v & 0x0F];
        }
        return new String(out);
    }
}
