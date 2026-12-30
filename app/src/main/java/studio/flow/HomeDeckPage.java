package studio.flow;

import java.util.Locale;
import studio.flow.Library.Song;
import static studio.flow.Icons.PAUSE;
import static studio.flow.Icons.PLAY;

/** Home only. Studio retains the layout and gesture state consumed by FlowView. */
final class HomeDeckPage {
    private HomeDeckPage() {}

    static void draw(Studio ui) {
        ui.header("", true);
        ui.deckY = ui.top + 76;
        ui.coverW = ui.w - 76;
        ui.coverH = Math.min(ui.coverW * 1.03f, Math.max(246, (ui.mini - ui.deckY) * .548f));
        float t = ui.deckY - ui.scroll + ui.overscrollY;
        ui.g.save();
        ui.upper = ui.top + 60;
        ui.g.clip(0, ui.upper, ui.w, ui.paintEnd() - ui.upper, 0);
        int n = ui.lib.deck.size();
        float pos = ui.resolvedDeckPos(n);
        int base = (int) Math.floor(pos);
        float frac = pos - base;
        int shownIdx = Studio.wrapIndex(Math.round(pos), n);

        for (int layer = Math.min(n - 1, 3); layer >= 0; layer--) {
            int deckIdx = Studio.wrapIndex(base + layer, n);
            int id = ui.lib.deck.get(deckIdx);
            float effLevel = layer - frac;
            if (effLevel > 2.99f) continue;
            float detailAlpha = effLevel <= 0f ? 1f : Spring.clamp(1f - effLevel * 1.24f, 0f, 1f);
            boolean isPrimary = layer == 0;
            boolean applyPress = (effLevel <= 0.02f && effLevel > -0.98f && isPrimary) || (layer == 1 && frac > 0.55f);
            drawCard(ui, id, t, effLevel, detailAlpha, applyPress);
        }
        ui.hit(20, t, ui.w - 34, ui.coverH, "deck", "打开推荐卡片");
        ui.hit(ui.coverW - 56, t + ui.coverH - 76, 66, 66, "deckPlay", "播放或暂停推荐曲目");
        if (n > 1) ui.hit(26 + ui.coverW, t + 14, ui.w - ui.coverW - 28, ui.coverH - 28, "nextCard", "下一张卡片");

        float dotsY = t + ui.coverH + 20;
        drawIndicator(ui, dotsY, n, shownIdx, base, frac);

        float y = ui.collection.homeShelf(ui, dotsY + 38, shownIdx) + 16;
        if (!ui.feed.isEmpty()) y = ui.collection.recommend(ui, y);
        ui.collection.banner(ui, y);
        y += 90;
        if (ui.lib.history.size() > 3) {
            ui.left("更早播放", 22, y, 20, true, Theme.TEXT_PRIMARY, ui.w - 40);
            y += 20;
            int end = Math.min(9, ui.lib.history.size());
            for (int i = 3; i < end; i++) {
                ui.row(ui.lib.history.get(i), y, "history", false, i + 1 < end);
                y += 66;
            }
        }
        ui.maxScroll = Math.max(0, y + (ui.scroll - ui.overscrollY) - ui.mini + 12);
        ui.g.restore();
        ui.upper = 0;
    }

    private static void drawIndicator(Studio ui, float dotsY, int n, int shownIdx, int base, float frac) {
        int count = Math.min(n, 8), start = Math.max(0, shownIdx - count + 1);
        float totalDotsW = (count - 1) * 11f + 18f;
        float cX = (ui.w - totalDotsW) / 2f;
        int acc = ui.accent();
        for (int i = 0; i < count; i++) {
            int targetCard = (start + i) % n;
            float dist = (n > 1 && targetCard == Studio.wrapIndex(base, n)) ? frac
                : (n > 1 && targetCard == Studio.wrapIndex(base + 1, n)) ? 1f - frac
                : (n == 1 ? 0f : 1f);
            float active = Spring.clamp(1f - dist, 0f, 1f);
            float size = Spring.lerp(4.5f, 18f, active);
            ui.g.fill(cX, dotsY - 2.25f, size, 4.5f, 2.25f, Spring.lerpColor(0x40ffffff, acc, active));
            ui.hit(cX - 3, dotsY - 14, size + 6, 28, "card:" + targetCard, "查看第 " + (targetCard + 1) + " 张卡片");
            cX += size + 6.5f;
        }
    }

    /** 连续几何叠卡绘制：纯净大图、克制暗角文字、无限齿轮咬合无左缘残留。 */
    private static void drawCard(Studio ui, int id, float y, float effLevel,
                                 float detailAlpha, boolean applyPress) {
        float out = effLevel < 0f ? -effLevel : 0f;
        if (out >= 0.96f) return;
        Song s = ui.lib.songs.get(id);
        float backLevel = Math.max(0f, effLevel);
        float outEase = out * out * (3f - 2f * out);

        float a = ui.coverW - backLevel * 11f;
        float b = ui.coverH - backLevel * 28f;
        float x = 22f + backLevel * 30f - outEase * (ui.w + 96f);
        float v = y + backLevel * 14f - out * 12f;
        float cx = x + a / 2f, cy = v + b / 2f;

        float sc = 1f - out * 0.06f;
        float rot = backLevel * 2.2f - out * 12f;
        float influence = Spring.clamp(1f - Math.abs(effLevel), 0, 1);
        if (influence > 0) {
            sc *= Spring.lerp(1f, ui.cardScale, influence);
            rot += ui.cardTilt * influence;
        }

        ui.g.save();
        if (Math.abs(sc - 1f) > 0.001f) ui.g.scale(sc, sc, cx, cy);
        if (Math.abs(rot) > 0.02f) ui.g.rotate(rot, cx, cy);

        float shadowLift = .95f - .4f * influence * Spring.clamp((1 - ui.cardScale) * 32, 0, 1);
        ui.softShadow(x, v, a, b, 22, Theme.COVER_GLOW[Studio.artIndex(s)], shadowLift);
        ui.g.art(s.art, x, v, a, b, 22);
        if (backLevel > 0.01f) {
            ui.g.fill(x, v, a, b, 22, Spring.withAlpha(0xff000000, Math.min(0.32f, backLevel * 0.16f)));
        }

        if (detailAlpha > 0.02f) {
            // 底部克制暗角渐变，直接承载干净排印，去掉塑料角标
            ui.g.gradient(x, v + b * .44f, a, b * .56f, 22, 0x00000000, Spring.withAlpha(0xe609090c, detailAlpha));
            boolean useAlpha = detailAlpha < 0.97f;
            if (useAlpha) ui.g.saveAlpha(x, v, a, b, detailAlpha);
            String label = s.demo() ? (id == 0 ? "随心听" : Library.LABELS[id]) : "我的卡片";
            String eyebrow = label + "  ·  长按更换";
            ui.left(eyebrow.toUpperCase(Locale.ROOT), x + 22, v + b - 84, 10.5f, true, 0xc0ffffff, a - 96);
            ui.left(s.name, x + 22, v + b - 56, 26, true, Theme.TEXT_PRIMARY, a - 102);
            ui.left(s.artist + (s.demo() ? "  ·  " + Library.MOODS[id] : ""), x + 22, v + b - 27, 13f, false, 0xc8ffffff, a - 98);

            float px = x + a - 44, py = v + b - 44;
            float pScale = applyPress ? ui.pressFactor("deckPlay") : 1f;
            if (Math.abs(pScale - 1f) > 0.002f) { ui.g.save(); ui.g.scale(pScale, pScale, px, py); }
            ui.g.fill(px - 23, py - 21, 46, 46, 23, 0x36000000);
            ui.g.fill(px - 23, py - 23, 46, 46, 23, 0xf2f5f5f7);
            ui.icon(id == ui.lib.current && ui.playing ? PAUSE : PLAY, px + .5f, py, 20, 0, 0xff0d0d11);
            if (Math.abs(pScale - 1f) > 0.002f) ui.g.restore();
            if (useAlpha) ui.g.restore();
        }
        ui.g.edgeDiag(x + .35f, v + .35f, a - .7f, b - .7f, 22, 0.7f, 0x2effffff, 0x0affffff);
        ui.g.restore();
    }
}
