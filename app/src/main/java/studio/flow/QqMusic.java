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
        Matcher m = Pattern.compile("(?:^|;\\s*)(?:p_uin|uin|wxuin|qqmusic_uin|login_uin)=o?0*(\\d{5,})").matcher(cookie);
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
                return QqMusic.resolveSource(track.qqMid,cookie);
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

    /** 检索 QQ 音乐歌手（search_type=9），仅返回公开元数据与头像。 */
    static List<studio.flow.provider.ArtistInfo> searchArtists(String keyword, int limit, String cookie) throws IOException {
        if (keyword == null || keyword.trim().isEmpty()) return Collections.emptyList();
        int cap = Math.max(1, Math.min(12, limit));
        String safeCookie = normalizeCookie(cookie);
        try {
            String uinStr = extractUin(safeCookie);
            long uinNum = 0;
            try { uinNum = Long.parseLong(uinStr); } catch (NumberFormatException ignored) {}
            JSONObject comm = new JSONObject().put("uin", uinNum).put("format", "json").put("ct", 19).put("cv", 1873);
            JSONObject param = new JSONObject().put("query", keyword.trim()).put("page_num", 1)
                .put("num_per_page", cap).put("search_type", 9);
            JSONObject req = new JSONObject().put("module", "music.search.SearchCgiService")
                .put("method", "DoSearchForQQMusicDesktop").put("param", param);
            String body = postJson("https://u.y.qq.com/cgi-bin/musicu.fcg",
                new JSONObject().put("comm", comm).put("req", req).toString(), safeCookie);
            JSONObject root = new JSONObject(body);
            JSONObject b = optObj(optObj(optObj(root, "req"), "data"), "body");
            JSONArray list = b == null ? null : optObj(b, "singer") == null ? null : optObj(b, "singer").optJSONArray("list");
            ArrayList<studio.flow.provider.ArtistInfo> out = new ArrayList<>();
            if (list == null) return out;
            for (int i = 0; i < list.length(); i++) {
                JSONObject s = list.optJSONObject(i);
                if (s == null) continue;
                String mid = s.optString("singerMID", s.optString("mid", "")).trim();
                String name = s.optString("singerName", s.optString("name", "")).trim();
                if (mid.isEmpty() || name.isEmpty()) continue;
                String pic = s.optString("singerPic", "").trim();
                if (pic.isEmpty()) pic = "https://y.gtimg.cn/music/photo_new/T001R300x300M000" + mid + ".jpg";
                else if (pic.startsWith("http://")) pic = "https://" + pic.substring(7);
                studio.flow.provider.ArtistInfo info = new studio.flow.provider.ArtistInfo(
                    name, pic, 0, mid, Library.QQ);
                info.qqCount = s.optInt("songNum", 0);
                out.add(info);
            }
            return out;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("QQ 音乐歌手检索异常", e);
        }
    }

    /** 获取 QQ 音乐歌手介绍与热门曲目（任一子请求缺字段均降级为空，不阻塞曲目列表）。 */
    static studio.flow.provider.ArtistInfo artistDetail(String singerMid, String rawCookie) throws IOException {
        if (singerMid == null || singerMid.trim().isEmpty()) throw new IOException("缺少 QQ 歌手 MID");
        String mid = singerMid.trim();
        String safeCookie = normalizeCookie(rawCookie);
        studio.flow.provider.ArtistInfo info = new studio.flow.provider.ArtistInfo(
            "", "https://y.gtimg.cn/music/photo_new/T001R300x300M000" + mid + ".jpg", 0, mid, Library.QQ);
        try {
            String uinStr = extractUin(safeCookie);
            long uinNum = 0;
            try { uinNum = Long.parseLong(uinStr); } catch (NumberFormatException ignored) {}
            JSONObject comm = new JSONObject().put("uin", uinNum).put("format", "json").put("ct", 19).put("cv", 1873);
            JSONObject reqSongs = new JSONObject()
                .put("module", "music.web_singer_info_svr")
                .put("method", "get_singer_detail_info")
                .put("param", new JSONObject().put("sort", 5).put("singermid", mid).put("sin", 0).put("num", 40));
            String body = postJson("https://u.y.qq.com/cgi-bin/musicu.fcg",
                new JSONObject().put("comm", comm).put("req", reqSongs).toString(), safeCookie);
            JSONObject root = new JSONObject(body);
            JSONObject data = optObj(optObj(root, "req"), "data");
            if (data != null) {
                JSONObject singerInfo = optObj(data, "singer_info");
                if (singerInfo != null) {
                    info.name = singerInfo.optString("name", info.name).trim();
                }
                JSONObject extra = optObj(data, "extra_info");
                if (extra != null) {
                    String desc = extra.optString("desc", "").trim();
                    if (!desc.isEmpty()) info.qqBio = desc;
                }
                JSONArray songs = data.optJSONArray("songlist");
                if (songs != null) {
                    info.tracks.addAll(parseSongList(songs));
                    info.qqCount = info.tracks.size();
                }
            }
            // 若详情接口未带出简介，再尝试旧版歌手描述接口
            if (info.qqBio.isEmpty()) {
                try {
                    String url = "https://c.y.qq.com/splcloud/fcgi-bin/fcg_get_singer_desc.fcg?singermid="
                        + URLEncoder.encode(mid, "UTF-8") + "&utf8=1&outCharset=utf-8&format=xml";
                    String xml = getText(url, safeCookie);
                    int s = xml.indexOf("<desc>");
                    int e = xml.indexOf("</desc>");
                    if (s >= 0 && e > s + 6) {
                        String desc = xml.substring(s + 6, e).replace("<![CDATA[", "").replace("]]>", "").trim();
                        if (!desc.isEmpty()) info.qqBio = desc;
                    }
                } catch (Exception ignored) {}
            }
            return info;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("QQ 音乐歌手详情异常", e);
        }
    }

    private static JSONObject optObj(JSONObject root, String key) {
        return root == null ? null : root.optJSONObject(key);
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
            OnlineTrack row=OnlineTrack.qq(mid, title, singers.toString(), albumName, durationMs, cover, vip);
            if(o.opt("isrc") instanceof String)row.isrc=o.optString("isrc");
            if(o.opt("genre") instanceof String)row.genre=o.optString("genre");
            if(o.opt("time_public") instanceof String)row.year=o.optString("time_public");
            out.add(row);
        }
        return out;
    }

    static String resolveUrl(String songmid, String cookie) throws IOException {
        return resolveSource(songmid,cookie).url;
    }

    private static MusicProvider.StreamSource resolveSource(String songmid,String cookie)throws IOException {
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
            JSONObject entry=midInfo.optJSONObject(0);
            String purl = entry.optString("purl", "");
            if (purl == null || purl.isEmpty()) throw new IOException("QQ 音乐该曲目受版权/会员限制，未返回完整直链");
            String sip = "https://ws.stream.qqmusic.qq.com/";
            JSONArray sips = data.optJSONArray("sip");
            if (sips != null && sips.length() > 0) {
                String cand = sips.optString(0, "");
                if (cand.startsWith("http://")) cand = "https://" + cand.substring(7);
                if (cand.startsWith("https://")) sip = cand;
            }
            // The default grant does not promise a codec or bitrate. Trust only
            // the returned media path and an explicit bitrate in bits per second.
            return PlaybackResolver.qqSource(sip+purl,entry.optInt("br",0));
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
            String pic = playlistCover(cd);
            JSONArray songs = cd.optJSONArray("songlist");
            List<OnlineTrack> tracks = parseSongList(songs);
            RemotePlaylist rp = new RemotePlaylist(OnlineTrack.Platform.QQ, id, name, creator, pic, Math.max(playlistCount(cd),tracks.size()), false);
            rp.tracks.addAll(tracks);rp.useTrackCover(tracks);
            return rp;
        } catch (JSONException e) {
            throw new IOException("QQ 音乐歌单响应无法解析", e);
        }
    }

    private static String playlistCover(JSONObject row){
        for(String key:new String[]{"cover_url","cover_url_big","cover_url_small","coverUrl","picurl","picUrl","logo","cover","pic","imgurl","diss_cover","pic_url"}){
            String url=RemotePlaylist.qqImage(row.optString(key));
            if(!url.isEmpty())return url;
            JSONObject image=row.optJSONObject(key);
            if(image!=null){
                url=RemotePlaylist.qqImage(image.optString("url"));
                if(!url.isEmpty())return url;
            }
        }
        return "";
    }

    private static final String[] COUNT_KEYS={"total_song_num","totalSongNum","total_song_count",
        "song_cnt","songCnt","songnum","songNum","song_num","song_count","songCount","trackCount","subtitle_num"};
    static int playlistCount(JSONObject row){
        if(row==null)return 0;
        for(String key:COUNT_KEYS){
            int n=row.optInt(key,0);
            if(n>0)return n;
        }
        return 0;
    }

    private static void readLists(JSONArray rows,boolean saved,Map<Long,RemotePlaylist> out){
        if(rows==null)return;
        for(int i=0;i<rows.length();i++){
            JSONObject o=rows.optJSONObject(i);if(o==null)continue;
            long id=o.optLong("tid");
            if(id<=0)id=o.optLong("dissid",o.optLong("diss_id"));
            String name=o.optString("diss_name",o.optString("dissname",o.optString("title","QQ 歌单")));
            boolean subscribed=saved||o.optBoolean("subscribed")||o.optInt("is_fav")==1||o.optInt("is_collect")==1;
            boolean liked=!subscribed&&(o.optInt("dirid",o.optInt("dirId"))==201||name.equals("我喜欢")||name.equals("我喜欢的音乐"));
            if(id<=0&&!liked)continue;
            int count=playlistCount(o);
            String author=o.optString("nickname",o.optString("creator_name","QQ 音乐"));
            RemotePlaylist item=new RemotePlaylist(OnlineTrack.Platform.QQ,id,liked?"我喜欢":name,author,playlistCover(o),count,subscribed);
            RemotePlaylist previous=out.get(id);
            if(previous==null)out.put(id,item);
            else{
                if(previous.coverUrl.isEmpty())previous.coverUrl=item.coverUrl;
                if(previous.trackCount==0)previous.trackCount=item.trackCount;
                if(item.subscribed&&!"我喜欢".equals(previous.name))previous.subscribed=true;
            }
        }
    }

    private static void profileLists(String auth,String uin,Map<Long,RemotePlaylist> out)throws IOException,JSONException{
        String url="https://c.y.qq.com/rsc/fcgi-bin/fcg_get_profile_homepage.fcg?cid=205360838&ct=20&userid="
            +URLEncoder.encode(uin,"UTF-8")+"&reqfrom=1&reqtype=0&format=json";
        JSONObject data=new JSONObject(getText(url,auth)).optJSONObject("data");
        if(data==null)return;
        for(String key:new String[]{"mydiss","myfavdiss","favdiss","collectdiss"}){
            JSONObject group=data.optJSONObject(key);
            readLists(group==null?data.optJSONArray(key):group.optJSONArray("list"),!"mydiss".equals(key),out);
        }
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
                    NetworkGate.release(conn);
                    if (loc == null || loc.trim().isEmpty()) throw new IOException("重定向目标缺失");
                    URL next = new URL(new URL(current), loc.trim());
                    String ns = next.toString();
                    current = ns.startsWith("http://") ? "https://" + ns.substring(7) : ns;
                    continue;
                }
                if (code != 200) throw new IOException("音频流 HTTP " + code);
                long total = 0;
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(dest)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        NetworkGate.check();total += n;
                        if (total > 200L * 1024 * 1024) throw new IOException("音频文件过大");
                        out.write(buf, 0, n);
                    }
                }
                if(conn.getContentLengthLong()>0&&total!=conn.getContentLengthLong())throw new IOException("音频下载不完整");
                if (total == 0) throw new IOException("音频内容为空");
                return total;
            } finally {
                if (conn != null) NetworkGate.release(conn);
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
            if (conn != null) NetworkGate.release(conn);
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
            if (conn != null) NetworkGate.release(conn);
        }
    }

    private static HttpURLConnection open(String url, String method, String cookie) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        NetworkGate.register(conn);
        String host=conn.getURL().getHost().toLowerCase(Locale.ROOT);
        if(!host.endsWith(".y.qq.com")&&!host.equals("y.qq.com"))cookie="";
        conn.setRequestMethod(method);
        conn.setConnectTimeout(NetworkGate.timeout(url.contains("/lyric/")?4000:10000));
        conn.setReadTimeout(NetworkGate.timeout(url.contains("/lyric/")?6000:12000));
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

    private static JSONObject query(String module,String method,JSONObject params,String auth)throws Exception{
        JSONObject req=new JSONObject().put("module",module).put("method",method).put("param",params);
        JSONObject comm=new JSONObject().put("ct",24).put("cv",0).put("uin",extractUin(auth)).put("format","json");
        JSONObject body=new JSONObject().put("comm",comm).put("req_0",req);
        JSONObject result=new JSONObject(postJson("https://u.y.qq.com/cgi-bin/musicu.fcg",body.toString(),auth)).getJSONObject("req_0");
        if(result.optInt("code")!=0)throw new IOException("QQ 音乐没有返回数据");
        return result.getJSONObject("data");
    }
    static List<RemotePlaylist> userPlaylists(String raw)throws IOException{
        String auth=normalizeCookie(raw),uin=extractUin(auth);
        if("0".equals(uin))throw new IOException("未读到 QQ 音乐账号");
        Map<Long,RemotePlaylist> out=new LinkedHashMap<>();
        try{
            for(int offset=0;offset<2000;offset+=100){
                NetworkGate.check();
                int before=out.size();
                JSONObject p=new JSONObject().put("uin",uin).put("offset",offset).put("size",100).put("order",1);
                JSONObject data=query("music.musicasset.PlaylistBaseRead","GetPlaylistByUin",p,auth);
                JSONArray list=data.optJSONArray("v_playlist");if(list==null)list=data.optJSONArray("list");
                readLists(list,false,out);
                readLists(data.optJSONArray("v_fav_playlist"),true,out);
                if(list==null||list.length()<100||out.size()==before)break;
            }
        }catch(Exception ignored){}
        NetworkGate.check();
        try{profileLists(auth,uin,out);}catch(IOException|JSONException ignored){}
        NetworkGate.check();
        RemotePlaylist liked=null;
        for(RemotePlaylist item:out.values()){
            if(!item.subscribed&&"我喜欢".equals(item.name)&&(liked==null||item.id>0))liked=item;
        }
        if(liked==null)liked=new RemotePlaylist(OnlineTrack.Platform.QQ,0,"我喜欢","QQ 音乐","",0,false);
        out.remove(liked.id);out.remove(0L);
        List<RemotePlaylist> result=new ArrayList<>();result.add(liked);result.addAll(out.values());return result;
    }
    static void pages(RemotePlaylist pl,String raw,Netease.Page cb)throws IOException{
        String auth=normalizeCookie(raw);int start=0;final int declared=pl.trackCount;
        try{
            Set<String> seen=new HashSet<>();
            while(start<5000){
                JSONObject p=new JSONObject().put("disstid",pl.id).put("song_begin",start).put("song_num",100);
                if(pl.id==0||(!pl.subscribed&&"我喜欢".equals(pl.name)))p.put("dirid",201).put("hostuin",extractUin(auth));
                JSONObject data=query("music.srfDissInfo.DissInfo","CgiGetDiss",p,auth);
                JSONArray rows=data.optJSONArray("songlist");
                if(rows==null)break;
                if(rows.length()==0){
                    if(start>0&&declared<=start){cb.append(Collections.emptyList(),start,true);return;}
                    break;
                }
                List<OnlineTrack> page=parseSongList(rows);page.removeIf(t->!seen.add(t.qqMid));
                if(page.isEmpty())break;
                start+=rows.length();
                // Top-level song_num can be the requested page size, not the library total.
                int total=data.optInt("total_song_num");
                if(total<=0)total=data.optInt("totalSongNum");
                if(total<=0)total=playlistCount(data.optJSONObject("dirinfo"));
                if(total<=0)total=playlistCount(data.optJSONObject("dissinfo"));
                boolean done=total>0?start>=total:rows.length()<100 && declared<=start;
                cb.append(page,total>0?Math.max(total,start):done?start:declared>start?declared:0,done);
                if(done)return;
            }
        }catch(Exception e){if(start>0)throw new IOException("QQ 歌单同步中断");}
        NetworkGate.check();
        if(start>0)throw new IOException("QQ 音乐只返回了部分曲目");
        if(pl.id<=0)throw new IOException("QQ 未返回喜欢列表，请检查登录和可见权限");
        RemotePlaylist back=playlist(pl.shareUrl(),raw);
        cb.append(back.tracks,Math.max(pl.trackCount,back.trackCount),true);
    }
    static List<RemotePlaylist> discover(String raw){
        String c=normalizeCookie(raw);
        ArrayList<RemotePlaylist> result=new ArrayList<>();
        try{
            JSONObject d=query("music.radioProxy.MbTrackRadioSvr","get_radio_track",new JSONObject().put("id",99).put("num",20).put("from",0).put("scene",0).put("song_ids",new JSONArray()),c);
            JSONArray rows=d.optJSONArray("tracks"),tracks=new JSONArray();
            if(rows!=null)for(int i=0;i<rows.length();i++){
                JSONObject t=rows.optJSONObject(i);if(t!=null)tracks.put(t.has("track")?t.optJSONObject("track"):t);
            }
            RemotePlaylist mix=new RemotePlaylist(OnlineTrack.Platform.QQ,0,"猜你喜欢","QQ 音乐","",0,false);
            mix.tracks.addAll(parseSongList(tracks));
            if(!mix.tracks.isEmpty()){mix.trackCount=mix.tracks.size();mix.coverUrl=mix.tracks.get(0).coverUrl;result.add(mix);}
        }catch(Exception ignored){}
        try{
            JSONObject d=query("playlist.HotRecommendServer","get_hot_recommend",new JSONObject().put("async",1).put("cmd",2),c);
            JSONArray rows=d.optJSONArray("v_hot");if(rows==null)rows=d.optJSONArray("list");
            if(rows!=null)for(int i=0;i<rows.length()&&result.size()<6;i++){
                JSONObject row=rows.optJSONObject(i);if(row==null)continue;
                long id=row.optLong("content_id",row.optLong("tid"));
                if(id>0)result.add(new RemotePlaylist(OnlineTrack.Platform.QQ,id,row.optString("title",row.optString("dissname")),"QQ 音乐",playlistCover(row),playlistCount(row),false));
            }
        }catch(Exception ignored){}
        return result;
    }
    static Lyrics.Sheet lyrics(String mid,String auth){
        if(mid.isEmpty())return Lyrics.EMPTY;
        try{
            String url="https://c.y.qq.com/lyric/fcgi-bin/fcg_query_lyric_new.fcg?format=json&nobase64=1&songmid="+URLEncoder.encode(mid,"UTF-8");
            JSONObject data=new JSONObject(getText(url,auth));
            return Lyrics.parse(data.optString("lyric"),data.optString("trans"));
        }catch(Exception ignored){return Lyrics.EMPTY;}
    }
}
