package studio.flow;

import static studio.flow.Icons.*;
import static studio.flow.Theme.*;
import java.util.List;

/**
 * 动态下载管理任务列表。
 * 保持虚拟化可见行渲染，仅注册视口内命中区；不直接调用振动器或执行绘制期 I/O。
 */
final class DownloadsPage {
    private static final float MARGIN = 20f;
    private static final float CARD_R = 20f;
    private static final float ROW_H = 74f;
    private static final float ROW_H_REASON = 90f;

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
        int acc = u.accent();
        float cardW = u.w - MARGIN * 2;
        boolean narrow = u.w < 380f;

        // 1. 顶部任务态势概览卡 + 分段进度条
        String summary = formatDownloadSummary(narrow, queued, running, paused, done, fail, cancelled);
        int summaryColor = (fail > 0 || cancelled > 0) ? Theme.DANGER : Theme.TEXT_SECONDARY;
        float ovH = list.isEmpty() ? 40f : 50f;
        u.glass(MARGIN, y - 6f, cardW, ovH, 16f, SURFACE_CARD, 0x10131922);
        u.left(summary, MARGIN + 14f, y + 14f, 11.8f, fail > 0 || cancelled > 0, summaryColor, cardW - 86f);
        u.right("共 " + list.size() + " 项", MARGIN + cardW - 14f, y + 14f, 11.4f, true, TEXT_TERTIARY, 66f);

        if (!list.isEmpty()) {
            float barX = MARGIN + 14f, barW = cardW - 28f, barY = y + 32f;
            u.g.fill(barX, barY, barW, 3.5f, 1.75f, 0x1dffffff);
            float total = list.size();
            float cursor = barX;
            cursor = drawSegment(u.g, cursor, barY, barW * (done / total), 3.5f, Theme.SUCCESS);
            cursor = drawSegment(u.g, cursor, barY, barW * (running / total), 3.5f, acc);
            cursor = drawSegment(u.g, cursor, barY, barW * ((fail + cancelled) / total), 3.5f, Theme.DANGER);
            drawSegment(u.g, cursor, barY, barW * (paused / total), 3.5f, 0x66c5cad3);
        }
        y += ovH + 4f;

        // 2. 三栏批量控制瓦片（高 58dp >= 48dp）
        float gap = 8f, bw = (cardW - gap * 2f) / 3f;
        String queueLabel = !u.downloadRunning ? "继续一批" : u.downloadPaused ? "继续队列" : "暂停队列";
        u.quickTile(MARGIN, y, bw, 58f, !u.downloadRunning || u.downloadPaused ? PLAY : PAUSE,
            queueLabel, Theme.TEXT_PRIMARY, "pauseDownload");
        u.quickTile(MARGIN + bw + gap, y, bw, 58f, REPEAT, "重试一批",
            (fail + cancelled) > 0 ? acc : Theme.TEXT_TERTIARY, "dlRetryAll");
        u.quickTile(MARGIN + (bw + gap) * 2f, y, bw, 58f, X, "清已完成",
            done > 0 ? Theme.TEXT_SECONDARY : Theme.TEXT_TERTIARY, "dlClearDone");
        y += 72f;

        // 3. 动态任务列表（严格虚拟化裁剪）
        float totalH = 0f;
        for (int i = 0; i < list.size(); i++) totalH += downloadRowHeight(list.get(i));
        u.upper = y;
        u.lower = u.h - foot - 10f;
        float viewportH = Math.max(1f, u.lower - u.upper);
        u.sheetMax = Math.max(0f, totalH > 0 ? (y + totalH + 12f - u.lower) : 0f);
        float scrollOffset = Spring.clamp(u.sheetScroll, 0f, u.sheetMax);

        u.g.save();
        u.g.clip(0, y, u.w, viewportH, 0);
        float base = y - scrollOffset;

        if (list.isEmpty()) {
            float emptyH = Math.min(138f, Math.max(112f, viewportH - 16f));
            u.glass(MARGIN, base + 8f, cardW, emptyH, CARD_R, SURFACE_CARD, 0x10131922);
            float cx = u.w * 0.5f;
            float iconY = base + 42f;
            u.g.fill(cx - 20f, iconY - 20f, 40f, 40f, 20f, 0x14ffffff);
            u.icon(ADD, cx, iconY, 18f, 1.8f, TEXT_SECONDARY);
            u.center("暂无下载任务", cx, base + 79f, 14.8f, true, Theme.TEXT_SECONDARY, cardW - 32f);
            u.center("点右上角「下载歌单」导出本地音频", cx, base + 104f, 12.0f, false, Theme.TEXT_TERTIARY, cardW - 32f);
        } else {
            float actionW = narrow ? 68f : 74f;
            float actionX = u.w - MARGIN - actionW - 4f;
            float textLeft = MARGIN + 16f;
            float textMaxW = Math.max(80f, actionX - textLeft - 10f);
            float ty = base;
            for (int i = 0; i < list.size(); i++) {
                DownloadQueue.Task t = list.get(i);
                float rh = downloadRowHeight(t);
                if (ty >= u.lower) break;
                if (ty + rh > u.upper) {
                    boolean isErr = t.state == DownloadQueue.FAILED || t.state == DownloadQueue.CANCELLED;
                    boolean hasErrMsg = isErr && t.message != null && !t.message.trim().isEmpty();
                    boolean isDone = t.state == DownloadQueue.DONE;
                    boolean isRun = t.state == DownloadQueue.RUNNING;
                    int stateCol = isErr ? Theme.DANGER : isDone ? Theme.SUCCESS : isRun ? acc : 0x669ca3af;

                    // 左侧细长语义状态条
                    float stripH = hasErrMsg ? 48f : 34f;
                    u.g.fill(MARGIN + 3f, ty + (rh - stripH) * 0.5f, 3f, stripH, 1.5f, stateCol);

                    String title = (t.title == null || t.title.isEmpty()) ? "未知歌曲" : t.title;
                    u.left(title, textLeft, ty + 22f, 14.2f, true, Theme.TEXT_PRIMARY, textMaxW);

                    String stateText = downloadStateText(t);
                    String msg = t.message == null ? "" : t.message.trim();
                    boolean dupMsg = !isErr && !msg.isEmpty()
                        && (msg.equals(stateText) || stateText.startsWith(msg));
                    String statusLine = (t.artist == null || t.artist.isEmpty() ? "" : t.artist + "  ·  ")
                        + stateText
                        + (!isErr && !msg.isEmpty() && !dupMsg ? "  ·  " + msg : "");
                    int mc = isErr ? Theme.DANGER : isDone ? Theme.SUCCESS : isRun ? acc : Theme.TEXT_SECONDARY;
                    u.left(statusLine, textLeft, ty + 42f, 11.4f, false, mc, textMaxW);

                    if (hasErrMsg) {
                        u.left("原因：" + t.message.trim(), textLeft, ty + 60f, 11.2f, false, Theme.DANGER, textMaxW);
                    }

                    // 进度不明时不显示误导性空/满格条；完成满格，已知进度显示实际比例
                    float barY = hasErrMsg ? ty + 74f : ty + 58f;
                    if (isDone || t.progress > 0) {
                        float prog = isDone ? 1f : Math.min(1f, t.progress / 100f);
                        u.g.fill(textLeft, barY, textMaxW, 3.0f, 1.5f, 0x1cffffff);
                        u.g.fill(textLeft, barY, textMaxW * prog, 3.0f, 1.5f, isDone ? Theme.SUCCESS : acc);
                    }

                    String actionLabel = downloadActionLabel(t.state);
                    String taskKey = "dlTask:" + t.id;
                    float visBtnH = 34f;
                    float visBtnY = ty + (rh - visBtnH) * 0.5f;
                    float hitH = 48f;
                    float hitY = ty + (rh - hitH) * 0.5f;
                    int btnFill = isErr ? Spring.withAlpha(acc, 0.18f) : 0x14ffffff;
                    int btnText = isErr ? acc : Theme.TEXT_SECONDARY;
                    u.g.fill(actionX, visBtnY, actionW, visBtnH, 12f, btnFill);
                    u.center(actionLabel, actionX + actionW * 0.5f, visBtnY + visBtnH * 0.5f,
                        actionLabel.length() > 2 ? 11.0f : 12.2f, true, btnText, actionW - 8f);
                    InteractionKit.highlight(u, taskKey, actionX, visBtnY, actionW, visBtnH);
                    u.hit(actionX, hitY, actionW, hitH, taskKey, actionLabel);

                    if (i < list.size() - 1) u.hairline(textLeft, ty + rh - 0.6f, u.w - textLeft - MARGIN);
                }
                ty += rh;
            }
        }
        u.g.restore();
        u.upper = 0;
        u.lower = u.h;
    }

    private static float drawSegment(Brush g, float x, float y, float w, float h, int color) {
        if (w <= 0.5f) return x;
        g.fill(x, y, w, h, h * 0.5f, color);
        return x + w;
    }

    private static float downloadRowHeight(DownloadQueue.Task t) {
        boolean isErr = t.state == DownloadQueue.FAILED || t.state == DownloadQueue.CANCELLED;
        boolean hasReason = isErr && t.message != null && !t.message.trim().isEmpty();
        return hasReason ? ROW_H_REASON : ROW_H;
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
