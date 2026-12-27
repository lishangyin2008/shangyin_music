package studio.flow;

/** High contrast glass surfaces; accent follows the current cover. */
final class Theme {
    // 强调色预设（存储在 Prefs 中）
    static final int ACCENT_COVER = 0;   // 跟随当前封面动态取色（默认）
    static final int ACCENT_CORAL = 1;   // Apple Music 经典珊瑚红
    static final int ACCENT_SILVER = 2;  // 极简银白

    static final String[] ACCENT_LABELS = {"跟随封面", "珊瑚红", "极简银白"};

    // 中性深炭黑与更通透的烟熏液态玻璃（让封面环境光柔和穿透，高对比度易读）
    static final int BG_VOID = 0xff09090b;
    static final int BG_ELEVATED = 0xff121216;
    static final int SURFACE_CARD = 0x18ffffff;      // 分组卡片底（轻薄透气）
    static final int SURFACE_CARD_HI = 0x24ffffff;
    static final int SURFACE_GLASS_TOP = 0x5c2a2e3a; // 更通透液态玻璃悬浮栏（~36% 不透明）
    static final int SURFACE_GLASS_BOT = 0x7212141e; // (~45% 不透明)
    static final int SHEET_GLASS_TOP = 0xde161822;   // 弹层厚磨砂玻璃（透出氛围色且不干扰文字阅读）
    static final int SHEET_GLASS_BOT = 0xed0c0d15;   // (~93% 底部渐暗保障高对比)
    static final int HAIRLINE = 0x1cffffff;          // 极细分割线 / 玻璃棱边
    static final int HAIRLINE_TOP = 0x86ffffff;      // 折射高光顶边
    static final int HAIRLINE_BOT = 0x26dbe8ff;      // 冷雾底边反光

    static final int TEXT_PRIMARY = 0xfff5f5f7;
    static final int TEXT_SECONDARY = 0xffb6b8c3;
    static final int TEXT_TERTIARY = 0xff999ca9;
    static final int DANGER = 0xffff4f64;
    static final int SUCCESS = 0xff34d399;

    // 封面对应低饱和深环境色与柔和强调色（避免廉价荧光蓝）
    static final int[] AMBIENT = {0xff244465, 0xff66202f, 0xff24473e, 0xff393449};
    static final int[] COVER_ACCENT = {0xffbfe3ff, 0xffff5c6c, 0xffabeddb, 0xffdfd0ff};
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
