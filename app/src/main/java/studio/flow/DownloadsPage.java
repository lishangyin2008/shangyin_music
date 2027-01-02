package studio.flow;

import static studio.flow.Icons.*;
import java.util.List;

final class DownloadsPage {
    static void draw(Studio u, float y, float foot) {
        List<DownloadQueue.Task> list = u.downloadQueue.snapshot();
        int queued = 0, running = 0, paused = 0, done = 0, fail = 0, cancelled = 0;
        for (DownloadQueue.Task t : list) {
            switch (t.state) {
                case DownloadQueue.RUNNING: running++; break;
                case DownloadQueue.PAUSED: paused++; break;
                case DownloadQueue.DONE: done++; break;
                case DownloadQueue.FAILED: fail++; break;
                case DownloadQueue.CANCELLED: cancelled++; break;
                default: queued++; break;
            }
        }
        String summary = formatDownloadSummary(u.w < 380f, queued, running, paused, done, fail, cancelled);
        int summaryColor = (fail > 0 || cancelled > 0) ? Theme.DANGER : Theme.TEXT_SECONDARY;
        u.left(summary, 24, y - 6, 11.8f, false, summaryColor, u.w - 48);
        y += 14;
        float gap = 8f, bw = (u.w - 40 - gap * 2) / 3f;
        u.quickTile(20, y, bw, 56, !u.downloadRunning || u.downloadPaused ? PLAY : PAUSE,
            !u.downloadRunning ? "继续一批" : u.downloadPaused ? "继续队列" : "暂停队列", Theme.TEXT_PRIMARY, "pauseDownload");
        u.quickTile(20 + bw + gap, y, bw, 56, REPEAT, "重试一批",
            (fail + cancelled) > 0 ? u.accent() : Theme.TEXT_TERTIARY, "dlRetryAll");
        u.quickTile(20 + (bw + gap) * 2, y, bw, 56, X, "清已完成",
            done > 0 ? Theme.TEXT_SECONDARY : Theme.TEXT_TERTIARY, "dlClearDone");
        y += 70;

        float totalH = 0f;
        for (int i = 0; i < list.size(); i++) totalH += downloadRowHeight(list.get(i));
        u.upper = y; u.lower = u.h - foot - 10;
        u.sheetMax = Math.max(0, y + totalH - u.lower);
        float scrollOffset = Math.max(0f, Math.min(u.sheetMax, u.sheetScroll));
        u.g.save(); u.g.clip(0, y, u.w, Math.max(1, u.lower - y), 0);
        float base = y - scrollOffset;
        if (list.isEmpty()) {
            u.center("暂无下载任务", u.w / 2, base + 48, 15, true, Theme.TEXT_SECONDARY, u.w - 44);
            u.center("点右上角「下载歌单」导出本地音频", u.w / 2, base + 78, 12, false, Theme.TEXT_TERTIARY, u.w - 44);
        } else {
            int acc = u.accent();
            float actionW = 66f;
            float actionX = u.w - 20f - actionW;
            float textMaxW = Math.max(80f, actionX - 24f - 10f);
            float ty = base;
            for (int i = 0; i < list.size(); i++) {
                DownloadQueue.Task t = list.get(i);
                float rh = downloadRowHeight(t);
                if (ty >= u.lower) break;
                if (ty + rh > u.upper) {
                    boolean isErr = t.state == DownloadQueue.FAILED || t.state == DownloadQueue.CANCELLED;
                    boolean hasErrMsg = isErr && t.message != null && !t.message.trim().isEmpty();
                    boolean isDone = t.state == DownloadQueue.DONE;
                    String title = (t.title == null || t.title.isEmpty()) ? "未知歌曲" : t.title;
                    u.left(title, 24, ty + 20, 14f, true, Theme.TEXT_PRIMARY, textMaxW);

                    String statusLine = (t.artist == null || t.artist.isEmpty() ? "" : t.artist + "  ·  ")
                        + downloadStateText(t)
                        + (!isErr && t.message != null && !t.message.isEmpty() ? "  ·  " + t.message : "");
                    int mc = isErr ? Theme.DANGER : isDone ? Theme.SUCCESS : Theme.TEXT_SECONDARY;
                    u.left(statusLine, 24, ty + 39, 11.4f, false, mc, textMaxW);

                    if (hasErrMsg) {
                        u.left("原因：" + t.message.trim(), 24, ty + 56, 11.2f, false, Theme.DANGER, textMaxW);
                    }

                    // 进度不明时不显示误导性空满格条；完成满格，已知进度显示实际比例
                    float barY = hasErrMsg ? ty + 68f : ty + 53f;
                    if (isDone || t.progress > 0) {
                        float prog = isDone ? 1f : Math.min(1f, t.progress / 100f);
                        u.g.fill(24, barY, textMaxW, 2.5f, 1.25f, 0x1cffffff);
                        u.g.fill(24, barY, textMaxW * prog, 2.5f, 1.25f, isDone ? Theme.SUCCESS : acc);
                    }

                    String actionLabel = downloadActionLabel(t.state);
                    float btnY = ty + (rh - 38f) * 0.5f;
                    int btnFill = isErr ? Spring.withAlpha(acc, .16f) : 0x12ffffff;
                    int btnText = isErr ? acc : Theme.TEXT_SECONDARY;
                    u.g.fill(actionX, btnY, actionW, 38f, 12f, btnFill);
                    u.center(actionLabel, actionX + actionW * 0.5f, btnY + 19f,
                        actionLabel.length() > 2 ? 11.2f : 12.2f, true, btnText, actionW - 8f);
                    InteractionKit.highlight(u,"dlTask:" + t.id,actionX,btnY,actionW,38f);
                    u.hit(actionX, btnY, actionW, 38f, "dlTask:" + t.id, actionLabel);
                    if (i < list.size() - 1) u.hairline(24, ty + rh - 0.6f, u.w - 48);
                }
                ty += rh;
            }
        }
        u.g.restore(); u.upper = 0; u.lower = u.h;
    }

    private static float downloadRowHeight(DownloadQueue.Task t) {
        boolean isErr = t.state == DownloadQueue.FAILED || t.state == DownloadQueue.CANCELLED;
        boolean hasReason = isErr && t.message != null && !t.message.trim().isEmpty();
        return hasReason ? 82f : 68f;
    }

    private static String downloadStateText(DownloadQueue.Task t) {
        switch (t.state) {
            case DownloadQueue.RUNNING: return t.progress > 0 ? "进行中 " + t.progress + "%" : "下载中";
            case DownloadQueue.PAUSED: return t.progress > 0 ? "已暂停 " + t.progress + "%" : "已暂停";
            case DownloadQueue.DONE: return "已完成";
            case DownloadQueue.FAILED: return "失败";
            case DownloadQueue.CANCELLED: return "已取消";
            default: return "排队中";
        }
    }

    private static String downloadActionLabel(int state) {
        if (state == DownloadQueue.FAILED || state == DownloadQueue.CANCELLED) return "重试";
        if (state == DownloadQueue.PAUSED) return "继续";
        if (state == DownloadQueue.DONE) return "移除记录";
        return "暂停";
    }

    private static String formatDownloadSummary(boolean narrow, int queued, int running, int paused, int done, int fail, int cancelled) {
        StringBuilder sb = new StringBuilder();
        // 窄屏优先保留异常和待处理分组，省略数量为 0 的分组
        if (narrow) {
            appendCount(sb, "失败", fail);
            appendCount(sb, "取消", cancelled);
            appendCount(sb, "进行", running);
            appendCount(sb, "排队", queued);
            appendCount(sb, "暂停", paused);
            if (sb.length() == 0 || done > 0 && sb.length() < 18) appendCount(sb, "完成", done);
        } else {
            appendCount(sb, "进行", running);
            appendCount(sb, "排队", queued);
            appendCount(sb, "暂停", paused);
            appendCount(sb, "失败", fail);
            appendCount(sb, "取消", cancelled);
            appendCount(sb, "完成", done);
        }
        return sb.length() == 0 ? "当前无待处理任务" : sb.toString();
    }

    private static void appendCount(StringBuilder sb, String label, int n) {
        if (n <= 0) return;
        if (sb.length() > 0) sb.append("  ·  ");
        sb.append(label).append(' ').append(n);
    }

}
