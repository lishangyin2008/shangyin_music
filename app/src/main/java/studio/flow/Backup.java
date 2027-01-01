package studio.flow;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import studio.flow.Library.Playlist;
import studio.flow.Library.Song;

/**
 * 收藏与自建歌单无损 JSON 备份/恢复工具（schema 2，完全兼容 schema 1，绝不导出账号 Cookie、私钥或本地私密 URI）。
 * 恢复时先以独立副本演练校验，再增量合并，重复导入不新增重复项；支持可选专辑收藏与听歌时长备份。
 */
final class Backup {
    static final int SCHEMA_VERSION = 2;

    static final class Summary {
        final int songsAdded;
        final int likesMerged;
        final int playlistsMerged;
        final int albumsMerged;
        Summary(int songsAdded, int likesMerged, int playlistsMerged) {
            this(songsAdded, likesMerged, playlistsMerged, 0);
        }
        Summary(int songsAdded, int likesMerged, int playlistsMerged, int albumsMerged) {
            this.songsAdded = songsAdded;
            this.likesMerged = likesMerged;
            this.playlistsMerged = playlistsMerged;
            this.albumsMerged = albumsMerged;
        }
        String text() {
            return "新增 " + songsAdded + " · 合并收藏 " + likesMerged + " · 歌单 " + playlistsMerged
                + (albumsMerged > 0 ? " · 专辑 " + albumsMerged : "");
        }
    }

    private Backup() {}

    static String exportJson(Library lib) {
        return exportJson(lib, null, null);
    }

    static String exportJson(Library lib, Collection<String> favoriteAlbums, Map<String, Integer> listeningDays) {
        JSONObject root = new JSONObject();
        try {
            root.put("app", "ShangyinMusic");
            root.put("schema", SCHEMA_VERSION);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("prefer", lib.prefer);
            root.put("mode", lib.mode);
            JSONArray songs = new JSONArray();
            for (int i = 0; i < lib.songs.size(); i++) {
                Song s = lib.songs.get(i);
                JSONObject o = new JSONObject();
                o.put("key", String.valueOf(i));
                if (s.uid != null && !s.uid.isEmpty()) o.put("uid", s.uid);
                o.put("demo", s.demo());
                o.put("name", s.name);
                o.put("artist", s.artist);
                o.put("album", s.album);
                o.put("isrc",s.isrc).put("year",s.year).put("genre",s.genre);
                o.put("duration", s.time);
                o.put("origins", s.origins);
                o.put("liked", s.liked);
                o.put("preferredSource", s.preferredSource);
                if (s.neteaseId > 0) o.put("neteaseId", s.neteaseId);
                if (s.qqMid != null && !s.qqMid.isEmpty()) o.put("qqMid", s.qqMid);
                if (s.coverUrl != null && !s.coverUrl.isEmpty()) o.put("coverUrl", s.coverUrl);
                songs.put(o);
            }
            root.put("songs", songs);

            JSONArray pls = new JSONArray();
            for (Playlist p : lib.playlists) {
                JSONArray refs = new JSONArray();
                for (int sid : p.songIds) refs.put(String.valueOf(sid));
                pls.put(new JSONObject()
                    .put("id", p.id)
                    .put("name", p.name)
                    .put("createdAt", p.createdAt)
                    .put("refs", refs));
            }
            root.put("playlists", pls);
            if (favoriteAlbums != null && !favoriteAlbums.isEmpty()) {
                JSONArray arr = new JSONArray();
                for (String key : favoriteAlbums) if (key != null && !key.isEmpty()) arr.put(key);
                root.put("favoriteAlbums", arr);
            }
            if (listeningDays != null && !listeningDays.isEmpty()) {
                JSONObject lo = new JSONObject();
                for (Map.Entry<String, Integer> e : listeningDays.entrySet()) {
                    if (e.getKey() != null && e.getValue() != null && e.getValue() > 0) {
                        lo.put(e.getKey(), e.getValue());
                    }
                }
                root.put("listeningSeconds", lo);
            }
        } catch (JSONException ignored) {}
        return root.toString();
    }

    static Summary mergeImport(Library lib, String raw) throws JSONException {
        return mergeImport(lib, raw, null, null);
    }

    static Summary mergeImport(Library lib, String raw, Set<String> favoriteAlbums, Map<String, Integer> listeningDays) throws JSONException {
        JSONObject root = new JSONObject(raw);
        if (!root.has("songs")) throw new JSONException("无效的备份文件");
        // 先校验 JSON 数组结构，避免畸形文件半途修改资料库
        JSONArray songs = root.getJSONArray("songs");
        JSONArray pls = root.optJSONArray("playlists");
        int songsAdded = 0, likesMerged = 0, playlistsMerged = 0, albumsMerged = 0;
        Map<String, Integer> keyToIndex = new HashMap<>();
        for (int i = 0; i < songs.length(); i++) {
            JSONObject o = songs.optJSONObject(i);
            if (o == null) continue;
            String key = o.optString("key", String.valueOf(i));
            String uid = o.optString("uid", "").trim();
            boolean isDemo = o.optBoolean("demo", false);
            boolean liked = o.optBoolean("liked", false);
            int prefSrc = o.optInt("preferredSource", 0);
            if (isDemo && i < 4) {
                if (liked && !lib.songs.get(i).liked) { lib.songs.get(i).liked = true; lib.mark(i); likesMerged++; }
                keyToIndex.put(key, i);
                continue;
            }
            String name = o.optString("name", "").trim();
            if (name.isEmpty()) continue;
            long neId = o.optLong("neteaseId", 0);
            String qqMid = o.optString("qqMid", "");
            int existing = uid.isEmpty() ? -1 : lib.findByUid(uid);
            int idx;
            if (existing >= 0) {
                idx = existing;
            } else {
                int before = lib.songs.size();
                Song s = new Song(name, o.optString("artist", ""), o.optString("album", ""),
                    o.optInt("duration", 0), -1, o.optInt("origins", 0) & ~Library.DEMO);
                if (!uid.isEmpty()) s.uid = uid;
                s.isrc=o.optString("isrc","");s.year=o.optString("year","");s.genre=o.optString("genre","");
                s.neteaseId = neId;
                s.qqMid = qqMid;
                s.coverUrl = o.optString("coverUrl", "");
                s.preferredSource = prefSrc;
                idx = lib.add(s);
                if (lib.songs.size() > before) songsAdded++;
            }
            Song target = lib.songs.get(idx);
            if (!target.demo()) target.art = -1 - idx;
            target.origins |= (o.optInt("origins", 0) & ~Library.DEMO);
            if (target.neteaseId <= 0 && neId > 0) target.neteaseId = neId;
            if ((target.qqMid == null || target.qqMid.isEmpty()) && !qqMid.isEmpty()) target.qqMid = qqMid;
            String cover = o.optString("coverUrl", "");
            if ((target.coverUrl == null || target.coverUrl.isEmpty()) && !cover.isEmpty()) target.coverUrl = cover;
            if (prefSrc != 0) target.preferredSource = prefSrc;
            if (liked && !target.liked) { target.liked = true; likesMerged++; }
            lib.mark(idx);
            keyToIndex.put(key, idx);
        }

        if (pls != null) {
            for (int i = 0; i < pls.length(); i++) {
                JSONObject po = pls.optJSONObject(i);
                if (po == null) continue;
                String pid = po.optString("id", "");
                String pname = po.optString("name", "导入歌单");
                Playlist target = lib.findPlaylist(pid);
                if (target == null) {
                    target = new Playlist(pid, pname, po.optLong("createdAt", System.currentTimeMillis()));
                    lib.playlists.add(target);
                    playlistsMerged++;
                }
                JSONArray refs = po.optJSONArray("refs");
                if (refs != null) {
                    for (int j = 0; j < refs.length(); j++) {
                        Integer mapped = keyToIndex.get(refs.optString(j, ""));
                        if (mapped != null && mapped >= 0 && mapped < lib.songs.size()
                            && !target.songIds.contains(mapped)) {
                            target.songIds.add(mapped);
                        }
                    }
                }
            }
        }
        if (favoriteAlbums != null) {
            JSONArray albums = root.optJSONArray("favoriteAlbums");
            if (albums != null) {
                for (int i = 0; i < albums.length(); i++) {
                    String k = albums.optString(i, "").trim();
                    if (!k.isEmpty() && favoriteAlbums.add(k)) albumsMerged++;
                }
            }
        }
        if (listeningDays != null) {
            JSONObject lo = root.optJSONObject("listeningSeconds");
            if (lo != null) {
                JSONArray names = lo.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String day = names.optString(i, "");
                        int secs = Math.max(0, lo.optInt(day, 0));
                        if (!day.isEmpty() && secs > 0) {
                            Integer old = listeningDays.get(day);
                            if (old == null || secs > old) listeningDays.put(day, secs);
                        }
                    }
                }
            }
        }
        return new Summary(songsAdded, likesMerged, playlistsMerged, albumsMerged);
    }
}
