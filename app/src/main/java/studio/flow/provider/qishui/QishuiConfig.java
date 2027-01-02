package studio.flow.provider.qishui;

import java.net.URI;

/**
 * 汽水音乐授权网关配置。
 * 仅允许配置经官方授权的 HTTPS 网关地址，不内置任何逆向签名或未授权解密服务。
 */
public final class QishuiConfig {
    public static final int DEFAULT_CONNECT_TIMEOUT_MS = 8000;
    public static final int DEFAULT_READ_TIMEOUT_MS = 12000;
    public static final int DEFAULT_MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    public static final long DEFAULT_CHALLENGE_TTL_MS = 120_000L;

    public final String baseUrl;
    public final String appId;
    public final int connectTimeoutMs;
    public final int readTimeoutMs;
    public final int maxResponseBytes;
    public final long challengeTtlMs;
    public final boolean searchAuthorized;
    public final boolean libraryAuthorized;
    public final boolean qrAuthorized;
    public final boolean smsAuthorized;
    public final boolean favoritesAuthorized;
    public final boolean lyricsAuthorized;
    public final boolean playbackAuthorized;

    private QishuiConfig(Builder b) {
        this.baseUrl = validateBaseUrl(b.baseUrl);
        this.appId = b.appId == null ? "" : b.appId.trim();
        this.connectTimeoutMs = clampInt(b.connectTimeoutMs, 1000, 30000);
        this.readTimeoutMs = clampInt(b.readTimeoutMs, 1000, 60000);
        this.maxResponseBytes = clampInt(b.maxResponseBytes, 16 * 1024, 8 * 1024 * 1024);
        this.challengeTtlMs = clampLong(b.challengeTtlMs, 10_000L, 600_000L);
        this.searchAuthorized = b.searchAuthorized;
        this.libraryAuthorized = b.libraryAuthorized;
        this.qrAuthorized = b.qrAuthorized;
        this.smsAuthorized = b.smsAuthorized;
        this.favoritesAuthorized = b.favoritesAuthorized;
        this.lyricsAuthorized = b.lyricsAuthorized;
        this.playbackAuthorized = b.playbackAuthorized;
    }

    private static String validateBaseUrl(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("missing authorized baseUrl");
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        URI uri = URI.create(trimmed);
        if (!"https".equalsIgnoreCase(uri.getScheme())) {
            throw new IllegalArgumentException("baseUrl must use https");
        }
        if (uri.getHost() == null || uri.getHost().isEmpty()) {
            throw new IllegalArgumentException("baseUrl missing host");
        }
        if (uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("baseUrl must not include credentials, query or fragment");
        }
        return trimmed;
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static long clampLong(long value, long min, long max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public String toString() {
        return "QishuiConfig{baseHost=" + URI.create(baseUrl).getHost()
                + ", appId=" + (appId.isEmpty() ? "<none>" : "<redacted>")
                + ", search=" + searchAuthorized
                + ", library=" + libraryAuthorized
                + ", qr=" + qrAuthorized
                + ", sms=" + smsAuthorized
                + ", favorites=" + favoritesAuthorized
                + ", lyrics=" + lyricsAuthorized
                + ", playback=" + playbackAuthorized + "}";
    }

    public static Builder builder(String authorizedHttpsBaseUrl) {
        return new Builder(authorizedHttpsBaseUrl);
    }

    public static final class Builder {
        private final String baseUrl;
        private String appId = "";
        private int connectTimeoutMs = DEFAULT_CONNECT_TIMEOUT_MS;
        private int readTimeoutMs = DEFAULT_READ_TIMEOUT_MS;
        private int maxResponseBytes = DEFAULT_MAX_RESPONSE_BYTES;
        private long challengeTtlMs = DEFAULT_CHALLENGE_TTL_MS;
        private boolean searchAuthorized;
        private boolean libraryAuthorized;
        private boolean qrAuthorized;
        private boolean smsAuthorized;
        private boolean favoritesAuthorized;
        private boolean lyricsAuthorized;
        private boolean playbackAuthorized;

        private Builder(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public Builder appId(String appId) { this.appId = appId; return this; }
        public Builder connectTimeoutMs(int ms) { this.connectTimeoutMs = ms; return this; }
        public Builder readTimeoutMs(int ms) { this.readTimeoutMs = ms; return this; }
        public Builder maxResponseBytes(int bytes) { this.maxResponseBytes = bytes; return this; }
        public Builder challengeTtlMs(long ms) { this.challengeTtlMs = ms; return this; }
        public Builder allowSearch(boolean v) { this.searchAuthorized = v; return this; }
        public Builder allowLibrary(boolean v) { this.libraryAuthorized = v; return this; }
        public Builder allowQr(boolean v) { this.qrAuthorized = v; return this; }
        public Builder allowSms(boolean v) { this.smsAuthorized = v; return this; }
        public Builder allowFavorites(boolean v) { this.favoritesAuthorized = v; return this; }
        public Builder allowLyrics(boolean v) { this.lyricsAuthorized = v; return this; }
        public Builder allowPlayback(boolean v) { this.playbackAuthorized = v; return this; }

        public QishuiConfig build() {
            return new QishuiConfig(this);
        }
    }
}
