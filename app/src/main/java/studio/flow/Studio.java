package studio.flow;

import static studio.flow.Icons.*;
import java.util.*;
import studio.flow.Library.Song;
import studio.flow.Library.Playlist;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/**
 * ShangyinMusic 0.5 统一场景图（Android Canvas + 桌面预览共用）。
 * 克制烟熏液态玻璃 + 封面自适应强调色 + Bento 网格操作面板 + Apple Inset Grouped 设置中心 + 同步歌词视图。
 */
final class Studio {
    final Library lib;
    static final int WHITE = Theme.TEXT_PRIMARY, SECOND = Theme.TEXT_SECONDARY,
        BLUE = 0xffe4e9f2, ROSE = Theme.DANGER, GREEN = Theme.SUCCESS;
    static final String BRAND = "ShangyinMusic";
    static final String[] TABS = {"首页", "搜索", "资料库", "设备"};
    static final int[] SKY = Theme.AMBIENT;
    static final int[] GLOW = Theme.COVER_GLOW;
    static int artIndex(Song s) { return s.art < 0 ? Math.abs(s.name.hashCode() % 4) : s.art; }

    static class Hit {
        final float x, y, w, h;
        final String key, label;
        Hit(float X, float Y, float W, float H, String k, String l) {
            x = X; y = Y; w = W; h = H; key = k; label = l;
        }
        boolean has(float a, float b) { return a >= x && a < x + w && b >= y && b < y + h; }
    }

    final ArrayList<Hit> hits = new ArrayList<>();
    int tab, index, filter, position, length, source;
    boolean playing, player, editing, accountActive;
    boolean neteaseBound, qqBound, extLoading, extTracksLoading;
    boolean lyricsOpen, hapticsEnabled = true, autoSyncPlaylists = true, weakNetCacheFallback = true, defaultAutoNcm = true;
    boolean downloadRunning, downloadPaused;
    int accentMode = Theme.ACCENT_COVER;
    int globalSourceOrder;
    String query = "", sheet = "", status = "", onlineStatus = "", sourceLabel = "", activePlaylistId = "", extPlaylistStatus = "";
    String defaultQualityLabel = "极高 320k", defaultFormatLabel = "原始格式", cacheSizeText = "0.0 MB";
    String neteaseBadge = "未绑定", qqBadge = "未绑定", backupStatusText = "自动快照保护已开启";
    final Set<Integer> selected = new LinkedHashSet<>();
    final ArrayList<OnlineTrack> onlineResults = new ArrayList<>();
    final ArrayList<RemotePlaylist> neteaseCreated = new ArrayList<>();
    final ArrayList<RemotePlaylist> neteaseSubscribed = new ArrayList<>();
    final ArrayList<RemotePlaylist> qqPlaylists = new ArrayList<>();
    Lyrics.Sheet lyricsSheet = Lyrics.EMPTY;
    DownloadQueue downloadQueue = new DownloadQueue();
    RemotePlaylist activeExtPlaylist;
    OnlineTrack pendingOnlineTrack;
    int pendingPickSongIdx = -1;
    float w, h, scroll, maxScroll, top, nav, mini, coverH, coverW, deckY, drag, seekY, sheetY, sheetScroll, sheetMax, lower, upper;

    // 物理动画状态（默认静止终态）
    float deckPos = Float.NaN;
    float cardScale = 1f, cardTilt = 0f, shimmerX = 0.35f;
    float tabPill = -1f, tabStretch = 0f;
    float filterPill = -1f;
    float playerOpen = -1f;
    float sheetOpen = -1f;
    String renderSheet = "";
    float coverBreath = -1f;
    float trackSlide = 0f;
    int bgFrom = SKY[0], bgTo = SKY[0], glowFrom = GLOW[0], glowTo = GLOW[0];
    float bgMix = 1f, ambientPhase = 0f;
    float toastAlpha = -1f;
    String pressedKey = "";
    float pressScale = 1f;
    float overscrollY = 0f;

    Brush g;
    Studio(Library l) { lib = l; }

    int accent() {
        int tone = player ? artIndex(lib.now()) : (lib.deck.isEmpty() ? 0 : artIndex(lib.songs.get(lib.deck.get(wrapIndex(Math.round(resolvedDeckPos(lib.deck.size())), lib.deck.size())))));
        return Theme.accentFor(accentMode, tone);
    }

    float resolvedPlayer() { return playerOpen < 0f ? (player ? 1f : 0f) : Spring.clamp(playerOpen, 0f, 1.06f); }
    float resolvedSheet() { return sheetOpen < 0f ? (sheet.isEmpty() ? 0f : 1f) : Spring.clamp(sheetOpen, 0f, 1.06f); }
    String activeSheet() { return !sheet.isEmpty() ? sheet : renderSheet; }
    float resolvedTabPill() { return tabPill < 0f ? tab : Spring.clamp(tabPill, -0.2f, 3.2f); }
    float resolvedFilterPill() { return filterPill < 0f ? filter : Spring.clamp(filterPill, -0.2f, 3.2f); }
    float resolvedCoverBreath() { return coverBreath < 0f ? (playing ? 1f : 0.94f) : Spring.clamp(coverBreath, 0.84f, 1.06f); }
    float resolvedToastAlpha() { return toastAlpha < 0f ? (status.isEmpty() ? 0f : 1f) : Spring.clamp(toastAlpha, 0f, 1f); }
    float pressFactor(String key) { return !pressedKey.isEmpty() && pressedKey.equals(key) ? pressScale : 1f; }

    private int wrapIndex(int i, int n) { return n <= 0 ? 0 : ((i % n) + n) % n; }
    float resolvedDeckPos(int n) {
        if (n <= 0) return 0f;
        if (!Float.isNaN(deckPos)) return deckPos;
        return index + Math.max(-1.05f, Math.min(1.05f, drag));
    }

    void hit(float x, float y, float width, float height, String key, String label) {
        float yy = Math.max(y, upper), hh = Math.min(y + height, lower) - yy;
        if (hh > 0 && width > 0) hits.add(new Hit(x, yy, width, hh, key, label));
    }
    String at(float x, float y) {
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).has(x, y)) return hits.get(i).key;
        return "";
    }
    void left(String t, float x, float mid, float size, boolean bold, int c, float width) { g.text(t, x, mid, size, bold, c, 0, width); }
    void center(String t, float x, float mid, float size, boolean bold, int c, float width) { g.text(t, x, mid, size, bold, c, 1, width); }
    void right(String t, float x, float mid, float size, boolean bold, int c, float width) { g.text(t, x, mid, size, bold, c, 2, width); }
    void icon(String s, float cx, float cy, float sz, float line, int color) { g.path(s, cx - sz / 2, cy - sz / 2, sz, line, color); }

    /** 克制烟熏液态玻璃：极薄 0.65dp 细棱边，零浮夸塑料白光带。 */
    void glass(float x, float y, float a, float b, float r, int light, int dark) {
        glass(x, y, a, b, r, light, dark, false);
    }
    void glass(float x, float y, float a, float b, float r, int light, int dark, boolean elevated) {
        if (a <= 0 || b <= 0) return;
        if (elevated) g.fill(x, y + 6f, a, b, r, 0x48000000);
        g.gradient(x, y, a, b, r, light, dark);
        g.edgeDiag(x + 0.35f, y + 0.35f, a - 0.7f, b - 0.7f, Math.max(0f, r - 0.35f),
            0.72f, elevated ? Theme.HAIRLINE_TOP : 0x24ffffff, Theme.HAIRLINE_BOT);
    }

    /** 安静中性磨砂选中胶囊（替代浮夸浅蓝玻璃块）。 */
    void liquidCapsule(float x, float y, float a, float b, float r) {
        g.gradient(x, y, a, b, r, 0x26ffffff, 0x14ffffff);
        g.edgeDiag(x + 0.35f, y + 0.35f, a - 0.7f, b - 0.7f, Math.max(0f, r - 0.35f),
            0.65f, 0x38ffffff, 0x10ffffff);
    }

    void hairline(float x, float y, float width) {
        if (width > 0) g.fill(x, y, width, 0.6f, 0, Theme.HAIRLINE);
    }

    void round(float cx, float cy, float d) { glass(cx - d / 2, cy - d / 2, d, d, d / 2, 0x22ffffff, 0x12ffffff, false); }
    void round(float cx, float cy, float d, String key) {
        float sc = pressFactor(key);
        if (Math.abs(sc - 1f) > 0.002f) { g.save(); g.scale(sc, sc, cx, cy); round(cx, cy, d); g.restore(); }
        else round(cx, cy, d);
    }
    void wave(float x, float y, int col) {
        int[] lengths = {7, 15, 21, 12, 7};
        for (int i = 0; i < 5; i++) g.fill(x + i * 4.6f, y - lengths[i] * .5f, 2.6f, lengths[i], 1.3f, col);
    }

    int blendedSky(int fallbackTone) {
        int n = lib.deck.size();
        if (!player && n > 1 && !Float.isNaN(deckPos)) {
            int base = (int) Math.floor(deckPos);
            float frac = deckPos - base;
            int a = artIndex(lib.songs.get(lib.deck.get(wrapIndex(base, n))));
            int b = artIndex(lib.songs.get(lib.deck.get(wrapIndex(base + 1, n))));
            return Spring.lerpColor(SKY[a], SKY[b], Spring.clamp(frac, 0f, 1f));
        }
        return bgMix >= 0.995f ? SKY[fallbackTone] : Spring.lerpColor(bgFrom, bgTo, bgMix);
    }

    int blendedGlow(int fallbackTone) {
        int n = lib.deck.size();
        if (!player && n > 1 && !Float.isNaN(deckPos)) {
            int base = (int) Math.floor(deckPos);
            float frac = deckPos - base;
            int a = artIndex(lib.songs.get(lib.deck.get(wrapIndex(base, n))));
            int b = artIndex(lib.songs.get(lib.deck.get(wrapIndex(base + 1, n))));
            return Spring.lerpColor(GLOW[a], GLOW[b], Spring.clamp(frac, 0f, 1f));
        }
        return bgMix >= 0.995f ? GLOW[fallbackTone] : Spring.lerpColor(glowFrom, glowTo, bgMix);
    }

    private float fullCoverSize() {
        float available = nav + 60 - top;
        return Math.max(204, Math.min(w - 52, available - 386));
    }

    void draw(Brush brush, float width, float height, float head, float foot) {
        g = brush; w = width; h = height; top = head; upper = 0; lower = h; hits.clear();
        nav = h - foot - 70; mini = nav - 71;
        int n = lib.deck.size();
        int tone = player ? artIndex(lib.now()) : artIndex(lib.songs.get(lib.deck.get(wrapIndex(index, n))));
        int bgTop = tab == 0 ? blendedSky(tone) : Theme.BG_VOID;
        int bgGlow = blendedGlow(tone);

        g.gradient(0, 0, w, h, 0, Spring.lerpColor(Theme.BG_VOID, bgTop, 0.72f), Theme.BG_VOID);
        if (tab == 0) {
            g.glow(w * .24f, top + 120, w * .92f, Spring.withAlpha(bgGlow, 0.20f));
        }

        float pOpen = resolvedPlayer();
        float sOpen = resolvedSheet();
        String sName = activeSheet();

        if (pOpen < 0.995f) {
            float bgScale = 1f - Math.min(0.03f, pOpen * 0.03f);
            g.save();
            if (pOpen > 0.005f) g.scale(bgScale, bgScale, w / 2, h / 2);
            if (tab == 0) home();
            else if (tab == 3) devices();
            else browse();
            dock(foot, 1f - Spring.clamp(pOpen * 2.2f, 0f, 1f));
            g.restore();
        }
        if (pOpen > 0.005f) {
            if (pOpen >= 0.995f) {
                hits.clear();
                full();
            } else {
                drawMorphPlayer(pOpen);
            }
        }
        if (sOpen > 0.005f && !sName.isEmpty()) panel(sName, sOpen);

        float tAlpha = resolvedToastAlpha();
        if (!status.isEmpty() && tAlpha > 0.02f) {
            float ty = top + 72 - (1f - tAlpha) * 14f;
            g.saveAlpha(20, ty - 26, w - 40, 52, tAlpha);
            boolean cancelable = downloadRunningHint();
            glass(24, ty - 21, w - 48, 42, 21, 0xee1e1e24, 0xf2121216, true);
            if (cancelable) {
                left(status, 40, ty, 12.5f, true, Theme.TEXT_PRIMARY, w - 166);
                center(downloadPaused ? "继续" : "暂停", w - 98, ty, 12.5f, true, accent(), 44);
                hit(w - 122, ty - 21, 46, 42, "pauseDownload", "暂停或继续下载");
                center("取消", w - 52, ty, 12.5f, true, Theme.DANGER, 44);
                hit(w - 74, ty - 21, 48, 42, "cancelDownload", "取消下载");
            } else {
                center(status, w / 2, ty, 12.5f, true, Theme.TEXT_PRIMARY, w - 76);
            }
            g.restore();
        }
    }

    private void drawMorphPlayer(float pOpen) {
        hits.clear();
        Song s = lib.now();
        int tone = artIndex(s);
        float cl = Spring.clamp(pOpen, 0f, 1f);

        float cx = Spring.lerp(14f, 0f, pOpen);
        float cy = Spring.lerp(mini, 0f, pOpen);
        float cw = Spring.lerp(w - 28f, w, pOpen);
        float ch = Spring.lerp(60f, h, pOpen);
        float cr = Spring.lerp(30f, 0f, cl);

        g.save();
        g.fill(cx, cy + 8f, cw, ch, cr, Spring.withAlpha(0xff000000, 0.50f * cl));
        g.clip(cx, cy, cw, ch, cr);
        int topCol = Spring.lerpColor(0xff1b1b20, Spring.lerpColor(Theme.BG_VOID, blendedSky(tone), 0.85f), cl);
        int botCol = Spring.lerpColor(0xff0f0f13, Theme.BG_VOID, cl);
        g.gradient(cx, cy, cw, ch, cr, topCol, botCol);
        g.glow(cx + cw * 0.25f, cy + ch * 0.26f, cw * 0.85f, Spring.withAlpha(Theme.COVER_GLOW[tone], 0.24f * cl));

        float ctrlAlpha = Spring.clamp((cl - 0.30f) / 0.70f, 0f, 1f);
        if (ctrlAlpha > 0.02f) {
            g.saveAlpha(cx, cy, cw, ch, ctrlAlpha);
            g.translate(0, (1f - ctrlAlpha) * 20f);
            fullControlsOnly(s, false);
            g.restore();
        }
        g.restore();

        float fullSize = fullCoverSize();
        float fx = (w - fullSize) / 2f, fy = top + 72f;
        float breath = resolvedCoverBreath();
        float endSize = fullSize * breath;
        float endX = fx + (fullSize - endSize) / 2f;
        float endY = fy + (fullSize - endSize) / 2f;

        float ax = Spring.lerp(23f, endX, pOpen);
        float ay = Spring.lerp(mini + 9f, endY, pOpen);
        float as = Spring.lerp(42f, endSize, pOpen);
        float ar = Spring.lerp(12f, 20f, cl);

        g.fill(ax + 6f * cl, ay + 12f * cl, as - 12f * cl, as - 2f * cl, ar + 2f, Spring.withAlpha(0xff000000, 0.38f * cl));
        g.art(s.art, ax, ay, as, as, ar);
        g.edgeDiag(ax + 0.35f, ay + 0.35f, as - 0.7f, as - 0.7f, ar, 0.7f, 0x36ffffff, 0x0affffff);
    }

    private boolean downloadRunningHint() {
        return downloadRunning || status.startsWith("下载中") || status.startsWith("已暂停")
            || status.startsWith("解密中") || status.startsWith("解密 NCM")
            || status.startsWith("转码") || status.startsWith("正在读取歌单");
    }

    /** 极简克制顶栏：首页无多余加号，仅资料库保留唯一统一添加入口，全站右上角直达设置中心。 */
    void header(String name, boolean main) {
        float y = top + 30;
        int acc = accent();
        if (main) {
            wave(20, y, acc);
            left(BRAND, 48, y, 20.5f, true, Theme.TEXT_PRIMARY, w - 160);
        } else {
            left(name, 22, y, 28, true, Theme.TEXT_PRIMARY, w - 140);
        }

        // 右侧最边：统一的账号 / 设置中心入口（全部 4 页一致）
        float sx = w - 38;
        float ss = pressFactor("settings");
        g.save(); g.scale(ss, ss, sx, y);
        round(sx, y, 36);
        icon(USER, sx, y, 17, 1.75f, accountActive ? acc : Theme.TEXT_PRIMARY);
        if (accountActive) g.fill(sx + 10, y - 12, 6.5f, 6.5f, 3.25f, Theme.SUCCESS);
        g.restore();
        hit(sx - 22, y - 24, 44, 48, "settings", "设置与账号");

        // 首页：队列按钮（去掉冗余 ＋ 号，改为长按主卡管理首页卡片）
        if (main) {
            float qx = w - 82;
            float qs = pressFactor("queue");
            g.save(); g.scale(qs, qs, qx, y);
            round(qx, y, 36);
            icon(LIST, qx, y, 17, 1.8f, Theme.TEXT_PRIMARY);
            g.restore();
            hit(qx - 22, y - 24, 44, 48, "queue", "播放队列");
        } else if (tab == 2) {
            // 资料库：全站唯一统一添加中心入口（弹出 2×2 Bento 网格）
            float px = w - 82;
            float ps = pressFactor("import");
            g.save(); g.scale(ps, ps, px, y);
            round(px, y, 36);
            icon(PLUS, px, y, 18, 2.0f, Theme.TEXT_PRIMARY);
            g.restore();
            hit(px - 22, y - 24, 44, 48, "import", "添加与导入");
        }
    }

    void home() {
        header("", true);
        deckY = top + 76;
        coverW = w - 76;
        coverH = Math.min(coverW * 1.03f, Math.max(246, (mini - deckY) * .548f));
        float t = deckY - scroll + overscrollY;
        g.save(); upper = top + 60; g.clip(0, upper, w, mini - upper, 0);
        int n = lib.deck.size();
        float pos = resolvedDeckPos(n);
        int base = (int) Math.floor(pos);
        float frac = pos - (float) Math.floor(pos);
        int shownIdx = wrapIndex(Math.round(pos), n);

        for (int layer = Math.min(n - 1, 3); layer >= 0; layer--) {
            int deckIdx = wrapIndex(base + layer, n);
            int id = lib.deck.get(deckIdx);
            float effLevel = layer - frac;
            if (effLevel > 2.99f) continue;
            float detailAlpha = effLevel <= 0f ? 1f : Spring.clamp(1f - effLevel * 1.24f, 0f, 1f);
            boolean isPrimary = layer == 0;
            boolean applyPress = (effLevel <= 0.02f && effLevel > -0.98f && isPrimary) || (layer == 1 && frac > 0.55f);
            drawCard(id, t, effLevel, detailAlpha, applyPress, Math.abs(frac));
        }
        hit(20, t, w - 34, coverH, "deck", "打开推荐卡片");
        hit(coverW - 56, t + coverH - 76, 66, 66, "deckPlay", "播放或暂停推荐曲目");
        if (n > 1) hit(26 + coverW, t + 14, w - coverW - 28, coverH - 28, "nextCard", "下一张卡片");

        float dotsY = t + coverH + 20;
        int count = Math.min(n, 8), start = Math.max(0, shownIdx - count + 1);
        float totalDotsW = (count - 1) * 11f + 18f;
        float cX = (w - totalDotsW) / 2f;
        int acc = accent();
        for (int i = 0; i < count; i++) {
            int targetCard = (start + i) % n;
            float dist = (n > 1 && targetCard == wrapIndex(base, n)) ? frac
                : (n > 1 && targetCard == wrapIndex(base + 1, n)) ? 1f - frac
                : (n == 1 ? 0f : 1f);
            float active = Spring.clamp(1f - dist, 0f, 1f);
            float size = Spring.lerp(4.5f, 18f, active);
            g.fill(cX, dotsY - 2.25f, size, 4.5f, 2.25f, Spring.lerpColor(0x40ffffff, acc, active));
            hit(cX - 3, dotsY - 14, size + 6, 28, "card:" + targetCard, "查看第 " + (targetCard + 1) + " 张卡片");
            cX += size + 6.5f;
        }

        float y = dotsY + 38;
        left("换个心情", 22, y, 21, true, Theme.TEXT_PRIMARY, w - 110);
        icon(RIGHT, 114, y + 1, 13, 2.1f, Theme.TEXT_TERTIARY);
        hit(12, y - 20, 128, 40, "all", "所有音乐");
        float ms = pressFactor("mix");
        g.save(); g.scale(ms, ms, w - 34, y);
        icon(SHUFFLE, w - 34, y, 19, 1.9f, Theme.TEXT_SECONDARY);
        g.restore();
        hit(w - 57, y - 20, 45, 41, "mix", "随机播放");

        float unit = Math.min((w - 52) * .55f, Math.max(158, mini - 30 - (y + 26 + scroll - overscrollY)));
        float wide = (w - 52) * .535f;
        y += 26;
        int featured = lib.deck.get(shownIdx);
        int first = featured < 4 ? (featured + 1) % 4 : 1;
        tile(22, y, wide, unit, first, true);
        tile(32 + wide, y, w - 54 - wide, (unit - 10) / 2, (first + 1) % 4, false);
        tile(32 + wide, y + (unit + 10) / 2, w - 54 - wide, (unit - 10) / 2, (first + 2) % 4, false);
        y += unit + 38;
        if (lib.history.size() > 0) {
            left("最近播放", 22, y, 21, true, Theme.TEXT_PRIMARY, w - 40);
            y += 20;
            for (int i = 0; i < Math.min(5, lib.history.size()); i++) {
                row(lib.history.get(i), y, "history", false, i < Math.min(5, lib.history.size()) - 1);
                y += 66;
            }
        }
        maxScroll = Math.max(0, y + (scroll - overscrollY) - mini + 12);
        g.restore(); upper = 0;
    }

    /** 连续几何叠卡绘制：纯净大图、克制暗角文字、无限齿轮咬合无左缘残留。 */
    void drawCard(int id, float y, float effLevel, float detailAlpha, boolean applyPress, float dragAmt) {
        float out = effLevel < 0f ? -effLevel : 0f;
        if (out >= 0.96f) return;
        Song s = lib.songs.get(id);
        float backLevel = Math.max(0f, effLevel);
        float outEase = 1f - (float) Math.pow(1f - out, 1.55);

        float a = coverW - backLevel * 11f;
        float b = coverH - backLevel * 28f;
        float x = 22f + backLevel * 30f - outEase * (w + 96f);
        float v = y + backLevel * 14f - out * 12f;
        float cx = x + a / 2f, cy = v + b / 2f;

        float sc = 1f - out * 0.06f;
        float rot = backLevel * 2.2f - out * 12f;
        if (applyPress && effLevel <= 0.02f) {
            sc *= cardScale;
            rot += cardTilt * (1f - out * 0.4f);
        }

        g.save();
        if (Math.abs(sc - 1f) > 0.001f) g.scale(sc, sc, cx, cy);
        if (Math.abs(rot) > 0.02f) g.rotate(rot, cx, cy);

        float shadowDrop = (applyPress && cardScale < 0.99f) ? 3f : 8f;
        g.fill(x + 4, v + shadowDrop, a - 4, b, 24, 0x36000000);
        g.art(s.art, x, v, a, b, 22);
        if (backLevel > 0.01f) {
            g.fill(x, v, a, b, 22, Spring.withAlpha(0xff000000, Math.min(0.32f, backLevel * 0.16f)));
        }

        if (detailAlpha > 0.02f) {
            // 底部克制暗角渐变，直接承载干净排印，去掉塑料角标
            g.gradient(x, v + b * .44f, a, b * .56f, 22, 0x00000000, Spring.withAlpha(0xe609090c, detailAlpha));
            boolean useAlpha = detailAlpha < 0.97f;
            if (useAlpha) g.saveAlpha(x, v, a, b, detailAlpha);
            String eyebrow = (s.demo() ? Library.LABELS[id] : "我的卡片") + "  ·  长按更换";
            left(eyebrow.toUpperCase(Locale.ROOT), x + 22, v + b - 84, 10.5f, true, 0xc0ffffff, a - 96);
            left(s.name, x + 22, v + b - 56, 26, true, Theme.TEXT_PRIMARY, a - 102);
            left(s.artist + (s.demo() ? "  ·  " + Library.MOODS[id] : ""), x + 22, v + b - 27, 13f, false, 0xc8ffffff, a - 98);

            float px = x + a - 44, py = v + b - 44;
            float pScale = applyPress ? pressFactor("deckPlay") : 1f;
            if (Math.abs(pScale - 1f) > 0.002f) { g.save(); g.scale(pScale, pScale, px, py); }
            g.fill(px - 23, py - 21, 46, 46, 23, 0x36000000);
            g.fill(px - 23, py - 23, 46, 46, 23, 0xf2f5f5f7);
            icon(id == lib.current && playing ? PAUSE : PLAY, px + .5f, py, 20, 0, 0xff0d0d11);
            if (Math.abs(pScale - 1f) > 0.002f) g.restore();
            if (useAlpha) g.restore();
        }
        g.edgeDiag(x + .35f, v + .35f, a - .7f, b - .7f, 22, 0.7f, 0x2effffff, 0x0affffff);
        g.restore();
    }

    void tile(float x, float y, float a, float b, int id, boolean big) {
        Song s = lib.songs.get(id);
        String key = "tile:" + id;
        float sc = pressFactor(key);
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + a / 2, y + b / 2);
        g.art(id, x, y, a, b, 16);
        g.gradient(x, y + b * .22f, a, b * .78f, 16, 0x00000000, 0xce09090c);
        g.edgeDiag(x + .35f, y + .35f, a - .7f, b - .7f, 16, 0.6f, 0x24ffffff, 0x08ffffff);
        left(s.name, x + 14, y + b - (big ? 38 : 20), big ? 18 : 15, true, Theme.TEXT_PRIMARY, a - 26);
        if (big) left(Library.MOODS[id], x + 14, y + b - 17, 12f, false, 0xb8ffffff, a - 28);
        g.restore();
        hit(x, y, a, b, key, s.name);
    }

    void dock(float foot, float miniAlpha) {
        Song s = lib.now();
        int acc = accent();
        float y = mini + 30;
        if (miniAlpha > 0.02f) {
            float fullScale = pressFactor("full");
            g.saveAlpha(10, mini - 4, w - 20, 68, miniAlpha);
            if (Math.abs(fullScale - 1f) > 0.002f) g.scale(fullScale, fullScale, w / 2, y);
            glass(14, mini, w - 28, 60, 30, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);

            float cleanSlide = Math.abs(trackSlide) < 0.005f ? 0f : trackSlide;
            float slidePx = cleanSlide * 92f;
            float slideAlpha = Spring.clamp(1f - Math.abs(cleanSlide) * 0.78f, 0.16f, 1f);
            g.save(); g.clip(18, mini + 4, w - 164, 52, 16);
            if (slideAlpha < 0.98f) g.saveAlpha(18, mini + 4, w - 164, 52, slideAlpha);
            g.translate(slidePx, 0);
            g.art(s.art, 23, y - 21, 42, 42, 12);
            left(s.name, 76, y - 9, 14.5f, true, Theme.TEXT_PRIMARY, w - 208);
            left(s.artist, 76, y + 11, 11.5f, false, Theme.TEXT_SECONDARY, w - 208);
            if (slideAlpha < 0.98f) g.restore();
            g.restore();

            hit(14, mini, w - 28, 60, "full", "展开播放器");
            for (int i = 0; i < 3; i++) {
                float cx = w - 130 + i * 44;
                String k = new String[]{"like:" + lib.current, "toggle", "next"}[i];
                float ps = pressFactor(k);
                g.save(); g.scale(ps, ps, cx, y);
                icon(i == 0 ? HEART : i == 1 ? (playing ? PAUSE : PLAY) : NEXT,
                    cx, y, i == 0 ? 20 : 22, i == 0 && !s.liked ? 1.75f : 0,
                    i == 0 && s.liked ? Theme.CORAL : Theme.TEXT_PRIMARY);
                g.restore();
                hit(cx - 22, mini, 44, 60, k, new String[]{"喜欢", "播放或暂停", "下一首"}[i]);
            }
            g.restore();
        }

        // 克制烟熏固定底栏（中性磨砂胶囊，无蓝光）
        glass(14, nav, w - 28, 62, 31, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);
        float span = (w - 44) / 4f;
        float pillPos = resolvedTabPill();
        float stretch = Math.min(14f, Math.abs(tabStretch) * 0.5f);
        float pillX = 22 + span * pillPos - stretch * 0.5f;
        liquidCapsule(pillX, nav + 5, span + stretch, 52, 26);
        for (int i = 0; i < 4; i++) {
            float x = 22 + span * (i + .5f);
            float activeAmt = Math.max(0f, 1f - Math.abs(pillPos - i));
            int c = Spring.lerpColor(Theme.TEXT_TERTIARY, activeAmt > 0.5f ? acc : Theme.TEXT_PRIMARY, activeAmt);
            float ps = pressFactor("tab:" + i);
            g.save(); g.scale(ps, ps, x, nav + 31);
            String symbol = new String[]{HOME, FIND, LIB, DEVICE}[i];
            icon(symbol, x, nav + 22, 20, i == 0 && activeAmt > 0.55f ? 0 : i == 2 ? 2.3f : 1.85f, c);
            center(TABS[i], x, nav + 44, 10.5f, activeAmt > 0.5f, c, span);
            g.restore();
            hit(x - span / 2, nav, span, 62, "tab:" + i, TABS[i]);
        }
    }

    void row(int id, float y, String kind, boolean option) {
        row(id, y, kind, option, true);
    }
    void row(int id, float y, String kind, boolean option, boolean divider) {
        float a = 22;
        if (y > lower || y + 66 < upper) return;
        Song s = lib.songs.get(id);
        boolean cur = id == lib.current && playing;
        String key = kind + ":" + id;
        float sc = pressFactor(key);
        int acc = accent();
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, w / 2, y + 33);
        g.art(s.art, a, y + 9, 48, 48, 10);
        left(s.name, 82, y + 23, 15f, true, cur ? acc : Theme.TEXT_PRIMARY, w - 146);
        String desc = (s.artist.isEmpty() ? "未知歌手" : s.artist) + "  ·  " + s.sources() + (s.playable() ? "" : "  ·  仅清单");
        left(desc, 82, y + 45, 12f, false, Theme.TEXT_SECONDARY, w - 140);
        if (option) {
            boolean active = kind.equals("choose") ? lib.deck.contains(id) : selected.contains(id);
            g.edge(w - 50, y + 23, 20, 20, 10, 1.3f, active ? acc : Theme.TEXT_TERTIARY);
            if (active) {
                g.fill(w - 50, y + 23, 20, 20, 10, acc);
                icon(CHECK, w - 40, y + 33, 12, 2.2f, Theme.onAccent(acc));
            }
        } else {
            icon(HEART, w - 40, y + 33, 18, s.liked ? 0 : 1.7f, s.liked ? Theme.CORAL : Theme.TEXT_TERTIARY);
        }
        g.restore();
        if (divider) hairline(82, y + 65.4f, w - 104);
        hit(a, y, w - 34, 66, key, s.name + " " + s.artist);
        if (!option) hit(w - 64, y, 50, 66, "like:" + id, "喜欢 " + s.name);
    }

    void onlineRow(OnlineTrack t, String key, float y, boolean divider) {
        if (y > lower || y + 66 < upper || t == null) return;
        float sc = pressFactor(key);
        boolean isN = (t.origins & Library.NETEASE) != 0;
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, w / 2, y + 33);
        g.gradient(22, y + 9, 48, 48, 10, isN ? 0xff461f29 : 0xff193a2e, 0xff141418);
        icon(MUSIC, 46, y + 33, 19, 1.7f, 0xd8ffffff);
        left(t.title, 82, y + 23, 15f, true, Theme.TEXT_PRIMARY, w - 146);
        String desc = (t.artist.isEmpty() ? "未知歌手" : t.artist) + "  ·  " + t.sourceLabel() + (t.vipOnly ? "  ·  会员" : "");
        left(desc, 82, y + 45, 12f, false, Theme.TEXT_SECONDARY, w - 140);
        icon(MORE, w - 40, y + 33, 16, 3.2f, Theme.TEXT_SECONDARY);
        g.restore();
        if (divider) hairline(82, y + 65.4f, w - 104);
        hit(22, y, w - 34, 66, key, t.title + " " + t.artist);
    }

    void onlineRow(int idx, float y) {
        ArrayList<OnlineTrack> shown = filteredOnline();
        if (idx < 0 || idx >= shown.size()) return;
        onlineRow(shown.get(idx), "online:" + idx, y, idx < shown.size() - 1);
    }

    /** 紧凑无边界行式歌单条目（用于 Grouped 歌单分组卡片内部）。 */
    void groupedPlaylistRow(String iconPath, int tintTop, String title, String sub, String key, float y, boolean divider) {
        float sc = pressFactor(key);
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, w / 2, y + 32);
        g.gradient(32, y + 10, 44, 44, 10, tintTop, 0xff141418);
        icon(iconPath, 54, y + 32, 18, 1.85f, Theme.TEXT_PRIMARY);
        left(title, 88, y + 23, 15f, true, Theme.TEXT_PRIMARY, w - 144);
        left(sub, 88, y + 43, 12f, false, Theme.TEXT_SECONDARY, w - 144);
        icon(RIGHT, w - 40, y + 32, 14, 2.0f, Theme.TEXT_TERTIARY);
        g.restore();
        if (divider) hairline(88, y + 63.4f, w - 118);
        hit(20, y, w - 40, 64, key, title);
    }

    /** 高对比主/次胶囊按钮（克制配色）。 */
    void button(float x, float y, float width, String label, String key, boolean active) {
        float sc = pressFactor(key);
        int acc = accent();
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + 22);
        if (active) {
            g.fill(x, y, width, 44, 22, acc);
            center(label, x + width / 2, y + 22, 14f, true, Theme.onAccent(acc), width - 16);
        } else {
            glass(x, y, width, 44, 22, 0x20ffffff, 0x12ffffff, false);
            center(label, x + width / 2, y + 22, 14f, true, Theme.TEXT_PRIMARY, width - 16);
        }
        g.restore();
        hit(x, y, width, 44, key, label);
    }

    /** Bento 网格功能卡片（解决单调竖排一列按钮）。 */
    void bentoTile(float x, float y, float width, float height, String sym, String title, String sub,
                   int tintTop, String key, boolean primary) {
        float sc = pressFactor(key);
        int acc = accent();
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + height / 2);
        if (primary) {
            g.fill(x, y, width, height, 18, acc);
            int fg = Theme.onAccent(acc);
            g.fill(x + 14, y + 14, 34, 34, 17, Spring.withAlpha(fg, 0.14f));
            icon(sym, x + 31, y + 31, 17, 1.9f, fg);
            left(title, x + 14, y + height - 34, 14.5f, true, fg, width - 24);
            if (!sub.isEmpty()) left(sub, x + 14, y + height - 16, 11f, false, Spring.withAlpha(fg, 0.72f), width - 24);
        } else {
            glass(x, y, width, height, 18, tintTop, 0x1414181e, false);
            g.fill(x + 14, y + 14, 34, 34, 17, 0x1effffff);
            icon(sym, x + 31, y + 31, 17, 1.85f, Theme.TEXT_PRIMARY);
            left(title, x + 14, y + height - 34, 14.5f, true, Theme.TEXT_PRIMARY, width - 24);
            if (!sub.isEmpty()) left(sub, x + 14, y + height - 16, 11f, false, Theme.TEXT_SECONDARY, width - 24);
        }
        g.restore();
        hit(x, y, width, height, key, title);
    }

    /** 紧凑横向快捷方块（例如 3-up / 4-up 工具栏）。 */
    void quickTile(float x, float y, float width, float height, String sym, String label, int iconColor, String key) {
        float sc = pressFactor(key);
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + height / 2);
        glass(x, y, width, height, 16, 0x20ffffff, 0x10ffffff, false);
        icon(sym, x + width / 2, y + height * 0.39f, 19, 1.8f, iconColor);
        center(label, x + width / 2, y + height * 0.73f, 11.5f, true, Theme.TEXT_PRIMARY, width - 8);
        g.restore();
        hit(x, y, width, height, key, label);
    }

    /** Apple Inset Grouped 设置行：标题 + 右侧当前值 / 开关 / 箭头。 */
    void settingsRow(float x, float y, float width, String title, String value, String key, boolean divider, boolean chevron) {
        float sc = pressFactor(key);
        g.save();
        if (Math.abs(sc - 1f) > 0.002f) g.scale(sc, sc, x + width / 2, y + 25);
        left(title, x + 16, y + 25, 14.5f, false, Theme.TEXT_PRIMARY, width * 0.56f);
        if (!value.isEmpty()) {
            right(value, x + width - (chevron ? 32 : 16), y + 25, 12.5f, false, Theme.TEXT_SECONDARY, width * 0.44f);
        }
        if (chevron) icon(RIGHT, x + width - 19, y + 25, 13, 1.9f, Theme.TEXT_TERTIARY);
        g.restore();
        if (divider) hairline(x + 16, y + 49.4f, width - 32);
        hit(x, y, width, 50, key, title);
    }

    void toggleRow(float x, float y, float width, String title, boolean on, String key, boolean divider) {
        int acc = accent();
        left(title, x + 16, y + 25, 14.5f, false, Theme.TEXT_PRIMARY, width - 90);
        float sw = 42, sh = 24, sx = x + width - 16 - sw, sy = y + 13;
        g.fill(sx, sy, sw, sh, 12, on ? acc : 0x2cffffff);
        float knobX = on ? sx + sw - 21 : sx + 3;
        g.fill(knobX, sy + 3, 18, 18, 9, on ? Theme.onAccent(acc) : 0xfff5f5f7);
        if (divider) hairline(x + 16, y + 49.4f, width - 32);
        hit(x, y, width, 50, key, title);
    }

    ArrayList<Integer> browseItems() {
        ArrayList<Integer> ids = lib.shown(tab == 1 ? query : "", tab == 1 ? 0 : filter);
        if (tab == 1 && source != 0) ids.removeIf(id -> (lib.songs.get(id).origins & source) == 0);
        return ids;
    }

    private ArrayList<OnlineTrack> filteredOnline() {
        ArrayList<OnlineTrack> out = new ArrayList<>();
        if (tab != 1 || query.trim().isEmpty()) return out;
        for (OnlineTrack t : onlineResults) {
            if (source == Library.LOCAL) continue;
            if (source != 0 && (t.origins & source) == 0) continue;
            out.add(t);
        }
        return out;
    }

    void browse() {
        header(TABS[tab], false);
        float y = top + 68;
        if (tab == 1) {
            glass(20, y, w - 40, 46, 23, 0x20ffffff, 0x12ffffff, false);
            icon(FIND, 44, y + 23, 18, 1.8f, Theme.TEXT_SECONDARY);
            if (!editing) left(query.isEmpty() ? "搜索本地、网易云与 QQ 音乐" : query, 66, y + 23, 14.5f, false, query.isEmpty() ? Theme.TEXT_TERTIARY : Theme.TEXT_PRIMARY, w - 118);
            hit(20, y, w - 40, 46, "input", "输入搜索内容");
            if (!query.isEmpty()) { icon(X, w - 42, y + 23, 16, 1.9f, Theme.TEXT_SECONDARY); hit(w - 65, y, 45, 46, "clear", "清空"); }
            y += 58;
            int[] masks = {0, Library.NETEASE, Library.QQ, Library.LOCAL};
            String[] labels = {"全部", "网易云", "QQ 音乐", "本地"};
            float step = (w - 40) / 4f;
            for (int i = 0; i < 4; i++) {
                float x = 20 + step * i;
                boolean chosen = masks[i] == source;
                if (chosen) liquidCapsule(x, y, step, 34, 17);
                center(labels[i], x + step / 2, y + 17, 13, chosen, chosen ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, step);
                hit(x, y - 2, step, 38, "source:" + masks[i], labels[i]);
            }
            y += 50;
            String st = onlineStatus.isEmpty() ? "同步检索网易云与 QQ 音乐（离线可用）" : onlineStatus;
            left(st, 22, y, 11.5f, false, Theme.TEXT_TERTIARY, w - 44);
            y += 18;

            ArrayList<Integer> localIds = browseItems();
            ArrayList<OnlineTrack> online = filteredOnline();
            upper = y; g.save(); g.clip(0, y, w, Math.max(1, mini - y), 0);
            float totalH = localIds.size() * 66f + (online.isEmpty() ? 0f : 30f + online.size() * 66f);
            maxScroll = Math.max(0, totalH + y - mini + 26);
            float curY = y - Math.min(scroll, maxScroll) + overscrollY;
            for (int i = 0; i < localIds.size(); i++) { row(localIds.get(i), curY, "row", false, i < localIds.size() - 1); curY += 66; }
            if (!online.isEmpty()) {
                left("在线结果", 22, curY + 14, 12.5f, true, Theme.TEXT_SECONDARY, w - 44);
                curY += 30;
                for (int i = 0; i < online.size(); i++) { onlineRow(i, curY); curY += 66; }
            }
            if (localIds.isEmpty() && online.isEmpty()) {
                center("没有找到相关歌曲", w / 2, y + 64, 17, true, Theme.TEXT_PRIMARY, w - 50);
                center("输入关键词可同时搜索网易云与 QQ 音乐", w / 2, y + 98, 13, false, Theme.TEXT_TERTIARY, w - 35);
            }
            g.restore(); upper = 0;
            return;
        }

        // 资料库：全部 / 喜欢 / 歌单 / 本地
        String[] f = {"全部", "喜欢", "歌单", "本地"};
        float unit = (w - 40) / 4f;
        glass(20, y, w - 40, 40, 20, 0x16ffffff, 0x0cffffff, false);
        float fp = resolvedFilterPill();
        liquidCapsule(20 + fp * unit + 3, y + 3, unit - 6, 34, 17);
        for (int i = 0; i < 4; i++) {
            float x = 20 + i * unit;
            float amt = Math.max(0f, 1f - Math.abs(fp - i));
            center(f[i], x + unit / 2, y + 20, 13.5f, amt > 0.5f, Spring.lerpColor(Theme.TEXT_SECONDARY, Theme.TEXT_PRIMARY, amt), unit);
            hit(x, y, unit, 40, "filter:" + i, f[i]);
        }
        y += 56;

        if (filter == 2) {
            // Apple Inset Grouped 歌单分组总览
            upper = y; g.save(); g.clip(0, y, w, Math.max(1, mini - y), 0);
            float localH = lib.playlists.isEmpty() ? 56 : lib.playlists.size() * 64f;
            float neMyH = !neteaseBound ? 56 : (neteaseCreated.isEmpty() ? 52 : neteaseCreated.size() * 64f);
            float neSubH = (neteaseBound && !neteaseSubscribed.isEmpty()) ? (32 + neteaseSubscribed.size() * 64f) : 0;
            float qqH = !qqBound ? 52 : (qqPlaylists.isEmpty() ? 52 : qqPlaylists.size() * 64f);
            float totalH = 30 + localH + 38 + neMyH + neSubH + 38 + qqH + 28;
            maxScroll = Math.max(0, totalH + y - mini + 20);
            float curY = y - Math.min(scroll, maxScroll) + overscrollY;

            // 分组 1：本软件自建歌单
            left("我的自建歌单", 24, curY + 12, 12.5f, true, Theme.TEXT_SECONDARY, w - 130);
            right("新建", w - 24, curY + 12, 12.5f, true, accent(), 64);
            hit(w - 88, curY - 6, 74, 34, "newPlaylist", "新建歌单");
            curY += 28;
            glass(20, curY, w - 40, localH, 18, Theme.SURFACE_CARD, 0x10141418, false);
            if (lib.playlists.isEmpty()) {
                center("点右上角「新建」或「＋」创建歌单", w / 2, curY + 28, 13, false, Theme.TEXT_TERTIARY, w - 60);
                hit(20, curY, w - 40, 56, "newPlaylist", "新建歌单");
            } else {
                for (int i = 0; i < lib.playlists.size(); i++) {
                    Playlist p = lib.playlists.get(i);
                    groupedPlaylistRow(LIB, 0xff2b364a, p.name, p.songIds.size() + " 首  ·  自建歌单",
                        "pl:" + p.id, curY + i * 64f, i < lib.playlists.size() - 1);
                }
            }
            curY += localH + 20;

            // 分组 2：网易云音乐歌单（我创建 + 我收藏）
            left("网易云 · 我的歌单", 24, curY + 10, 12.5f, true, Theme.TEXT_SECONDARY, w - 120);
            right(neteaseBound ? (extLoading ? "同步中" : "刷新") : "去绑定", w - 24, curY + 10, 12.5f, true, accent(), 72);
            hit(w - 94, curY - 8, 80, 34, neteaseBound ? "refreshExtPl" : "accounts", neteaseBound ? "刷新外部歌单" : "绑定账号");
            curY += 26;
            glass(20, curY, w - 40, neMyH, 18, Theme.SURFACE_CARD, 0x10141418, false);
            if (!neteaseBound) {
                center("绑定网易云账号，同步创建与收藏的歌单", w / 2, curY + 28, 13, false, Theme.TEXT_SECONDARY, w - 60);
                hit(20, curY, w - 40, 56, "accounts", "绑定网易云账号");
            } else if (neteaseCreated.isEmpty()) {
                String msg = extLoading ? "正在读取网易云歌单…" : (extPlaylistStatus.isEmpty() ? "点「刷新」同步歌单" : extPlaylistStatus);
                center(msg, w / 2, curY + 26, 12.5f, false, Theme.TEXT_TERTIARY, w - 60);
            } else {
                for (int i = 0; i < neteaseCreated.size(); i++) {
                    RemotePlaylist rp = neteaseCreated.get(i);
                    groupedPlaylistRow(MUSIC, 0xff5a2430, rp.name, rp.trackCount + " 首  ·  我创建",
                        "extPl:nc:" + i, curY + i * 64f, i < neteaseCreated.size() - 1);
                }
            }
            curY += neMyH + 16;

            if (neteaseBound && !neteaseSubscribed.isEmpty()) {
                left("网易云 · 我收藏的歌单", 24, curY + 10, 12.5f, true, Theme.TEXT_SECONDARY, w - 48);
                curY += 26;
                float sh = neteaseSubscribed.size() * 64f;
                glass(20, curY, w - 40, sh, 18, Theme.SURFACE_CARD, 0x10141418, false);
                for (int i = 0; i < neteaseSubscribed.size(); i++) {
                    RemotePlaylist rp = neteaseSubscribed.get(i);
                    String sub = rp.trackCount + " 首" + (rp.creator.isEmpty() ? "" : "  ·  " + rp.creator);
                    groupedPlaylistRow(MUSIC, 0xff462332, rp.name, sub,
                        "extPl:ns:" + i, curY + i * 64f, i < neteaseSubscribed.size() - 1);
                }
                curY += sh + 16;
            }

            // 分组 3：QQ 音乐歌单
            left("QQ 音乐歌单", 24, curY + 10, 12.5f, true, Theme.TEXT_SECONDARY, w - 120);
            if (!qqBound) {
                right("去绑定", w - 24, curY + 10, 12.5f, true, accent(), 72);
                hit(w - 94, curY - 8, 80, 34, "accounts", "绑定 QQ 音乐账号");
            }
            curY += 26;
            glass(20, curY, w - 40, qqH, 18, Theme.SURFACE_CARD, 0x10141418, false);
            if (!qqBound) {
                center("绑定 QQ 音乐账号后可尝试读取公开歌单", w / 2, curY + 26, 12.5f, false, Theme.TEXT_TERTIARY, w - 60);
                hit(20, curY, w - 40, 52, "accounts", "绑定 QQ 音乐账号");
            } else if (qqPlaylists.isEmpty()) {
                center(extLoading ? "正在读取 QQ 音乐歌单…" : "暂未读取到 QQ 音乐歌单（受接口或隐私限制）", w / 2, curY + 26, 12, false, Theme.TEXT_TERTIARY, w - 60);
            } else {
                for (int i = 0; i < qqPlaylists.size(); i++) {
                    RemotePlaylist rp = qqPlaylists.get(i);
                    groupedPlaylistRow(MUSIC, 0xff1c4a3a, rp.name, rp.trackCount + " 首  ·  QQ 音乐",
                        "extPl:qq:" + i, curY + i * 64f, i < qqPlaylists.size() - 1);
                }
            }
            g.restore(); upper = 0;
            return;
        }

        ArrayList<Integer> ids = browseItems();
        upper = y; g.save(); g.clip(0, y, w, Math.max(1, mini - y), 0);
        maxScroll = Math.max(0, 66 * ids.size() + y - mini + 26);
        float base = y - Math.min(scroll, maxScroll) + overscrollY;
        int begin = Math.max(0, (int) ((y - base) / 66));
        for (int k = begin; k < ids.size() && base + k * 66 < mini; k++) row(ids.get(k), base + k * 66, "row", false, k < ids.size() - 1);
        if (ids.isEmpty()) {
            center("这里还没有歌曲", w / 2, y + 64, 17, true, Theme.TEXT_PRIMARY, w - 50);
            center(filter == 1 ? "点爱心把喜欢的歌收在一起" : "点右上角 ＋ 添加音频、歌单或解密 NCM", w / 2, y + 98, 13, false, Theme.TEXT_TERTIARY, w - 35);
        }
        g.restore(); upper = 0;
    }

    /** 极简硬件风设备传输页（去除卡通随身听图形与大蓝块按钮）。 */
    void devices() {
        header("设备", false);
        float y = top + 74 - scroll + overscrollY;
        upper = top + 60; g.save(); g.clip(0, upper, w, mini - upper, 0);
        ArrayList<Integer> items = lib.shown("", 4);
        int acc = accent();

        glass(20, y, w - 40, 142, 22, 0x22ffffff, 0x10141418, true);
        // 右侧克制的金属同心圆盘徽章（替代卡通 iPod）
        float dx = w - 76, dy = y + 71;
        g.fill(dx - 38, dy - 38, 76, 76, 38, 0x16ffffff);
        g.edge(dx - 38, dy - 38, 76, 76, 38, 0.8f, 0x36ffffff);
        g.edge(dx - 24, dy - 24, 48, 48, 24, 0.8f, 0x22ffffff);
        g.fill(dx - 11, dy - 11, 22, 22, 11, 0x28ffffff);
        g.edge(dx - 11, dy - 11, 22, 22, 11, 0.7f, 0x44ffffff);

        left("随身听导出", 40, y + 36, 19, true, Theme.TEXT_PRIMARY, w - 164);
        left(items.isEmpty() ? "连接 OTG 播放器后选择目录" : "已就绪 " + items.size() + " 首标准 MP3", 40, y + 68, 13, false, Theme.TEXT_SECONDARY, w - 164);
        left("仅原样复制 · 不转码 · 同名自动跳过", 40, y + 104, 11.5f, false, Theme.TEXT_TERTIARY, w - 164);
        y += 164;

        // 2-up 快捷操作栏（取代单调单列）
        float bw = (w - 50) / 2f;
        if (items.isEmpty()) {
            bentoTile(20, y, bw, 90, MUSIC, "导入本地 MP3", "从文件选择器多选", 0x22ffffff, "audio", true);
            bentoTile(30 + bw, y, bw, 90, PLUS, "歌单下载转码", "导出标准 MP3", 0x1cffffff, "playlist", false);
            y += 110;
        } else {
            left("可传输曲目", 24, y + 12, 12.5f, true, Theme.TEXT_SECONDARY, w - 130);
            right(selected.size() == items.size() ? "取消全选" : "全选", w - 24, y + 12, 12.5f, true, acc, 76);
            hit(w - 98, y - 6, 84, 34, "selectAll", "全选");
            y += 30;
            button(20, y, w - 40, "选择目标文件夹  ·  " + selected.size() + " 首", "transfer", !selected.isEmpty());
            y += 58;
            for (int i = 0; i < items.size(); i++) { row(items.get(i), y, "select", true, i < items.size() - 1); y += 66; }
        }
        maxScroll = Math.max(0, y + (scroll - overscrollY) - mini + 40);
        g.restore(); upper = 0;
    }

    void full() {
        Song s = lib.now();
        int tone = artIndex(s);
        int color = Spring.lerpColor(Theme.BG_VOID, blendedSky(tone), 0.90f);
        g.gradient(0, 0, w, h, 0, color, Theme.BG_VOID);
        float dxGlow = (float) Math.sin(ambientPhase) * 14f;
        float dyGlow = (float) Math.cos(ambientPhase * 0.7f) * 10f;
        g.glow(w * .22f + dxGlow, h * .28f + dyGlow, w * .90f, Spring.withAlpha(blendedGlow(tone), 0.24f));
        fullControlsOnly(s, true);
    }

    private void fullControlsOnly(Song s, boolean drawCover) {
        float header = top + 28;
        int acc = accent();
        float bs = pressFactor("back");
        g.save(); g.scale(bs, bs, 36, header); icon(DOWN, 36, header, 20, 2.2f, Theme.TEXT_PRIMARY); g.restore();
        hit(7, header - 25, 58, 54, "back", "收起");
        center(lyricsOpen ? "歌词" : "正在播放", w / 2, header, 13.5f, true, Theme.TEXT_SECONDARY, w - 140);
        round(w - 39, header, 36, "quality"); icon(MORE, w - 39, header, 16, 3.6f, Theme.TEXT_PRIMARY);
        hit(w - 68, header - 24, 60, 48, "quality", "音质与音源");

        float available = nav + 60 - top;
        float a = fullCoverSize(), x = (w - a) / 2, y = top + 72;
        if (lyricsOpen) {
            // 同步滚动歌词视图（轻点返回封面）
            drawLyricsPanel(22, top + 66, w - 44, a + 20);
            hit(22, top + 66, w - 44, a + 20, "toggleLyrics", "切回封面");
        } else if (drawCover) {
            float breath = resolvedCoverBreath();
            float cleanSlide = Math.abs(trackSlide) < 0.005f ? 0f : trackSlide;
            float slidePx = cleanSlide * w * 0.62f;
            float slideAlpha = Spring.clamp(1f - Math.abs(cleanSlide) * 0.78f, 0.20f, 1f);
            float slideScale = 1f - Math.min(0.10f, Math.abs(cleanSlide) * 0.10f);
            float acx = x + a / 2, acy = y + a / 2;
            g.save();
            if (slideAlpha < 0.98f) g.saveAlpha(0, y - 20, w, a + 40, slideAlpha);
            g.translate(slidePx, 0);
            g.scale(breath * slideScale, breath * slideScale, acx, acy);
            float sDrop = breath > 0.96f ? 14f : 7f;
            g.fill(x + 12, y + sDrop, a - 24, a - 4, 24, 0x3a000000);
            g.art(s.art, x, y, a, a, 20);
            g.edgeDiag(x + .35f, y + .35f, a - .7f, a - .7f, 20, 0.7f, 0x32ffffff, 0x0affffff);
            if (slideAlpha < 0.98f) g.restore();
            g.restore();
            hit(x, y, a, a, "toggleLyrics", "显示歌词");
        }

        float gap = Math.max(0, available - a - 419);
        y += a + 44 + gap * .28f;
        float textShift = (Math.abs(trackSlide) < 0.005f ? 0f : trackSlide) * 46f;
        g.save(); g.translate(textShift, 0);
        left(s.name, 30, y, 24, true, Theme.TEXT_PRIMARY, w - 116);
        left(s.artist, 31, y + 30, 15.5f, false, Theme.TEXT_SECONDARY, w - 104);
        g.restore();
        round(w - 50, y + 13, 42, "like:" + lib.current);
        float ls = pressFactor("like:" + lib.current);
        g.save(); g.scale(ls, ls, w - 50, y + 13);
        icon(HEART, w - 50, y + 13, 21, s.liked ? 0 : 1.75f, s.liked ? Theme.CORAL : Theme.TEXT_PRIMARY);
        g.restore();
        hit(w - 76, y - 15, 52, 56, "like:" + lib.current, "喜欢");

        Library.FileRef f = s.fileAt(lib.activeFile);
        String tier = f == null ? "" : f.tier();
        String originTag = !sourceLabel.isEmpty() ? sourceLabel : (s.demo() ? "Shangyin 原声" : s.hasOnline() && f == null ? "在线音源" : "本地音频");
        String detail = (tier.isEmpty() ? "" : tier + "   ·   ") + originTag + (s.files.size() > 1 ? "   ·   " + s.files.size() + " 个版本" : "");
        center(detail, w / 2, y + 66 + gap * .06f, 11.5f, true, Theme.TEXT_TERTIARY, w - 44);
        hit(w / 2 - 78, y + 46, 156, 36, "quality", "音质与音源");

        seekY = y + 99 + gap * .14f;
        float p = Math.max(0, Math.min(1, position / (float) Math.max(1, length)));
        g.fill(30, seekY - 1.75f, w - 60, 3.5f, 1.75f, 0x26ffffff);
        g.fill(30, seekY - 1.75f, p * (w - 60), 3.5f, 1.75f, acc);
        g.fill(25 + p * (w - 60), seekY - 5, 10, 10, 5, acc);
        left(Library.clock(position), 30, seekY + 20, 11.5f, false, Theme.TEXT_TERTIARY, 70);
        right(Library.clock(length), w - 30, seekY + 20, 11.5f, false, Theme.TEXT_TERTIARY, 70);
        hit(16, seekY - 18, w - 32, 38, "seek", "播放进度");

        y = seekY + 80 + gap * .16f;
        float dx = (w - 64) * .31f;
        float tScale = pressFactor("toggle");
        g.save(); g.scale(tScale, tScale, w / 2, y);
        g.fill(w / 2 - 34, y - 34, 68, 68, 34, Theme.TEXT_PRIMARY);
        icon(playing ? PAUSE : PLAY, w / 2 + (playing ? 0 : 2), y, 32, 0, Theme.BG_VOID);
        g.restore();
        float pvs = pressFactor("prev"), nxs = pressFactor("next");
        g.save(); g.scale(pvs, pvs, w / 2 - dx, y); icon(PREV, w / 2 - dx, y, 30, 0, Theme.TEXT_PRIMARY); g.restore();
        g.save(); g.scale(nxs, nxs, w / 2 + dx, y); icon(NEXT, w / 2 + dx, y, 30, 0, Theme.TEXT_PRIMARY); g.restore();
        for (int i = -1; i <= 1; i++) {
            hit(w / 2 + dx * i - 34, y - 36, 68, 72,
                i == 0 ? "toggle" : i == 1 ? "next" : "prev",
                i == 0 ? "播放或暂停" : i == 1 ? "下一首" : "上一首");
        }

        // 底部安静烟熏工具栏（模式 | 歌词 | 音源 | 队列）
        y = nav + 30;
        glass(30, y - 24, w - 60, 48, 24, Theme.SURFACE_GLASS_TOP, Theme.SURFACE_GLASS_BOT, true);
        float seg = (w - 60) / 4f;
        icon(lib.mode == 2 ? SHUFFLE : REPEAT, 30 + seg * 0.5f, y, 19, 1.85f, lib.mode == 0 ? Theme.TEXT_SECONDARY : acc);
        if (lib.mode == 1) center("1", 30 + seg * 0.5f, y, 8.5f, true, acc, 10);
        center("词", 30 + seg * 1.5f, y, 14, true, lyricsOpen ? acc : Theme.TEXT_SECONDARY, seg);
        icon(MORE, 30 + seg * 2.5f, y, 17, 3.0f, Theme.TEXT_SECONDARY);
        icon(LIST, 30 + seg * 3.5f, y, 18, 1.85f, Theme.TEXT_SECONDARY);
        hit(30, y - 24, seg, 48, "mode", "播放模式");
        hit(30 + seg, y - 24, seg, 48, "toggleLyrics", "歌词");
        hit(30 + seg * 2, y - 24, seg, 48, "quality", "音质与音源");
        hit(30 + seg * 3, y - 24, seg, 48, "queue", "播放队列");
    }

    private void drawLyricsPanel(float x, float y, float width, float height) {
        g.save();
        g.clip(x, y, width, height, 18);
        if (lyricsSheet == null || lyricsSheet.isEmpty()) {
            center("暂无歌词", x + width / 2, y + height / 2 - 12, 18, true, Theme.TEXT_SECONDARY, width - 32);
            center("轻点此区域返回封面", x + width / 2, y + height / 2 + 20, 12.5f, false, Theme.TEXT_TERTIARY, width - 32);
            g.restore();
            return;
        }
        int cur = lyricsSheet.indexAt(position);
        if (cur < 0) cur = 0;
        float midY = y + height / 2f;
        float lineGap = 42f;
        for (int delta = -4; delta <= 4; delta++) {
            int idx = cur + delta;
            if (idx < 0 || idx >= lyricsSheet.lines.size()) continue;
            Lyrics.Line line = lyricsSheet.lines.get(idx);
            float ly = midY + delta * lineGap;
            if (ly < y - 10 || ly > y + height + 10) continue;
            boolean active = delta == 0;
            float fade = active ? 1f : Math.max(0.20f, 1f - Math.abs(delta) * 0.24f);
            int col = Spring.withAlpha(active ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, fade);
            center(line.text, x + width / 2, ly - (active && !line.trans.isEmpty() ? 7 : 0),
                active ? 19f : 15f, active, col, width - 24);
            if (active && !line.trans.isEmpty()) {
                center(line.trans, x + width / 2, ly + 15, 12f, false, Theme.TEXT_TERTIARY, width - 24);
            }
        }
        g.restore();
    }

    /** 统一弹层渲染器：Bento 网格 + Apple Inset Grouped 样式，告别单调竖排按钮。 */
    void panel(String name, float open) {
        hits.clear(); lower = h;
        float cl = Spring.clamp(open, 0f, 1f);
        g.fill(0, 0, w, h, 0, Spring.withAlpha(0xff000000, 0.62f * cl));
        boolean custom = name.equals("custom"), queue = name.equals("queue"), quality = name.equals("quality");
        boolean playlistView = name.equals("playlistView"), onlineAction = name.equals("onlineAction");
        boolean pickPlaylist = name.equals("pickPlaylist"), extPlaylist = name.equals("extPlaylist");
        boolean settings = name.equals("settings"), downloads = name.equals("downloads");
        Playlist activePl = playlistView ? lib.findPlaylist(activePlaylistId) : null;
        ArrayList<Integer> items = new ArrayList<>();
        if (custom) { for (int i = 0; i < lib.songs.size(); i++) if (lib.songs.get(i).playable()) items.add(i); }
        if (queue) items.addAll(lib.queue);
        if (playlistView && activePl != null) items.addAll(activePl.songIds);

        float foot = h - nav - 70;
        float wanted;
        if (quality) wanted = 336;
        else if (onlineAction) wanted = 384;
        else if (pickPlaylist) wanted = Math.min(480, 178 + 86 * ((lib.playlists.size() + 2) / 2));
        else if (settings) wanted = h - top - 52;
        else if (downloads) wanted = Math.min(h - top - 64, 210 + 70 * Math.max(2, downloadQueue.items.size()));
        else if (extPlaylist) wanted = Math.min(h - top - 72, 224 + 66 * Math.max(2, activeExtPlaylist == null ? 2 : activeExtPlaylist.tracks.size()));
        else if (queue || custom || playlistView) wanted = 176 + 66 * Math.max(1, items.size());
        else wanted = 446; // import 统一添加中心（2×2 Bento + 2-up CSV + 2 行入口）

        float targetY = Math.max(top + 34, h - foot - wanted);
        sheetY = targetY;
        float slideOffset = (1f - open) * (h - targetY + 36f);
        hit(0, 0, w, targetY, "dismiss", "关闭");

        g.save();
        g.translate(0, slideOffset);
        float y = targetY;
        glass(0, y, w, h - y + 40, 28, 0xf618181d, 0xf80c0c10, true);
        g.fill(w / 2 - 18, y + 10, 36, 4, 2, 0x3cffffff);
        String title = custom ? "更换首页卡片"
            : queue ? "播放队列"
            : quality ? "音质与音源"
            : onlineAction ? (pendingOnlineTrack == null ? "歌曲" : pendingOnlineTrack.title)
            : pickPlaylist ? "添加到歌单"
            : settings ? "设置"
            : downloads ? "下载队列"
            : extPlaylist ? (activeExtPlaylist == null ? "外部歌单" : activeExtPlaylist.name)
            : playlistView ? (activePl == null ? "歌单" : activePl.name)
            : "添加与导入";
        left(title, 24, y + 46, 20, true, Theme.TEXT_PRIMARY, w - 140);
        if (custom) {
            right("＋ 本地", w - 68, y + 46, 13.5f, true, accent(), 72);
            hit(w - 134, y + 24, 72, 44, "addCard", "添加本地音乐卡片");
        }
        round(w - 38, y + 46, 32, "dismiss"); icon(X, w - 38, y + 46, 14, 1.9f, Theme.TEXT_SECONDARY);
        hit(w - 64, y + 22, 52, 48, "dismiss", "关闭");
        y += 80;

        if (onlineAction && pendingOnlineTrack != null) {
            OnlineTrack ot = pendingOnlineTrack;
            boolean isN = (ot.origins & Library.NETEASE) != 0;
            glass(20, y - 4, w - 40, 66, 18, isN ? 0x2a5a2430 : 0x261c4a3a, 0x10141418, false);
            g.gradient(30, y + 5, 48, 48, 11, isN ? 0xff6e2838 : 0xff1c5240, 0xff141418);
            icon(MUSIC, 54, y + 29, 20, 1.8f, Theme.TEXT_PRIMARY);
            left(ot.title, 90, y + 19, 15.5f, true, Theme.TEXT_PRIMARY, w - 122);
            left((ot.artist.isEmpty() ? "未知歌手" : ot.artist) + "  ·  " + ot.sourceLabel() + (ot.vipOnly ? "  ·  会员" : ""),
                90, y + 41, 12f, false, Theme.TEXT_SECONDARY, w - 122);

            float cy = y + 76;
            button(20, cy, w - 40, "立即播放  ·  自动换源", "oaPlay", true);
            cy += 58;
            // 3-up 横排快捷方块（替代单调竖排）
            float gap = 10f, tw = (w - 40 - gap * 2) / 3f;
            quickTile(20, cy, tw, 68, HEART, "收藏喜欢", Theme.CORAL, "oaLike");
            quickTile(20 + tw + gap, cy, tw, 68, LIB, "加入歌单", Theme.TEXT_PRIMARY, "oaPlaylist");
            quickTile(20 + (tw + gap) * 2, cy, tw, 68, PLUS, "下载歌单", Theme.TEXT_PRIMARY, "oaDownload");
            cy += 82;
            // 4 段单曲偏好音源选择器
            left("此曲优先音源", 24, cy + 8, 11.5f, true, Theme.TEXT_TERTIARY, w - 48);
            cy += 22;
            String[] sl = {"自动", "本地", "网易云", "QQ"};
            int[] sv = {0, Library.LOCAL, Library.NETEASE, Library.QQ};
            float sw = (w - 40) / 4f;
            glass(20, cy, w - 40, 38, 19, 0x16ffffff, 0x0cffffff, false);
            for (int i = 0; i < 4; i++) {
                float sx = 20 + i * sw;
                center(sl[i], sx + sw / 2, cy + 19, 12.5f, i == 0, i == 0 ? Theme.TEXT_PRIMARY : Theme.TEXT_SECONDARY, sw);
                hit(sx, cy, sw, 38, "oaSrc:" + sv[i], sl[i]);
            }
        } else if (quality) {
            Library.FileRef f = lib.now().fileAt(lib.activeFile);
            left("当前  ·  " + (f == null ? (lib.now().hasOnline() ? "在线音源" : "无本地音频") : f.details()),
                24, y - 4, 12f, false, Theme.TEXT_SECONDARY, w - 48);
            y += 18;
            // 3-up 横排音质卡片
            String[] tiers = {"HD", "无损", "Hi-Res"};
            String[] subs = {"256k+ 有损", "FLAC / ALAC", "24bit · 48k+"};
            float gap = 10f, tw = (w - 40 - gap * 2) / 3f;
            int acc = accent();
            for (int i = 0; i < 3; i++) {
                boolean active = lib.prefer == i + 1;
                float tx = 20 + i * (tw + gap);
                if (active) g.fill(tx, y, tw, 84, 18, acc);
                else glass(tx, y, tw, 84, 18, 0x1cffffff, 0x0effffff, false);
                int fg = active ? Theme.onAccent(acc) : Theme.TEXT_PRIMARY;
                int fgSub = active ? Spring.withAlpha(fg, 0.72f) : Theme.TEXT_SECONDARY;
                center(tiers[i], tx + tw / 2, y + 32, 16, true, fg, tw - 10);
                center(subs[i], tx + tw / 2, y + 56, 10.5f, false, fgSub, tw - 10);
                hit(tx, y, tw, 84, "tier:" + (i + 1), tiers[i]);
            }
            y += 102;
            glass(20, y, w - 40, 100, 18, Theme.SURFACE_CARD, 0x10141418, false);
            settingsRow(20, y, w - 40, "全局音源顺序", sourceOrderLabel(globalSourceOrder), "cycleSourceOrder", true, true);
            toggleRow(20, y + 50, w - 40, "弱网自动缓存播放", weakNetCacheFallback, "toggleWeakNetCache", false);
        } else if (pickPlaylist) {
            // 2 列 Bento 歌单选择网格
            upper = y; lower = h - foot - 10;
            int totalTiles = 1 + lib.playlists.size();
            int rows = (totalTiles + 1) / 2;
            sheetMax = Math.max(0, y + rows * 84 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
            float base = y - Math.min(sheetMax, sheetScroll);
            float gap = 10f, tw = (w - 40 - gap) / 2f;
            bentoTile(20, base, tw, 74, PLUS, "新建歌单", "创建并自动加入", 0x20ffffff, "newPlaylist", true);
            for (int i = 0; i < lib.playlists.size(); i++) {
                Playlist p = lib.playlists.get(i);
                int slot = i + 1;
                float tx = 20 + (slot % 2) * (tw + gap);
                float ty = base + (slot / 2) * 84;
                boolean has = pendingPickSongIdx >= 0 && p.songIds.contains(pendingPickSongIdx);
                bentoTile(tx, ty, tw, 74, has ? CHECK : LIB, p.name, p.songIds.size() + " 首歌曲",
                    has ? 0x2effffff : 0x1cffffff, "pickPl:" + p.id, false);
            }
            g.restore(); upper = 0; lower = h;
        } else if (settings) {
            drawSettingsBody(y, foot);
        } else if (downloads) {
            drawDownloadsBody(y, foot);
        } else if (extPlaylist && activeExtPlaylist != null) {
            RemotePlaylist rp = activeExtPlaylist;
            left(rp.badge() + "  ·  " + (extTracksLoading ? "加载中…" : rp.tracks.size() + " 首"), 24, y - 6, 12, false, Theme.TEXT_SECONDARY, w - 48);
            y += 14;
            float bw = (w - 50) / 2f;
            button(20, y, bw, "播放全部", "extPlayAll", true);
            button(30 + bw, y, bw, "下载整张歌单", "extDownload", false);
            y += 56;
            upper = y; lower = h - foot - 10;
            sheetMax = Math.max(0, y + rp.tracks.size() * 66 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
            float base = y - Math.min(sheetMax, sheetScroll);
            if (extTracksLoading) center("正在同步歌单曲目…", w / 2, base + 48, 13.5f, false, Theme.TEXT_SECONDARY, w - 44);
            else if (rp.tracks.isEmpty()) center("歌单暂无可读取曲目", w / 2, base + 48, 13.5f, false, Theme.TEXT_SECONDARY, w - 44);
            else for (int i = 0; i < rp.tracks.size(); i++) onlineRow(rp.tracks.get(i), "extTrack:" + i, base + 66 * i, i < rp.tracks.size() - 1);
            g.restore(); upper = 0; lower = h;
        } else if (custom || queue) {
            left(custom ? "勾选显示在首页的推荐卡片（至少 1 张）" : items.size() + " 首可播放歌曲", 24, y - 4, 12, false, Theme.TEXT_SECONDARY, w - 48);
            y += 16; upper = y; lower = h - foot - 10; sheetMax = Math.max(0, y + items.size() * 66 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0); y -= Math.min(sheetMax, sheetScroll);
            int start = Math.max(0, (int) ((upper - y) / 66));
            for (int i = start; i < items.size() && y + 66 * i < lower; i++) {
                row(items.get(i), y + 66 * i, custom ? "choose" : "queued", custom, i < items.size() - 1);
            }
            g.restore(); upper = 0; lower = h;
        } else if (playlistView && activePl != null) {
            button(20, y, w - 40, "播放全部  ·  " + items.size() + " 首", "playPlaylist", true);
            y += 54;
            float bw = (w - 50) / 2f;
            button(20, y, bw, "重命名", "renamePlaylist", false);
            button(30 + bw, y, bw, "删除歌单", "deletePlaylist", false);
            y += 56;
            upper = y; lower = h - foot - 10; sheetMax = Math.max(0, y + items.size() * 66 - lower);
            g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0); y -= Math.min(sheetMax, sheetScroll);
            for (int i = 0; i < items.size(); i++) row(items.get(i), y + 66 * i, "plRow", false, i < items.size() - 1);
            if (items.isEmpty()) center("歌单为空，去搜索页添加歌曲", w / 2, y + 38, 13, false, Theme.TEXT_TERTIARY, w - 44);
            g.restore(); upper = 0; lower = h;
        } else {
            // 统一「＋」添加中心：2×2 Bento 网格 + 2-up CSV + 2 行 Inset Grouped 入口
            float gap = 10f, tw = (w - 40 - gap) / 2f;
            bentoTile(20, y, tw, 88, MUSIC, "本地音频", "多选导入设备文件", 0x20ffffff, "audio", true);
            bentoTile(20 + tw + gap, y, tw, 88, PLUS, "歌单下载", "链接 / 自动转码", 0x22ffffff, "playlist", false);
            y += 98;
            bentoTile(20, y, tw, 88, LIB, "解密 NCM", "批量还原音频", 0x22ffffff, "ncm", false);
            bentoTile(20 + tw + gap, y, tw, 88, STAR, "新建歌单", "创建自建合集", 0x22ffffff, "newPlaylist", false);
            y += 98;
            quickTile(20, y, tw, 58, LIST, "网易云 CSV", 0xffd08898, "netease");
            quickTile(20 + tw + gap, y, tw, 58, LIST, "QQ 音乐 CSV", 0xff7cc8a8, "qq");
            y += 70;
            glass(20, y, w - 40, 100, 18, Theme.SURFACE_CARD, 0x10141418, false);
            settingsRow(20, y, w - 40, "双平台账号与登录", neteaseBound || qqBound ? "已绑定" : "未绑定", "accounts", true, true);
            int dqActive = downloadQueue.activeCount();
            int dqFail = downloadQueue.failedCount();
            String qStat = dqActive > 0 ? dqActive + " 进行中" : (dqFail > 0 ? dqFail + " 项失败" : downloadQueue.items.size() + " 项记录");
            settingsRow(20, y + 50, w - 40, "下载任务队列", qStat, "downloads", false, true);
        }
        g.restore();
    }

    private void drawSettingsBody(float y, float foot) {
        upper = y; lower = h - foot - 10;
        float contentH = 856f;
        sheetMax = Math.max(0, y + contentH - lower);
        g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
        float cy = y - Math.min(sheetMax, sheetScroll);

        // 外观强调色（3-up 内联切换）
        left("外观与强调色", 26, cy + 10, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 24;
        float gap = 8f, sw = (w - 40 - gap * 2) / 3f;
        int acc = accent();
        for (int i = 0; i < 3; i++) {
            boolean chosen = accentMode == i;
            float sx = 20 + i * (sw + gap);
            if (chosen) g.fill(sx, cy, sw, 40, 14, acc);
            else glass(sx, cy, sw, 40, 14, Theme.SURFACE_CARD, 0x10141418, false);
            center(Theme.ACCENT_LABELS[i], sx + sw / 2, cy + 20, 12.5f, chosen, chosen ? Theme.onAccent(acc) : Theme.TEXT_PRIMARY, sw - 6);
            hit(sx, cy, sw, 40, "accent:" + i, Theme.ACCENT_LABELS[i]);
        }
        cy += 58;

        // 账号与同步
        left("账号与同步", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 150, 18, Theme.SURFACE_CARD, 0x10141418, false);
        settingsRow(20, cy, w - 40, "网易云音乐", neteaseBadge, "accounts", true, true);
        settingsRow(20, cy + 50, w - 40, "QQ 音乐", qqBadge, "accounts", true, true);
        toggleRow(20, cy + 100, w - 40, "自动同步外部歌单", autoSyncPlaylists, "toggleAutoSync", false);
        cy += 168;

        // 播放与音频
        left("播放与音频", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 200, 18, Theme.SURFACE_CARD, 0x10141418, false);
        String[] tierNames = {"", "HD", "无损", "Hi-Res"};
        settingsRow(20, cy, w - 40, "音质偏好", tierNames[Math.max(1, Math.min(3, lib.prefer))], "quality", true, true);
        settingsRow(20, cy + 50, w - 40, "全局音源顺序", sourceOrderLabel(globalSourceOrder), "cycleSourceOrder", true, true);
        toggleRow(20, cy + 100, w - 40, "弱网自动缓存回退", weakNetCacheFallback, "toggleWeakNetCache", true);
        toggleRow(20, cy + 150, w - 40, "齿轮触觉反馈", hapticsEnabled, "toggleHaptics", false);
        cy += 218;

        // 下载与缓存
        left("下载与转码", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 200, 18, Theme.SURFACE_CARD, 0x10141418, false);
        int qAct = downloadQueue.activeCount(), qFail = downloadQueue.failedCount();
        settingsRow(20, cy, w - 40, "下载任务队列", qAct > 0 ? qAct + " 进行中" : (qFail > 0 ? qFail + " 失败" : downloadQueue.items.size() + " 项"), "downloads", true, true);
        settingsRow(20, cy + 50, w - 40, "默认音质 / 格式", defaultQualityLabel + " · " + defaultFormatLabel, "playlist", true, true);
        toggleRow(20, cy + 100, w - 40, "下载自动解密 NCM", defaultAutoNcm, "toggleAutoNcm", true);
        settingsRow(20, cy + 150, w - 40, "清理在线临时缓存", cacheSizeText, "clearCache", false, true);
        cy += 218;

        // 资料库与备份
        left("资料库与备份", 26, cy + 8, 12, true, Theme.TEXT_TERTIARY, w - 52);
        cy += 22;
        glass(20, cy, w - 40, 150, 18, Theme.SURFACE_CARD, 0x10141418, false);
        settingsRow(20, cy, w - 40, "导出收藏与歌单 (JSON)", "不含凭证", "backupExport", true, true);
        settingsRow(20, cy + 50, w - 40, "导入 / 恢复备份", "增量合并", "backupImport", true, true);
        settingsRow(20, cy + 100, w - 40, "清空播放历史", lib.history.size() + " 条", "clearHistory", false, true);
        cy += 168;

        center("ShangyinMusic  0.5.0  ·  " + backupStatusText, w / 2, cy + 10, 11.5f, false, Theme.TEXT_TERTIARY, w - 40);
        g.restore(); upper = 0; lower = h;
    }

    private void drawDownloadsBody(float y, float foot) {
        int active = downloadQueue.activeCount();
        int done = downloadQueue.doneCount();
        int fail = downloadQueue.failedCount();
        left("进行中 " + active + "  ·  已完成 " + done + "  ·  失败 " + fail, 24, y - 6, 12, false, Theme.TEXT_SECONDARY, w - 48);
        y += 14;
        float gap = 8f, bw = (w - 40 - gap * 2) / 3f;
        quickTile(20, y, bw, 56, downloadPaused ? PLAY : PAUSE, downloadPaused ? "全部继续" : "暂停队列", Theme.TEXT_PRIMARY, "pauseDownload");
        quickTile(20 + bw + gap, y, bw, 56, REPEAT, "重试失败", fail > 0 ? accent() : Theme.TEXT_TERTIARY, "dlRetryAll");
        quickTile(20 + (bw + gap) * 2, y, bw, 56, X, "清已完成", Theme.TEXT_SECONDARY, "dlClearDone");
        y += 70;

        List<DownloadQueue.Task> list = downloadQueue.snapshot();
        upper = y; lower = h - foot - 10;
        sheetMax = Math.max(0, y + list.size() * 68 - lower);
        g.save(); g.clip(0, y, w, Math.max(1, lower - y), 0);
        float base = y - Math.min(sheetMax, sheetScroll);
        if (list.isEmpty()) {
            center("暂无下载任务", w / 2, base + 48, 15, true, Theme.TEXT_SECONDARY, w - 44);
            center("前往「资料库 → ＋ → 歌单下载」添加任务", w / 2, base + 78, 12, false, Theme.TEXT_TERTIARY, w - 44);
        } else {
            int acc = accent();
            for (int i = 0; i < list.size(); i++) {
                DownloadQueue.Task t = list.get(i);
                float ty = base + i * 68f;
                if (ty > lower || ty + 68 < upper) continue;
                left(t.title, 24, ty + 20, 14.5f, true, Theme.TEXT_PRIMARY, w - 126);
                String meta = (t.artist.isEmpty() ? "" : t.artist + "  ·  ") + t.stateLabel() + (t.message.isEmpty() ? "" : "  ·  " + t.message);
                int mc = t.state == DownloadQueue.FAILED ? Theme.DANGER : t.state == DownloadQueue.DONE ? Theme.SUCCESS : Theme.TEXT_SECONDARY;
                left(meta, 24, ty + 40, 11.5f, false, mc, w - 126);
                // 单曲进度条
                g.fill(24, ty + 54, w - 126, 2.5f, 1.25f, 0x1cffffff);
                float prog = t.state == DownloadQueue.DONE ? 1f : t.progress / 100f;
                if (prog > 0f) g.fill(24, ty + 54, (w - 126) * prog, 2.5f, 1.25f, t.state == DownloadQueue.DONE ? Theme.SUCCESS : acc);
                String actionLabel = t.state == DownloadQueue.FAILED || t.state == DownloadQueue.CANCELLED ? "重试"
                    : (t.state == DownloadQueue.PAUSED ? "继续" : (t.state == DownloadQueue.DONE ? "移除" : "暂停"));
                center(actionLabel, w - 48, ty + 32, 12.5f, true,
                    t.state == DownloadQueue.FAILED ? acc : Theme.TEXT_SECONDARY, 56);
                hit(w - 82, ty + 6, 62, 52, "dlTask:" + t.id, actionLabel);
                if (i < list.size() - 1) hairline(24, ty + 67.4f, w - 48);
            }
        }
        g.restore(); upper = 0; lower = h;
    }

    private static String sourceOrderLabel(int order) {
        switch (order) {
            case 1: case Library.NETEASE: return "网易云优先";
            case 2: case Library.QQ: return "QQ 优先";
            case 3: case Library.LOCAL: return "仅本地";
            default: return "自动切换";
        }
    }
}
