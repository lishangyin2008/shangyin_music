package studio.flow.provider;

import java.util.*;
import java.util.concurrent.*;
import studio.flow.match.TrackMatcher;

/**
 * 双平台并发统一搜索聚合器（纯 Java 8）：
 * - 并行检索网易云音乐与 QQ 音乐；
 * - 使用 TrackMatcher 智能合并同一录音，保留双平台 ID（供自动换源播放使用）；
 * - 任一平台网络异常/受限不阻塞另一平台返回，并诚实反馈错误摘要。
 */
public final class UnifiedSearch {
    public static final class Result {
        public final List<OnlineTrack> tracks = new ArrayList<>();
        public int neteaseCount;
        public int qqCount;
        public int mergedCount;
        public String neteaseError = "";
        public String qqError = "";

        public String statusLine() {
            StringBuilder b = new StringBuilder();
            b.append("网易云 ");
            b.append(neteaseError.isEmpty() ? neteaseCount + " 首" : "暂不可用");
            b.append("  ·  QQ 音乐 ");
            b.append(qqError.isEmpty() ? qqCount + " 首" : "暂不可用");
            if (mergedCount > 0) b.append("  ·  合并 ").append(mergedCount).append(" 首");
            return b.toString();
        }
    }

    private static final ExecutorService POOL = Executors.newFixedThreadPool(2);

    private UnifiedSearch() {}

    public static Result searchBoth(String keyword, int limit,
                                    final MusicProvider netease, final String neteaseCookie,
                                    final MusicProvider qq, final String qqCookie) {
        final Result out = new Result();
        if (keyword == null || keyword.trim().isEmpty()) return out;
        final String q = keyword.trim();

        Future<List<OnlineTrack>> fN = POOL.submit(() -> netease.search(q, limit, neteaseCookie));
        Future<List<OnlineTrack>> fQ = POOL.submit(() -> qq.search(q, limit, qqCookie));

        List<OnlineTrack> listN = Collections.emptyList();
        List<OnlineTrack> listQ = Collections.emptyList();
        try {
            listN = fN.get(12, TimeUnit.SECONDS);
            out.neteaseCount = listN.size();
        } catch (Exception e) {
            out.neteaseError = brief(e);
        }
        try {
            listQ = fQ.get(12, TimeUnit.SECONDS);
            out.qqCount = listQ.size();
        } catch (Exception e) {
            out.qqError = brief(e);
        }
        Result merged = merge(listN, listQ);
        out.tracks.addAll(merged.tracks);
        out.mergedCount = merged.mergedCount;
        return out;
    }

    /** 确定性双平台合并（可被 FlowTest 离线直接单测）。 */
    public static Result merge(List<OnlineTrack> neteaseList, List<OnlineTrack> qqList) {
        Result res = new Result();
        if (neteaseList != null) res.neteaseCount = neteaseList.size();
        if (qqList != null) res.qqCount = qqList.size();

        Map<String, List<Integer>> byCore = new HashMap<>();
        if (neteaseList != null) {
            for (OnlineTrack t : neteaseList) {
                if (t == null || t.title.isEmpty()) continue;
                int idx = res.tracks.size();
                res.tracks.add(t.copy());
                byCore.computeIfAbsent(TrackMatcher.coreKey(t.title), k -> new ArrayList<>()).add(idx);
            }
        }
        if (qqList != null) {
            for (OnlineTrack q : qqList) {
                if (q == null || q.title.isEmpty()) continue;
                String key = TrackMatcher.coreKey(q.title);
                List<Integer> candidates = byCore.getOrDefault(key, Collections.emptyList());
                int found = -1;
                TrackMatcher.Candidate qc = q.asCandidate();
                for (int idx : candidates) {
                    OnlineTrack existing = res.tracks.get(idx);
                    if ((existing.origins & OnlineTrack.Platform.QQ.originBit) != 0) continue;
                    if (TrackMatcher.match(existing.asCandidate(), qc).isAutoMerge()) {
                        found = found == -1 ? idx : -2;
                    }
                }
                if (found >= 0) {
                    OnlineTrack target = res.tracks.get(found);
                    target.origins |= q.origins;
                    if (target.qqMid.isEmpty()) target.qqMid = q.qqMid;
                    if (target.coverUrl.isEmpty()) target.coverUrl = q.coverUrl;
                    if (target.album.isEmpty()) target.album = q.album;
                    target.vipOnly = target.vipOnly && q.vipOnly;
                    res.mergedCount++;
                } else {
                    int idx = res.tracks.size();
                    res.tracks.add(q.copy());
                    byCore.computeIfAbsent(key, k -> new ArrayList<>()).add(idx);
                }
            }
        }
        return res;
    }

    private static String brief(Throwable t) {
        Throwable cur = t;
        if (cur instanceof ExecutionException && cur.getCause() != null) cur = cur.getCause();
        String msg = cur.getMessage();
        if (msg == null || msg.trim().isEmpty()) msg = cur.getClass().getSimpleName();
        return msg.length() > 48 ? msg.substring(0, 46) + "…" : msg;
    }
}
