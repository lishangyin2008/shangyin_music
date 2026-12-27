package studio.flow;

/**
 * ShangyinMusic 0.5 视觉令牌：克制烟熏液态玻璃 + 封面自适应强调色。
 * 设计原则：去除浮夸蓝白渐变与塑料白光条，以深炭黑底色、0.5dp 细棱边、
 * 高对比排印与封面主色营造耐看的高级质感。
 */
final class Theme {
    // 强调色预设（存储在 Prefs 中）
    static final int ACCENT_COVER = 0;   // 跟随当前封面动态取色（默认）
    static final int ACCENT_CORAL = 1;   // Apple Music 经典珊瑚红
    static final int ACCENT_SILVER = 2;  // 极简银白

    static final String[] ACCENT_LABELS = {"跟随封面", "珊瑚红", "极简银白"};

    // 中性深炭黑与烟熏灰阶（低饱和度、高阅读对比）
    static final int BG_VOID = 0xff09090b;
    static final int BG_ELEVATED = 0xff121216;
    static final int SURFACE_CARD = 0x1affffff;      // 分组卡片底
    static final int SURFACE_CARD_HI = 0x26ffffff;
    static final int SURFACE_GLASS_TOP = 0xd81c1c21; // 烟熏悬浮栏/弹层
    static final int SURFACE_GLASS_BOT = 0xe8101014;
    static final int HAIRLINE = 0x1effffff;          // 极细分割线 / 玻璃棱边
    static final int HAIRLINE_TOP = 0x30ffffff;
    static final int HAIRLINE_BOT = 0x0affffff;

    static final int TEXT_PRIMARY = 0xfff5f5f7;
    static final int TEXT_SECONDARY = 0xff9a9aa2;
    static final int TEXT_TERTIARY = 0xff6e6e77;
    static final int DANGER = 0xffff4f64;
    static final int SUCCESS = 0xff34d399;

    // 封面对应低饱和深环境色与柔和强调色（避免廉价荧光蓝）
    static final int[] AMBIENT = {0xff1e293b, 0xff33141c, 0xff182620, 0xff1c1c22};
    static final int[] COVER_ACCENT = {0xffe4e9f2, 0xffff5c6c, 0xffb8d4be, 0xffd8d6de};
    static final int[] COVER_GLOW = {0xff5c7fa8, 0xffc84b52, 0xff5a8068, 0xff6e6d7d};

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
