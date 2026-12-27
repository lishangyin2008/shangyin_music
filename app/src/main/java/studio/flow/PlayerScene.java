package studio.flow;
import studio.flow.Library.Song;
import static studio.flow.Icons.*;

/** Portrait transport, cover and lyric transition share one coordinate system. */
final class PlayerScene {
    private final Studio u;
    PlayerScene(Studio studio){u=studio;}
    void full() {
        Song s = u.lib.now();
        int tone = Studio.artIndex(s);
        int color = Spring.lerpColor(Theme.BG_VOID, u.blendedSky(tone), 0.90f);
        u.g.gradient(0, 0, u.w, u.h, 0, color, Theme.BG_VOID);
        float dxGlow = (float) Math.sin(u.ambientPhase) * u.w*.125f;
        float dyGlow = (float) Math.cos(u.ambientPhase * 0.7f) * u.h*.06f;
        u.g.glow(u.w * .22f + dxGlow, u.h * .28f + dyGlow, u.w * .90f, Spring.withAlpha(u.blendedGlow(tone), 0.39f));
        u.g.glow(u.w*.88f-dxGlow,u.h*.57f-dyGlow,u.w*.74f,Spring.withAlpha(u.blendedGlow(tone),.34f));
        u.g.glow(u.w*.34f-dxGlow,u.h*.87f,u.w*.61f,Spring.withAlpha(Theme.COVER_ACCENT[(tone+3)%4],.075f));
        fullControlsOnly(s, true);
    }

    void fullControlsOnly(Song s, boolean drawCover) {
        float header = u.top + 28;
        int acc = u.accent();
        float mix = u.lyricAmount();
        float zen = u.lyricFocusAmount() * mix;
        float ctrlAlpha = Spring.clamp(1f - zen, 0f, 1f);

        float available = u.nav + 60 - u.top;
        float a = u.fullCoverSize(), x = (u.w - a) / 2, y = u.top + 72;
        u.seekStart = 30; u.seekEnd = u.w - 30;
        float gap = Math.max(0, available - a - 419);
        u.seekY = Math.min(u.nav - 124, y + a + 143 + gap * .42f);

        if (ctrlAlpha > 0.02f) {
            boolean useTopAlpha = ctrlAlpha < 0.99f;
            if (useTopAlpha) u.g.saveAlpha(0, 0, u.w, u.top + 70, ctrlAlpha);
            u.g.save(); u.g.translate(0, -12f * zen);
            float bs = u.pressFactor("back");
            u.g.save(); u.g.scale(bs, bs, 36, header); u.icon(DOWN, 36, header, 20, 2.2f, Theme.TEXT_PRIMARY); u.g.restore();
            if (zen < 0.7f) u.hit(7, header - 25, 58, 54, "back", "收起");
            u.center(u.lyricsOpen ? (u.guide ? "听音导览" : "歌词") : "正在播放", u.w / 2, header, 13.5f, true, Theme.TEXT_SECONDARY, u.w - 140);
            u.round(u.w - 39, header, 36, "quality"); u.icon(MORE, u.w - 39, header, 16, 3.6f, Theme.TEXT_PRIMARY);
            if (zen < 0.7f) u.hit(u.w - 68, header - 24, 60, 48, "quality", "音质与菜单");
            u.g.restore();
            if (useTopAlpha) u.g.restore();
        }

        if (mix > .008f) {
            if (ctrlAlpha > 0.02f) {
                float headMix = mix * ctrlAlpha;
                if (headMix < .995f) u.g.saveAlpha(0, u.top + 52, u.w, 68, headMix);
                u.g.save(); u.g.translate(0, -14f * zen);
                u.left(s.name, 90, u.top + 76, 17.5f, true, Theme.TEXT_PRIMARY, u.w - 155);
                u.left(s.artist, 90, u.top + 99, 13f, false, Theme.TEXT_SECONDARY, u.w - 155);
                u.icon(HEART, u.w - 46, u.top + 87, 21, s.liked ? 0 : 1.8f, s.liked ? Theme.CORAL : Theme.TEXT_PRIMARY);
                if (zen < 0.7f) u.hit(u.w - 73, u.top + 62, 52, 52, "like:" + u.lib.current, "喜欢");
                u.g.restore();
                if (headMix < .995f) u.g.restore();
            }
            float lyrTop = Spring.lerp(u.top + 128, u.top + 28, zen);
            float lyrH = Spring.lerp(Math.max(100, u.seekY - u.top - 182), Math.max(180, u.nav + 28 - u.top - 40), zen);
            if (mix < .995f) u.g.saveAlpha(0, lyrTop - 4, u.w, lyrH + 8, mix);
            u.stage.draw(u, 29, lyrTop, u.w - 58, lyrH, zen > 0.7f);
            if (mix < .995f) u.g.restore();
            if (zen > 0.7f) {
                u.hit(0, 0, u.w, u.h, "wakeLyrics", "显示控制");
            }
        }
        if (drawCover && ctrlAlpha > 0.02f) {
            float original = a;
            a = Spring.lerp(a, 48, mix);
            x = Spring.lerp(x, 28, mix);
            y = Spring.lerp(y, u.top + 63 - 14f * zen, mix);
            float breath = Spring.lerp(u.resolvedCoverBreath(), 1, mix);
            float cleanSlide = Math.abs(u.trackSlide) < 0.005f ? 0f : u.trackSlide;
            float slidePx = cleanSlide * u.w * 0.62f;
            float slideAlpha = Spring.clamp(1f - Math.abs(cleanSlide) * 0.78f, 0.20f, 1f) * ctrlAlpha;
            float slideScale = 1f - Math.min(0.10f, Math.abs(cleanSlide) * 0.10f);
            float acx = x + a / 2, acy = y + a / 2;
            u.g.save();
            if (slideAlpha < 0.98f) u.g.saveAlpha(0, y - 28, u.w, a + 62, slideAlpha);
            u.g.translate(slidePx, 0);
            u.g.scale(breath * slideScale, breath * slideScale, acx, acy);
            float radius = 20 - 10 * mix;
            // 柔和环境色多层弥散阴影（彻底消除纯黑硬边矩形及小封面下巴残留）
            int tone = Studio.artIndex(s);
            u.softShadow(x, y, a, a, u.sound.vinyl && mix < .995f ? Spring.lerp(a / 2, 10, mix) : radius,
                Theme.COVER_GLOW[tone], (1f - mix * 0.55f) * (0.72f + 0.28f * breath));
            if (u.sound.vinyl && mix < .995f) {
                radius = Spring.lerp(a / 2, 10, mix);
                u.g.fill(x, y, a, a, radius, 0xff121319);
                float r = a * .50f;
                for (int j = 0; j < 15; j++) {
                    float d = (j + 1) * a * .011f;
                    u.g.edge(x + d, y + d, a - 2 * d, a - 2 * d, r - d, .84f, 0x18ffffff);
                }
                float margin = .18f * a * (1 - mix);
                u.g.save(); u.g.rotate(u.spin * (1 - mix), acx, acy);
                u.g.art(s.art, x + margin, y + margin, a - margin * 2, a - margin * 2, radius - margin); u.g.restore();
                u.g.fill(acx - 6, acy - 6, 12, 12, 6, Spring.withAlpha(0xff0b0d11, 1 - mix));
            } else {
                u.g.art(s.art, x, y, a, a, radius);
            }
            u.g.edgeDiag(x + .35f, y + .35f, a - .7f, a - .7f, radius, 0.7f, 0x36ffffff, 0x0affffff);
            if (slideAlpha < 0.98f) u.g.restore();
            u.g.restore();
            if (zen < 0.7f) u.hit(x, y, a, a, "toggleLyrics", u.lyricsOpen ? "切回封面" : "显示歌词");
            a = original;
        }

        // 沉浸全屏歌词下保留极细微进度丝线，避免丢失当前播放感知
        if (zen > 0.45f) {
            float fp = Spring.clamp(u.position / (float) Math.max(1, u.length), 0, 1);
            float lineAlpha = Spring.clamp((zen - 0.45f) / 0.55f, 0f, 1f);
            float ly = u.nav + 42f;
            u.g.fill(32, ly, u.w - 64, 2f, 1f, Spring.withAlpha(0x36ffffff, lineAlpha));
            u.g.fill(32, ly, (u.w - 64) * fp, 2f, 1f, Spring.withAlpha(acc, 0.62f * lineAlpha));
        }

        if (ctrlAlpha <= 0.02f) return;

        boolean useBotAlpha = ctrlAlpha < 0.99f;
        if (useBotAlpha) u.g.saveAlpha(0, u.seekY - 140, u.w, u.h - (u.seekY - 140), ctrlAlpha);
        u.g.save(); u.g.translate(0, 16f * zen);

        y = u.seekY - 99 - gap * .14f;
        if (mix < .995f) {
            if (mix > .005f) u.g.saveAlpha(0, y - 35, u.w, 94, 1 - mix);
            float textShift = (Math.abs(u.trackSlide) < 0.005f ? 0f : u.trackSlide) * 46f;
            u.g.save(); u.g.translate(textShift, 0);
            u.left(s.name, 30, y, 24, true, Theme.TEXT_PRIMARY, u.w - 116);
            u.left(s.artist, 31, y + 30, 15.5f, false, Theme.TEXT_SECONDARY, u.w - 104);
            u.g.restore();
            u.round(u.w - 50, y + 13, 42, "like:" + u.lib.current);
            float ls = u.pressFactor("like:" + u.lib.current);
            u.g.save(); u.g.scale(ls, ls, u.w - 50, y + 13);
            u.icon(HEART, u.w - 50, y + 13, 21, s.liked ? 0 : 1.75f, s.liked ? Theme.CORAL : Theme.TEXT_PRIMARY);
            u.g.restore();
            if (zen < 0.7f) u.hit(u.w - 76, y - 15, 52, 56, "like:" + u.lib.current, "喜欢");
            if (mix > .005f) u.g.restore();
        }

        int previewMs = u.lyricsOpen ? u.stage.targetTimeMs() : -1;
        boolean hasPreview = previewMs >= 0 && u.length > 0;
        Library.FileRef f = s.fileAt(u.lib.activeFile);
        String tier = u.details.isEmpty() ? (f == null || u.sourceLabel.startsWith("正在连接") ? "" : f.tier()) : QualityPlan.NAMES[u.actualTier];
        String originTag = !u.sourceLabel.isEmpty() ? u.sourceLabel : (s.demo() ? "Shangyin 原声" : s.hasOnline() && f == null ? "在线音源" : "本地音频");
        String detail = hasPreview ? ("跳至歌词位置  ·  " + Library.clock(previewMs))
            : (tier.isEmpty() ? "" : tier + "   ·   ") + originTag + (s.files.size() > 1 ? "   ·   " + s.files.size() + " 个版本" : "");
        u.center(u.switching ? "正在切换  ·  " + QualityPlan.NAMES[u.lib.prefer] : detail, u.w / 2, u.seekY - 33, 12f, true, hasPreview ? acc : 0xc4ffffff, u.w - 44);
        if (zen < 0.7f) u.hit(u.w / 2 - 78, u.seekY - 51, 156, 32, hasPreview ? ("lyric:" + previewMs) : "quality", hasPreview ? "跳至该句歌词" : "音质与菜单");

        float p = Spring.clamp(u.position / (float) Math.max(1, u.length), 0, 1);
        float barW = u.w - 60, r = 2 + 2.4f * u.seekMix;
        if (hasPreview) {
            float tp = Spring.clamp(previewMs / (float) Math.max(1, u.length), 0, 1);
            // 淡化背景轨与当前进度，在目标歌词处绘制柔和半透明指示进度与空心预览节点
            u.g.fill(30, u.seekY - r, barW, 2 * r, r, 0x22ffffff);
            if (tp > p) {
                u.g.fill(30, u.seekY - r, p * barW, 2 * r, r, Spring.withAlpha(acc, 0.44f));
                // 虚化浅色目标预览条（指示后面的目标歌词位置）
                float segStart = 30 + p * barW, segEnd = 30 + tp * barW;
                for (float dx = segStart; dx < segEnd; dx += 8f) {
                    u.g.fill(dx, u.seekY - r, Math.min(5f, segEnd - dx), 2 * r, r, Spring.withAlpha(acc, 0.34f));
                }
            } else {
                u.g.fill(30, u.seekY - r, tp * barW, 2 * r, r, Spring.withAlpha(acc, 0.40f));
                float segStart = 30 + tp * barW, segEnd = 30 + p * barW;
                for (float dx = segStart; dx < segEnd; dx += 8f) {
                    u.g.fill(dx, u.seekY - r, Math.min(5f, segEnd - dx), 2 * r, r, 0x28ffffff);
                }
            }
            float curKnob = 4.2f;
            u.g.fill(30 - curKnob + p * barW, u.seekY - curKnob, 2 * curKnob, 2 * curKnob, curKnob, 0x80ffffff);
            float pvKnob = 6.2f;
            u.g.fill(30 - pvKnob + tp * barW, u.seekY - pvKnob, 2 * pvKnob, 2 * pvKnob, pvKnob, Spring.withAlpha(acc, 0.25f));
            u.g.edge(30 - pvKnob + tp * barW, u.seekY - pvKnob, 2 * pvKnob, 2 * pvKnob, pvKnob, 1.5f, Spring.withAlpha(acc, 0.90f));
        } else {
            u.g.fill(30, u.seekY - r, barW, 2 * r, r, 0x38ffffff);
            u.g.fill(30, u.seekY - r, p * barW, 2 * r, r, acc);
            float knob = 5 + 4 * u.seekMix;
            u.g.fill(30 - knob + p * barW, u.seekY - knob, 2 * knob, 2 * knob, knob, 0xffffffff);
        }
        u.left(Library.clock(u.position), 30, u.seekY + 20, 11.5f, false, hasPreview ? 0x66ffffff : Theme.TEXT_TERTIARY, 70);
        u.right(hasPreview ? Library.clock(previewMs) : Library.clock(u.length), u.w - 30, u.seekY + 20, 11.5f, hasPreview, hasPreview ? acc : Theme.TEXT_TERTIARY, 70);
        if (zen < 0.7f) u.hit(16, u.seekY - 18, u.w - 32, 38, "seek", "播放进度");

        y = Spring.lerp(u.seekY, u.nav + 6, .56f);
        float dx = (u.w - 64) * .31f;
        float tScale = u.pressFactor("toggle");
        u.g.save(); u.g.scale(tScale, tScale, u.w / 2, y);
        u.g.fill(u.w / 2 - 34, y - 34, 68, 68, 34, Theme.TEXT_PRIMARY);
        u.icon(u.playing ? PAUSE : PLAY, u.w / 2 + (u.playing ? 0 : 2), y, 32, 0, Theme.BG_VOID);
        u.g.restore();
        float pvs = u.pressFactor("prev"), nxs = u.pressFactor("next");
        u.g.save(); u.g.scale(pvs, pvs, u.w / 2 - dx, y); u.icon(PREV, u.w / 2 - dx, y, 30, 0, Theme.TEXT_PRIMARY); u.g.restore();
        u.g.save(); u.g.scale(nxs, nxs, u.w / 2 + dx, y); u.icon(NEXT, u.w / 2 + dx, y, 30, 0, Theme.TEXT_PRIMARY); u.g.restore();
        if (zen < 0.7f) {
            for (int i = -1; i <= 1; i++) {
                u.hit(u.w / 2 + dx * i - 34, y - 36, 68, 72,
                    i == 0 ? "toggle" : i == 1 ? "next" : "prev",
                    i == 0 ? "播放或暂停" : i == 1 ? "下一首" : "上一首");
            }
        }

        // 底部更通透液态玻璃工具栏（模式 | 歌词 | 听感 | 队列）
        y = u.nav + 30;
        u.glass(30, y - 24, u.w - 60, 48, 24, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);
        float seg = (u.w - 60) / 4f;
        u.icon(u.lib.mode == 2 ? SHUFFLE : REPEAT, 30 + seg * 0.5f, y, 19, 1.85f, u.lib.mode == 0 ? Theme.TEXT_SECONDARY : acc);
        if (u.lib.mode == 1) u.center("1", 30 + seg * 0.5f, y, 8.5f, true, acc, 10);
        u.center("词", 30 + seg * 1.5f, y, 14, true, u.lyricsOpen ? acc : Theme.TEXT_SECONDARY, seg);
        for (int j = -2; j <= 2; j++) {
            float hh = (j == 0 ? 22 : Math.abs(j) == 1 ? 13 : 7);
            u.g.fill(30 + seg * 2.5f + j * 4 - 1, y - hh / 2, 2, hh, 1, u.sound.eq ? acc : Theme.TEXT_SECONDARY);
        }
        if (u.lyricsOpen) u.g.fill(30 + seg * 1.5f - 2, y + 15, 4, 4, 2, acc);
        u.icon(LIST, 30 + seg * 3.5f, y, 18, 1.85f, Theme.TEXT_SECONDARY);
        if (zen < 0.7f) {
            u.hit(30, y - 24, seg, 48, "mode", "播放模式");
            u.hit(30 + seg, y - 24, seg, 48, "toggleLyrics", "歌词");
            u.hit(30 + seg * 2, y - 24, seg, 48, "sound", "听感与输出");
            u.hit(30 + seg * 3, y - 24, seg, 48, "queue", "播放队列");
        }
        u.g.restore();
        if (useBotAlpha) u.g.restore();
    }

}
