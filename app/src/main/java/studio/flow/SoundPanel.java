package studio.flow;

import static studio.flow.Spring.*;
import static studio.flow.Theme.*;

/** Pure UI and bounded parameter edits. Effects are committed on gesture release. */
final class SoundPanel {
    float mid, left, right, fadeLeft, fadeRight, feedLeft, feedRight;
    private static final String[] TITLE = {"频率", "增益", "Q 值"};
    private static final float MARGIN = 20f;
    private static final float CARD_R = 20f;
    private static final float EQ_HALF = 44f; // ±10 dB 对应 ±44dp（每 dB 4.4dp）
    private static final float EQ_STEP = 4.4f;
    private static final int CURVE_SAMPLES = 72;

    void draw(Studio u, float y, float foot) {
        Brush g = u.g;
        SoundProfile p = u.sound;
        float w = u.w;
        float cardW = w - MARGIN * 2;
        int acc = u.accent();
        float startY = y;

        // 预先估算精确总高度，确保末行说明与交叉淡化滑块永远完整滚入视野
        float totalH = 48f + 12f + 48f + 12f + 178f + 14f + 40f + 78f + 12f
            + 20f + 132f + 12f + 20f + 322f + 34f;
        u.upper = startY;
        u.lower = u.h - foot - 6f;
        float viewportH = Math.max(1f, u.lower - u.upper);
        u.sheetMax = Math.max(0f, totalH - viewportH);
        float scrollOffset = Spring.clamp(u.sheetScroll, 0f, u.sheetMax);

        g.save();
        g.clip(0, startY, w, viewportH, 0);
        y = startY - scrollOffset;

        // 1. 顶部实际输出链路控制台栏 + 一键旁路（诚实状态，绝不虚标 bit-perfect）
        u.glass(MARGIN, y, cardW, 48f, 16f, SURFACE_CARD, 0x10131922);
        int dotCol = p.bypass ? TEXT_TERTIARY : Theme.SUCCESS;
        g.fill(MARGIN + 14f, y + 20.5f, 7f, 7f, 3.5f, dotCol);
        String routeText = safe(u.output, "系统输出") + "  ·  " + (p.bypass ? "音效已旁路" : safe(u.effects, "均衡器"));
        u.left(routeText, MARGIN + 29f, y + 24f, 11.8f, true, p.bypass ? TEXT_TERTIARY : TEXT_SECONDARY, cardW - 116f);

        float bpW = 68f, bpX = MARGIN + cardW - bpW - 8f;
        InteractionKit.highlight(u, "audioBypass", bpX - 2f, y + 6f, bpW + 4f, 36f);
        if (p.bypass) g.fill(bpX, y + 9f, bpW, 30f, 15f, acc);
        else u.glass(bpX, y + 9f, bpW, 30f, 15f, 0x20ffffff, 0x0cffffff, false);
        u.center(p.bypass ? "已旁路" : "旁路", bpX + bpW * 0.5f, y + 24f, 11.5f, true,
            p.bypass ? Theme.onAccent(acc) : TEXT_PRIMARY, bpW - 8f);
        u.hit(bpX - 4f, y, bpW + 8f, 48f, "audioBypass", "音效旁路开关");
        y += 60f;

        // 2. 音效预设分段条（单一圆角控制台容器，48dp 触控高度）
        u.glass(MARGIN, y, cardW, 48f, 24f, 0x14ffffff, 0x0bffffff);
        float seg = (cardW - 6f) / 4f;
        for (int i = 0; i < 4; i++) {
            float x = MARGIN + 3f + i * seg;
            boolean active = !p.bypass && p.preset == i;
            String key = "preset:" + i;
            if (active) {
                u.liquidCapsule(x, y + 3f, seg, 42f, 21f);
                g.fill(x + 2f, y + 5f, seg - 4f, 38f, 19f, Spring.withAlpha(acc, 0.14f));
            }
            InteractionKit.highlight(u, key, x + 3f, y + 6f, seg - 6f, 36f);
            u.center(SoundProfile.NAMES[i], x + seg * 0.5f, y + 24f, 12.8f, active,
                active ? acc : (p.bypass ? TEXT_TERTIARY : TEXT_PRIMARY), seg - 8f);
            u.hit(x, y, seg, 48f, key, SoundProfile.NAMES[i]);
        }
        y += 60f;

        // 3. 10 段图示均衡器 + 实时频响包络曲线暗舱
        float eqH = 178f;
        u.glass(MARGIN, y, cardW, eqH, CARD_R, 0x1c0f1522, 0x2a070a10);
        mid = y + 90f;
        float innerLeft = MARGIN + 26f;
        float innerRight = MARGIN + cardW - 14f;
        float innerW = Math.max(40f, innerRight - innerLeft);

        // dB 参考刻度线（+10 / +5 / 0 / -5 / -10）
        int[] refs = {10, 5, 0, -5, -10};
        for (int r : refs) {
            float ry = mid - r * EQ_STEP;
            g.fill(innerLeft, ry, innerW, r == 0 ? 1.0f : 0.6f, 0, r == 0 ? 0x36ffffff : 0x12ffffff);
        }
        u.left("+10", MARGIN + 5f, mid - 10 * EQ_STEP, 8.2f, false, TEXT_TERTIARY, 20f);
        u.left("0", MARGIN + 9f, mid, 8.2f, false, TEXT_TERTIARY, 12f);
        u.left("-10", MARGIN + 5f, mid + 10 * EQ_STEP, 8.2f, false, TEXT_TERTIARY, 20f);

        // 基于 SoundProfile.response(hz) 的实时频响预览（纯 fill 绘制，零路径缓存增长、零 I/O）
        drawResponseCurve(g, p, innerLeft, innerW, mid, acc);

        // 10 段推子与触控热区
        float bandW = innerW / 10f;
        for (int i = 0; i < 10; i++) {
            float x = innerLeft + (i + 0.5f) * bandW;
            float shownGain = p.bypass ? 0f : p.gains[i];
            float sy = mid - shownGain * EQ_STEP;
            int barCol = p.bypass ? TEXT_TERTIARY : acc;
            String eqKey = "eq:" + i;
            InteractionKit.highlight(u, eqKey, x - bandW * 0.44f, mid - 54f, bandW * 0.88f, 108f);
            String valText = (p.gains[i] > 0 ? "+" : "") + p.gains[i];
            u.center(valText, x, y + 18f, 9.6f, true,
                p.gains[i] == 0 || p.bypass ? TEXT_TERTIARY : acc, bandW);
            g.fill(x - 1.8f, mid - EQ_HALF, 3.6f, EQ_HALF * 2f, 1.8f, 0x26ffffff);
            if (Math.abs(mid - sy) > 0.5f) {
                g.fill(x - 1.8f, Math.min(mid, sy), 3.6f, Math.abs(mid - sy), 1.8f, barCol);
            }
            g.fill(x - 6.5f, sy - 6.5f, 13f, 13f, 6.5f, p.bypass ? 0x99d0d4dc : 0xffffffff);
            if (!p.bypass) g.fill(x - 2.5f, sy - 2.5f, 5f, 5f, 2.5f, acc);
            u.center(SoundProfile.LABEL[i], x, y + eqH - 17f, 9.6f, false, TEXT_SECONDARY, bandW + 2f);
            u.hit(x - bandW * 0.5f, mid - 54f, bandW, 108f, eqKey, SoundProfile.LABEL[i] + " Hz");
        }
        y += eqH + 14f;

        // 4. 参数均衡 / AutoEq 标题与三栏步进卡
        String eqHead;
        if (p.autoEqName.isEmpty()) {
            eqHead = "参数均衡  ·  单峰";
        } else {
            String preamp = Math.abs(p.preampDb) > 0.05f
                ? String.format(java.util.Locale.US, " (%.1f dB)", p.preampDb) : "";
            eqHead = "AutoEq · " + p.autoEqName + preamp;
        }
        u.left(eqHead, MARGIN + 6f, y + 20f, 12.0f, true, TEXT_SECONDARY, cardW - 156f);
        String autoEqKey = p.peqFilters.isEmpty() ? "importAutoEq" : "clearAutoEq";
        InteractionKit.highlight(u, autoEqKey, w - MARGIN - 144f, y + 2f, 90f, 36f);
        u.right(p.peqFilters.isEmpty() ? "导入 AutoEq" : "清除预设", w - MARGIN - 60f, y + 20f, 12.0f, true, acc, 86f);
        u.hit(w - MARGIN - 146f, y, 92f, 40f, autoEqKey, "AutoEq 预设");
        InteractionKit.highlight(u, "audioReset", w - MARGIN - 50f, y + 2f, 50f, 36f);
        u.right("重置", w - MARGIN - 6f, y + 20f, 12.0f, true, TEXT_SECONDARY, 44f);
        u.hit(w - MARGIN - 52f, y, 52f, 40f, "audioReset", "重置均衡器");
        y += 40f;

        float gap = 8f;
        float boxW = (cardW - gap * 2f) / 3f;
        String[] data = {p.peakHz + " Hz", (p.peakDb > 0 ? "+" : "") + p.peakDb + " dB",
            String.format(java.util.Locale.US, "%.1f", p.q10 / 10f)};
        for (int i = 0; i < 3; i++) {
            float x = MARGIN + (boxW + gap) * i;
            u.glass(x, y, boxW, 78f, 16f, SURFACE_CARD, 0x10131922);
            u.center(TITLE[i], x + boxW * 0.5f, y + 15f, 10.6f, false, TEXT_TERTIARY, boxW - 8f);
            u.center(data[i], x + boxW * 0.5f, y + 34f, 13.0f, true, p.bypass ? TEXT_SECONDARY : TEXT_PRIMARY, boxW - 8f);
            u.hairline(x + 10f, y + 46f, boxW - 20f);
            g.fill(x + boxW * 0.5f - 0.3f, y + 51f, 0.6f, 20f, 0, Theme.HAIRLINE);
            for (int k = 0; k < 2; k++) {
                String pk = "peak:" + (i * 2 + k);
                float bx = x + k * boxW * 0.5f;
                InteractionKit.highlight(u, pk, bx + 2f, y + 47f, boxW * 0.5f - 4f, 29f);
                u.center(k == 0 ? "−" : "+", bx + boxW * 0.25f, y + 61.5f, 17f, true,
                    p.bypass ? TEXT_TERTIARY : acc, boxW * 0.5f - 6f);
                u.hit(bx, y + 44f, boxW * 0.5f, 34f, pk, TITLE[i] + (k == 0 ? "降低" : "提高"));
            }
        }
        y += 90f;

        // 5. 声场与通道卡片（统一收口左右平衡与交叉馈送）
        u.left("声场与通道", MARGIN + 6f, y + 9f, 11.8f, true, TEXT_TERTIARY, cardW - 12f);
        y += 20f;
        u.glass(MARGIN, y, cardW, 132f, CARD_R, SURFACE_CARD, 0x10131922);

        String balLabel = p.bypass ? "已旁路"
            : p.balance == 0 ? "居中"
            : p.balance < 0 ? "左 " + Math.abs(p.balance) + "%" : "右 " + p.balance + "%";
        u.left("左右声道平衡", MARGIN + 16f, y + 20f, 13.0f, true, TEXT_PRIMARY, cardW * 0.55f);
        u.right(balLabel, MARGIN + cardW - 16f, y + 20f, 12.0f, true, p.bypass ? TEXT_TERTIARY : acc, cardW * 0.4f);

        left = MARGIN + 44f;
        right = MARGIN + cardW - 44f;
        float balY = y + 44f;
        u.left("左", MARGIN + 16f, balY, 11.5f, true, TEXT_SECONDARY, 24f);
        u.right("右", MARGIN + cardW - 16f, balY, 11.5f, true, TEXT_SECONDARY, 24f);
        g.fill(left, balY - 2f, right - left, 4f, 2f, 0x35ffffff);
        g.fill((left + right) * 0.5f - 1f, balY - 6f, 2f, 12f, 1f, TEXT_SECONDARY);
        float balX = (left + right) * 0.5f + p.balance * (right - left) / 200f;
        if (!p.bypass && p.balance != 0) {
            float midX = (left + right) * 0.5f;
            g.fill(Math.min(midX, balX), balY - 2f, Math.abs(balX - midX), 4f, 2f, acc);
        }
        g.fill(balX - 7f, balY - 7f, 14f, 14f, 7f, p.bypass ? TEXT_TERTIARY : TEXT_PRIMARY);
        u.hit(left - 14f, balY - 24f, right - left + 28f, 48f, "balance", "左右声道平衡");

        u.hairline(MARGIN + 16f, y + 66f, cardW - 32f);

        float cfY = y + 66f;
        u.left("交叉馈送", MARGIN + 16f, cfY + 20f, 13.0f, true, TEXT_PRIMARY, cardW * 0.55f);
        u.right(p.bypass ? "已旁路" : p.crossfeed == 0 ? "关闭" : p.crossfeed + "%",
            MARGIN + cardW - 16f, cfY + 20f, 12.0f, true, p.bypass ? TEXT_TERTIARY : acc, cardW * 0.4f);
        feedLeft = MARGIN + 16f;
        feedRight = MARGIN + cardW - 16f;
        InteractionKit.slider(u, feedLeft, feedRight, cfY + 45f, p.crossfeed / 100f, !p.bypass);
        u.hit(MARGIN, cfY + 18f, cardW, 48f, "crossfeed", "交叉馈送 0 到 100%");
        y += 144f;

        // 6. 处理与切换卡片（5 项 toggleRow + 内嵌交叉淡化）
        u.left("处理与切换", MARGIN + 6f, y + 9f, 11.8f, true, TEXT_TERTIARY, cardW - 12f);
        y += 20f;
        u.glass(MARGIN, y, cardW, 322f, CARD_R, SURFACE_CARD, 0x10131922);
        u.toggleRow(MARGIN, y, cardW, "防削波增益余量 (Headroom)", p.headroom, "audioHeadroom", true);
        u.toggleRow(MARGIN, y + 50f, cardW, "动态音量均衡", p.autoLevel, "audioLevel", true);
        u.toggleRow(MARGIN, y + 100f, cardW, "下一首预载 · 在线会用流量", p.gapless, "audioGap", true);
        u.toggleRow(MARGIN, y + 150f, cardW, "切歌淡入", p.fade, "audioFade", true);
        u.toggleRow(MARGIN, y + 200f, cardW, "黑胶唱片模式", p.vinyl, "audioVinyl", true);

        float fadeY = y + 250f;
        u.left("交叉淡化", MARGIN + 16f, fadeY + 22f, 13.5f, false, TEXT_PRIMARY, 96f);
        String fadeVal = !p.gapless ? "需开启下一首预载"
            : p.crossfade == 0 ? "关闭 · 无缝衔接" : p.crossfade + " 秒";
        u.right(fadeVal, MARGIN + cardW - 16f, fadeY + 22f, 12.0f, true,
            p.gapless ? acc : TEXT_TERTIARY, cardW - 132f);
        fadeLeft = MARGIN + 16f;
        fadeRight = MARGIN + cardW - 16f;
        InteractionKit.slider(u, fadeLeft, fadeRight, fadeY + 48f, p.crossfade / 12f, p.gapless && p.crossfade > 0);
        u.hit(MARGIN, fadeY + 24f, cardW, 48f, "crossfade", "交叉淡化 0 到 12 秒");
        y += 332f;

        u.center("注：经系统音频会话处理，未实测设备不宣称 bit-perfect",
            w * 0.5f, y + 8f, 10.6f, false, TEXT_TERTIARY, cardW);
        g.restore();
        u.upper = 0;
        u.lower = u.h;
    }

    private static void drawResponseCurve(Brush g, SoundProfile p, float left, float width, float mid, int acc) {
        int lineColor = p.bypass ? 0x558c93a3 : Spring.withAlpha(acc, 0.85f);
        int areaColor = p.bypass ? 0x00000000 : Spring.withAlpha(acc, 0.14f);
        float stepW = width / CURVE_SAMPLES;
        double minLog = Math.log(25.0);
        double spanLog = Math.log(18000.0) - minLog;
        for (int s = 0; s < CURVE_SAMPLES; s++) {
            float t = (s + 0.5f) / CURVE_SAMPLES;
            float hz = (float) Math.exp(minLog + spanLog * t);
            float db = Spring.clamp(p.response(hz), -11f, 11f);
            float cy = mid - db * EQ_STEP;
            float cx = left + s * stepW;
            if (!p.bypass && Math.abs(mid - cy) > 0.8f) {
                g.fill(cx, Math.min(mid, cy), Math.max(1f, stepW - 0.6f), Math.abs(mid - cy), 0, areaColor);
            }
            g.fill(cx, cy - 1.1f, Math.max(1.5f, stepW + 0.4f), 2.2f, 1.1f, lineColor);
        }
    }

    private static String safe(String s, String fallback) {
        return s == null || s.trim().isEmpty() ? fallback : s.trim();
    }

    void drag(SoundProfile p, String k, float x, float y) {
        if (k.equals("crossfade")) {
            p.crossfade = Overlap.seconds(Math.round(12 * (x - fadeLeft) / Math.max(1, fadeRight - fadeLeft)));
        } else if (k.equals("crossfeed")) {
            p.crossfeed = Math.round(clamp(100 * (x - feedLeft) / Math.max(1, feedRight - feedLeft), 0, 100));
            if (p.crossfeed < 4) p.crossfeed = 0;
        } else if (k.equals("balance")) {
            p.balance = Math.round(clamp((x - left) / Math.max(1, right - left) * 200 - 100, -100, 100));
            if (Math.abs(p.balance) < 5) p.balance = 0;
        } else {
            int band = Integer.parseInt(k.substring(3));
            p.gains[band] = Math.round(clamp((mid - y) / EQ_STEP, -10, 10));
            p.preset = -1;
            p.eq = true;
            p.bypass = false;
        }
    }

    static void apply(SoundProfile p, String key, int n) {
        switch (key) {
            case "preset": p.choose(n); p.bypass = false; break;
            case "peak":
                int d = n % 2 == 0 ? -1 : 1;
                if (n / 2 == 0) p.peakHz = Math.round(clamp((float) (p.peakHz * Math.pow(2, d / 3.0)), 30, 16000));
                if (n / 2 == 1) p.peakDb = (int) clamp(p.peakDb + d, -10, 10);
                if (n / 2 == 2) p.q10 = (int) clamp(p.q10 + 2 * d, 2, 60);
                p.eq = true; p.preset = -1; p.bypass = false; break;
            case "audioBypass": p.bypass = !p.bypass; break;
            case "audioHeadroom": p.headroom = !p.headroom; break;
            case "clearAutoEq": p.clearAutoEq(); break;
            case "audioReset": p.choose(0); p.peakHz = 1000; p.q10 = 10; p.balance = 0; p.crossfeed = 0; p.bypass = false; break;
            case "audioLevel": p.autoLevel = !p.autoLevel; break;
            case "audioGap": p.gapless = !p.gapless; break;
            case "audioSkip": p.skip = !p.skip; break;
            case "audioMotion": p.reduceMotion = !p.reduceMotion; break;
            case "audioVinyl": p.vinyl = !p.vinyl; break;
            case "audioFade": p.fade = !p.fade; break;
        }
    }
}
