package studio.flow;

import java.io.IOException;
import java.io.PrintWriter;
import java.net.SocketTimeoutException;
import java.text.ParseException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.LongSupplier;

/** Process-local counters. No strings or exceptions are accepted as stored values. */
final class Diagnostics {
    enum Site {
        NETEASE_SEARCH("网易云检索"), QQ_SEARCH("QQ 检索"), COVER("封面"),
        QUEUE("下载队列"), SOURCE("音源选择"), PLAYER("播放");
        final String label;
        Site(String label) { this.label = label; }
    }

    enum Reason {
        TIMEOUT("超时"), PERMISSION("权限"), PARSE("解析"), DECODE("解码"),
        CANCELLED("取消"), IO("读写"), OTHER("其他");
        final String label;
        Reason(String label) { this.label = label; }
    }

    private static final Site[] SITES = Site.values();
    private static final Reason[] REASONS = Reason.values();
    static final int CAPACITY = SITES.length * REASONS.length;
    static final Diagnostics PROCESS = new Diagnostics(System::nanoTime);

    final CompletionEvidence completion = new CompletionEvidence();
    private final long[] counts = new long[CAPACITY];
    private final long[] lastSeconds = new long[CAPACITY];
    private final LongSupplier clock;
    private final long start;

    Diagnostics(LongSupplier clock) {
        this.clock = clock;
        start = clock.getAsLong();
    }

    synchronized void record(Site site, Reason reason) {
        int slot = site.ordinal() * REASONS.length + reason.ordinal();
        if (counts[slot] < Long.MAX_VALUE) counts[slot]++;
        lastSeconds[slot] = TimeUnit.NANOSECONDS.toSeconds(Math.max(0, clock.getAsLong() - start));
    }

    void failure(Site site, Throwable error) {
        record(site, classify(error));
    }

    // Inspect types only. Nested IO wrappers often contain a more specific cause.
    private static Reason classify(Throwable e) {
        Reason result = Reason.OTHER;
        for (int depth = 0; e != null && depth < 5; depth++, e = e.getCause()) {
            if (e instanceof SocketTimeoutException || e instanceof TimeoutException) return Reason.TIMEOUT;
            if (e instanceof SecurityException) return Reason.PERMISSION;
            if (e instanceof ParseException || e instanceof NumberFormatException
                    || "org.json.JSONException".equals(e.getClass().getName())) return Reason.PARSE;
            if (e instanceof InterruptedException || e instanceof CancellationException) return Reason.CANCELLED;
            if (e instanceof IOException) result = Reason.IO;
        }
        return result;
    }

    // Copy under the lock. Formatting and binder output never hold up a player callback.
    private String format(boolean human) {
        long[] totals, times;
        synchronized (this) {
            totals = counts.clone();
            times = lastSeconds.clone();
        }
        StringBuilder out = new StringBuilder(human
            ? "本次运行的分类计数，时间从诊断开始算起。" : "FlowDiagnostics v1");
        int rows = 0;
        for (Site site : SITES) {
            for (Reason reason : REASONS) {
                int i = site.ordinal() * REASONS.length + reason.ordinal();
                if (totals[i] == 0) continue;
                rows++;
                if (human) {
                    out.append('\n').append(site.label).append(" · ").append(reason.label)
                        .append("  ").append(totals[i]).append(" 次，最近在第 ").append(times[i]).append(" 秒");
                } else {
                    out.append("\nFlowDiagnostic site=").append(site.name()).append(" reason=").append(reason.name())
                        .append(" count=").append(totals[i]).append(" lastSec=").append(times[i]);
                }
            }
        }
        String observed = completion.summary();
        if (!observed.isEmpty()) out.append('\n').append(observed);
        else if (human && rows == 0) out.append("\n暂无记录");
        return out.toString();
    }

    String summary() { return format(true); }
    void dump(PrintWriter out) { out.println(format(false)); }
}
