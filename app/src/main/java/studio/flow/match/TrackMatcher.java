package studio.flow.match;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 双平台歌曲匹配引擎（纯 Java 8，零 Android 依赖）。
 *
 * 设计目标：
 * 1. 兼容网易云与 QQ 音乐常见的元数据异构写法（多歌手分隔符、feat.、全角/半角、常用繁简字、标点差异）；
 * 2. 严格保留版本特征词（Live/现场、翻唱、伴奏、混音、不插电、重制、Demo、变速、TV 版），
 *    避免不同录音误合并破坏收藏；
 * 3. 输出可解释置信度评分与原因列表，便于后续人工核对 UI 与批量歌单对账。
 */
public final class TrackMatcher {
    public enum Level {
        /** 标题、艺人、版本、时长与专辑均严格一致，可安全自动合并。 */
        EXACT,
        /** 高度相似（例如时长差在 2–4 秒或主艺人子集吻合），建议人工确认，不自动合并。 */
        LIKELY,
        /** 存在歧义或信息缺失（例如缺失时长、专辑冲突、多候选并列），需要用户选择。 */
        AMBIGUOUS,
        /** 不匹配。 */
        NONE
    }

    public static final class Candidate {
        public final String name;
        public final String artist;
        public final String album;
        public final int durationMs;
        public final int origins;
        public final boolean demo;

        public Candidate(String name, String artist, String album, int durationMs, int origins, boolean demo) {
            this.name = name == null ? "" : name;
            this.artist = artist == null ? "" : artist;
            this.album = album == null ? "" : album;
            this.durationMs = Math.max(0, durationMs);
            this.origins = origins;
            this.demo = demo;
        }
    }

    public static final class Result {
        public final Level level;
        public final int score;
        public final int durationDiffMs;
        public final List<String> reasons;

        Result(Level level, int score, int durationDiffMs, List<String> reasons) {
            this.level = level;
            this.score = Math.max(0, Math.min(100, score));
            this.durationDiffMs = durationDiffMs;
            this.reasons = Collections.unmodifiableList(new ArrayList<>(reasons));
        }

        public boolean isAutoMerge() {
            return level == Level.EXACT;
        }

        @Override public String toString() {
            return level + "(" + score + "): " + String.join("；", reasons);
        }
    }

    public static final class PairMatch {
        public final int baseIndex;
        public final int incomingIndex;
        public final Result result;

        PairMatch(int baseIndex, int incomingIndex, Result result) {
            this.baseIndex = baseIndex;
            this.incomingIndex = incomingIndex;
            this.result = result;
        }
    }

    public static final class BatchReport {
        public final List<PairMatch> exact = new ArrayList<>();
        public final List<PairMatch> likely = new ArrayList<>();
        public final List<PairMatch> ambiguous = new ArrayList<>();
        public final List<Integer> unmatched = new ArrayList<>();

        public int totalIncoming() {
            return exact.size() + likely.size() + ambiguous.size() + unmatched.size();
        }
    }

    /** 标题拆解结果：核心主标题、附加副标题、合作艺人、版本标记集合。 */
    public static final class TitleParts {
        public final String coreTitle;
        public final Set<String> featuredArtists;
        public final Set<String> versionTags;
        public final Set<String> extraNotes;

        TitleParts(String coreTitle, Set<String> featuredArtists, Set<String> versionTags, Set<String> extraNotes) {
            this.coreTitle = coreTitle;
            this.featuredArtists = featuredArtists;
            this.versionTags = versionTags;
            this.extraNotes = extraNotes;
        }
    }

    private static final Pattern ZERO_WIDTH = Pattern.compile("[\\u200B-\\u200F\\u202A-\\u202E\\uFEFF]");
    private static final Pattern PARENS = Pattern.compile("\\(([^()]*)\\)|\\[([^\\[\\]]*)]|【([^【】]*)】|（([^（）]*)）");
    private static final Pattern FEAT_TAIL = Pattern.compile("(?i)(?:^|\\s)(?:feat\\.?|ft\\.?|featuring)\\s+(.+)$");
    private static final Pattern ARTIST_SPLIT = Pattern.compile("(?i)\\s*(?:/|、|;|；|,|&|\\+|×|·|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\band\\b|\\bwith\\b)\\s*");
    private static final Pattern NON_ALNUM_SPACE = Pattern.compile("[^\\p{L}\\p{N}\\s]+");

    // 常用繁体/港台异体/日本新字体到简体高频对照（OpenCC 思路，轻量零依赖）
    private static final String[][] T2S_PHRASES = {
        {"軟體", "软件"}, {"網路", "网络"}, {"專輯", "专辑"}, {"現場", "现场"},
        {"記憶", "记忆"}, {"溫柔", "温柔"}, {"夢見", "梦见"}, {"聲音", "声音"},
        {"樂章", "乐章"}, {"車站", "车站"}, {"黃昏", "黄昏"}, {"音樂", "音乐"},
        {"發行", "发行"}, {"發布", "发布"}, {"精選", "精选"}, {"紀念", "纪念"},
        {"無損", "无损"}, {"電視", "电视"}, {"電影", "电影"}, {"主題", "主题"}
    };
    private static final String TRAD =
        "音樂愛風紅時開來後裡說戀離夢雲電無雙聽歌寫與為這個會動網易專輯現場純聲錄製版" +
        "華語歲月星辰海浪長夜溫柔遺憾難過錯過記得忘掉擁抱歸去歸來黃昏清晨煙火綻放燈光影" +
        "響轉變斷續終結開始等待遇見追尋飛翔藍天白雲山野橋邊車站電影主題插曲片尾鋼琴小提琴" +
        "吉他獨唱對唱合唱重製修復精選紀念發行發布萬億千百號單曲總" +
        "體學發國實藝灣廣經書語戲淚願錯終點線遠邊關飛躍歲單歎問答擁親撫輕重慢憂傷痛" +
        "櫻桜華葉樹島魚鳥龍鳳馬車門窗牆樓鐵鋼鐘鏡鎖鑰輝閃爍陽陰霧雨雪霜雷湧滿淨涼暖熱" +
        "寒殘零亂齊盡餘僅唯塵埃跡蹤恆長暫緩逝環漂気氣駅図畫繪唄観視覺觸緒懷癡醉現虛" +
        "誠諾誓約訣逢隨尋覓逃避躲藏隱嘆微聚繫縛解釋寬諒憐憫珍寶貴麗豔潔闇黒" +
        "倫陳張劉趙吳鄭謝韓馮蕭蘇盧蔣鄧許羅楊孫傑賢榮詠儀凱瑋銘澤鋒謙穎團節韻調週";
    private static final String SIMP =
        "音乐爱风红时开来后里说恋离梦云电无双听歌写与为这个会动网易专辑现场纯声录制版" +
        "华语岁月星辰海浪长夜温柔遗憾难过错过记得忘掉拥抱归去归来黄昏清晨烟火绽放灯光影" +
        "响转变断续终结开始等待遇见追寻飞翔蓝天白云山野桥边车站电影主题插曲片尾钢琴小提琴" +
        "吉他独唱对唱合唱重制修复精选纪念发行发布万亿千百号单曲总" +
        "体学发国实艺湾广经书语戏泪愿错终点线远边关飞跃岁单叹问答拥亲抚轻重慢忧伤痛" +
        "樱樱华叶树岛鱼鸟龙凤马车门窗墙楼铁钢钟镜锁钥辉闪烁阳阴雾雨雪霜雷涌满净凉暖热" +
        "寒残零乱齐尽余仅唯尘埃迹踪恒长暂缓逝环漂气气站图画绘歌观视觉触绪怀痴醉现虚" +
        "诚诺誓约诀逢随寻觅逃避躲藏隐叹微聚系缚解释宽谅怜悯珍宝贵丽艳洁暗黑" +
        "伦陈张刘赵吴郑谢韩冯萧苏卢蒋邓许罗杨孙杰贤荣咏仪凯玮铭泽锋谦颖团节韵调周";
    private static final Map<Character, Character> T2S = buildT2S();

    private TrackMatcher() {}

    private static Map<Character, Character> buildT2S() {
        Map<Character, Character> map = new HashMap<>();
        int n = Math.min(TRAD.length(), SIMP.length());
        for (int i = 0; i < n; i++) {
            char t = TRAD.charAt(i), s = SIMP.charAt(i);
            if (t != s) map.put(t, s);
        }
        return map;
    }

    /** 基础文本规范化：NFKC、词组+单字繁简/新字体统一、去零宽字符、小写、折叠空白。 */
    public static String normText(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String s = Normalizer.normalize(raw, Normalizer.Form.NFKC);
        s = ZERO_WIDTH.matcher(s).replaceAll("");
        s = s.toLowerCase(Locale.ROOT);
        for (String[] pair : T2S_PHRASES) {
            if (s.indexOf(pair[0]) >= 0) s = s.replace(pair[0], pair[1]);
        }
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            Character mapped = T2S.get(c);
            out.append(mapped != null ? mapped : c);
        }
        return out.toString().trim().replaceAll("\\s+", " ");
    }

    /** 标点宽松化比较键（保留文字与数字）。 */
    static String compactKey(String raw) {
        String s = normText(raw);
        s = NON_ALNUM_SPACE.matcher(s).replaceAll(" ");
        return s.trim().replaceAll("\\s+", " ");
    }

    /** 提取核心索引键（剥离 feat. 与括号版本词，仅用于快速召回候选，不直接判定合并）。 */
    public static String coreKey(String title) {
        TitleParts p = parseTitle(title);
        String key = compactKey(p.coreTitle);
        return key.isEmpty() ? normText(title) : key;
    }

    /** 拆解标题中的 feat. 艺人、版本词和附加括号备注。 */
    public static TitleParts parseTitle(String rawTitle) {
        String normalized = normText(rawTitle);
        Set<String> feats = new LinkedHashSet<>();
        Set<String> versions = new TreeSet<>();
        Set<String> notes = new TreeSet<>();

        StringBuffer main = new StringBuffer();
        Matcher m = PARENS.matcher(normalized);
        while (m.find()) {
            String inner = firstNonNull(m.group(1), m.group(2), m.group(3), m.group(4)).trim();
            if (inner.isEmpty()) {
                m.appendReplacement(main, " ");
                continue;
            }
            Matcher fm = FEAT_TAIL.matcher(inner);
            if (fm.find()) {
                feats.addAll(splitArtists(fm.group(1)));
                m.appendReplacement(main, " ");
                continue;
            }
            Set<String> tag = extractVersionTags(inner);
            if (!tag.isEmpty()) {
                versions.addAll(tag);
                m.appendReplacement(main, " ");
            } else {
                notes.add(compactKey(inner));
                m.appendReplacement(main, " ");
            }
        }
        m.appendTail(main);

        String core = main.toString().trim().replaceAll("\\s+", " ");
        // 处理未加括号的 "歌名 feat. 歌手" 写法
        Matcher tailFeat = FEAT_TAIL.matcher(core);
        if (tailFeat.find()) {
            feats.addAll(splitArtists(tailFeat.group(1)));
            core = core.substring(0, tailFeat.start()).trim();
        }
        // 处理破折号结尾的版本词，如 "夜曲 - Live"
        int dash = core.lastIndexOf(" - ");
        if (dash > 0) {
            String tail = core.substring(dash + 3).trim();
            Set<String> tag = extractVersionTags(tail);
            if (!tag.isEmpty()) {
                versions.addAll(tag);
                core = core.substring(0, dash).trim();
            }
        }
        // 若备注为空，清掉空串
        notes.remove("");
        return new TitleParts(core.isEmpty() ? normalized : core, feats, versions, notes);
    }

    private static String firstNonNull(String... values) {
        for (String v : values) if (v != null) return v;
        return "";
    }

    private static Set<String> extractVersionTags(String text) {
        String s = compactKey(text);
        Set<String> tags = new TreeSet<>();
        if (s.isEmpty()) return tags;
        if (hasAny(s, "live", "现场", "演唱会", "音乐会", "liveshow", "live version", "on stage")) tags.add("live");
        if (hasAny(s, "cover", "翻唱")) tags.add("cover");
        if (hasAny(s, "inst", "instrumental", "伴奏", "纯音乐", "karaoke", "ktv", "off vocal", "纯享伴奏")) tags.add("inst");
        if (hasAny(s, "remix", "混音", "dj", "bootleg", "mashup", "dub mix", "club mix")) tags.add("remix");
        if (hasAny(s, "acoustic", "不插电", "unplugged", "木吉他")) tags.add("acoustic");
        if (hasAny(s, "remaster", "remastered", "重制", "修复版", "reissue")) tags.add("remaster");
        if (hasAny(s, "demo", "小样", "工程版", "试听版")) tags.add("demo");
        if (hasAny(s, "sped up", "speed up", "slowed", "变速", "加速", "慢放", "降调", "升调")) tags.add("speed");
        if (hasAny(s, "tv size", "tv ver", "tv version", "动画版", "op ver", "ed ver", "short ver")) tags.add("tv");
        if (hasAny(s, "piano ver", "piano version", "钢琴版")) tags.add("piano");
        if (hasAny(s, "extended", "加长版", "完整版")) tags.add("extended");
        return tags;
    }

    private static boolean hasAny(String text, String... keywords) {
        String padded = " " + text + " ";
        for (String kw : keywords) {
            if (isAscii(kw)) {
                if (padded.contains(" " + kw + " ")) return true;
            } else {
                if (text.contains(kw)) return true;
            }
        }
        return false;
    }

    private static boolean isAscii(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) return false;
        return true;
    }

    /** 拆分并规范化多歌手字段。 */
    public static Set<String> splitArtists(String rawArtist) {
        Set<String> set = new LinkedHashSet<>();
        String n = normText(rawArtist);
        if (n.isEmpty()) return set;
        for (String part : ARTIST_SPLIT.split(n)) {
            String key = compactKey(part);
            if (!key.isEmpty()) set.add(key);
        }
        return set;
    }

    /** 比较两首歌曲并返回可解释的匹配结论。 */
    public static Result match(Candidate a, Candidate b) {
        List<String> reasons = new ArrayList<>();
        if (a == null || b == null) return new Result(Level.NONE, 0, -1, Collections.singletonList("候选为空"));
        if (a.demo || b.demo) return new Result(Level.NONE, 0, -1, Collections.singletonList("内置演示曲不参与合并"));

        TitleParts ta = parseTitle(a.name);
        TitleParts tb = parseTitle(b.name);
        String keyA = compactKey(ta.coreTitle);
        String keyB = compactKey(tb.coreTitle);
        if (keyA.isEmpty() || keyB.isEmpty()) {
            return new Result(Level.NONE, 0, -1, Collections.singletonList("歌名为空"));
        }

        // 1. 标题比较（满分 40）
        int score = 0;
        boolean exactTitle = keyA.equals(keyB);
        if (exactTitle) {
            score += 40;
            reasons.add("标题一致");
        } else {
            double sim = bigramSimilarity(keyA, keyB);
            if (sim < 0.72) {
                return new Result(Level.NONE, (int) Math.round(sim * 25), -1, Collections.singletonList("标题差异过大"));
            }
            score += (int) Math.round(sim * 30);
            reasons.add("标题相近(" + Math.round(sim * 100) + "%)");
        }

        // 2. 版本词强约束（绝不允许 Live/Cover/Inst/Remix 等跨版本自动合并）
        boolean versionConflict = !ta.versionTags.equals(tb.versionTags);
        if (versionConflict) {
            Set<String> diff = new TreeSet<>(ta.versionTags);
            for (String v : tb.versionTags) if (!diff.add(v)) diff.remove(v);
            reasons.add("版本冲突(" + String.join("/", diff) + ")");
            return new Result(Level.NONE, Math.max(0, score - 25), durationDiff(a, b), reasons);
        }
        if (!ta.versionTags.isEmpty()) reasons.add("版本一致(" + String.join("/", ta.versionTags) + ")");

        // 3. 非版本括号副标题差异（例如 Part 1 vs Part 2、主题曲 vs 宣传曲）
        boolean noteConflict = !ta.extraNotes.isEmpty() && !tb.extraNotes.isEmpty() && !ta.extraNotes.equals(tb.extraNotes);
        if (noteConflict) {
            reasons.add("副标题不一致");
            return new Result(Level.AMBIGUOUS, Math.max(0, score - 10), durationDiff(a, b), reasons);
        }
        boolean oneHasNote = ta.extraNotes.isEmpty() != tb.extraNotes.isEmpty();

        // 4. 艺人比较（合并标题中的 feat. 艺人，满分 30）
        Set<String> artA = new LinkedHashSet<>(splitArtists(a.artist));
        artA.addAll(ta.featuredArtists);
        Set<String> artB = new LinkedHashSet<>(splitArtists(b.artist));
        artB.addAll(tb.featuredArtists);
        if (artA.isEmpty() || artB.isEmpty()) {
            reasons.add("缺少歌手信息");
            return new Result(Level.AMBIGUOUS, Math.max(0, score), durationDiff(a, b), reasons);
        }
        int overlap = 0;
        for (String s : artA) if (artB.contains(s)) overlap++;
        if (overlap == 0) {
            return new Result(Level.NONE, Math.max(0, score - 15), durationDiff(a, b), Collections.singletonList("歌手不一致"));
        }
        int union = artA.size() + artB.size() - overlap;
        boolean exactArtist = overlap == union;
        boolean subsetArtist = overlap == Math.min(artA.size(), artB.size());
        if (exactArtist) {
            score += 30;
            reasons.add("歌手一致");
        } else if (subsetArtist) {
            score += 22;
            reasons.add("主歌手包含匹配");
        } else {
            double jacc = overlap / (double) union;
            score += (int) Math.round(jacc * 22);
            reasons.add("歌手部分重合(" + overlap + "/" + union + ")");
        }

        // 5. 专辑比较（满分 5，冲突直接降级不自动合并）
        String albA = compactKey(a.album);
        String albB = compactKey(b.album);
        boolean albumConflict = !albA.isEmpty() && !albB.isEmpty() && !albA.equals(albB);
        if (!albA.isEmpty() && !albB.isEmpty()) {
            if (!albumConflict) {
                score += 5;
                reasons.add("专辑一致");
            } else {
                score -= 10;
                reasons.add("专辑不同");
            }
        }

        // 6. 时长比较（满分 25）
        int diff = durationDiff(a, b);
        if (diff < 0) {
            reasons.add("缺少时长，需确认");
            return new Result(Level.AMBIGUOUS, Math.min(79, score), -1, reasons);
        }
        if (diff <= 1000) {
            score += 25;
            reasons.add("时长吻合(差 " + diff + " ms)");
        } else if (diff <= 2000) {
            score += 22;
            reasons.add("时长接近(差 " + diff + " ms)");
        } else if (diff <= 4000) {
            score += 8;
            reasons.add("时长差 " + diff + " ms，建议核对");
            return new Result(Level.LIKELY, Math.min(84, score), diff, reasons);
        } else {
            reasons.add("时长差异过大(" + diff + " ms)");
            return new Result(Level.NONE, Math.max(0, score - 20), diff, reasons);
        }

        // 综合判定级别：严格守卫自动合并
        if (exactTitle && exactArtist && !albumConflict && !oneHasNote && diff <= 2000) {
            return new Result(Level.EXACT, score, diff, reasons);
        }
        if (albumConflict) {
            return new Result(Level.AMBIGUOUS, Math.min(79, score), diff, reasons);
        }
        if (exactTitle && (subsetArtist || oneHasNote) && diff <= 2000) {
            if (oneHasNote) reasons.add("存在单边副标题备注");
            return new Result(Level.LIKELY, Math.min(88, score), diff, reasons);
        }
        return new Result(score >= 70 ? Level.LIKELY : Level.AMBIGUOUS, score, diff, reasons);
    }

    /** 判断两个候选是否满足严格的自动合并条件。 */
    public static boolean isExactAutoMerge(Candidate a, Candidate b) {
        return match(a, b).isAutoMerge();
    }

    /** 批量对账两份平台清单（例如网易云与 QQ 音乐歌单预览匹配）。 */
    public static BatchReport matchBatches(List<Candidate> base, List<Candidate> incoming) {
        BatchReport report = new BatchReport();
        if (incoming == null) return report;
        Map<String, List<Integer>> index = new HashMap<>();
        if (base != null) {
            for (int i = 0; i < base.size(); i++) {
                Candidate c = base.get(i);
                if (c == null || c.demo) continue;
                String key = coreKey(c.name);
                index.computeIfAbsent(key, k -> new ArrayList<>()).add(i);
            }
        }
        for (int j = 0; j < incoming.size(); j++) {
            Candidate in = incoming.get(j);
            if (in == null || in.demo) {
                report.unmatched.add(j);
                continue;
            }
            List<Integer> candidates = index.getOrDefault(coreKey(in.name), Collections.emptyList());
            int exactCount = 0, exactIdx = -1;
            Result exactRes = null;
            int bestIdx = -1;
            Result bestRes = null;
            for (int idx : candidates) {
                Result r = match(base.get(idx), in);
                if (r.level == Level.EXACT) {
                    exactCount++;
                    exactIdx = idx;
                    exactRes = r;
                }
                if (r.level != Level.NONE && (bestRes == null || r.score > bestRes.score)) {
                    bestRes = r;
                    bestIdx = idx;
                }
            }
            if (exactCount == 1) {
                report.exact.add(new PairMatch(exactIdx, j, exactRes));
            } else if (exactCount > 1) {
                report.ambiguous.add(new PairMatch(exactIdx, j,
                    new Result(Level.AMBIGUOUS, exactRes.score, exactRes.durationDiffMs,
                        Collections.singletonList("存在 " + exactCount + " 个相同候选，保留独立"))));
            } else if (bestRes != null && bestRes.level == Level.LIKELY) {
                report.likely.add(new PairMatch(bestIdx, j, bestRes));
            } else if (bestRes != null && bestRes.level == Level.AMBIGUOUS) {
                report.ambiguous.add(new PairMatch(bestIdx, j, bestRes));
            } else {
                report.unmatched.add(j);
            }
        }
        return report;
    }

    private static int durationDiff(Candidate a, Candidate b) {
        if (a.durationMs <= 0 || b.durationMs <= 0) return -1;
        return (int) Math.abs((long) a.durationMs - b.durationMs);
    }

    /** 简单字符二元组 Dice 相似度，适用于中英文短歌名。 */
    private static double bigramSimilarity(String a, String b) {
        if (a.equals(b)) return 1.0;
        if (a.length() < 2 || b.length() < 2) return 0.0;
        Map<String, Integer> freq = new HashMap<>();
        for (int i = 0; i < a.length() - 1; i++) {
            String bg = a.substring(i, i + 2);
            freq.put(bg, freq.getOrDefault(bg, 0) + 1);
        }
        int hits = 0;
        for (int i = 0; i < b.length() - 1; i++) {
            String bg = b.substring(i, i + 2);
            Integer cnt = freq.get(bg);
            if (cnt != null && cnt > 0) {
                hits++;
                freq.put(bg, cnt - 1);
            }
        }
        return (2.0 * hits) / ((a.length() - 1) + (b.length() - 1));
    }
}
