package studio.flow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 纯 Java LRC 歌词解析器与二分时间定位（零 Android 依赖，供全屏歌词视图与桌面测试共用）。
 */
final class Lyrics {
    private static final Pattern TAG_TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");
    private static final int MAX_CACHE = 48;

    private static final Map<String, Sheet> CACHE = Collections.synchronizedMap(
        new LinkedHashMap<String, Sheet>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Sheet> eldest) {
                return size() > MAX_CACHE;
            }
        });

    static final class Line implements Comparable<Line> {
        final int timeMs;
        final String text;
        String trans = "";

        Line(int timeMs, String text) {
            this.timeMs = Math.max(0, timeMs);
            this.text = text == null ? "" : text.trim();
        }

        @Override public int compareTo(Line other) {
            return Integer.compare(this.timeMs, other.timeMs);
        }
    }

    static final class Sheet {
        final ArrayList<Line> lines;
        final boolean synced;

        Sheet(ArrayList<Line> lines, boolean synced) {
            this.lines = lines;
            this.synced = synced;
        }

        boolean isEmpty() {
            return lines.isEmpty();
        }

        /** 二分查找当前播放毫秒对应的歌词行索引；无匹配返回 -1。 */
        int indexAt(int positionMs) {
            if (lines.isEmpty()) return -1;
            if (!synced) return 0;
            int lo = 0, hi = lines.size() - 1, ans = -1;
            while (lo <= hi) {
                int mid = (lo + hi) >>> 1;
                if (lines.get(mid).timeMs <= positionMs) {
                    ans = mid;
                    lo = mid + 1;
                } else {
                    hi = mid - 1;
                }
            }
            return ans;
        }
    }

    static final Sheet EMPTY = new Sheet(new ArrayList<>(), false);

    private Lyrics() {}

    static Sheet getCached(String key) {
        return key == null || key.isEmpty() ? null : CACHE.get(key);
    }

    static void putCached(String key, Sheet sheet) {
        if (key != null && !key.isEmpty() && sheet != null) CACHE.put(key, sheet);
    }

    static Sheet parse(String rawLrc) {
        return parse(rawLrc, null);
    }

    static Sheet parse(String rawLrc, String rawTransLrc) {
        if (rawLrc == null || rawLrc.trim().isEmpty()) return EMPTY;
        ArrayList<Line> out = new ArrayList<>();
        ArrayList<String> plain = new ArrayList<>();
        String[] rows = rawLrc.split("\\r?\\n");
        for (String row : rows) {
            String trimmed = row.trim();
            if (trimmed.isEmpty()) continue;
            Matcher m = TAG_TIME.matcher(trimmed);
            ArrayList<Integer> stamps = new ArrayList<>(2);
            int lastEnd = 0;
            while (m.find()) {
                int min = parseInt(m.group(1));
                int sec = parseInt(m.group(2));
                String frac = m.group(3);
                int ms = 0;
                if (frac != null && !frac.isEmpty()) {
                    if (frac.length() == 1) ms = parseInt(frac) * 100;
                    else if (frac.length() == 2) ms = parseInt(frac) * 10;
                    else ms = parseInt(frac.substring(0, 3));
                }
                stamps.add(min * 60000 + sec * 1000 + ms);
                lastEnd = m.end();
            }
            if (!stamps.isEmpty()) {
                String text = trimmed.substring(lastEnd).trim();
                if (text.isEmpty() || text.startsWith("作词") && text.length() < 4) continue;
                for (int t : stamps) out.add(new Line(t, text));
            } else if (!trimmed.startsWith("[")) {
                plain.add(trimmed);
            }
        }
        if (!out.isEmpty()) {
            Collections.sort(out);
            if (rawTransLrc != null && !rawTransLrc.trim().isEmpty()) {
                mergeTranslation(out, parse(rawTransLrc, null));
            }
            return new Sheet(out, true);
        }
        for (int i = 0; i < plain.size(); i++) out.add(new Line(i * 4000, plain.get(i)));
        return new Sheet(out, false);
    }

    private static void mergeTranslation(List<Line> primary, Sheet trans) {
        if (!trans.synced || trans.lines.isEmpty()) return;
        int j = 0;
        for (Line line : primary) {
            while (j < trans.lines.size() && trans.lines.get(j).timeMs < line.timeMs - 400) j++;
            if (j < trans.lines.size() && Math.abs(trans.lines.get(j).timeMs - line.timeMs) <= 400) {
                line.trans = trans.lines.get(j).text;
            }
        }
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }
}
