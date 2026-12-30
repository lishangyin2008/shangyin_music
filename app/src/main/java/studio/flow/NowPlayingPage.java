package studio.flow;

import static studio.flow.Icons.*;
import static studio.flow.Theme.*;

/** Shared playback controls. Layout and visibility are owned by each orientation. */
final class NowPlayingPage {
    static void progress(Studio u, float left, float end, int previewMs, boolean wide) {
        float width = end - left, y = u.seekY;
        float radius = 2 + (wide ? 2 : 2.4f) * u.seekMix;
        boolean preview = previewMs >= 0 && u.length > 0;
        float x = left + width * Spring.clamp(u.position / (float)Math.max(1, u.length), 0, 1);
        u.g.fill(left, y-radius, width, 2*radius, radius, 0x38ffffff);
        float target = preview ? left + width * Spring.clamp(previewMs / (float)u.length, 0, 1) : x;
        // Solid to the earlier point. Dashes always connect the actual knob to the target ring.
        u.g.fill(left, y-radius, Math.min(x, target)-left, 2*radius, radius, PROGRESS);
        if (preview) {
            float last = Math.max(target, x);
            for (float d = Math.min(target, x); d < last; d += 8)
                u.g.fill(d, y-radius, Math.min(5, last-d), 2*radius, radius, SEEK_PREVIEW);
            u.g.edge(target-6, y-6, 12, 12, 6, 1.5f, PLAYER_IDLE);
        }
        float knob = preview ? 4 : wide ? 6 : 5 + 4 * u.seekMix;
        u.g.fill(x-knob, y-knob, 2*knob, 2*knob, knob, PROGRESS);
        float ty = y + (wide ? 17 : 20), font = wide ? 11 : 11.5f;
        int color = wide ? TEXT_SECONDARY : TEXT_TERTIARY;
        u.left(Library.clock(u.position), left, ty, font, false, color, wide ? 64 : 70);
        u.right(Library.clock(preview ? previewMs : u.length), end, ty, font, preview,
                preview ? PLAYER_IDLE : color, wide ? 64 : 70);
    }

    private static int state(Studio u, float x, float y, boolean on) {
        if (on) u.g.fill(x-2, y+15, 4, 4, 2, PLAYER_SELECTED);
        return on ? PLAYER_SELECTED : PLAYER_IDLE;
    }

    static void mode(Studio u, float x, float y, float size) {
        float scale = u.sound.reduceMotion ? 1 : u.pressFactor("mode");
        u.g.save();
        u.g.scale(scale, scale, x, y);
        int color = state(u, x, y, u.lib.mode != 0);
        u.icon(u.lib.mode == 2 ? SHUFFLE : REPEAT, x, y, size, 1.85f, color);
        if (u.lib.mode == 1) u.center("1", x, y, 8.5f, true, color, 10);
        u.g.restore();
    }

    static void together(Studio u, float y) {
        float sw = 42, x = u.w - 36 - sw;
        u.glass(20, y, u.w - 40, 56, 18, SURFACE_CARD, 0x0c141418, false);
        u.left("一起听", 36, y+17, 15, true, TEXT_PRIMARY, x-46);
        u.left("两颗心终会同频。", 36, y+38, 12, false, TEXT_SECONDARY, x-46);
        if (u.togetherPending) {
            u.right("取消切换", u.w-36, y+28, 13, true, PLAYER_SELECTED, 64);
        } else {
            u.g.fill(x, y+16, sw, 24, 12, u.together ? PLAYER_SELECTED : 0x30ffffff);
            u.g.fill(x + (u.together ? 21 : 3), y+19, 18, 18, 9,
                    u.together ? BG_ELEVATED : PLAYER_IDLE);
        }
        String action = u.togetherPending ? "取消切换" : u.together ? "关闭" : "开启";
        u.hit(20, y, u.w-40, 56, "together", action + "一起听");
    }

    static void toolbar(Studio u, boolean interactive) {
        float y = u.nav + 30, seg = (u.w - 60) / 4;
        u.glass(30, y - 24, u.w - 60, 48, 24, SURFACE_GLASS_TOP, SURFACE_GLASS_BOT, true);
        mode(u, 30 + seg * .5f, y, 19);
        float lyrics = 30 + seg * 1.5f, eq = 30 + seg * 2.5f;
        u.center("词", lyrics, y, 14, true, state(u, lyrics, y, u.lyricsOpen), seg);
        int eqColor = state(u, eq, y, u.sound.eq);
        for (int j = -2; j <= 2; j++) {
            float h = j == 0 ? 22 : Math.abs(j) == 1 ? 13 : 7;
            u.g.fill(eq + j * 4 - 1, y - h / 2, 2, h, 1, eqColor);
        }
        float queue = 30 + seg * 3.5f;
        u.icon(LIST, queue, y, 18, 1.85f, state(u, queue, y, "queue".equals(u.sheet)));
        if (interactive) {
            u.hit(30, y - 24, seg, 48, "mode", "播放模式");
            u.hit(30 + seg, y - 24, seg, 48, "toggleLyrics", "歌词");
            u.hit(30 + seg * 2, y - 24, seg, 48, "sound", "听感与输出");
            u.hit(30 + seg * 3, y - 24, seg, 48, "queue", "播放队列");
        }
    }
}
