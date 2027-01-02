package studio.flow.provider.qishui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;

/**
 * 汽水音乐默认 HTTPS 传输实现。
 * 强制 HTTPS、超时、取消检查、响应大小上限，并禁止自动重定向以免泄露授权头。
 */
public final class QishuiHttpTransport implements QishuiTransport {
    @Override
    public Response execute(Request request) throws IOException {
        if (request.cancelled.get()) {
            throw new IOException("请求已取消");
        }
        URL url = new URL(request.url);
        if (!"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("仅允许 HTTPS 授权连接");
        }
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setRequestMethod(request.method);
            conn.setConnectTimeout(request.connectTimeoutMs);
            conn.setReadTimeout(request.readTimeoutMs);
            conn.setUseCaches(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("Accept-Encoding", "gzip");
            for (Map.Entry<String, String> e : request.headers.entrySet()) {
                if (e.getKey() != null && e.getValue() != null) {
                    conn.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if (request.cancelled.get()) {
                throw new IOException("请求已取消");
            }
            if (request.body != null && !request.body.isEmpty()) {
                byte[] bytes = request.body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(bytes.length);
                if (!request.headers.containsKey("Content-Type")) {
                    conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                }
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
            }
            if (request.cancelled.get()) {
                throw new IOException("请求已取消");
            }
            int code = conn.getResponseCode();
            InputStream raw = code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            String body = readBounded(raw, conn.getContentEncoding(), request.maxResponseBytes, request.cancelled);
            return new Response(code, body);
        } catch (SocketTimeoutException e) {
            throw new IOException("网络请求超时", e);
        } catch (IOException e) {
            if (request.cancelled.get()) {
                throw new IOException("请求已取消", e);
            }
            throw new IOException("网络请求失败");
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
                if (cancelled.get()) {
                    throw new IOException("请求已取消");
                }
                total += n;
                if (total > maxBytes) {
                    throw new IOException("响应体超过上限");
                }
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
