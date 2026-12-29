package studio.flow;

/**
 * 感知色彩提取与约束工具（纯 Java 8，零 Android 依赖）。
 * 参考 material-foundation/material-color-utilities（Apache 2.0）HCT 亮度/色度约束思路：
 * - 将采样 RGB 转为 HSL/感知明度空间；
 * - 生成适合深色液态玻璃背景的低饱和环境底色（Ambient）与可读高对比强调色（Accent）。
 */
final class PerceptualPalette {
    static final class Swatch {
        final int ambient;
        final int accent;
        final int glow;
        Swatch(int ambient, int accent, int glow) {
            this.ambient = ambient;
            this.accent = accent;
            this.glow = glow;
        }
    }

    private PerceptualPalette() {}

    /** 从一组采样 ARGB 像素计算受限深色主题配色（自动过滤极端黑/白/灰像素）。 */
    static Swatch fromPixels(int[] argb) {
        if (argb == null || argb.length == 0) {
            return new Swatch(Theme.AMBIENT[0], Theme.COVER_ACCENT[0], Theme.COVER_GLOW[0]);
        }
        double sinSum = 0, cosSum = 0, satSum = 0, wSum = 0;
        for (int c : argb) {
            int a = (c >>> 24) & 255;
            if (a < 128) continue;
            float[] hsl = rgbToHsl(c);
            // 抑制极暗/极亮/低饱和像素，优先保留主色相
            float chromaWeight = hsl[1] * (1f - Math.abs(hsl[2] * 2f - 1f));
            if (chromaWeight < 0.04f) continue;
            double rad = hsl[0] * Math.PI / 180.0;
            sinSum += Math.sin(rad) * chromaWeight;
            cosSum += Math.cos(rad) * chromaWeight;
            satSum += hsl[1] * chromaWeight;
            wSum += chromaWeight;
        }
        if (wSum < 0.01) {
            // 纯黑 / 黑白灰封面严格保持中性深炭灰与银白，严禁回退成紫色
            return new Swatch(0xff0f1014, Theme.SILVER, 0xff2b2c33);
        }
        float hue = (float) Math.toDegrees(Math.atan2(sinSum, cosSum));
        if (hue < 0) hue += 360f;
        float avgSat = (float) Math.max(0.18, Math.min(0.68, satSum / wSum));
        // 深色环境底：低明度 + 克制饱和度；高对比强调色：高明度保证 AA 对比
        int ambient = hslToRgb(hue, Math.min(0.46f, avgSat * 0.78f), 0.21f);
        int glow = hslToRgb(hue, Math.min(0.48f, avgSat * 0.72f), 0.42f);
        int accent = hslToRgb(hue, Math.min(0.62f, avgSat + 0.10f), 0.80f);
        return new Swatch(ambient, accent, glow);
    }

    static float[] rgbToHsl(int argb) {
        float r = ((argb >>> 16) & 255) / 255f;
        float g = ((argb >>> 8) & 255) / 255f;
        float b = (argb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float l = (max + min) * 0.5f;
        float d = max - min;
        float s = d == 0 ? 0 : d / (1f - Math.abs(2f * l - 1f));
        float h = 0;
        if (d > 1e-6f) {
            if (max == r) h = ((g - b) / d) % 6f;
            else if (max == g) h = (b - r) / d + 2f;
            else h = (r - g) / d + 4f;
            h *= 60f;
            if (h < 0) h += 360f;
        }
        return new float[]{h, s, l};
    }

    static int hslToRgb(float h, float s, float l) {
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = l - c * 0.5f;
        float r = 0, g = 0, b = 0;
        if (h < 60) { r = c; g = x; }
        else if (h < 120) { r = x; g = c; }
        else if (h < 180) { g = c; b = x; }
        else if (h < 240) { g = x; b = c; }
        else if (h < 300) { r = x; b = c; }
        else { r = c; b = x; }
        int ri = Math.max(0, Math.min(255, Math.round((r + m) * 255f)));
        int gi = Math.max(0, Math.min(255, Math.round((g + m) * 255f)));
        int bi = Math.max(0, Math.min(255, Math.round((b + m) * 255f)));
        return 0xff000000 | (ri << 16) | (gi << 8) | bi;
    }
}
