package studio.flow;

import java.util.HashMap;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import studio.flow.Library.Playlist;
import studio.flow.Library.Song;

/**
 * 收藏与自建歌单无损 JSON 备份/恢复工具（绝不导出账号 Cookie、私钥或本地私密 URI）。
 * 恢复时采用增量合并策略，绝不清空用户现有收藏。
 */
final class Backup {
    static final class Summary {
        final int songsAdded;
        final int likesMerged;
        final int playlistsMerged;
        Summary(int songsAdded, int likesMerged, int playlistsMerged) {
            this.songsAdded = songsAdded;
            this.likesMerged = likesMerged;
            this.playlistsMerged = playlistsMerged;
        }
        String text() {
            return "新增条目 " + songsAdded + " · 合并收藏 " + likesMerged + " · 合并歌单 " + playlistsMerged;
        }
    }

    private Backup() {}

    static String exportJson(Library lib) {
        JSONObject root = new JSONObject();
        try {
            root.put("app", "ShangyinMusic");
            root.put("schema", 1);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("prefer", lib.prefer);
            root.put("mode", lib.mode);
            JSONArray songs = new JSONArray();
            for (int i = 0; i < lib.songs.size(); i++) {
                Song s = lib.songs.get(i);
                JSONObject o = new JSONObject();
                o.put("key", String.valueOf(i));
                o.put("demo", s.demo());
                o.put("name", s.name);
                o.put("artist", s.artist);
                o.put("album", s.album);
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
        } catch (JSONException ignored) {}
        return root.toString();
    }

    static Summary mergeImport(Library lib, String raw) throws JSONException {
        JSONObject root = new JSONObject(raw);
        if (!root.has("songs")) throw new JSONException("无效的备份文件");
        int songsAdded = 0, likesMerged = 0, playlistsMerged = 0;
        Map<String, Integer> keyToIndex = new HashMap<>();
        JSONArray songs = root.getJSONArray("songs");
        for (int i = 0; i < songs.length(); i++) {
            JSONObject o = songs.optJSONObject(i);
            if (o == null) continue;
            String key = o.optString("key", String.valueOf(i));
            boolean isDemo = o.optBoolean("demo", false);
            boolean liked = o.optBoolean("liked", false);
            int prefSrc = o.optInt("preferredSource", 0);
            if (isDemo && i < 4) {
                if (liked && !lib.songs.get(i).liked) { lib.songs.get(i).liked = true;lib.mark(i); likesMerged++; }
                keyToIndex.put(key, i);
                continue;
            }
            String name = o.optString("name", "").trim();
            if (name.isEmpty()) continue;
            int before = lib.songs.size();
            Song s = new Song(name, o.optString("artist", ""), o.optString("album", ""),
                o.optInt("duration", 0), -1, o.optInt("origins", 0) & ~Library.DEMO);
            s.neteaseId = o.optLong("neteaseId", 0);
            s.qqMid = o.optString("qqMid", "");
            s.coverUrl = o.optString("coverUrl", "");
            s.preferredSource = prefSrc;
            int idx = lib.add(s);
            if (lib.songs.size() > before) songsAdded++;
            Song target = lib.songs.get(idx);
            if (!target.demo()) target.art = -1 - idx;
            if (target.neteaseId <= 0 && s.neteaseId > 0) target.neteaseId = s.neteaseId;
            if ((target.qqMid == null || target.qqMid.isEmpty()) && !s.qqMid.isEmpty()) target.qqMid = s.qqMid;
            if ((target.coverUrl == null || target.coverUrl.isEmpty()) && !s.coverUrl.isEmpty()) target.coverUrl = s.coverUrl;
            if (prefSrc != 0) target.preferredSource = prefSrc;
            if (liked && !target.liked) { target.liked = true; likesMerged++; }
            lib.mark(idx);keyToIndex.put(key, idx);
        }

        JSONArray pls = root.optJSONArray("playlists");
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
        return new Summary(songsAdded, likesMerged, playlistsMerged);
    }
}
