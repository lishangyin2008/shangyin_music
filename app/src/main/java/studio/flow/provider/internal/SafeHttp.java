package studio.flow.provider.internal;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;
import javax.net.ssl.SSLException;
import studio.flow.provider.PlatformModule.ErrorCode;
import studio.flow.provider.PlatformModule.PlatformException;

/**
 * 共享 HTTPS 传输执行器（纯 Java 8，零外部依赖）。
 * 强制 HTTPS、禁用自动重定向、限制响应大小、透明解压 gzip，并按异常类型脱敏分类。
 * 不透传底层异常中的 URL 查询参数、手机号、Token 或响应原文。
 */
public final class SafeHttp {
    public static final class HttpResult {
        public final int statusCode;
        public final String body;

        public HttpResult(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body == null ? "" : body;
        }

        @Override public String toString() {
            return "HttpResult{status=" + statusCode + ", bodyLen=" + body.length() + "}";
        }
    }

    private SafeHttp() {}

    public static HttpResult execute(String method, String urlString, Map<String, String> headers,
                                     String body, int connectTimeoutMs, int readTimeoutMs,
                                     int maxResponseBytes, AtomicBoolean cancelled) throws IOException {
        if (cancelled != null && cancelled.get()) {
            throw new PlatformException(ErrorCode.CANCELLED, "请求已取消");
        }
        URL url = new URL(urlString);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "仅允许 HTTPS 授权连接");
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod(method);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Accept-Encoding", "gzip");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null) {
                        conn.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
            }
            if (cancelled != null && cancelled.get()) {
                throw new PlatformException(ErrorCode.CANCELLED, "请求已取消");
            }
            if (body != null && !body.isEmpty()) {
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(bytes.length);
                if (headers == null || !headers.containsKey("Content-Type")) {
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                }
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
            }
            if (cancelled != null && cancelled.get()) {
                throw new PlatformException(ErrorCode.CANCELLED, "请求已取消");
            }
            int code = conn.getResponseCode();
            InputStream raw = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String respBody = readBounded(raw, conn.getContentEncoding(), maxResponseBytes, cancelled);
            return new HttpResult(code, respBody);
        } catch (PlatformException e) {
            throw e;
        } catch (SocketTimeoutException e) {
            throw new PlatformException(ErrorCode.NETWORK_ERROR, "网络请求超时");
        } catch (UnknownHostException e) {
            throw new PlatformException(ErrorCode.NETWORK_ERROR, "域名解析失败，请检查网络或 DNS");
        } catch (SSLException e) {
            throw new PlatformException(ErrorCode.NETWORK_ERROR, "安全连接失败，请检查系统时间或网络代理");
        } catch (ConnectException e) {
            throw new PlatformException(ErrorCode.NETWORK_ERROR, "无法连接授权服务，请稍后重试");
        } catch (IOException e) {
            if (cancelled != null && cancelled.get()) {
                throw new PlatformException(ErrorCode.CANCELLED, "请求已取消");
            }
            throw new PlatformException(ErrorCode.NETWORK_ERROR, "网络连接中断，请检查网络后重试");
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static String readBounded(InputStream raw, String encoding, int maxBytes,
                                      AtomicBoolean cancelled) throws IOException {
        if (raw == null) {
            return "";
        }
        InputStream in = raw;
        if (encoding != null && encoding.toLowerCase(Locale.ROOT).contains("gzip")) {
            in = new GZIPInputStream(raw);
        }
        try (InputStream stream = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int total = 0;
            int n;
            while ((n = stream.read(buf)) != -1) {
                if (cancelled != null && cancelled.get()) {
                    throw new PlatformException(ErrorCode.CANCELLED, "请求已取消");
                }
                total += n;
                if (total > maxBytes) {
                    throw new PlatformException(ErrorCode.INVALID_RESPONSE, "响应体超过上限");
                }
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
