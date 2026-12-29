package studio.flow;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 纯 Java 8 音频处理数学模型（0.12.0）：
 * - RBJ Audio EQ Cookbook 双二阶（Biquad）参数均衡滤波器频率响应计算（Peak / LowShelf / HighShelf）；
 * - 标准 AutoEq 参数均衡预设（.txt）安全解析；
 * - 增益余量（Headroom）与交叉馈送（Crossfeed）边界保护。
 * 不宣称任何未经设备实测的 bit-perfect 输出。
 */
final class AudioDsp {
    enum FilterType { PEAK, LOW_SHELF, HIGH_SHELF }

    static final class Filter {
        final FilterType type;
        final float freqHz;
        final float gainDb;
        final float q;

        Filter(FilterType type, float freqHz, float gainDb, float q) {
            this.type = type == null ? FilterType.PEAK : type;
            this.freqHz = Math.max(20f, Math.min(20000f, freqHz));
            this.gainDb = Math.max(-18f, Math.min(18f, gainDb));
            this.q = Math.max(0.2f, Math.min(12f, q));
        }

        /** 计算双二阶滤波器在目标频率 hz（采样率 sr）下的精确幅频响应（dB）。 */
        double responseDb(double hz, double sr) {
            if (Math.abs(gainDb) < 1e-4) return 0.0;
            double f0 = Math.max(20.0, Math.min(sr * 0.45, freqHz));
            double f = Math.max(10.0, Math.min(sr * 0.49, hz));
            double A = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * f0 / sr;
            double cosW0 = Math.cos(w0);
            double sinW0 = Math.sin(w0);
            double alpha = sinW0 / (2.0 * q);
            double b0, b1, b2, a0, a1, a2;
            switch (type) {
                case LOW_SHELF: {
                    double twoSqrtAAlpha = 2.0 * Math.sqrt(A) * alpha;
                    b0 = A * ((A + 1) - (A - 1) * cosW0 + twoSqrtAAlpha);
                    b1 = 2 * A * ((A - 1) - (A + 1) * cosW0);
                    b2 = A * ((A + 1) - (A - 1) * cosW0 - twoSqrtAAlpha);
                    a0 = (A + 1) + (A - 1) * cosW0 + twoSqrtAAlpha;
                    a1 = -2 * ((A - 1) + (A + 1) * cosW0);
                    a2 = (A + 1) + (A - 1) * cosW0 - twoSqrtAAlpha;
                    break;
                }
                case HIGH_SHELF: {
                    double twoSqrtAAlpha = 2.0 * Math.sqrt(A) * alpha;
                    b0 = A * ((A + 1) + (A - 1) * cosW0 + twoSqrtAAlpha);
                    b1 = -2 * A * ((A - 1) + (A + 1) * cosW0);
                    b2 = A * ((A + 1) + (A - 1) * cosW0 - twoSqrtAAlpha);
                    a0 = (A + 1) - (A - 1) * cosW0 + twoSqrtAAlpha;
                    a1 = 2 * ((A - 1) - (A + 1) * cosW0);
                    a2 = (A + 1) - (A - 1) * cosW0 - twoSqrtAAlpha;
                    break;
                }
                default: { // PEAK
                    b0 = 1 + alpha * A;
                    b1 = -2 * cosW0;
                    b2 = 1 - alpha * A;
                    a0 = 1 + alpha / A;
                    a1 = -2 * cosW0;
                    a2 = 1 - alpha / A;
                    break;
                }
            }
            b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0;
            double w = 2.0 * Math.PI * f / sr;
            double c1 = Math.cos(-w), s1 = Math.sin(-w);
            double c2 = Math.cos(-2 * w), s2 = Math.sin(-2 * w);
            double numR = b0 + b1 * c1 + b2 * c2;
            double numI = b1 * s1 + b2 * s2;
            double denR = 1 + a1 * c1 + a2 * c2;
            double denI = a1 * s1 + a2 * s2;
            double mag2 = (numR * numR + numI * numI) / Math.max(1e-18, denR * denR + denI * denI);
            return 10.0 * Math.log10(Math.max(1e-12, mag2));
        }
    }

    static final class AutoEqPreset {
        final String name;
        final float preampDb;
        final List<Filter> filters;
        AutoEqPreset(String name, float preampDb, List<Filter> filters) {
            this.name = name == null ? "AutoEq" : name;
            this.preampDb = Math.max(-18f, Math.min(6f, preampDb));
            this.filters = filters;
        }
    }

    private static final Pattern PREAMP_PAT = Pattern.compile("(?i)^\\s*Preamp\\s*:\\s*([+-]?\\d+(?:\\.\\d+)?)\\s*dB");
    private static final Pattern FILTER_PAT = Pattern.compile(
        "(?i)^\\s*Filter\\s+\\d+\\s*:\\s*ON\\s+(PK|LSC?|HSC?)\\s+Fc\\s+(\\d+(?:\\.\\d+)?)\\s*Hz\\s+Gain\\s+([+-]?\\d+(?:\\.\\d+)?)\\s*dB\\s+Q\\s+(\\d+(?:\\.\\d+)?)");

    private AudioDsp() {}

    /** 解析 EqualizerAPO / AutoEq 标准 .txt 参数均衡预设（最多 16 段）。 */
    static AutoEqPreset parseAutoEq(String name, String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return new AutoEqPreset(name, 0f, new ArrayList<>());
        }
        float preamp = 0f;
        ArrayList<Filter> filters = new ArrayList<>();
        String[] lines = rawText.split("\\r?\\n");
        for (String line : lines) {
            Matcher pm = PREAMP_PAT.matcher(line);
            if (pm.find()) {
                try { preamp = Float.parseFloat(pm.group(1)); } catch (NumberFormatException ignored) {}
                continue;
            }
            if (filters.size() >= 16) continue;
            Matcher fm = FILTER_PAT.matcher(line);
            if (fm.find()) {
                String code = fm.group(1).toUpperCase();
                FilterType type = code.startsWith("LS") ? FilterType.LOW_SHELF
                    : code.startsWith("HS") ? FilterType.HIGH_SHELF : FilterType.PEAK;
                try {
                    float fc = Float.parseFloat(fm.group(2));
                    float gain = Float.parseFloat(fm.group(3));
                    float q = Float.parseFloat(fm.group(4));
                    filters.add(new Filter(type, fc, gain, q));
                } catch (NumberFormatException ignored) {}
            }
        }
        return new AutoEqPreset(name, preamp, filters);
    }

    /** 计算推荐的防削波增益余量（负 dB），保证任意采样频点峰值不破音。 */
    static float safeHeadroomDb(SoundProfile p) {
        if (p == null || p.bypass || !p.headroom) return 0f;
        double peak = 0.0;
        for (int i = 0; i < 30; i++) {
            double hz = 25.0 * Math.pow(2.0, i / 3.0);
            peak = Math.max(peak, p.response((float) hz));
        }
        return (float) -Math.min(18.0, Math.max(0.0, peak + 0.5));
    }

    /** 交叉馈送（Crossfeed 0–100%）左右声道安全混合系数，确保单声道总响度不超过 1.0。 */
    static float crossfeedBleed(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        return clamped / 100f * 0.35f;
    }

    /** 计算左右声道经平衡与交叉馈送后的安全输出增益（0..1）。 */
    static float channelGain(int balance, int crossfeedPercent, boolean left) {
        float bal = 1f - Math.max(0, (left ? balance : -balance)) / 100f;
        float bleed = crossfeedBleed(crossfeedPercent);
        return Math.max(0f, Math.min(1f, bal * (1f - bleed * 0.35f)));
    }
}
