package studio.flow.provider.qishui;

import java.io.IOException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 汽水音乐模块可替换网络传输契约（纯 Java 8，零外部依赖）。
 * 阻塞调用仅允许在工作线程执行；错误消息禁止包含凭据、手机号、验证码或二维码内容。
 */
public interface QishuiTransport {
    Response execute(Request request) throws IOException;

    final class Request {
        public final String method;
        public final String url;
        public final Map<String, String> headers;
        public final String body;
        public final int connectTimeoutMs;
        public final int readTimeoutMs;
        public final int maxResponseBytes;
        public final AtomicBoolean cancelled;

        public Request(String method, String url, Map<String, String> headers, String body,
                       int connectTimeoutMs, int readTimeoutMs, int maxResponseBytes,
                       AtomicBoolean cancelled) {
            this.method = method == null ? "GET" : method;
            this.url = url == null ? "" : url;
            this.headers = headers == null
                    ? Collections.<String, String>emptyMap()
                    : Collections.unmodifiableMap(new LinkedHashMap<>(headers));
            this.body = body;
            this.connectTimeoutMs = connectTimeoutMs;
            this.readTimeoutMs = readTimeoutMs;
            this.maxResponseBytes = maxResponseBytes;
            this.cancelled = cancelled == null ? new AtomicBoolean(false) : cancelled;
        }
    }

    final class Response {
        public final int statusCode;
        public final String body;

        public Response(int statusCode, String body) {
            this.statusCode = statusCode;
            this.body = body == null ? "" : body;
        }
    }
}
