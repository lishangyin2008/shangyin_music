package studio.flow;

/** High contrast glass surfaces; accent follows the current cover. */
final class Theme {
    // 强调色预设（存储在 Prefs 中）
    static final int ACCENT_COVER = 0;   // 跟随当前封面动态取色（默认）
    static final int ACCENT_CORAL = 1;   // Apple Music 经典珊瑚红
    static final int ACCENT_SILVER = 2;  // 极简银白

    static final String[] ACCENT_LABELS = {"跟随封面", "珊瑚红", "极简银白"};

    // 中性深炭黑与 Apple 级克制烟熏液态玻璃（降低多余装饰色块，高对比易读）
    static final int BG_VOID = 0xff08090c;
    static final int BG_ELEVATED = 0xff111217;
    static final int SURFACE_CARD = 0x11ffffff;      // 分组卡片底（轻薄透气）
    static final int SURFACE_CARD_HI = 0x22ffffff;
    static final int SURFACE_GLASS_TOP = 0x2d2b3746;
    static final int SURFACE_GLASS_BOT = 0x4810131d;
    static final int SHEET_GLASS_TOP = 0xaa151824;
    static final int SHEET_GLASS_BOT = 0xd20a0c13;
    static final int HAIRLINE = 0x18ffffff;          // 极细分割线 / 玻璃棱边
    static final int HAIRLINE_TOP = 0x82ffffff;      // 折射高光顶边
    static final int HAIRLINE_BOT = 0x24dbe8ff;      // 冷雾底边反光

    static final int PROGRESS = 0xfff2f2f2;
    static final int SEEK_PREVIEW = 0x9ac5cad3;
    static final int PLAYER_SELECTED = 0xffffffff;
    static final int PLAYER_IDLE = 0xffc5cad3;
    static final int TEXT_PRIMARY = 0xfff5f5f7;
    static final int TEXT_SECONDARY = 0xffb8bac5;
    static final int TEXT_TERTIARY = 0xff9396a4;
    static final int DANGER = 0xffff4f64;
    static final int SUCCESS = 0xff34d399;

    // 封面对应低饱和深环境色与柔和强调色（参考 HCT 感知亮度约束，避免廉价荧光蓝）
    static final int[] AMBIENT = {0xff213c59, 0xff5a1e2b, 0xff1f4139, 0xff343045};
    static final int[] COVER_ACCENT = {0xffb7defd, 0xffff6978, 0xff9fe7d4, 0xffd7c8ff};
    static final int[] COVER_GLOW = {0xff54769c, 0xffbc464e, 0xff507861, 0xff67657a};

    static final int CORAL = 0xfffa2d48;
    static final int SILVER = 0xfff2f2f7;

    private Theme() {}

    static int accentFor(int mode, int artTone) {
        if (mode == ACCENT_CORAL) return CORAL;
        if (mode == ACCENT_SILVER) return SILVER;
        int idx = ((artTone % COVER_ACCENT.length) + COVER_ACCENT.length) % COVER_ACCENT.length;
        return COVER_ACCENT[idx];
    }

    /** 深色背景按钮文字自动保证高对比度。 */
    static int onAccent(int accent) {
        int r = (accent >>> 16) & 255;
        int g = (accent >>> 8) & 255;
        int b = accent & 255;
        double lum = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return lum > 165 ? 0xff0d0d11 : 0xfffafafc;
    }

    static String accentLabel(int mode) {
        return mode >= 0 && mode < ACCENT_LABELS.length ? ACCENT_LABELS[mode] : ACCENT_LABELS[0];
    }
}
