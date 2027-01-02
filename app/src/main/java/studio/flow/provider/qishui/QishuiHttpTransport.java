package studio.flow.provider.qishui;

import java.io.IOException;
import studio.flow.provider.internal.SafeHttp;

/**
 * 汽水模块默认 HTTPS 传输实现（委托共享 {@link SafeHttp} 执行，强制 HTTPS、禁用重定向与脱敏错误）。
 */
public final class QishuiHttpTransport implements QishuiTransport {
    @Override
    public Response execute(Request request) throws IOException {
        SafeHttp.HttpResult result = SafeHttp.execute(
                request.method,
                request.url,
                request.headers,
                request.body,
                request.connectTimeoutMs,
                request.readTimeoutMs,
                request.maxResponseBytes,
                request.cancelled
        );
        return new Response(result.statusCode, result.body);
    }
}
