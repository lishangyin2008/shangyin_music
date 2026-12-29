package studio.flow.provider;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import studio.flow.match.TrackMatcher;

/**
 * 跨平台歌手模型（纯 Java 8，零 Android 依赖）。
 * - 支持合并网易云音乐与 QQ 音乐同名歌手；
 * - 介绍文案策略：仅一个平台有介绍时直接使用该平台；双平台均有介绍时按设置优先级（0=网易云优先，1=QQ 优先）；
 * - 歌手歌曲通过 UnifiedSearch.merge 去重合并展示，保留双平台自动换源 ID。
 */
public final class ArtistInfo {
    public static final int BIO_NETEASE_FIRST = 0;
    public static final int BIO_QQ_FIRST = 1;

    public String name = "";
    public String avatarUrl = "";
    public long neteaseId;
    public String qqMid = "";
    public int origins;
    public String neteaseBio = "";
    public String qqBio = "";
    public int neteaseCount;
    public int qqCount;
    public int mergedCount;
    public String neteaseError = "";
    public String qqError = "";
    public final List<OnlineTrack> tracks = new ArrayList<>();

    public ArtistInfo() {}

    public ArtistInfo(String name, String avatarUrl, long neteaseId, String qqMid, int origins) {
        this.name = name == null ? "" : name.trim();
        this.avatarUrl = avatarUrl == null ? "" : avatarUrl.trim();
        this.neteaseId = Math.max(0, neteaseId);
        this.qqMid = qqMid == null ? "" : qqMid.trim();
        this.origins = origins;
    }

    public ArtistInfo copy() {
        ArtistInfo c = new ArtistInfo(name, avatarUrl, neteaseId, qqMid, origins);
        c.neteaseBio = neteaseBio;
        c.qqBio = qqBio;
        c.neteaseCount = neteaseCount;
        c.qqCount = qqCount;
        c.mergedCount = mergedCount;
        c.neteaseError = neteaseError;
        c.qqError = qqError;
        for (OnlineTrack t : tracks) c.tracks.add(t.copy());
        return c;
    }

    public String sourceLabel() {
        boolean n = (origins & OnlineTrack.Platform.NETEASE.originBit) != 0;
        boolean q = (origins & OnlineTrack.Platform.QQ.originBit) != 0;
        if (n && q) return "网易云 · QQ 音乐";
        if (n) return "网易云音乐";
        if (q) return "QQ 音乐";
        return "未知平台";
    }

    /** 根据设置优先级选择歌手介绍文本与来源标签；返回数组 [bioText, sourceName]。 */
    public String[] resolveBio(int priority) {
        String nb = neteaseBio == null ? "" : neteaseBio.trim();
        String qb = qqBio == null ? "" : qqBio.trim();
        boolean hasN = !nb.isEmpty();
        boolean hasQ = !qb.isEmpty();
        if (hasN && !hasQ) return new String[]{nb, "网易云音乐"};
        if (!hasN && hasQ) return new String[]{qb, "QQ 音乐"};
        if (hasN && hasQ) {
            return priority == BIO_QQ_FIRST
                ? new String[]{qb, "QQ 音乐"}
                : new String[]{nb, "网易云音乐"};
        }
        return new String[]{"", ""};
    }

    /** 将网易云与 QQ 的歌手搜索结果按规范化名称合并（简繁/大小写/空格归一）。 */
    public static List<ArtistInfo> mergeArtists(List<ArtistInfo> neList, List<ArtistInfo> qqList) {
        List<ArtistInfo> out = new ArrayList<>();
        Map<String, Integer> byKey = new HashMap<>();
        if (neList != null) {
            for (ArtistInfo a : neList) {
                if (a == null || a.name.isEmpty()) continue;
                String key = TrackMatcher.normText(a.name);
                if (byKey.containsKey(key)) continue;
                byKey.put(key, out.size());
                out.add(a.copy());
            }
        }
        if (qqList != null) {
            for (ArtistInfo q : qqList) {
                if (q == null || q.name.isEmpty()) continue;
                String key = TrackMatcher.normText(q.name);
                Integer idx = byKey.get(key);
                if (idx != null) {
                    ArtistInfo target = out.get(idx);
                    target.origins |= q.origins;
                    if (target.qqMid.isEmpty() && !q.qqMid.isEmpty()) target.qqMid = q.qqMid;
                    if (target.avatarUrl.isEmpty() && !q.avatarUrl.isEmpty()) target.avatarUrl = q.avatarUrl;
                    if (target.qqBio.isEmpty() && !q.qqBio.isEmpty()) target.qqBio = q.qqBio;
                    target.qqCount = Math.max(target.qqCount, q.qqCount);
                } else {
                    byKey.put(key, out.size());
                    out.add(q.copy());
                }
            }
        }
        return out;
    }

    /** 合并两个平台同一歌手的曲目列表，精确去重并保留双源 ID。 */
    public void applyMergedTracks(List<OnlineTrack> neSongs, List<OnlineTrack> qqSongs) {
        UnifiedSearch.Result res = UnifiedSearch.merge(neSongs, qqSongs);
        this.tracks.clear();
        this.tracks.addAll(res.tracks);
        this.neteaseCount = res.neteaseCount;
        this.qqCount = res.qqCount;
        this.mergedCount = res.mergedCount;
    }

    public String summaryLine() {
        StringBuilder b = new StringBuilder();
        b.append("共 ").append(tracks.size()).append(" 首");
        if (mergedCount > 0) b.append(" · 双平台合并 ").append(mergedCount).append(" 首");
        if (!neteaseError.isEmpty() || !qqError.isEmpty()) {
            b.append(" · ");
            if (!neteaseError.isEmpty() && !qqError.isEmpty()) b.append("双平台暂不可用");
            else if (!neteaseError.isEmpty()) b.append("网易云暂不可用");
            else b.append("QQ 音乐暂不可用");
        }
        return b.toString();
    }
}
