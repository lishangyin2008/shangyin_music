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
    static int clampOverlay(int pixel,int range){return Math.max(0,Math.min(pixel,range));}
    private static final Pattern TAG_TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?]");
    private static final int MAX_CACHE = 48;

    private static final Map<String, Sheet> CACHE = Collections.synchronizedMap(
        new LinkedHashMap<String, Sheet>(16, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Sheet> eldest) {
                return size() > MAX_CACHE;
            }
        });

    private static final Pattern WORD=Pattern.compile("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>");
    private static final Pattern OFFSET=Pattern.compile("(?i)\\[offset:\\s*([+-]?\\d+)\\s*]");
    static final class Line implements Comparable<Line> {
        final int timeMs;
        final String text;
        String trans = "";

        int[] marks, offsets;
        Line(int timeMs,String raw){this(timeMs,raw,0);}
        private Line(String clean,int timeMs){
            this.timeMs=Math.max(0,timeMs);this.text=clean;
        }
        Line(int timeMs,String raw,int shift){
            this.timeMs=Math.max(0,timeMs);
            String s=raw==null?"":raw.trim();
            if(s.indexOf('<')<0){text=s;return;}
            Matcher m=WORD.matcher(s);
            StringBuilder b=new StringBuilder();int end=0;
            ArrayList<Integer> times=new ArrayList<>(), chars=new ArrayList<>();
            while(m.find()){
                b.append(s,end,m.start());end=m.end();
                String ms=m.group(3);
                int t=parseInt(m.group(1))*60000+parseInt(m.group(2))*1000+shift+
                    (ms==null?0:parseInt((ms+"000").substring(0,3)));
                if(times.isEmpty()||t>times.get(times.size()-1)){times.add(t);chars.add(b.length());}
            }
            text=b.append(s,end,s.length()).toString();
            if(!times.isEmpty()){
                marks=new int[times.size()];offsets=new int[marks.length];
                for(int i=0;i<marks.length;i++){marks[i]=times.get(i);offsets[i]=chars.get(i);}
            }
        }
        float cursor(int ms,int until){
            if(marks==null)return text.length();
            int i=0;
            while(i<marks.length&&marks[i]<=ms)i++;
            if(i==0)return 0;
            int to=i==marks.length?text.length():offsets[i];
            int end=i==marks.length?until:marks[i];
            return offsets[i-1]+(to-offsets[i-1])*Spring.clamp((ms-marks[i-1])/(float)Math.max(1,end-marks[i-1]),0,1);
        }

        @Override public int compareTo(Line other) {
            return Integer.compare(this.timeMs, other.timeMs);
        }
    }

    // v1 started with a positive line count. v2 adds per-word times and UTF-16 offsets.
    private static final int WORD_CACHE=-2;
    static void writeCache(java.io.DataOutput out,Sheet sheet)throws java.io.IOException{
        out.writeInt(WORD_CACHE);
        out.writeInt(sheet.lines.size());out.writeBoolean(sheet.synced);
        for(Line l:sheet.lines){
            out.writeInt(l.timeMs);out.writeUTF(l.text);out.writeUTF(l.trans);
            int count=l.marks==null?0:l.marks.length;
            out.writeInt(count);
            for(int i=0;i<count;i++){out.writeInt(l.marks[i]);out.writeInt(l.offsets[i]);}
        }
    }
    static Sheet readCache(java.io.DataInput in)throws java.io.IOException{
        int n=in.readInt();boolean words=n==WORD_CACHE;
        if(words)n=in.readInt();
        if(n<=0||n>20000)throw new java.io.IOException("Invalid line count");
        boolean synced=in.readBoolean();
        ArrayList<Line> lines=new ArrayList<>(n);
        int budget=200000;
        for(int i=0;i<n;i++){
            int start=in.readInt();Line l=new Line(in.readUTF(),start);
            l.trans=in.readUTF();
            int count=words?in.readInt():0;
            if(count<0||count>8192||(budget-=count)<0)throw new java.io.IOException("Invalid word count");
            if(count>0){
                l.marks=new int[count];l.offsets=new int[count];
                for(int j=0;j<count;j++){
                    int time=in.readInt(),offset=in.readInt();
                    if(offset<0||offset>l.text.length()||j>0&&(time<=l.marks[j-1]||offset<l.offsets[j-1]))
                        throw new java.io.IOException("Invalid word timing");
                    l.marks[j]=time;l.offsets[j]=offset;
                }
            }
            lines.add(l);
        }
        return new Sheet(lines,synced);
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

    // Time-coded listening prompts for the four instrumental previews, not song lyrics.
    static Sheet guide(int art){
        String[][] lines={
            {"海风来信","先听远处的声音","潮水慢慢靠岸","留一点空白给风","让思绪漂远一点","再回到这片海","听最后一层余韵"},
            {"红色时差","把城市留在窗外","留意低频的起伏","跟着拍子呼吸","街灯从身旁掠过","听见远处的回声","夜色又安静下来"},
            {"去山野","放慢脚步","把耳朵交给山谷","听轻重之间的变化","等云影走过","分辨远近的层次","在山风里停一停"},
            {"月落之前","把灯调暗一点","听声音缓缓铺开","在空隙里呼吸","让时间慢下来","月光落在窗边","听它慢慢消散"}
        };
        ArrayList<Line> out=new ArrayList<>();int n=0;
        for(String sentence:lines[Math.floorMod(art,4)])out.add(new Line(4500*n++,sentence));
        return new Sheet(out,true);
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
        String probe = rawLrc.trim();
        if (probe.startsWith("<tt") || (probe.startsWith("<?xml") && probe.contains("<tt"))) {
            return parseTtml(probe);
        }
        ArrayList<Line> out = new ArrayList<>();
        ArrayList<String> plain = new ArrayList<>();
        Matcher offset=OFFSET.matcher(rawLrc);
        int shift=offset.find()?(int)Spring.clamp(-parseInt(offset.group(1)),-3600000,3600000):0;
        int characters=0;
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
                for(int t:stamps){
                    if(out.size()>=10000||text.length()>4096||(characters+=text.length())>262144)return EMPTY;
                    out.add(new Line(t+shift,text,shift));
                }
            } else if (!trimmed.startsWith("[")) {
                if(trimmed.length()>4096||plain.size()>=10000||(characters+=trimmed.length())>262144)return EMPTY;
                plain.add(trimmed);
            }
        }
        if (!out.isEmpty()) {
            Collections.sort(out);
            // Many bilingual LRC files repeat the timestamp for the translation.
            ArrayList<Line> aligned=new ArrayList<>(out.size());
            for(Line line:out){
                Line last=aligned.isEmpty()?null:aligned.get(aligned.size()-1);
                if(last!=null&&last.timeMs==line.timeMs&&last.trans.isEmpty()){
                    if(!line.text.equals(last.text))last.trans=line.text;
                }else aligned.add(line);
            }
            out=aligned;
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

    private static final Pattern TTML_P = Pattern.compile("(?is)<p\\b([^>]*)>(.*?)</p>");
    private static final Pattern TTML_SPAN = Pattern.compile("(?is)<span\\b([^>]*)>(.*?)</span>");
    private static final Pattern TTML_BEGIN = Pattern.compile("(?i)\\bbegin\\s*=\\s*\"([^\"]+)\"");
    private static final Pattern TTML_ROLE = Pattern.compile("(?i)role\\s*=\\s*\"([^\"]+)\"");

    /** 轻量纯 Java TTML 逐字歌词解析（无外部 XML 实体，防 XXE 与超长输入）。 */
    static Sheet parseTtml(String xml) {
        if (xml == null || xml.length() > 512000) return EMPTY;
        ArrayList<Line> out = new ArrayList<>();
        Matcher pm = TTML_P.matcher(xml);
        int budget = 262144;
        while (pm.find()) {
            String attrs = pm.group(1);
            String body = pm.group(2);
            Matcher bm = TTML_BEGIN.matcher(attrs);
            int lineStart = bm.find() ? parseTtmlTime(bm.group(1)) : -1;
            if (lineStart < 0) continue;
            // 若 <p> 内含 <span ttm:role="x-translation"> 则剥离为翻译
            StringBuilder text = new StringBuilder();
            StringBuilder trans = new StringBuilder();
            ArrayList<Integer> times = new ArrayList<>();
            ArrayList<Integer> chars = new ArrayList<>();
            Matcher sm = TTML_SPAN.matcher(body);
            int pos = 0;
            boolean hasSpans = false;
            while (sm.find()) {
                hasSpans = true;
                String before = unescapeXml(body.substring(pos, sm.start()));
                if (!before.isEmpty() && text.length() > 0 && before.trim().isEmpty()) text.append(' ');
                String sa = sm.group(1);
                String st = unescapeXml(stripTags(sm.group(2)));
                Matcher rm = TTML_ROLE.matcher(sa);
                String role = rm.find() ? rm.group(1) : "";
                if ("x-translation".equalsIgnoreCase(role)) {
                    if (trans.length() > 0) trans.append(' ');
                    trans.append(st.trim());
                } else if (!"x-roman".equalsIgnoreCase(role) && !st.isEmpty()) {
                    Matcher sbm = TTML_BEGIN.matcher(sa);
                    int wt = sbm.find() ? parseTtmlTime(sbm.group(1)) : lineStart;
                    if (wt >= 0 && (times.isEmpty() || wt > times.get(times.size() - 1))) {
                        times.add(wt);
                        chars.add(text.length());
                    }
                    text.append(st);
                }
                pos = sm.end();
            }
            if (!hasSpans) {
                text.append(unescapeXml(stripTags(body)).trim());
            } else {
                String tail = unescapeXml(stripTags(body.substring(pos))).trim();
                if (!tail.isEmpty()) text.append(tail);
            }
            String clean = text.toString().trim();
            if (clean.isEmpty()) continue;
            if (out.size() >= 10000 || clean.length() > 4096 || (budget -= clean.length()) < 0) return EMPTY;
            Line line = new Line(clean, lineStart);
            if (trans.length() > 0) line.trans = trans.toString().trim();
            if (!times.isEmpty()) {
                line.marks = new int[times.size()];
                line.offsets = new int[times.size()];
                for (int i = 0; i < times.size(); i++) {
                    line.marks[i] = times.get(i);
                    line.offsets[i] = Math.min(clean.length(), chars.get(i));
                }
            }
            out.add(line);
        }
        if (out.isEmpty()) return EMPTY;
        Collections.sort(out);
        return new Sheet(out, true);
    }

    private static int parseTtmlTime(String raw) {
        if (raw == null) return -1;
        String s = raw.trim();
        if (s.isEmpty()) return -1;
        if (s.endsWith("ms")) {
            try { return (int) Math.max(0, Math.round(Double.parseDouble(s.substring(0, s.length() - 2)))); }
            catch (NumberFormatException e) { return -1; }
        }
        if (s.endsWith("s")) {
            try { return (int) Math.max(0, Math.round(Double.parseDouble(s.substring(0, s.length() - 1)) * 1000)); }
            catch (NumberFormatException e) { return -1; }
        }
        String[] parts = s.split(":");
        try {
            if (parts.length == 3) {
                return (int) Math.max(0, Math.round((Integer.parseInt(parts[0]) * 3600
                    + Integer.parseInt(parts[1]) * 60 + Double.parseDouble(parts[2])) * 1000));
            }
            if (parts.length == 2) {
                return (int) Math.max(0, Math.round((Integer.parseInt(parts[0]) * 60
                    + Double.parseDouble(parts[1])) * 1000));
            }
            return (int) Math.max(0, Math.round(Double.parseDouble(s) * 1000));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String stripTags(String s) {
        return s.replaceAll("<[^>]*>", "");
    }

    private static String unescapeXml(String s) {
        if (s.indexOf('&') < 0) return s;
        return s.replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&apos;", "'");
    }

    private static int parseInt(String s) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return 0; }
    }
}
