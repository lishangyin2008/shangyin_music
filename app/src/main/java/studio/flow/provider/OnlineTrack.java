package studio.flow.provider;

import studio.flow.match.TrackMatcher;

/** 跨平台统一在线歌曲模型（纯 Java 8，零 Android 依赖）。 */
public final class OnlineTrack {
    public enum Platform {
        NETEASE(4, "网易云"),
        QQ(8, "QQ音乐");

        public final int originBit;
        public final String label;

        Platform(int originBit, String label) {
            this.originBit = originBit;
            this.label = label;
        }
    }

    public String isrc="",year="",genre="";
    public String title = "";
    public String artist = "";
    public String album = "";
    public String coverUrl = "";
    public int durationMs;
    public int origins;
    public long neteaseId;
    public String qqMid = "";
    public boolean vipOnly;
    public String note = "";

    public OnlineTrack() {}

    public static OnlineTrack netease(long id, String title, String artist, String album,
                                      int durationMs, String coverUrl, boolean vipOnly) {
        OnlineTrack t = new OnlineTrack();
        t.neteaseId = id;
        t.origins = Platform.NETEASE.originBit;
        t.title = title == null ? "" : title;
        t.artist = artist == null ? "" : artist;
        t.album = album == null ? "" : album;
        t.durationMs = Math.max(0, durationMs);
        t.coverUrl = coverUrl == null ? "" : coverUrl;
        t.vipOnly = vipOnly;
        return t;
    }

    public static OnlineTrack qq(String mid, String title, String artist, String album,
                                 int durationMs, String coverUrl, boolean vipOnly) {
        OnlineTrack t = new OnlineTrack();
        t.qqMid = mid == null ? "" : mid;
        t.origins = Platform.QQ.originBit;
        t.title = title == null ? "" : title;
        t.artist = artist == null ? "" : artist;
        t.album = album == null ? "" : album;
        t.durationMs = Math.max(0, durationMs);
        t.coverUrl = coverUrl == null ? "" : coverUrl;
        t.vipOnly = vipOnly;
        return t;
    }

    public TrackMatcher.Candidate asCandidate() {
        return new TrackMatcher.Candidate(title, artist, album, durationMs, origins, false);
    }

    public String sourceLabel() {
        boolean n = (origins & Platform.NETEASE.originBit) != 0;
        boolean q = (origins & Platform.QQ.originBit) != 0;
        if (n && q) return "网易云 · QQ音乐";
        if (n) return "网易云";
        if (q) return "QQ音乐";
        return "未知";
    }

    public OnlineTrack copy() {
        OnlineTrack c = new OnlineTrack();
        c.isrc=isrc;c.genre=genre;c.year=year;
        c.title = title; c.artist = artist; c.album = album; c.coverUrl = coverUrl;
        c.durationMs = durationMs; c.origins = origins;
        c.neteaseId = neteaseId; c.qqMid = qqMid; c.vipOnly = vipOnly; c.note = note;
        return c;
    }
}
