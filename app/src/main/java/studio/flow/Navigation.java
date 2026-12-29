package studio.flow;

import static studio.flow.Icons.*;

/** Shared dimensions for drawing, hit testing and drag interpolation. */
final class Navigation {
    static final float INSET=22;
    static final int COUNT=4;
    static float barTop(float h,float foot){return h-foot-70;}
    static float miniTop(float nav){return nav-71;}
    static float span(float w){return Math.max(1,w-2*INSET)/COUNT;}
    static float tabAt(float x,float width){
        return Spring.clamp((x-INSET)/span(width)-.5f,0,3);
    }
    static void header(Studio u,String name, boolean main) {
        float y = u.top + 30;
        int acc = u.accent();
        if (main) {
            u.wave(20, y, acc);
            u.left(Studio.BRAND, 48, y, 20.5f, true, Theme.TEXT_PRIMARY, u.w - 160);
        } else {
            u.left(name, 22, y, 28, true, Theme.TEXT_PRIMARY, u.w - 140);
        }

        // 右侧最边：统一的账号 / 设置中心入口（全部 4 页一致）
        float sx = u.w - 38;
        float ss = u.pressFactor("settings");
        u.g.save(); u.g.scale(ss, ss, sx, y);
        u.round(sx, y, 36);
        u.icon(USER, sx, y, 17, 1.75f, u.accountActive ? acc : Theme.TEXT_PRIMARY);
        if (u.accountActive) u.g.fill(sx + 10, y - 12, 6.5f, 6.5f, 3.25f, Theme.SUCCESS);
        u.g.restore();
        u.hit(sx - 22, y - 24, 44, 48, "settings", "设置与账号");

        // 首页：队列按钮；资料库：统一 ＋ 按钮（去掉第 3 个拥挤圆钮，唱片架和日历收敛到资料库与首页）
        if (main) {
            float qx = u.w - 82;
            float qs = u.pressFactor("queue");
            u.g.save(); u.g.scale(qs, qs, qx, y);
            u.round(qx, y, 36);
            u.icon(LIST, qx, y, 17, 1.8f, Theme.TEXT_PRIMARY);
            u.g.restore();
            u.hit(qx - 22, y - 24, 44, 48, "queue", "播放队列");
        } else if (u.tab == 2) {
            float px = u.w - 82;
            float ps = u.pressFactor("import");
            u.g.save(); u.g.scale(ps, ps, px, y);
            u.round(px, y, 36);
            u.icon(PLUS, px, y, 18, 2.0f, Theme.TEXT_PRIMARY);
            u.g.restore();
            u.hit(px - 22, y - 24, 44, 48, "import", "添加与导入");
        }
    }

}
