package studio.flow;

import java.util.*;

/**
 * 歌单下载音质、输出格式与请求回退策略（纯 Java 8，可独立单测）。
 */
final class DownloadOptions {
    enum Quality {
        STANDARD("standard", "标准 · 128k MP3", 128),
        EXHIGH("exhigh", "极高 · 320k MP3", 320),
        LOSSLESS("lossless", "无损 · FLAC", 320),
        HIRES("hires", "Hi-Res · 高解析无损", 320),
        JYEFFECT("jyeffect", "高清臻音 · Spatial", 320),
        JYMASTER("jymaster", "超清母带 · Master", 320);

        final String apiLevel;
        final String label;
        final int targetMp3Kbps;

        Quality(String apiLevel, String label, int targetMp3Kbps) {
            this.apiLevel = apiLevel;
            this.label = label;
            this.targetMp3Kbps = targetMp3Kbps;
        }

        boolean isLosslessOrAbove() {
            return ordinal() >= LOSSLESS.ordinal();
        }

        static Quality fromKey(String key) {
            if (key != null) {
                for (Quality q : values()) if (q.apiLevel.equalsIgnoreCase(key)) return q;
            }
            return EXHIGH;
        }

        static String[] labels() {
            Quality[] vals = values();
            String[] out = new String[vals.length];
            for (int i = 0; i < vals.length; i++) out[i] = vals[i].label;
            return out;
        }
    }

    enum Format {
        ORIGINAL("original", "原格式（推荐 · 零损耗）", ""),
        MP3("mp3", "MP3（随身听通用）", "mp3"),
        M4A("m4a", "M4A（AAC 高效）", "m4a"),
        FLAC("flac", "FLAC（无损直出）", "flac"),
        WAV("wav", "WAV（无损 PCM）", "wav");

        final String key;
        final String label;
        final String ext;

        Format(String key, String label, String ext) {
            this.key = key;
            this.label = label;
            this.ext = ext;
        }

        static Format fromKey(String key) {
            if (key != null) {
                for (Format f : values()) if (f.key.equalsIgnoreCase(key)) return f;
            }
            return ORIGINAL;
        }

        static String[] labels() {
            Format[] vals = values();
            String[] out = new String[vals.length];
            for (int i = 0; i < vals.length; i++) out[i] = vals[i].label;
            return out;
        }
    }

    static final class RequestSpec {
        final String level;
        final String encodeType;

        RequestSpec(String level, String encodeType) {
            this.level = level;
            this.encodeType = encodeType;
        }
    }

    private static final Quality[] DESC_ORDER = {
        Quality.JYMASTER, Quality.JYEFFECT, Quality.HIRES, Quality.LOSSLESS, Quality.EXHIGH, Quality.STANDARD
    };

    private DownloadOptions() {}

    /**
     * 按用户目标音质与输出格式生成网易云播放地址请求序列（严格从目标档位向下回退）。
     * - 输出 MP3：优先直接向服务端请求 mp3 编码避免重复有损转码；若仅提供 FLAC/M4A 等再自动转码。
     * - 输出 FLAC：优先请求 flac 编码（若仅存在有损源会标记回退并诚实保留原格式，绝不假升无损）。
     * - 输出 M4A/WAV/原格式：按目标音质请求最佳原生流（无损及以上优先 flac）。
     */
    static List<RequestSpec> requestPlan(Quality targetQuality, Format targetFormat) {
        if (targetQuality == null) targetQuality = Quality.EXHIGH;
        if (targetFormat == null) targetFormat = Format.ORIGINAL;

        ArrayList<RequestSpec> plan = new ArrayList<>();
        boolean started = false;

        if (targetFormat == Format.MP3) {
            if (targetQuality == Quality.STANDARD) {
                plan.add(new RequestSpec("standard", "mp3"));
            } else {
                // 先要原生 320k MP3（零损且最快），失败再回退 128k MP3，若平台仅给无损/其他格式则自动拉取并转码为 320k MP3
                plan.add(new RequestSpec("exhigh", "mp3"));
                plan.add(new RequestSpec("standard", "mp3"));
                if (targetQuality.isLosslessOrAbove()) {
                    plan.add(new RequestSpec(targetQuality.apiLevel, "flac"));
                    plan.add(new RequestSpec("lossless", "flac"));
                }
            }
            return plan;
        }

        if (targetFormat == Format.FLAC) {
            Quality start = targetQuality.isLosslessOrAbove() ? targetQuality : Quality.LOSSLESS;
            for (Quality q : DESC_ORDER) {
                if (q == start) started = true;
                if (!started) continue;
                plan.add(new RequestSpec(q.apiLevel, q.isLosslessOrAbove() ? "flac" : "mp3"));
            }
            return plan;
        }

        // ORIGINAL / M4A / WAV：从目标档位向下请求最佳可用音源
        for (Quality q : DESC_ORDER) {
            if (q == targetQuality) started = true;
            if (!started) continue;
            String enc = q.isLosslessOrAbove() ? "flac" : "mp3";
            plan.add(new RequestSpec(q.apiLevel, enc));
        }
        return plan;
    }

    /** 判断实际格式是否是有损编码。 */
    static boolean isLossyExt(String ext) {
        return "mp3".equals(ext) || "m4a".equals(ext) || "aac".equals(ext) || "ogg".equals(ext);
    }

    /** 友好展示网易云档位名称。 */
    static String levelLabel(String level) {
        if (level == null || level.isEmpty()) return "未知音质";
        switch (level.toLowerCase(Locale.ROOT)) {
            case "standard": return "标准 128k";
            case "higher": return "较高 192k";
            case "exhigh": return "极高 320k";
            case "lossless": return "无损 FLAC";
            case "hires": return "Hi-Res";
            case "jyeffect": return "高清臻音";
            case "sky": return "沉浸环绕";
            case "jymaster": return "超清母带";
            default: return level;
        }
    }

    /** 去重键：同时纳入曲目 ID 与目标格式，避免用户更换输出格式重下时被旧格式误跳过。 */
    static String dedupeKey(long trackId, Format format, Quality quality) {
        Format f = format == null ? Format.ORIGINAL : format;
        Quality q = quality == null ? Quality.EXHIGH : quality;
        return "netease:" + trackId + ":" + f.key + ":" + q.apiLevel;
    }
}
