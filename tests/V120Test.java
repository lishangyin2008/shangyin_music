package studio.flow;

import java.util.*;
import studio.flow.match.TrackMatcher;
import studio.flow.provider.ArtistInfo;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.UnifiedSearch;

/** 0.9.9 / 0.10.0 / 0.10.1 / 0.12.0 联合回归测试（纯 Java 8）。 */
public final class V120Test {
    private static int checks;

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError("V120Test FAIL: " + msg);
    }

    private static void near(double a, double b, double eps, String msg) {
        check(Math.abs(a - b) <= eps, msg + " (got " + a + ", expected " + b + ")");
    }

    public static void main(String[] args) {
        testUnifiedLibrary();
        testArtistAggregation();
        testTtmlLyrics();
        testAudioDsp();
        testPerceptualPalette();
        System.out.println("PASS V120Test " + checks + " checks");
    }

    private static void testUnifiedLibrary() {
        // 1. OpenCC 思路词组 + 港台繁简 + 日本新字体归一
        check(TrackMatcher.normText("溫柔的記憶").equals(TrackMatcher.normText("温柔的记忆")), "phrase/char T2S");
        check(TrackMatcher.normText("音樂專輯").equals(TrackMatcher.normText("音乐专辑")), "album T2S");
        check(TrackMatcher.normText("駅前の桜").equals(TrackMatcher.normText("站前の樱")), "shinjitai");
        check(TrackMatcher.normText("無損現場版").equals(TrackMatcher.normText("无损现场版")), "version T2S");

        // 2. 自动合并记录 + 撤销误合并（完整还原来源、ID 与独立条目）
        Library lib = new Library();
        Library.Song a = new Library.Song("晴天", "周杰伦", "叶惠美", 269000, -1, Library.NETEASE);
        a.neteaseId = 186016L;
        a.liked = true;
        int idxA = lib.add(a);
        int sizeAfterA = lib.songs.size();
        Library.Song b = new Library.Song("晴天", "周杰伦", "叶惠美", 269800, -1, Library.QQ);
        b.qqMid = "0039MnYb0qxYhV";
        int idxB = lib.add(b);
        check(idxA == idxB, "exact match auto-merged");
        check(lib.songs.size() == sizeAfterA, "no duplicate slot after auto-merge");
        check((lib.songs.get(idxA).origins & (Library.NETEASE | Library.QQ)) == (Library.NETEASE | Library.QQ), "origins merged");
        check(lib.mergeHistory.size() == 1, "merge history recorded");

        int restored = lib.undoLastMerge();
        check(restored == sizeAfterA, "undo restored separate slot");
        check(lib.songs.get(idxA).origins == Library.NETEASE && lib.songs.get(idxA).qqMid.isEmpty(), "original row restored");
        check(lib.songs.get(idxA).liked, "favorite preserved on undo");
        check(lib.songs.get(restored).origins == Library.QQ && "0039MnYb0qxYhV".equals(lib.songs.get(restored).qqMid), "detached row restored");
        check(lib.mergeHistory.isEmpty(), "undo popped stack");

        // 3. 疑似匹配留待确认，不自动合并
        Library.Song c = new Library.Song("晴天", "周杰伦", "叶惠美", 272200, -1, Library.QQ);
        c.qqMid = "00DIFF";
        int idxC = lib.add(c);
        check(idxC != idxA, "likely match not auto-merged");
        check(!lib.pendingMerges.isEmpty(), "likely match queued for review");

        // 4. 副本迁移演练不污染原资料库
        Library copy = lib.copyForMigration();
        copy.createPlaylist("迁移测试");
        check(lib.playlists.isEmpty(), "migration copy isolated");
        check(lib.findByUid(lib.songs.get(idxA).uid) == idxA, "uid lookup works");
    }

    private static void testArtistAggregation() {
        List<ArtistInfo> neList = Collections.singletonList(
            new ArtistInfo("周杰倫", "https://p1.music.126.net/a.jpg", 6452L, "", Library.NETEASE));
        List<ArtistInfo> qqList = Collections.singletonList(
            new ArtistInfo("周杰伦", "", 0L, "0025NhlN2yWrP4", Library.QQ));
        List<ArtistInfo> merged = ArtistInfo.mergeArtists(neList, qqList);
        check(merged.size() == 1, "traditional/simplified artist merged");
        ArtistInfo jay = merged.get(0);
        check(jay.neteaseId == 6452L && "0025NhlN2yWrP4".equals(jay.qqMid), "artist dual IDs preserved");
        check((jay.origins & (Library.NETEASE | Library.QQ)) == (Library.NETEASE | Library.QQ), "artist dual origins");

        // 介绍优先级规则：单边有则用该边；两边都有按设置优先级
        jay.neteaseBio = "网易云简介";
        jay.qqBio = "";
        check("网易云简介".equals(jay.resolveBio(ArtistInfo.BIO_QQ_FIRST)[0]), "only NE bio -> NE even if QQ preferred");
        check("网易云音乐".equals(jay.resolveBio(ArtistInfo.BIO_QQ_FIRST)[1]), "bio source attribution NE");

        jay.neteaseBio = "";
        jay.qqBio = "QQ简介";
        check("QQ简介".equals(jay.resolveBio(ArtistInfo.BIO_NETEASE_FIRST)[0]), "only QQ bio -> QQ even if NE preferred");
        check("QQ 音乐".equals(jay.resolveBio(ArtistInfo.BIO_NETEASE_FIRST)[1]), "bio source attribution QQ");

        jay.neteaseBio = "网易云简介";
        jay.qqBio = "QQ简介";
        check("网易云简介".equals(jay.resolveBio(ArtistInfo.BIO_NETEASE_FIRST)[0]), "both -> NE priority");
        check("QQ简介".equals(jay.resolveBio(ArtistInfo.BIO_QQ_FIRST)[0]), "both -> QQ priority");

        // 歌手曲目双平台合并去重
        List<OnlineTrack> neSongs = Arrays.asList(
            OnlineTrack.netease(101, "稻香", "周杰伦", "魔杰座", 223000, "", false),
            OnlineTrack.netease(102, "夜曲", "周杰伦", "十一月的萧邦", 226000, "", false));
        List<OnlineTrack> qqSongs = Arrays.asList(
            OnlineTrack.qq("Q1", "稻香", "周杰伦", "魔杰座", 223500, "", false),
            OnlineTrack.qq("Q2", "告白气球", "周杰伦", "周杰伦的床边故事", 215000, "", false));
        jay.applyMergedTracks(neSongs, qqSongs);
        check(jay.tracks.size() == 3, "artist songs deduplicated 2+2->3");
        check(jay.mergedCount == 1, "mergedCount=1");
        check(jay.tracks.get(0).neteaseId == 101 && "Q1".equals(jay.tracks.get(0).qqMid), "merged song carries dual IDs");
        check(jay.summaryLine().contains("双平台合并 1 首"), "summaryLine reports merged count");
    }

    private static void testTtmlLyrics() {
        String xml = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
            + "<tt xmlns=\"http://www.w3.org/ns/ttml\" xmlns:ttm=\"http://www.w3.org/ns/ttml#metadata\">"
            + "<body><div>"
            + "<p begin=\"00:01.000\" end=\"00:05.000\">"
            + "<span begin=\"00:01.000\" end=\"00:02.000\">Hello </span>"
            + "<span begin=\"00:02.000\" end=\"00:04.000\">World</span>"
            + "<span ttm:role=\"x-translation\">你好世界</span>"
            + "</p>"
            + "<p begin=\"6.5s\" end=\"9s\">Second line &amp; more</p>"
            + "</div></body></tt>";
        Lyrics.Sheet sheet = Lyrics.parse(xml);
        check(sheet.synced, "TTML marked synced");
        check(sheet.lines.size() == 2, "TTML parsed 2 lines");
        check("Hello World".equals(sheet.lines.get(0).text), "TTML word spans joined");
        check("你好世界".equals(sheet.lines.get(0).trans), "TTML translation extracted");
        check(sheet.lines.get(0).marks != null && sheet.lines.get(0).marks.length == 2, "TTML word marks");
        check(sheet.lines.get(0).marks[0] == 1000 && sheet.lines.get(0).marks[1] == 2000, "TTML word times ms");
        check(sheet.lines.get(1).timeMs == 6500 && "Second line & more".equals(sheet.lines.get(1).text), "TTML seconds + XML unescape");
        check(sheet.indexAt(2500) == 0 && sheet.indexAt(7000) == 1, "TTML binary search indexAt");
        // 超长/畸形防护
        check(Lyrics.parse("<tt><p>broken</tt>").isEmpty(), "TTML missing begin safely empty");
    }

    private static void testAudioDsp() {
        // RBJ Biquad Peaking 中心频点精确度
        AudioDsp.Filter pk = new AudioDsp.Filter(AudioDsp.FilterType.PEAK, 1000f, 6f, 2.0f);
        near(pk.responseDb(1000.0, 48000.0), 6.0, 0.05, "peaking center +6dB");
        near(pk.responseDb(50.0, 48000.0), 0.0, 0.05, "peaking far low ~0dB");

        // LowShelf 直流端精确度
        AudioDsp.Filter ls = new AudioDsp.Filter(AudioDsp.FilterType.LOW_SHELF, 120f, 4.5f, 0.707f);
        near(ls.responseDb(20.0, 48000.0), 4.5, 0.15, "low shelf bass ~+4.5dB");
        near(ls.responseDb(10000.0, 48000.0), 0.0, 0.05, "low shelf treble ~0dB");

        // HighShelf 高频端精确度
        AudioDsp.Filter hs = new AudioDsp.Filter(AudioDsp.FilterType.HIGH_SHELF, 8000f, -3.0f, 0.707f);
        near(hs.responseDb(18000.0, 48000.0), -3.0, 0.25, "high shelf treble ~-3dB");
        near(hs.responseDb(100.0, 48000.0), 0.0, 0.05, "high shelf bass ~0dB");

        // AutoEq 标准 EqualizerAPO .txt 解析
        String autoEqTxt = "Preamp: -6.2 dB\n"
            + "Filter 1: ON LSC Fc 105 Hz Gain 5.5 dB Q 0.70\n"
            + "Filter 2: ON PK Fc 2400 Hz Gain -3.2 dB Q 1.80\n"
            + "Filter 3: ON HSC Fc 10000 Hz Gain 2.0 dB Q 0.70\n"
            + "Filter 4: OFF PK Fc 500 Hz Gain 4.0 dB Q 1.00\n";
        AudioDsp.AutoEqPreset preset = AudioDsp.parseAutoEq("HD600", autoEqTxt);
        check("HD600".equals(preset.name), "AutoEq name");
        near(preset.preampDb, -6.2, 0.01, "AutoEq preamp");
        check(preset.filters.size() == 3, "AutoEq skips OFF filter");
        check(preset.filters.get(0).type == AudioDsp.FilterType.LOW_SHELF, "LSC mapped to LOW_SHELF");
        check(preset.filters.get(1).type == AudioDsp.FilterType.PEAK, "PK mapped to PEAK");
        check(preset.filters.get(2).type == AudioDsp.FilterType.HIGH_SHELF, "HSC mapped to HIGH_SHELF");

        // SoundProfile 旁路 / Headroom / 交叉馈送安全边界
        SoundProfile sp = new SoundProfile();
        sp.applyAutoEq(preset);
        check(sp.eq && sp.response(105f) > 1.0f, "AutoEq active response");
        check(AudioDsp.safeHeadroomDb(sp) < 0f, "headroom negative dB");
        sp.bypass = true;
        near(sp.response(105f), 0.0, 1e-6, "bypass yields 0 dB");
        near(AudioDsp.safeHeadroomDb(sp), 0.0, 1e-6, "bypass yields 0 headroom");
        near(sp.channel(true), 1.0, 1e-6, "bypass yields unity left");
        sp.bypass = false;
        sp.crossfeed = 100;
        check(sp.channel(true) > 0f && sp.channel(true) <= 1f, "crossfeed gain bounded");
        check(AudioDsp.crossfeedBleed(150) == AudioDsp.crossfeedBleed(100), "crossfeed clamped at 100%");
    }

    private static void testPerceptualPalette() {
        int[] redArt = new int[64];
        Arrays.fill(redArt, 0xffd03848);
        PerceptualPalette.Swatch sw = PerceptualPalette.fromPixels(redArt);
        float[] amb = PerceptualPalette.rgbToHsl(sw.ambient);
        float[] acc = PerceptualPalette.rgbToHsl(sw.accent);
        check(amb[2] <= 0.25f, "ambient stays dark for glass legibility");
        check(acc[2] >= 0.75f, "accent stays bright for dark background contrast");
        // 纯灰像素回退为中性银白
        PerceptualPalette.Swatch gray = PerceptualPalette.fromPixels(new int[]{0xff202020, 0xff808080});
        check(gray.accent == Theme.SILVER, "achromatic cover falls back to silver");
    }
}
