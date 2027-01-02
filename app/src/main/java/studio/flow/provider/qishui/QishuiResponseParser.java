/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 合规复用声明：
 * 本文件的纯 Java 响应解析、19 位雪花 ID 文本保留、歌单游标防死循环、
 * bit_rates 脱敏与错误码分类逻辑，适配自 raclen/AnhePlayer-Mobile (GPL-3.0,
 * v2.1.35, commit df8d0b7f08ca7a48d51bd33a956d45fcf5094831) 的：
 *   - source/qishui/QishuiAccountApi.kt (QishuiAccountResponses & smsErrorMessage)
 *   - source/qishui/QishuiPlaylistDetail.kt
 *   - source/lx/QishuiTrackMapping.kt
 *   - source/qishui/QishuiCarApi.kt (错误码分类)
 * 见 NOTICES.md 与 docs/THIRD_PARTY_ANHE.md。
 *
 * 安全边界：本文件不含比亚迪车机 client_key / signature / com.luna.music.car、
 * LunaOpenSDK / LunaPC 伪装头、xor5Hex / msToken 或 Spade/CENC 解密代码。
 */
package studio.flow.provider.qishui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import studio.flow.provider.PlatformModule.AccountProfile;
import studio.flow.provider.PlatformModule.ErrorCode;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.PlatformException;
import studio.flow.provider.PlatformModule.PlaylistSummary;
import studio.flow.provider.PlatformModule.Track;
import studio.flow.provider.internal.SafeJson;

final class QishuiResponseParser {
    static final int DEFAULT_PAGE_SIZE = 50;
    private static final Pattern HTML_TAGS = Pattern.compile("<[^>]+>");

    static final class BitRateInfo {
        final long br;
        final long size;
        final String quality;

        BitRateInfo(long br, long size, String quality) {
            this.br = br;
            this.size = size;
            this.quality = quality == null ? "" : quality;
        }
    }

    static final class TrackPage {
        final String title;
        final List<Track> items;
        final int totalCount;
        final String nextCursor;
        final boolean hasMore;

        TrackPage(String title, List<Track> items, int totalCount, String nextCursor, boolean hasMore) {
            this.title = title == null ? "" : title;
            this.items = items == null ? Collections.<Track>emptyList() : items;
            this.totalCount = totalCount;
            this.nextCursor = nextCursor == null ? "" : nextCursor;
            this.hasMore = hasMore;
        }
    }

    private QishuiResponseParser() {}

    static String cleanText(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        return HTML_TAGS.matcher(raw).replaceAll("")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .trim();
    }

    /** 校验数字歌单 ID（1–30 位，不全为零），完整保留前导零与 19 位雪花 ID。 */
    static String validatePlaylistId(String value) throws PlatformException {
        if (value == null) throw invalidPlaylistParam();
        String trimmed = value.trim();
        if (trimmed.isEmpty() || trimmed.length() > 30) throw invalidPlaylistParam();
        boolean nonZero = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c < '0' || c > '9') throw invalidPlaylistParam();
            if (c != '0') nonZero = true;
        }
        if (!nonZero) throw invalidPlaylistParam();
        return trimmed;
    }

    static String normalizeCover(Object node) {
        if (node instanceof String) {
            return normalizeHttpsUrl((String) node);
        }
        if (!(node instanceof Map)) return "";
        Map<String, Object> info = SafeJson.asObject(node);
        String uri = SafeJson.str(info, "uri").trim();
        String template = SafeJson.str(info, "template_prefix").trim();
        List<Object> urls = SafeJson.asArray(info.get("urls"));
        String first = "";
        for (Object item : urls) {
            if (item instanceof String) {
                String candidate = normalizeHttpsUrl((String) item);
                if (!candidate.isEmpty()) {
                    first = candidate;
                    break;
                }
            }
        }
        if (!first.isEmpty() && !uri.isEmpty() && first.endsWith("/")) {
            String suffix = template.isEmpty() ? "" : ("~" + template + "-image.image");
            return first + uri + suffix;
        }
        if (!first.isEmpty()) {
            return (uri.isEmpty() || first.contains(uri)) ? first : (first + uri);
        }
        if (!uri.isEmpty() && !template.isEmpty()) {
            return "https://p3-luna.douyinpic.com/img/" + uri + "~" + template + "-resize:960:960.png";
        }
        return "";
    }

    private static String normalizeHttpsUrl(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.startsWith("http://")) s = "https://" + s.substring("http://".length());
        return s.startsWith("https://") ? s : "";
    }

    static AccountProfile parseProfile(Map<String, Object> root) throws PlatformException {
        Map<String, Object> data = SafeJson.optObj(root, "data");
        Map<String, Object> container = data != null ? data : root;
        Map<String, Object> nested = SafeJson.optObj(container, "data");
        Map<String, Object> info = SafeJson.optObj(container, "my_info");
        if (info == null) info = SafeJson.optObj(container, "user");
        if (info == null && nested != null) info = SafeJson.optObj(nested, "my_info");
        if (info == null && nested != null) info = SafeJson.optObj(nested, "user");
        if (info == null && nested != null) info = nested;
        if (info == null) info = container;

        String uid = SafeJson.firstIdStr(info, "id", "uid", "user_id", "user_id_str");
        if (uid.isEmpty()) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水账号资料缺少用户 ID");
        }
        String nickname = cleanText(SafeJson.firstStr(info, "nickname", "name", "screen_name", "accountName"));
        String douyinId = SafeJson.firstStr(info, "douyin_id", "unique_id", "short_id");
        String avatar = firstAvatar(info);
        Boolean vip = SafeJson.nullableBool(info, "is_vip");
        String vipHint = vip != null && vip.booleanValue() ? "VIP" : "";
        return new AccountProfile(uid, nickname, avatar, douyinId, vipHint);
    }

    private static String firstAvatar(Map<String, Object> info) {
        String direct = normalizeHttpsUrl(SafeJson.firstStr(info,
                "avatar_url", "avatar", "thumb_avatar_url", "medium_avatar_url"));
        if (!direct.isEmpty()) return direct;
        Map<String, Object> obj = SafeJson.optObj(info, "avatar_larger");
        if (obj == null) obj = SafeJson.optObj(info, "avatar_thumb");
        if (obj == null) return "";
        List<Object> list = SafeJson.asArray(obj.get("url_list"));
        if (list.isEmpty()) list = SafeJson.asArray(obj.get("urls"));
        for (Object item : list) {
            if (item instanceof String) {
                String url = normalizeHttpsUrl((String) item);
                if (!url.isEmpty()) return url;
            }
        }
        return "";
    }

    /** 解析统一网关及汽水账号歌单结构（兼容 base_info / resource_cnt / mixed_collections）。 */
    static List<PlaylistSummary> parsePlaylists(Map<String, Object> root, boolean collectedFallback)
            throws PlatformException {
        Map<String, Object> data = SafeJson.optObj(root, "data");
        Map<String, Object> container = data != null ? data : root;
        List<Object> rows = SafeJson.optArr(container, "playlists");
        if (rows == null) rows = SafeJson.optArr(container, "playlist_list");
        if (rows == null) rows = SafeJson.optArr(container, "mixed_collections");
        if (rows == null) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水账号歌单列表格式异常，请稍后重试");
        }
        LinkedHashMap<String, PlaylistSummary> unique = new LinkedHashMap<>();
        for (Object entry : rows) {
            if (!(entry instanceof Map)) continue;
            Map<String, Object> m = SafeJson.asObject(entry);
            Map<String, Object> pl = SafeJson.optObj(m, "playlist");
            if (pl == null) {
                Map<String, Object> entity = SafeJson.optObj(m, "entity");
                if (entity != null) pl = SafeJson.optObj(entity, "playlist");
            }
            if (pl == null) pl = m;
            PlaylistSummary summary = mapPlaylist(pl, collectedFallback);
            if (summary == null || unique.containsKey(summary.id)) continue;
            unique.put(summary.id, summary);
        }
        if (!rows.isEmpty() && unique.isEmpty() && container.get("mixed_collections") == null) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水账号歌单列表格式异常，请稍后重试");
        }
        return unique.isEmpty() ? Collections.<PlaylistSummary>emptyList() : new ArrayList<>(unique.values());
    }

    private static PlaylistSummary mapPlaylist(Map<String, Object> pl, boolean collectedFallback) {
        Map<String, Object> base = SafeJson.optObj(pl, "base_info");
        if (base == null) base = pl;
        String id = SafeJson.firstIdStr(base, "id", "playlist_id");
        if (id.isEmpty() || "0".equals(id)) return null;
        String name = cleanText(SafeJson.firstStr(base, "title", "name"));
        if (name.isEmpty()) return null;

        Object coverNode = null;
        Map<String, Object> displayInfo = SafeJson.optObj(pl, "display_info");
        if (displayInfo != null) coverNode = displayInfo.get("url_cover");
        if (coverNode == null) coverNode = pl.get("url_cover");
        if (coverNode == null) coverNode = pl.get("cover");
        if (coverNode == null) coverNode = pl.get("cover_url");
        String cover = normalizeCover(coverNode);

        int count = -1;
        Map<String, Object> resourceCnt = SafeJson.optObj(pl, "resource_cnt");
        String[] countKeys = {"track_cnt", "count_tracks", "track_count", "song_count", "songCount", "resource_cnt"};
        for (String key : countKeys) {
            Long v = resourceCnt != null ? SafeJson.nullableLong(resourceCnt, key) : null;
            if (v == null) v = SafeJson.nullableLong(pl, key);
            if (v == null) v = SafeJson.nullableLong(base, key);
            if (v != null && v.longValue() >= 0L && v.longValue() <= Integer.MAX_VALUE) {
                count = v.intValue();
                break;
            }
        }

        String creator = "";
        Map<String, Object> owner = SafeJson.optObj(pl, "owner");
        if (owner == null) {
            Map<String, Object> rel = SafeJson.optObj(pl, "relation_info");
            if (rel != null) owner = SafeJson.optObj(rel, "owner");
        }
        if (owner != null) {
            creator = cleanText(SafeJson.firstStr(owner, "nickname", "name"));
        } else {
            creator = cleanText(SafeJson.str(pl, "creator"));
        }

        Long typeVal = SafeJson.nullableLong(base, "type");
        boolean isDefaultLiked = typeVal != null && typeVal.longValue() == 1L;
        Boolean isPrivate = SafeJson.nullableBool(base, "is_private");
        boolean subscribed = SafeJson.bool(pl, "subscribed", collectedFallback && !isDefaultLiked);
        return new PlaylistSummary(id, id, name, cover, creator, count, subscribed, isDefaultLiked, isPrivate);
    }

    /** 仅明确公开的普通歌单允许匿名读目录；私密、未知及「我喜欢」须带当前账号上下文。 */
    static boolean isExplicitlyPublic(PlaylistSummary summary) {
        return summary != null && Boolean.FALSE.equals(summary.isPrivate) && !summary.isDefault;
    }

    /** 解析统一网关、公共搜索(base_info)及账号歌单精简曲目，严禁复制 player_info 播放凭据。 */
    static Track parseTrack(Map<String, Object> track) {
        if (track == null || track.isEmpty()) return null;
        Map<String, Object> base = SafeJson.optObj(track, "base_info");
        if (base != null) {
            return parseSearchTrack(track, base);
        }
        // 统一网关结构（含 title/artist/durationMs）
        String gwTitle = SafeJson.str(track, "title");
        if (!gwTitle.isEmpty()) {
            String id = SafeJson.idStr(track, "id");
            if (id.trim().isEmpty()) return null;
            long durationMs = Math.max(0L, SafeJson.longVal(track, "durationMs", 0L));
            return new Track(
                    Id.QISHUI,
                    id,
                    cleanText(gwTitle),
                    SafeJson.str(track, "artist"),
                    SafeJson.str(track, "album"),
                    normalizeCover(track.get("cover")),
                    durationMs
            );
        }
        return parseLunaTrack(track);
    }

    private static Track parseSearchTrack(Map<String, Object> track, Map<String, Object> base) {
        String songId = SafeJson.idStr(base, "id").trim();
        if (songId.isEmpty()) return null;
        String title = cleanText(SafeJson.str(base, "name"));
        if (title.isEmpty()) return null;
        Map<String, Object> related = SafeJson.obj(track, "related_info");
        String artist = joinArtists(SafeJson.asArray(related.get("artist_links")));
        Map<String, Object> albumLink = SafeJson.obj(related, "album_link");
        String albumName = cleanText(SafeJson.str(albumLink, "name"));
        String cover = normalizeCover(SafeJson.obj(track, "display_info").get("cover_url"));
        long durationMs = Math.max(0L, SafeJson.longVal(base, "duration_ms", 0L));
        return new Track(Id.QISHUI, songId, title, artist, albumName, cover, durationMs);
    }

    private static Track parseLunaTrack(Map<String, Object> track) {
        String songId = SafeJson.idStr(track, "id").trim();
        if (songId.isEmpty()) return null;
        String title = cleanText(SafeJson.firstStr(track, "name", "trackName"));
        if (title.isEmpty()) return null;
        String artist = joinArtists(SafeJson.asArray(track.get("artists")));
        Map<String, Object> album = SafeJson.obj(track, "album");
        String albumName = cleanText(SafeJson.str(album, "name"));
        String cover = normalizeCover(album.get("url_cover"));
        Long durationMs = SafeJson.nullableLong(track, "duration");
        if (durationMs == null) durationMs = SafeJson.nullableLong(track, "duration_ms");
        long clamped = durationMs == null ? 0L : Math.max(0L, durationMs.longValue());
        return new Track(Id.QISHUI, songId, title, artist, albumName, cover, clamped);
    }

    /** 仅提取 br / size / quality 三个脱敏目录字段，绝不保留 player_info URL 或 token。 */
    static List<BitRateInfo> sanitizeBitRates(Map<String, Object> track) {
        if (track == null) return Collections.emptyList();
        List<BitRateInfo> direct = extractBitRates(track.get("bit_rates"));
        if (!direct.isEmpty()) return direct;
        Map<String, Object> playerInfo = SafeJson.optObj(track, "player_info");
        if (playerInfo == null) return Collections.emptyList();
        List<BitRateInfo> full = extractBitRates(SafeJson.obj(playerInfo, "full").get("bit_rates"));
        if (!full.isEmpty()) return full;
        return extractBitRates(SafeJson.obj(playerInfo, "preview").get("bit_rates"));
    }

    private static List<BitRateInfo> extractBitRates(Object node) {
        if (!(node instanceof List)) return Collections.emptyList();
        List<Object> rows = SafeJson.asArray(node);
        List<BitRateInfo> out = new ArrayList<>();
        for (Object entry : rows) {
            if (!(entry instanceof Map)) continue;
            Map<String, Object> m = SafeJson.asObject(entry);
            long br = Math.max(0L, SafeJson.longVal(m, "br", 0L));
            long size = Math.max(0L, SafeJson.longVal(m, "size", 0L));
            String quality = SafeJson.str(m, "quality").trim();
            if (br > 0L || size > 0L || !quality.isEmpty()) {
                out.add(new BitRateInfo(br, size, quality));
            }
        }
        return out;
    }

    /** 解析歌单曲目分页（含游标前进校验与正计数空结果拦截）。 */
    static TrackPage parsePlaylistTracks(Map<String, Object> root, String currentCursor,
                                         boolean carFormat, Integer expectedCount) throws PlatformException {
        Map<String, Object> data = SafeJson.optObj(root, "data");
        Map<String, Object> container = data != null ? data : root;
        List<Object> rows = SafeJson.optArr(container, "tracks");
        if (rows == null && carFormat) {
            rows = SafeJson.optArr(container, "media_entities");
            if (rows == null) rows = SafeJson.optArr(container, "media_list");
        }
        if (rows == null) {
            rows = SafeJson.optArr(container, "media_resources");
        }
        if (rows == null) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水未返回歌单歌曲列表，请稍后重试");
        }

        LinkedHashMap<String, Track> unique = new LinkedHashMap<>();
        for (Object raw : rows) {
            if (!(raw instanceof Map)) continue;
            Map<String, Object> item = SafeJson.asObject(raw);
            Map<String, Object> entity = SafeJson.optObj(item, "entity");
            Map<String, Object> candidate = SafeJson.optObj(item, "track_entity");
            if (candidate == null && entity != null) candidate = SafeJson.obj(entity, "media").isEmpty() ? null : SafeJson.optObj(SafeJson.obj(entity, "media"), "track_entity");
            if (candidate == null && entity != null) candidate = SafeJson.optObj(entity, "track_entity");
            if (candidate == null && entity != null) candidate = SafeJson.optObj(SafeJson.obj(entity, "track_wrapper"), "track");
            if (candidate == null && entity != null) candidate = SafeJson.optObj(entity, "track");
            if (candidate == null) candidate = SafeJson.optObj(SafeJson.obj(item, "track_wrapper"), "track");
            if (candidate == null) candidate = SafeJson.optObj(item, "track");
            if (candidate == null && (item.get("base_info") instanceof Map || !SafeJson.idStr(item, "id").isEmpty())) {
                candidate = item;
            }
            if (candidate == null) continue;
            Track track = parseTrack(candidate);
            if (track != null && !unique.containsKey(track.id)) {
                unique.put(track.id, track);
            }
        }

        Map<String, Object> playlistObj = SafeJson.optObj(container, "playlist");
        Map<String, Object> base = playlistObj != null ? SafeJson.optObj(playlistObj, "base_info") : null;
        if (base == null) base = playlistObj;

        String next = SafeJson.firstStr(container, "next_cursor", "nextCursor");
        Object moreObj = container.containsKey("has_more") ? container.get("has_more") : container.get("hasMore");
        boolean hasMore;
        if (moreObj == null) {
            hasMore = !carFormat && !next.isEmpty() && !next.equals(currentCursor) && !"0".equals(next);
        } else {
            Boolean parsedMore = container.containsKey("has_more")
                    ? SafeJson.nullableBool(container, "has_more")
                    : SafeJson.nullableBool(container, "hasMore");
            if (parsedMore == null) {
                throw new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水歌单分页状态异常，请稍后重试");
            }
            hasMore = parsedMore.booleanValue();
        }
        if (hasMore && (next.isEmpty() || next.equals(currentCursor) || (carFormat && "0".equals(next)))) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水歌单的下一页没有前进，请稍后重试");
        }
        if (unique.isEmpty() && (!rows.isEmpty() || hasMore)) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水返回的歌单歌曲无法识别，请稍后重试");
        }
        Long detailCount = null;
        if (playlistObj != null) {
            detailCount = SafeJson.nullableLong(SafeJson.obj(playlistObj, "resource_cnt"), "track_cnt");
        }
        if (detailCount == null && base != null) {
            detailCount = SafeJson.nullableLong(base, "count_tracks");
        }
        if (detailCount == null) detailCount = SafeJson.nullableLong(container, "totalCount");
        int resolvedTotal = detailCount != null && detailCount.longValue() >= 0L && detailCount.longValue() <= Integer.MAX_VALUE
                ? detailCount.intValue() : -1;
        boolean atStart = currentCursor == null || currentCursor.isEmpty() || "0".equals(currentCursor);
        int expected = resolvedTotal > 0 ? resolvedTotal : (expectedCount != null ? expectedCount.intValue() : 0);
        if (unique.isEmpty() && atStart && expected > 0) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "歌单有歌曲，但汽水未返回可读取的曲目，请刷新后重试");
        }
        String title = base != null ? cleanText(SafeJson.firstStr(base, "title", "name")) : "";
        List<Track> items = unique.isEmpty() ? Collections.<Track>emptyList() : new ArrayList<>(unique.values());
        return new TrackPage(title, items, resolvedTotal, hasMore ? next : "", hasMore);
    }

    /** 汽水/抖音业务错误脱敏分类（适配自 QishuiCarApi 与 QishuiAccountApi）。 */
    static void ensureBusinessSuccess(Map<String, Object> root) throws PlatformException {
        if (root == null) return;
        Map<String, Object> data = SafeJson.optObj(root, "data");
        Long errNo = firstNonZero(root, "err_no", "status_code");
        if (errNo == null) errNo = firstNonZero(SafeJson.obj(root, "status_info"), "status_code");
        if (errNo == null && data != null) errNo = firstNonZero(data, "error_code", "status_code");
        if (errNo == null && data != null) errNo = firstNonZero(SafeJson.obj(data, "status_info"), "status_code");
        if (errNo == null) return;

        int code = (int) errNo.longValue();
        if (code == 28001003 || code == 28001007 || code == 28001008 || code == 10007 || code == 1000016) {
            throw new PlatformException(ErrorCode.SESSION_EXPIRED, 0, String.valueOf(code),
                    "汽水账号登录已失效，请重新登录");
        }
        if (code == 28035007) {
            throw new PlatformException(ErrorCode.SESSION_EXPIRED, 0, String.valueOf(code),
                    "授权码已过期，请重新扫码");
        }
        if (code == 7) {
            throw new PlatformException(ErrorCode.RATE_LIMITED, 0, "7",
                    "汽水限制了请求频率，请稍后重试或改用扫码登录");
        }
        if (code == 1105 || code == 2032 || code == 2046) {
            throw new PlatformException(ErrorCode.RISK_VERIFICATION_REQUIRED, 0, String.valueOf(code),
                    "需要安全验证，请改用扫码登录并在官方客户端确认");
        }
        if (code == 16) {
            throw new PlatformException(ErrorCode.UNAUTHORIZED, 0, "16",
                    "当前客户端暂未开放手机号登录，请改用扫码登录");
        }
        if (code == 1454) {
            throw new PlatformException(ErrorCode.UNAUTHORIZED, 0, "1454",
                    "该手机号关联多个汽水账号，请改用扫码登录");
        }
        if (code >= 1200 && code <= 1300) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, 0, String.valueOf(code),
                    "验证码或手机号错误，请检查后重试");
        }
        throw new PlatformException(ErrorCode.INVALID_RESPONSE, 0, String.valueOf(code),
                "汽水账号服务暂不可用（错误码 " + code + "），请稍后重试");
    }

    private static Long firstNonZero(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Long v = SafeJson.nullableLong(map, key);
            if (v != null && v.longValue() != 0L) return v;
        }
        return null;
    }

    private static String joinArtists(List<Object> rows) {
        if (rows.isEmpty()) return "未知歌手";
        StringBuilder sb = new StringBuilder();
        for (Object item : rows) {
            Map<String, Object> m = SafeJson.asObject(item);
            String name = cleanText(SafeJson.firstStr(m, "name", "simple_display_name"));
            if (name.isEmpty()) {
                name = cleanText(SafeJson.str(SafeJson.obj(m, "user_info"), "nickname"));
            }
            if (name.isEmpty()) continue;
            if (sb.length() > 0) sb.append(" / ");
            sb.append(name);
        }
        return sb.length() == 0 ? "未知歌手" : sb.toString();
    }

    private static PlatformException invalidPlaylistParam() {
        return new PlatformException(ErrorCode.INVALID_RESPONSE, "汽水歌单参数无效");
    }
}
