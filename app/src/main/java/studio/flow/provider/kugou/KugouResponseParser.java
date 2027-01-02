/*
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * 合规复用声明：
 * 本文件的纯 Java 响应解析、分页指纹校验、歌单倒序探测、歌词状态解码、
 * 媒体链接校验与脱敏错误分类逻辑，适配自 raclen/AnhePlayer-Mobile (GPL-3.0,
 * v2.1.35, commit df8d0b7f08ca7a48d51bd33a956d45fcf5094831) 的：
 *   - source/kugou/KugouAccountPlaylists.kt
 *   - source/kugou/KugouAccountTracks.kt
 *   - source/kugou/KugouParser.kt
 *   - source/kugou/KugouLyricsProtocol.kt
 *   - source/kugou/KugouPlaybackProtocol.kt
 *   - source/kugou/KugouApi.kt (ensureSuccess 错误分类)
 * 酷狗协议字段约定同时保留上游 KuGouMusicApi MIT 版权声明：
 *   Copyright (c) 2023 MakcRe (见 NOTICES.md 与 docs/THIRD_PARTY_ANHE.md)。
 *
 * 安全边界：本文件不含任何客户端签名盐值、RSA/AES 密钥、streamKey、
 * 设备风控注册 (/risk/v2/r_register_dev) 或每日领 VIP 逻辑。
 */
package studio.flow.provider.kugou;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import studio.flow.provider.PlatformModule.AccountProfile;
import studio.flow.provider.PlatformModule.ErrorCode;
import studio.flow.provider.PlatformModule.Id;
import studio.flow.provider.PlatformModule.PlatformException;
import studio.flow.provider.PlatformModule.PlaylistSummary;
import studio.flow.provider.PlatformModule.Track;
import studio.flow.provider.internal.SafeJson;

final class KugouResponseParser {
    static final int PAGE_SIZE = 30;
    static final int MAX_PAGES = 200;
    static final String DEFAULT_QUALITY = "128k";
    private static final Pattern HASH_PATTERN = Pattern.compile("[a-f0-9]{32}");
    private static final Pattern HTML_TAGS = Pattern.compile("<[^>]+>");
    private static final String[] LIST_ROW_KEYS = {"playlists", "info", "lists", "list", "data", "Lists"};
    private static final String[] SONG_ROW_KEYS = {"songs", "tracks", "info", "list", "lists", "data", "song_list", "songlist"};

    enum PlaybackAccess { FULL, PREVIEW, UNKNOWN }

    static final class AccountPage<T> {
        final List<T> items;
        final int rawCount;
        final Long total;
        final String fingerprint;

        AccountPage(List<T> items, int rawCount, Long total, String fingerprint) {
            this.items = items == null ? Collections.<T>emptyList() : items;
            this.rawCount = rawCount;
            this.total = total;
            this.fingerprint = fingerprint == null ? "" : fingerprint;
        }
    }

    static final class OrderedTrack {
        final Track track;
        final Long position;

        OrderedTrack(Track track, Long position) {
            this.track = track;
            this.position = position;
        }
    }

    static final class Pagination {
        final int page;
        final long rawCount;
        final boolean hasMore;
        private final Set<String> fingerprints;

        Pagination() {
            this(0, 0L, true, Collections.<String>emptySet());
        }

        private Pagination(int page, long rawCount, boolean hasMore, Set<String> fingerprints) {
            this.page = page;
            this.rawCount = rawCount;
            this.hasMore = hasMore;
            this.fingerprints = fingerprints;
        }

        int requireNextPage() throws PlatformException {
            if (!hasMore) throw new PlatformException(ErrorCode.INVALID_RESPONSE, "歌单已加载完");
            if (page >= MAX_PAGES) throw new PlatformException(ErrorCode.INVALID_RESPONSE, "达到安全加载上限，请分批浏览");
            return page + 1;
        }

        Pagination advance(AccountPage<?> result) throws PlatformException {
            requireNextPage();
            if (result.rawCount < 0 || result.rawCount > PAGE_SIZE) {
                throw new PlatformException(ErrorCode.INVALID_RESPONSE, "酷狗歌单分页数量异常，请刷新后重试");
            }
            if (result.rawCount > 0 && fingerprints.contains(result.fingerprint)) {
                throw new PlatformException(ErrorCode.INVALID_RESPONSE, "酷狗分页未前进，请刷新后重试");
            }
            long consumed = rawCount + result.rawCount;
            boolean more = result.rawCount == PAGE_SIZE
                    && (result.total == null || result.total.longValue() == 0L || consumed < result.total.longValue());
            Set<String> nextFingerprints = new HashSet<>(fingerprints);
            nextFingerprints.add(result.fingerprint);
            return new Pagination(page + 1, consumed, more, Collections.unmodifiableSet(nextFingerprints));
        }
    }

    static final class LyricCandidate {
        final String id;
        final String accessKey;

        LyricCandidate(String id, String accessKey) {
            this.id = id;
            this.accessKey = accessKey;
        }

        @Override public String toString() {
            return "LyricCandidate{hasId=" + !id.isEmpty() + ", hasKey=" + !accessKey.isEmpty() + "}";
        }
    }

    private KugouResponseParser() {}

    static String cleanText(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        return HTML_TAGS.matcher(raw).replaceAll("")
                .replace("&nbsp;", " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .trim();
    }

    static String normalizeCover(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String normalized = raw.trim().replace("{size}", "480");
        if (normalized.startsWith("http://")) {
            normalized = "https://" + normalized.substring("http://".length());
        }
        return normalized.startsWith("https://") ? normalized : "";
    }

    static boolean isValidHash(String value) {
        return value != null && HASH_PATTERN.matcher(value.toLowerCase(Locale.ROOT)).matches();
    }

    static String extractSongHash(Map<String, Object> item) {
        if (item == null) return null;
        Map<String, Object> audio = SafeJson.obj(item, "audio_info");
        Map<String, Object> deprecated = SafeJson.obj(item, "deprecated");
        Map<String, Object> trans = SafeJson.obj(item, "trans_param");
        List<Object> relatedGoods = SafeJson.asArray(item.get("relate_goods"));

        List<String> candidates = new ArrayList<>();
        addIfPresent(candidates, SafeJson.firstStr(item, "hash", "FileHash", "filehash"));
        addIfPresent(candidates, SafeJson.str(item, "hash_128"));
        addIfPresent(candidates, SafeJson.firstStr(audio, "hash", "hash_128"));
        addIfPresent(candidates, SafeJson.str(deprecated, "hash"));
        for (Object entry : relatedGoods) {
            Map<String, Object> m = SafeJson.asObject(entry);
            addIfPresent(candidates, SafeJson.firstStr(m, "hash", "hash_128"));
        }
        addIfPresent(candidates, SafeJson.firstStr(item, "HQFileHash", "320hash", "hash_320"));
        addIfPresent(candidates, SafeJson.firstStr(item, "SQFileHash", "sqhash", "hash_flac"));
        addIfPresent(candidates, SafeJson.firstStr(item, "ResFileHash", "res_hash"));
        addIfPresent(candidates, SafeJson.firstStr(audio, "hash_320", "hash_flac"));
        addIfPresent(candidates, SafeJson.firstStr(trans, "ogg_320_hash", "ogg_128_hash"));

        for (String c : candidates) {
            String lower = c.toLowerCase(Locale.ROOT);
            if (HASH_PATTERN.matcher(lower).matches()) return lower;
        }
        return null;
    }

    private static void addIfPresent(List<String> target, String value) {
        if (value != null && !value.trim().isEmpty()) {
            target.add(value.trim());
        }
    }

    /** 解析统一网关曲目格式，保留原始字符串 ID 与前导零。 */
    static Track parseGatewayTrack(Map<String, Object> m) {
        if (m == null) return null;
        String id = SafeJson.idStr(m, "id");
        if (id.trim().isEmpty()) {
            String hash = extractSongHash(m);
            if (hash == null) return null;
            return parseUpstreamTrack(m);
        }
        long duration = Math.max(0L, SafeJson.longVal(m, "durationMs", 0L));
        return new Track(
                Id.KUGOU,
                id,
                SafeJson.str(m, "title"),
                SafeJson.str(m, "artist"),
                SafeJson.str(m, "album"),
                normalizeCover(SafeJson.str(m, "cover")),
                duration
        );
    }

    /**
     * 解析酷狗上游结构曲目（适配自 KugouParser.song）：
     * relate_goods 必须与选中的 hash 配对，防止不同版本元数据串位。
     */
    static Track parseUpstreamTrack(Map<String, Object> item) {
        if (item == null || item.isEmpty()) return null;
        String hash = extractSongHash(item);
        if (hash == null) return null;

        Map<String, Object> audio = SafeJson.obj(item, "audio_info");
        Map<String, Object> deprecated = SafeJson.obj(item, "deprecated");
        List<Object> relatedGoods = SafeJson.asArray(item.get("relate_goods"));
        Map<String, Object> related = Collections.emptyMap();
        for (Object obj : relatedGoods) {
            Map<String, Object> row = SafeJson.asObject(obj);
            String rowHash = SafeJson.firstStr(row, "hash", "hash_128");
            if (hash.equalsIgnoreCase(rowHash)) {
                related = row;
                break;
            }
        }
        Map<String, Object> relatedInfo = SafeJson.obj(related, "info");

        String combinedName = cleanText(SafeJson.firstStr(item, "name", "filename", "FileName"));
        String singer = cleanText(SafeJson.firstStr(item, "singername", "SingerName", "author_name", "singer"));
        if (singer.isEmpty()) singer = joinNames(SafeJson.asArray(item.get("authors")), "author_name", "name");
        if (singer.isEmpty()) singer = joinNames(SafeJson.asArray(item.get("singerinfo")), "name", "author_name");
        if (singer.isEmpty()) {
            int sep = combinedName.indexOf(" - ");
            if (sep > 0) singer = combinedName.substring(0, sep).trim();
        }

        String title = cleanText(SafeJson.firstStr(item, "ori_audio_name", "OriSongName", "SongName",
                "songname", "songname_original", "audio_name"));
        if (title.isEmpty()) {
            title = cleanText(SafeJson.firstStr(related, "songname", "ori_audio_name"));
        }
        if (title.isEmpty()) {
            int sep = combinedName.indexOf(" - ");
            title = sep >= 0 ? combinedName.substring(sep + 3).trim() : combinedName;
        }
        if (title.isEmpty()) return null;

        Map<String, Object> albumObj = SafeJson.obj(item, "album_info");
        Map<String, Object> albumInfo = SafeJson.obj(item, "albuminfo");
        String albumName = cleanText(SafeJson.firstStr(item, "album_name", "AlbumName", "albumname"));
        if (albumName.isEmpty()) albumName = cleanText(SafeJson.str(albumInfo, "name"));
        if (albumName.isEmpty()) albumName = cleanText(SafeJson.str(albumObj, "album_name"));
        if (albumName.isEmpty()) albumName = cleanText(SafeJson.firstStr(related, "albumname", "album_name"));

        Map<String, Object> trans = SafeJson.obj(item, "trans_param");
        String cover = normalizeCover(SafeJson.firstStr(item, "Image", "image", "cover", "sizable_cover", "imgurl"));
        if (cover.isEmpty()) cover = normalizeCover(SafeJson.firstStr(trans, "union_cover", "sizable_cover", "album_sizable_cover"));
        if (cover.isEmpty()) cover = normalizeCover(SafeJson.str(relatedInfo, "image"));

        long durationMs = 0L;
        Long sec = firstPositiveLong(item, "Duration", "duration", "time_length");
        if (sec == null) sec = firstPositiveLong(deprecated, "duration");
        if (sec == null) sec = firstPositiveLong(relatedInfo, "duration");
        if (sec != null) {
            durationMs = sec.longValue() * 1000L;
        } else {
            Long ms = firstPositiveLong(item, "timelen", "timelength", "timeLength");
            if (ms == null) ms = firstPositiveLong(audio, "timelength");
            if (ms != null) durationMs = ms.longValue();
        }
        return new Track(Id.KUGOU, hash, title, singer.isEmpty() ? "未知歌手" : singer, albumName, cover, durationMs);
    }

    static AccountProfile parseProfile(Map<String, Object> root) {
        Map<String, Object> data = SafeJson.optObj(root, "data");
        Map<String, Object> info = data != null ? data : root;
        String uid = SafeJson.firstIdStr(info, "userid", "uid", "user_id", "kugouid");
        String nickname = cleanText(SafeJson.firstStr(info, "nickname", "nick_name", "username", "accountName"));
        String avatar = normalizeCover(SafeJson.firstStr(info, "pic", "avatar", "avatarUrl"));
        String vipHint = SafeJson.firstStr(info, "vipHint", "vipDescription");
        return new AccountProfile(uid, nickname, avatar, "", vipHint);
    }

    /**
     * 解析账号歌单分页（兼容统一网关与酷狗 cloudlist/v8 响应）：
     * - 过滤明确的收藏专辑（authors 非空或 musiclib_id > 0）；
     * - 收藏歌单优先取 list_create_gid，避免副本 gid 读不到原歌单曲目；
     * - 逐字段取曲目总数最大值，缺失返回 -1（避免与真实空歌单 0 混淆）。
     */
    static AccountPage<PlaylistSummary> parseAccountPlaylists(Map<String, Object> body, String expectedUserId)
            throws PlatformException {
        if (body == null) throw invalidPlaylistResponse();
        Long status = SafeJson.nullableLong(body, "status");
        if (status != null && status.longValue() != 1L) throw invalidPlaylistResponse();

        Object dataNode = unwrapContainer(body, LIST_ROW_KEYS);
        if (expectedUserId != null && !expectedUserId.trim().isEmpty()) {
            checkOwnerMatches(SafeJson.optObj(body, "data"), expectedUserId.trim());
            if (dataNode instanceof Map) checkOwnerMatches(SafeJson.asObject(dataNode), expectedUserId.trim());
        }
        List<Object> rows = extractRows(dataNode, LIST_ROW_KEYS);
        if (rows == null) throw invalidPlaylistResponse();
        if (rows.size() > MAX_PAGES * PAGE_SIZE) throw invalidPlaylistResponse();

        LinkedHashMap<String, PlaylistSummary> unique = new LinkedHashMap<>();
        List<String> ids = new ArrayList<>(rows.size());
        for (Object raw : rows) {
            if (!(raw instanceof Map)) throw invalidPlaylistResponse();
            Map<String, Object> row = SafeJson.asObject(raw);
            // 过滤明确的收藏专辑，但缺 gid 的默认歌单仍需保留
            Object authors = row.get("authors");
            Long musicLibId = SafeJson.nullableLong(row, "musiclib_id");
            if (authors != null || (musicLibId != null && musicLibId.longValue() > 0L)) {
                ids.add(SafeJson.firstIdStr(row, "listid", "list_id", "id"));
                continue;
            }
            String id = SafeJson.firstIdStr(row, "listid", "list_id", "id");
            if (id.isEmpty()) throw invalidPlaylistResponse();
            String name = cleanText(SafeJson.firstStr(row, "name", "list_name", "specialname"));
            if (name.isEmpty()) throw invalidPlaylistResponse();
            ids.add(id);
            if (unique.containsKey(id)) continue;

            String creatorId = SafeJson.firstIdStr(row, "list_create_userid", "create_userid", "userid");
            String createListId = SafeJson.firstIdStr(row, "list_create_listid", "create_listid", "from_listid");
            Long listType = SafeJson.nullableLong(row, "type");
            if (listType == null) listType = SafeJson.nullableLong(row, "list_type");
            String ownGid = SafeJson.firstIdStr(row, "global_collection_id", "globalCollectionId", "gid");
            String createGid = SafeJson.firstIdStr(row, "list_create_gid", "create_gid");
            boolean subscribedFlag = SafeJson.bool(row, "subscribed", false);
            boolean isCollected = subscribedFlag
                    || (listType != null && listType.longValue() == 1L)
                    || (expectedUserId != null && !expectedUserId.isEmpty() && !creatorId.isEmpty()
                            && !"0".equals(creatorId) && !creatorId.equals(expectedUserId))
                    || (!createListId.isEmpty() && !"0".equals(createListId) && !createListId.equals(id))
                    || (!ownGid.isEmpty() && !createGid.isEmpty() && !createGid.equals(ownGid));
            String resolvedGid = isCollected
                    ? (createGid.isEmpty() ? ownGid : createGid)
                    : (ownGid.isEmpty() ? createGid : ownGid);
            String cover = normalizeCover(SafeJson.firstStr(row, "pic", "sizable_cover", "flexible_cover", "cover", "imgurl"));
            String creator = cleanText(SafeJson.firstStr(row, "creator", "list_create_username", "nickname"));
            int count = resolveSongCount(row);
            Long isDef = SafeJson.nullableLong(row, "is_def");
            boolean isDefault = (isDef != null && isDef.longValue() > 0L) || SafeJson.bool(row, "isDefault", false);
            Boolean isPrivate = SafeJson.nullableBool(row, "is_private");
            unique.put(id, new PlaylistSummary(id, resolvedGid, name, cover, creator, count, isCollected, isDefault, isPrivate));
        }

        Long total = null;
        if (dataNode instanceof Map) {
            total = readStrictTotal(SafeJson.asObject(dataNode), "list_count", "listCount", "totalCount", "count");
        }
        return new AccountPage<>(new ArrayList<>(unique.values()), rows.size(), total, fingerprint(ids));
    }

    /** 批量详情接口曲目数解析：缺失或损坏行忽略，不影响歌单列表主流程。 */
    static Map<String, Integer> parseDetailCounts(Map<String, Object> body) throws PlatformException {
        if (body == null) return Collections.emptyMap();
        Long status = SafeJson.nullableLong(body, "status");
        if (status != null && status.longValue() != 1L) throw invalidPlaylistResponse();
        Object root = body.get("data");
        if (root == null) return Collections.emptyMap();
        List<Object> rows;
        if (root instanceof List) {
            rows = SafeJson.asArray(root);
        } else if (root instanceof Map) {
            Map<String, Object> rootMap = SafeJson.asObject(root);
            List<Object> nested = extractRows(rootMap, LIST_ROW_KEYS);
            rows = nested != null ? nested : Collections.<Object>singletonList(rootMap);
        } else {
            throw invalidPlaylistResponse();
        }
        LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();
        for (Object item : rows) {
            if (!(item instanceof Map)) throw invalidPlaylistResponse();
            Map<String, Object> row = SafeJson.asObject(item);
            String gid = SafeJson.firstIdStr(row, "global_collection_id", "list_create_gid", "gid");
            if (gid.isEmpty()) continue;
            int count = resolveSongCount(row);
            if (count > 0) counts.put(gid, Integer.valueOf(count));
        }
        return counts;
    }

    /** 收藏歌单以原歌单详情计数为准；自建歌单仅在列表行缺失或为 0 时补全。 */
    static List<PlaylistSummary> applyDetailCounts(List<PlaylistSummary> items, Map<String, Integer> counts) {
        if (items == null || items.isEmpty() || counts == null || counts.isEmpty()) {
            return items == null ? Collections.<PlaylistSummary>emptyList() : items;
        }
        List<PlaylistSummary> merged = new ArrayList<>(items.size());
        for (PlaylistSummary item : items) {
            Integer resolved = item.globalId.isEmpty() ? null : counts.get(item.globalId);
            boolean shouldReplace = resolved != null && resolved.intValue() > 0
                    && (item.subscribed || item.songCount <= 0);
            if (shouldReplace) {
                merged.add(new PlaylistSummary(item.id, item.globalId, item.name, item.cover,
                        item.creator, resolved.intValue(), item.subscribed, item.isDefault, item.isPrivate));
            } else {
                merged.add(item);
            }
        }
        return merged;
    }

    /**
     * 解析账号歌单曲目分页（保留 sort 位置，不按曲目 ID 去重）：
     * 空对象 {} 判定为响应损坏；有业务字段但缺少有效 hash/id 的失效条目安全跳过。
     */
    static AccountPage<OrderedTrack> parseAccountSongs(Map<String, Object> body) throws PlatformException {
        if (body == null) throw invalidPlaylistResponse();
        Long status = SafeJson.nullableLong(body, "status");
        if (status != null && status.longValue() != 1L) throw invalidPlaylistResponse();

        Object dataNode = unwrapContainer(body, SONG_ROW_KEYS);
        Long total = null;
        if (dataNode instanceof Map) {
            Map<String, Object> dataMap = SafeJson.asObject(dataNode);
            total = readStrictTotal(dataMap, "count", "total", "total_count", "totalCount");
            if (total == null) {
                Map<String, Object> listInfo = SafeJson.optObj(dataMap, "list_info");
                if (listInfo != null) {
                    total = readStrictTotal(listInfo, "count", "total", "total_count", "totalCount");
                }
            }
        }
        List<Object> rows = extractSongRows(dataNode, total);
        List<OrderedTrack> songs = new ArrayList<>(rows.size());
        List<String> keys = new ArrayList<>(rows.size());
        for (int idx = 0; idx < rows.size(); idx++) {
            Object raw = rows.get(idx);
            if (!(raw instanceof Map)) throw invalidPlaylistResponse();
            Map<String, Object> row = SafeJson.asObject(raw);
            if (row.isEmpty()) throw invalidPlaylistResponse();
            Track track = parseGatewayTrack(row);
            String idPart = track != null ? track.id : ("row-" + idx);
            keys.add(SafeJson.str(row, "fileid") + ":" + SafeJson.str(row, "sort") + ":" + idPart);
            if (track == null) continue;
            Long pos = parseNonNegativeLong(SafeJson.str(row, "sort"));
            songs.add(new OrderedTrack(track, pos));
        }
        return new AccountPage<>(songs, rows.size(), total, fingerprint(keys));
    }

    /** 稳定按 sort 位置排序，空位置排在末尾，不按曲目 ID 去重。 */
    static List<Track> inPlaylistOrder(List<OrderedTrack> entries) {
        if (entries == null || entries.isEmpty()) return Collections.emptyList();
        List<OrderedTrack> copy = new ArrayList<>(entries);
        copy.sort(new Comparator<OrderedTrack>() {
            @Override public int compare(OrderedTrack a, OrderedTrack b) {
                if (a.position == null && b.position == null) return 0;
                if (a.position == null) return 1;
                if (b.position == null) return -1;
                return Long.compare(a.position.longValue(), b.position.longValue());
            }
        });
        List<Track> out = new ArrayList<>(copy.size());
        for (OrderedTrack ot : copy) out.add(ot.track);
        return out;
    }

    static int pageCount(long total) {
        return (int) ((total + PAGE_SIZE - 1L) / PAGE_SIZE);
    }

    static boolean matchesDescending(List<OrderedTrack> items, long expectedStart) {
        for (int i = 0; i < items.size(); i++) {
            Long pos = items.get(i).position;
            if (pos == null || pos.longValue() != expectedStart - i) return false;
        }
        return true;
    }

    static Long detectReverseBase(AccountPage<OrderedTrack> firstPage) {
        if (firstPage == null || firstPage.total == null) return null;
        long count = firstPage.total.longValue();
        if (count <= PAGE_SIZE || count > (long) PAGE_SIZE * MAX_PAGES) return null;
        if (firstPage.items.size() != PAGE_SIZE) return null;
        Long firstPos = firstPage.items.get(0).position;
        if (firstPos == null) return null;
        long base = firstPos.longValue() - (count - 1L);
        if (base != 0L && base != 1L) return null;
        return matchesDescending(firstPage.items, count - 1L + base) ? Long.valueOf(base) : null;
    }

    /** 歌词端点采用 HTTP 风格状态：status=200、errcode=200 为成功，404 视为无词。 */
    static boolean ensureLyricsSuccess(Map<String, Object> body) throws PlatformException {
        Long status = SafeJson.nullableLong(body, "status");
        Long errcode = SafeJson.nullableLong(body, "errcode");
        Long errorCode = firstLong(body, "error_code", "errorcode", "errno");
        if (eq(status, 404L) || eq(errcode, 404L) || eq(errorCode, 404L)) return false;
        boolean okStatus = status == null || eq(status, 1L) || eq(status, 200L);
        boolean okErr = errcode == null || eq(errcode, 0L) || eq(errcode, 200L);
        boolean okError = errorCode == null || eq(errorCode, 0L);
        if (okStatus && okErr && okError) return true;
        long code = (errorCode != null && errorCode.longValue() != 0L) ? errorCode.longValue()
                : (errcode != null && errcode.longValue() != 0L && errcode.longValue() != 200L) ? errcode.longValue()
                : (status != null ? status.longValue() : -1L);
        throw new PlatformException(ErrorCode.INVALID_RESPONSE, 0, String.valueOf(code),
                "酷狗歌词请求失败（状态码 " + code + "）");
    }

    static LyricCandidate parseLyricCandidate(Map<String, Object> body) throws PlatformException {
        if (body == null || !ensureLyricsSuccess(body)) return null;
        List<Object> rows = SafeJson.asArray(body.get("candidates"));
        if (rows.isEmpty()) rows = SafeJson.asArray(SafeJson.obj(body, "data").get("candidates"));
        for (Object item : rows) {
            Map<String, Object> m = SafeJson.asObject(item);
            String id = SafeJson.idStr(m, "id");
            String key = SafeJson.str(m, "accesskey");
            if (!id.trim().isEmpty() && !key.trim().isEmpty()) {
                return new LyricCandidate(id.trim(), key.trim());
            }
        }
        return null;
    }

    static String decodeLyricsContent(Map<String, Object> body) throws PlatformException {
        if (body == null || !ensureLyricsSuccess(body)) return "";
        String direct = SafeJson.str(body, "lrc");
        if (!direct.trim().isEmpty()) return direct;
        String encoded = SafeJson.str(body, "content");
        if (encoded.trim().isEmpty()) encoded = SafeJson.str(SafeJson.obj(body, "data"), "content");
        if (encoded.trim().isEmpty()) return "";
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(encoded.trim());
        } catch (IllegalArgumentException e) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "酷狗歌词内容编码无效，请重试");
        }
        try {
            String decoded = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
            if (decoded.startsWith("\uFEFF")) decoded = decoded.substring(1);
            return decoded.trim().isEmpty() ? "" : decoded;
        } catch (CharacterCodingException e) {
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, "酷狗歌词不是有效的 UTF-8 文本，请重试");
        }
    }

    static List<String> validateMediaUrls(Map<String, Object> response, boolean httpsOnly) {
        LinkedHashSet<String> urls = new LinkedHashSet<>();
        collectUrls(urls, response.get("url"), httpsOnly);
        collectUrls(urls, response.get("backupUrl"), httpsOnly);
        collectUrls(urls, response.get("backup_url"), httpsOnly);
        return urls.isEmpty() ? Collections.<String>emptyList() : new ArrayList<>(urls);
    }

    static PlaybackAccess parsePlaybackAccess(Map<String, Object> response) {
        Long flag = firstLong(response, "is_free_part", "is_trial");
        if (flag == null) {
            Boolean preview = SafeJson.nullableBool(response, "preview");
            if (preview != null) return preview.booleanValue() ? PlaybackAccess.PREVIEW : PlaybackAccess.FULL;
            return PlaybackAccess.UNKNOWN;
        }
        if (flag.longValue() == 1L) return PlaybackAccess.PREVIEW;
        if (flag.longValue() == 0L) return PlaybackAccess.FULL;
        return PlaybackAccess.UNKNOWN;
    }

    static boolean shouldTryStandardForPreview(String quality, PlaybackAccess access) {
        return !DEFAULT_QUALITY.equals(quality) && access == PlaybackAccess.PREVIEW;
    }

    static int nextCandidateForRetry(int currentIndex, int totalCandidates, long streamEpoch, long currentEpoch) {
        int next = currentIndex + 1;
        return (streamEpoch == currentEpoch && next >= 0 && next < totalCandidates) ? next : -1;
    }

    /** 酷狗业务错误脱敏分类（适配自 KugouApi.ensureSuccess）。 */
    static void ensureBusinessSuccess(Map<String, Object> body) throws PlatformException {
        if (body == null) return;
        Long status = SafeJson.nullableLong(body, "status");
        Long code = firstLong(body, "error_code", "errcode", "errorcode", "errno");
        if (eq(status, 0L) || (code != null && code.longValue() != 0L)) {
            String msg = SafeJson.firstStr(body, "error_msg", "errmsg", "message").toLowerCase(Locale.ROOT);
            boolean expired = msg.contains("token expired") || msg.contains("invalid token")
                    || msg.contains("token无效") || msg.contains("token已过期") || msg.contains("token过期")
                    || msg.contains("登录已失效") || msg.contains("登录状态失效") || msg.contains("登录已过期");
            if (eq(code, 20028L)) {
                throw new PlatformException(ErrorCode.RISK_VERIFICATION_REQUIRED, 0, "20028",
                        "账号需要安全验证，请前往官方酷狗 APP 完成");
            }
            if (expired) {
                throw new PlatformException(ErrorCode.SESSION_EXPIRED, 0,
                        code == null ? "" : String.valueOf(code),
                        "酷狗登录已失效，请重新登录");
            }
            String safeCode = code == null ? "" : String.valueOf(code);
            String label = safeCode.isEmpty() ? "酷狗暂时无法完成请求" : "酷狗暂时无法完成请求（错误码 " + safeCode + "）";
            throw new PlatformException(ErrorCode.INVALID_RESPONSE, 0, safeCode, label);
        }
    }

    private static int resolveSongCount(Map<String, Object> row) {
        int max = -1;
        for (String key : Arrays.asList("songcount", "song_count", "songCount", "count", "m_count", "audio_total")) {
            Long val = SafeJson.nullableLong(row, key);
            if (val != null && val.longValue() >= 0L && val.longValue() <= Integer.MAX_VALUE) {
                if (val.intValue() > max) max = val.intValue();
            }
        }
        return max;
    }

    private static void collectUrls(Set<String> target, Object node, boolean httpsOnly) {
        if (node instanceof String) {
            String value = ((String) node).trim();
            if (isValidMediaUrl(value, httpsOnly)) target.add(value);
        } else if (node instanceof List) {
            for (Object child : SafeJson.asArray(node)) {
                collectUrls(target, child, httpsOnly);
            }
        }
    }

    static boolean isValidMediaUrl(String value, boolean httpsOnly) {
        if (value == null || value.isEmpty()) return false;
        try {
            URI uri = URI.create(value);
            String scheme = uri.getScheme();
            boolean okScheme = httpsOnly
                    ? "https".equalsIgnoreCase(scheme)
                    : ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme));
            if (!okScheme || uri.getHost() == null || uri.getHost().isEmpty()) return false;
            if (uri.getRawUserInfo() != null || uri.getRawFragment() != null) return false;
            int port = uri.getPort();
            return port == -1 || (port >= 1 && port <= 65535);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static Object unwrapContainer(Map<String, Object> body, String[] rowKeys) {
        Object root = body.get("data");
        if (root == null) return body;
        if (hasRows(root, rowKeys)) return root;
        if (root instanceof Map) {
            Object nested = SafeJson.asObject(root).get("data");
            if (nested != null && (hasRows(nested, rowKeys)
                    || (nested instanceof Map && SafeJson.asObject(nested).containsKey("count")))) {
                return nested;
            }
        }
        return root;
    }

    private static boolean hasRows(Object node, String[] rowKeys) {
        if (node instanceof List) return true;
        if (!(node instanceof Map)) return false;
        Map<String, Object> map = SafeJson.asObject(node);
        for (String key : rowKeys) {
            if (map.get(key) instanceof List) return true;
        }
        return false;
    }

    private static List<Object> extractRows(Object container, String[] rowKeys) {
        if (container instanceof List) return SafeJson.asArray(container);
        if (!(container instanceof Map)) return null;
        Map<String, Object> map = SafeJson.asObject(container);
        for (String key : rowKeys) {
            List<Object> arr = SafeJson.optArr(map, key);
            if (arr != null) return arr;
        }
        return null;
    }

    private static List<Object> extractSongRows(Object container, Long total) throws PlatformException {
        if (container == null) return Collections.emptyList();
        if (container instanceof List) return SafeJson.asArray(container);
        if (!(container instanceof Map)) throw invalidPlaylistResponse();
        Map<String, Object> map = SafeJson.asObject(container);
        for (String key : SONG_ROW_KEYS) {
            Object value = map.get(key);
            if (value instanceof List) return SafeJson.asArray(value);
            if (value != null) throw invalidPlaylistResponse();
        }
        if (total != null && total.longValue() > 0L) throw invalidPlaylistResponse();
        return Collections.emptyList();
    }

    private static void checkOwnerMatches(Map<String, Object> container, String expectedUserId) throws PlatformException {
        if (container == null) return;
        String returnedUid = SafeJson.firstIdStr(container, "userid", "user_id", "uid");
        if (!returnedUid.isEmpty() && !returnedUid.equals(expectedUserId)) {
            throw invalidPlaylistResponse();
        }
    }

    private static Long readStrictTotal(Map<String, Object> container, String... keys) throws PlatformException {
        for (String key : keys) {
            Object value = container.get(key);
            if (value == null) continue;
            if (value instanceof SafeJson.RawNumber) {
                Long n = ((SafeJson.RawNumber) value).toNullableLong();
                if (n == null || n.longValue() < 0L) throw invalidPlaylistResponse();
                return n;
            }
            if (value instanceof String) {
                Long n = parseNonNegativeLong((String) value);
                if (n == null) throw invalidPlaylistResponse();
                return n;
            }
            throw invalidPlaylistResponse();
        }
        return null;
    }

    private static Long parseNonNegativeLong(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) return null;
        try {
            long val = Long.parseLong(trimmed);
            return val >= 0L ? Long.valueOf(val) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long firstPositiveLong(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Long v = SafeJson.nullableLong(map, key);
            if (v != null && v.longValue() > 0L) return v;
        }
        return null;
    }

    private static Long firstLong(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Long v = SafeJson.nullableLong(map, key);
            if (v != null) return v;
        }
        return null;
    }

    private static String joinNames(List<Object> rows, String primary, String fallback) {
        if (rows.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (Object item : rows) {
            String name = SafeJson.firstStr(SafeJson.asObject(item), primary, fallback);
            if (name.isEmpty()) continue;
            if (sb.length() > 0) sb.append("、");
            sb.append(name);
        }
        return sb.toString();
    }

    static String fingerprint(List<String> ids) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            for (int i = 0; i < ids.size(); i++) {
                if (i > 0) md.update((byte) 0);
                String s = ids.get(i);
                if (s != null) md.update(s.getBytes(StandardCharsets.UTF_8));
            }
            byte[] digest = md.digest();
            char[] hex = new char[digest.length * 2];
            char[] digits = "0123456789abcdef".toCharArray();
            for (int i = 0; i < digest.length; i++) {
                int v = digest[i] & 0xFF;
                hex[i * 2] = digits[v >>> 4];
                hex[i * 2 + 1] = digits[v & 0x0F];
            }
            return new String(hex);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    private static boolean eq(Long a, long b) {
        return a != null && a.longValue() == b;
    }

    private static PlatformException invalidPlaylistResponse() {
        return new PlatformException(ErrorCode.INVALID_RESPONSE, "酷狗账号歌单响应结构异常，请稍后重试");
    }
}
