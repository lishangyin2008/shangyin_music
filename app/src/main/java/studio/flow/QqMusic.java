package studio.flow;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.*;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/**
 * 独立 QQ 音乐接口模块：
 * - 歌单链接/ID 解析、Cookie 归一化；
 * - 公开检索接口（musicu.fcg → client_search_cp 回退）；
 * - 播放地址仅在平台允许返回完整直链时使用，无权限/加密/试听时诚实报错并交给上层自动切换音源。
 */
final class QqMusic {
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final Pattern PLAYLIST_PAT = Pattern.compile("(?i)(?:/playlist/|playlist[?&]id=|[?&]disstid=|[?&]id=)(\\d{5,})");
    private static final Pattern DIGITS = Pattern.compile("\\d{5,}");

    private QqMusic() {}

    static long playlistId(String input) {
        if (input == null) return -1;
        String text = input.trim();
        if (text.isEmpty()) return -1;
        Matcher m = PLAYLIST_PAT.matcher(text);
        if (m.find()) return parsePositive(m.group(1));
        if (DIGITS.matcher(text).matches()) return parsePositive(text);
        return -1;
    }

    static String normalizeCookie(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (s.regionMatches(true, 0, "cookie:", 0, 7)) s = s.substring(7).trim();
        s = s.replaceAll("[\\r\\n]+", "; ");
        return s;
    }

    static String extractUin(String cookie) {
        if (cookie == null || cookie.isEmpty()) return "0";
        Matcher m = Pattern.compile("(?:^|;\\s*)(?:p_uin|uin)=o?0*(\\d{5,})").matcher(cookie);
        return m.find() ? m.group(1) : "0";
    }

    static MusicProvider provider() {
        return new MusicProvider() {
            @Override public OnlineTrack.Platform platform() { return OnlineTrack.Platform.QQ; }
            @Override public String displayName() { return "QQ 音乐"; }
            @Override public List<OnlineTrack> search(String keyword, int limit, String cookie) throws IOException {
                return QqMusic.search(keyword, limit, cookie);
            }
            @Override public StreamSource resolve(OnlineTrack track, String cookie, String level, String format) throws IOException {
                if (track == null || track.qqMid.isEmpty()) throw new IOException("缺少 QQ 音乐曲目 ID");
                String url = QqMusic.resolveUrl(track.qqMid, cookie);
                return new StreamSource(url, "standard", "m4a", 128000, false);
            }
        };
    }

    static List<OnlineTrack> search(String keyword, int limit, String cookie) throws IOException {
        if (keyword == null || keyword.trim().isEmpty()) return Collections.emptyList();
        int cap = Math.max(1, Math.min(30, limit));
        String safeCookie = normalizeCookie(cookie);
        IOException lastError = null;
        try {
            List<OnlineTrack> primary = searchMusicu(keyword.trim(), cap, safeCookie);
            if (!primary.isEmpty()) return primary;
        } catch (IOException e) {
            lastError = e;
        }
        try {
            return searchLegacy(keyword.trim(), cap, safeCookie);
        } catch (IOException e) {
            if (lastError != null) throw lastError;
            throw e;
        }
    }

    private static List<OnlineTrack> searchMusicu(String keyword, int limit, String cookie) throws IOException {
        try {
            String uinStr = extractUin(cookie);
            long uinNum = 0;
            try { uinNum = Long.parseLong(uinStr); } catch (NumberFormatException ignored) {}
            JSONObject comm = new JSONObject()
                .put("uin", uinNum)
                .put("format", "json")
                .put("ct", 19)
                .put("cv", 1873);
            JSONObject param = new JSONObject()
                .put("query", keyword)
                .put("page_num", 1)
                .put("num_per_page", limit)
                .put("search_type", 0);
            JSONObject req = new JSONObject()
                .put("module", "music.search.SearchCgiService")
                .put("method", "DoSearchForQQMusicDesktop")
                .put("param", param);
            JSONObject payload = new JSONObject().put("comm", comm).put("req", req);

            String body = postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", payload.toString(), cookie);
            JSONObject root = new JSONObject(body);
            JSONObject reqObj = root.optJSONObject("req");
            JSONObject data = reqObj == null ? null : reqObj.optJSONObject("data");
            JSONObject b = data == null ? null : data.optJSONObject("body");
            JSONObject song = b == null ? null : b.optJSONObject("song");
            JSONArray list = song == null ? null : song.optJSONArray("list");
            return parseSongList(list);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("QQ 音乐检索响应异常", e);
        }
    }

    private static List<OnlineTrack> searchLegacy(String keyword, int limit, String cookie) throws IOException {
        try {
            String url = "https://c.y.qq.com/soso/fcgi-bin/client_search_cp?ct=24&qqmusic_ver=1298&format=json&outCharset=utf-8&p=1&n="
                + limit + "&w=" + URLEncoder.encode(keyword, "UTF-8");
            String body = getText(url, cookie);
            JSONObject root = new JSONObject(body);
            JSONObject data = root.optJSONObject("data");
            JSONObject song = data == null ? null : data.optJSONObject("song");
            JSONArray list = song == null ? null : song.optJSONArray("list");
            return parseSongList(list);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("QQ 音乐备用检索异常", e);
        }
    }

    private static List<OnlineTrack> parseSongList(JSONArray list) {
        ArrayList<OnlineTrack> out = new ArrayList<>();
        if (list == null) return out;
        for (int i = 0; i < list.length(); i++) {
            JSONObject o = list.optJSONObject(i);
            if (o == null) continue;
            String mid = o.optString("mid", o.optString("songmid", ""));
            String title = o.optString("title", "");
            if (title.isEmpty()) title = o.optString("songname", "");
            if (title.isEmpty()) title = o.optString("name", "");
            if (mid.isEmpty() || title.isEmpty()) continue;

            StringBuilder singers = new StringBuilder();
            JSONArray sa = o.optJSONArray("singer");
            if (sa != null) {
                for (int j = 0; j < sa.length(); j++) {
                    JSONObject sg = sa.optJSONObject(j);
                    String name = sg == null ? "" : sg.optString("name", "");
                    if (name.isEmpty()) continue;
                    if (singers.length() > 0) singers.append(" / ");
                    singers.append(name);
                }
            }
            JSONObject alb = o.optJSONObject("album");
            String albumName = alb != null ? alb.optString("name", "") : o.optString("albumname", "");
            String albumMid = alb != null ? alb.optString("mid", "") : o.optString("albummid", "");
            String cover = albumMid.isEmpty() ? "" : "https://y.gtimg.cn/music/photo_new/T002R300x300M000" + albumMid + ".jpg";
            int durationMs = Math.max(0, o.optInt("interval", 0) * 1000);
            JSONObject pay = o.optJSONObject("pay");
            boolean vip = pay != null && pay.optInt("pay_play", pay.optInt("payplay", 0)) == 1;
            out.add(OnlineTrack.qq(mid, title, singers.toString(), albumName, durationMs, cover, vip));
        }
        return out;
    }

    static String resolveUrl(String songmid, String cookie) throws IOException {
        if (songmid == null || songmid.isEmpty()) throw new IOException("缺少 QQ 音乐曲目 ID");
        String safeCookie = normalizeCookie(cookie);
        String uin = extractUin(safeCookie);
        try {
            JSONObject param = new JSONObject()
                .put("guid", "0")
                .put("songmid", new JSONArray().put(songmid))
                .put("songtype", new JSONArray().put(0))
                .put("uin", uin)
                .put("loginflag", uin.equals("0") ? 0 : 1)
                .put("platform", "20");
            JSONObject req = new JSONObject()
                .put("module", "vkey.GetVkeyServer")
                .put("method", "CgiGetVkey")
                .put("param", param);
            JSONObject payload = new JSONObject()
                .put("comm", new JSONObject().put("uin", uin).put("format", "json").put("ct", 24).put("cv", 0))
                .put("req", req);

            String body = postJson("https://u.y.qq.com/cgi-bin/musicu.fcg", payload.toString(), safeCookie);
            JSONObject data = new JSONObject(body).optJSONObject("req").optJSONObject("data");
            if (data == null) throw new IOException("QQ 音乐未返回播放授权");
            JSONArray midInfo = data.optJSONArray("midurlinfo");
            if (midInfo == null || midInfo.length() == 0) throw new IOException("QQ 音乐暂无可用播放源");
            String purl = midInfo.optJSONObject(0).optString("purl", "");
            if (purl == null || purl.isEmpty()) throw new IOException("QQ 音乐该曲目受版权/会员限制，未返回完整直链");
            String sip = "https://ws.stream.qqmusic.qq.com/";
            JSONArray sips = data.optJSONArray("sip");
            if (sips != null && sips.length() > 0) {
                String cand = sips.optString(0, "");
                if (cand.startsWith("http://")) cand = "https://" + cand.substring(7);
                if (cand.startsWith("https://")) sip = cand;
            }
            return sip + purl;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("QQ 音乐播放地址解析失败", e);
        }
    }

    /** 尽力解析 QQ 音乐歌单链接的公开曲目预览（受平台限制，失败时如实报错）。 */
    static RemotePlaylist playlist(String input, String rawCookie) throws IOException {
        long id = playlistId(input);
        if (id < 0) throw new IOException("请粘贴有效的 QQ 音乐歌单链接或 ID");
        String url = "https://c.y.qq.com/qzone/fcg-bin/fcg_ucc_getcdinfo_byids_cp.fcg?type=1&json=1&utf8=1&onlysong=0&format=json&disstid=" + id;
        String body = getText(url, normalizeCookie(rawCookie));
        try {
            JSONObject root = new JSONObject(body);
            JSONArray cds = root.optJSONArray("cdlist");
            if (cds == null || cds.length() == 0) throw new IOException("QQ 歌单不存在或受隐私限制");
            JSONObject cd = cds.getJSONObject(0);
            String name = cd.optString("dissname", "QQ 歌单");
            String creator = cd.optString("nickname", "");
            String pic = cd.optString("logo", "");
            if (pic.startsWith("http://")) pic = "https://" + pic.substring(7);
            JSONArray songs = cd.optJSONArray("songlist");
            List<OnlineTrack> tracks = parseSongList(songs);
            RemotePlaylist rp = new RemotePlaylist(OnlineTrack.Platform.QQ, id, name, creator, pic, tracks.size(), false);
            rp.tracks.addAll(tracks);
            return rp;
        } catch (JSONException e) {
            throw new IOException("QQ 音乐歌单响应无法解析", e);
        }
    }

    /** 尝试读取 QQ 音乐个人创建的歌单（受平台接口及隐私设置影响，失败时返回空列表不伪造）。 */
    static List<RemotePlaylist> userPlaylists(String rawCookie) throws IOException {
        String safeCookie = normalizeCookie(rawCookie);
        String uin = extractUin(safeCookie);
        if ("0".equals(uin)) return Collections.emptyList();
        String url = "https://c.y.qq.com/rsc/fcgi-bin/fcg_get_profile_homepage.fcg?cid=205360838&ct=20&userid="
            + URLEncoder.encode(uin, "UTF-8") + "&reqfrom=1&reqtype=0&format=json";
        String body = getText(url, safeCookie);
        JSONObject root;
        try {
            root = new JSONObject(body);
        } catch (JSONException e) {
            throw new IOException("QQ 音乐歌单响应无法解析", e);
        }
        JSONObject data = root.optJSONObject("data");
        if (data == null) return Collections.emptyList();
        ArrayList<RemotePlaylist> out = new ArrayList<>();
        JSONObject mydiss = data.optJSONObject("mydiss");
        JSONArray list = mydiss == null ? null : mydiss.optJSONArray("list");
        if (list != null) {
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                if (o == null) continue;
                long id = o.optLong("dissid", 0);
                if (id <= 0) continue;
                String name = o.optString("title", "QQ 歌单");
                int count = o.optInt("subtitle_num", 0);
                String pic = o.optString("picurl", "");
                if (pic.startsWith("http://")) pic = "https://" + pic.substring(7);
                out.add(new RemotePlaylist(OnlineTrack.Platform.QQ, id, name, "QQ " + uin, pic, count, false));
            }
        }
        return out;
    }

    /** 安全下载 QQ 音频直链到本地临时文件（绝不向 CDN 发送 Cookie）。 */
    static long downloadStream(String url, File dest) throws IOException {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) throw new IOException("音频地址无效");
        String current = url.startsWith("http://") ? "https://" + url.substring(7) : url;
        for (int hops = 0; hops < 5; hops++) {
            HttpURLConnection conn = null;
            try {
                conn = open(current, "GET", "");
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    conn.disconnect();
                    if (loc == null || loc.trim().isEmpty()) throw new IOException("重定向目标缺失");
                    URL next = new URL(new URL(current), loc.trim());
                    String ns = next.toString();
                    current = ns.startsWith("http://") ? "https://" + ns.substring(7) : ns;
                    continue;
                }
                if (code != 200 && code != 206) throw new IOException("音频流 HTTP " + code);
                long total = 0;
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(dest)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        total += n;
                        if (total > 200L * 1024 * 1024) throw new IOException("音频文件过大");
                        out.write(buf, 0, n);
                    }
                }
                if (total == 0) throw new IOException("音频内容为空");
                return total;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        throw new IOException("重定向次数过多");
    }

    private static String getText(String url, String cookie) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = open(url, "GET", cookie);
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("QQ 音乐返回 HTTP " + code);
            return readAll(conn.getInputStream());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String postJson(String url, String json, String cookie) throws IOException {
        HttpURLConnection conn = null;
        try {
            conn = open(url, "POST", cookie);
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = conn.getOutputStream()) { out.write(bytes); }
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("QQ 音乐接口返回 HTTP " + code);
            return readAll(conn.getInputStream());
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static HttpURLConnection open(String url, String method, String cookie) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(12000);
        conn.setInstanceFollowRedirects(false);
        conn.setUseCaches(false);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Referer", "https://y.qq.com/");
        conn.setRequestProperty("Origin", "https://y.qq.com");
        conn.setRequestProperty("Accept", "application/json, text/plain, */*");
        if (cookie != null && !cookie.isEmpty()) conn.setRequestProperty("Cookie", cookie);
        return conn;
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) return "";
        try (InputStream src = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = src.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 4 * 1024 * 1024) throw new IOException("响应过大");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static long parsePositive(String s) {
        try {
            long v = Long.parseLong(s);
            return v > 0 ? v : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
