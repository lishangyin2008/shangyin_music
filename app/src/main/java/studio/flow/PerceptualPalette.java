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
    static final Swatch NEUTRAL = new Swatch(0xff202a3a, Theme.SILVER, 0xff495974);
    static final int GRID = 9;

    static Swatch fromPixels(int[] argb) {
        if (argb == null || argb.length == 0) return NEUTRAL;
        // Cluster neighbouring hues, including both sides of 0°. Give area
        // more influence than saturation so a small logo cannot tint a record.
        float[] weight = new float[12], hueSum = new float[12], saturation = new float[12];
        float[] hsl = new float[3];
        int visible = 0;
        for (int c : argb) {
            if ((c >>> 24) < 128) continue;
            visible++;
            rgbToHsl(c, hsl);
            float chroma = hsl[1] * (1 - Math.abs(hsl[2] * 2 - 1));
            if (chroma < .065f) continue;
            float amount = Math.min(1, chroma * 3);
            int bin = Math.round(hsl[0] / 30) % 12;
            float delta = hsl[0] - bin * 30;
            if (delta > 180) delta -= 360;
            weight[bin] += amount;
            hueSum[bin] += delta * amount;
            saturation[bin] += hsl[1] * amount;
        }
        float best = 0, hue = 0, sat = 0;
        for (int i = 0; i < 12; i++) {
            int left = (i + 11) % 12, right = (i + 1) % 12;
            float sum = weight[i] + .6f * (weight[left] + weight[right]);
            if (sum <= best) continue;
            best = sum;
            hue = i * 30 + (hueSum[i] + .6f * (hueSum[left] + hueSum[right]
                + 30 * (weight[right] - weight[left]))) / sum;
            sat = (saturation[i] + .6f * (saturation[left] + saturation[right])) / sum;
        }
        if (best == 0 || best < visible * .06f) return NEUTRAL;
        hue = (hue + 360) % 360;
        sat = Spring.clamp(sat, .20f, .65f);
        // Keep a blue-black floor and cap green/yellow as well as red/blue.
        int ambient = capped(hue, sat * .87f, .235f, .044);
        int glow = capped(hue, sat * .93f, .405f, .115);
        int accent = hslToRgb(hue, Math.min(.60f, sat + .08f), .82f);
        return new Swatch(ambient, accent, glow);
    }

    private static int capped(float hue, float sat, float light, double limit) {
        int c;
        do {
            c = Spring.lerpColor(0xff101824, hslToRgb(hue, sat, light), .86f);
            light -= .01f;
        } while (luminance(c) > limit && light > .05f);
        return c;
    }

    private static double linear(int value) {
        double v = (value & 255) / 255.0;
        return v <= .04045 ? v / 12.92 : Math.pow((v + .055) / 1.055, 2.4);
    }

    static double luminance(int c) {
        return .2126 * linear(c >> 16) + .7152 * linear(c >> 8) + .0722 * linear(c);
    }

    static float[] rgbToHsl(int argb) {
        float[] result = new float[3];
        rgbToHsl(argb, result);
        return result;
    }

    private static void rgbToHsl(int argb, float[] result) {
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
        result[0] = h; result[1] = s; result[2] = l;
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
