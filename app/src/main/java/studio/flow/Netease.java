package studio.flow;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.GZIPInputStream;
import org.json.*;
import studio.flow.provider.MusicProvider;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** Minimal NetEase web API client for playlist metadata and playable URLs. */
final class Netease {
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final String BASE = "https://music.163.com";
    private static final int MAX_TRACKS = 3000;
    private static final long MAX_AUDIO = 320L * 1024 * 1024;

    static final class Track {
        long id;
        String name = "";
        String artist = "";
        String album = "";
        String isrc="",year="",genre="";
        OnlineTrack metadata(boolean vip){
            OnlineTrack row=OnlineTrack.netease(id,name,artist,album,durationMs,coverUrl,vip);
            row.isrc=isrc;row.genre=genre;row.year=year;return row;
        }
        String coverUrl = "";
        int durationMs;
        boolean vipOnly;
    }

    static final class WriteResult {
        final int added;
        final int skippedExisting;
        final int failed;
        final String error;
        WriteResult(int added, int skippedExisting, int failed, String error) {
            this.added = added;
            this.skippedExisting = skippedExisting;
            this.failed = failed;
            this.error = error == null ? "" : error;
        }
        String summary() {
            String base = "已写入 " + added + " 首 · 已存在跳过 " + skippedExisting + " 首";
            if (failed > 0) base += " · 失败 " + failed + " 首";
            if (!error.isEmpty()) base += "（" + error + "）";
            return base;
        }
    }

    static final class Playlist {
        long id;
        String name = "";
        int declaredTotal;
        final ArrayList<Track> tracks = new ArrayList<>();
    }

    static final class Source {
        String url = "";
        String level = "";
        String type = "";
        boolean fellBack;
        long size;
        int br;
    }

    private Netease() {}

    static MusicProvider provider() {
        return new MusicProvider() {
            @Override public OnlineTrack.Platform platform() { return OnlineTrack.Platform.NETEASE; }
            @Override public String displayName() { return "网易云音乐"; }
            @Override public List<OnlineTrack> search(String keyword, int limit, String cookie) throws IOException {
                return Netease.search(keyword, limit, cookie);
            }
            @Override public StreamSource resolve(OnlineTrack track, String cookie, String level, String format) throws IOException {
                if (track == null || track.neteaseId <= 0) throw new IOException("缺少网易云曲目 ID");
                Track t = new Track();
                t.id = track.neteaseId;
                t.name = track.title;
                Source s = Netease.resolve(t, cookie,
                    DownloadOptions.Quality.fromKey(level),
                    DownloadOptions.Format.fromKey(format));
                return new StreamSource(s.url, s.level, s.type, s.br, s.fellBack);
            }
        };
    }

    static final class UserAccount {
        final long uid;
        final String nickname;
        UserAccount(long uid, String nickname) {
            this.uid = uid;
            this.nickname = nickname == null ? "" : nickname;
        }
    }

    static List<OnlineTrack> search(String keyword, int limit, String cookie) throws IOException {
        if (keyword == null || keyword.trim().isEmpty()) return Collections.emptyList();
        int cap = Math.max(1, Math.min(30, limit));
        String encoded = URLEncoder.encode(keyword.trim(), "UTF-8");
        String safeCookie = PlaylistLink.cookie(cookie);
        // 优先使用 cloudsearch 接口以获取完整专辑封面 al.picUrl、ar、dt 与 fee
        try {
            List<OnlineTrack> res = searchAt(BASE + "/api/cloudsearch/get/web?s=" + encoded
                + "&type=1&limit=" + cap + "&offset=0", safeCookie);
            if (!res.isEmpty()) return res;
        } catch (IOException ignored) {}
        return searchAt(BASE + "/api/search/get/web?s=" + encoded
            + "&type=1&limit=" + cap + "&offset=0", safeCookie);
    }

    private static List<OnlineTrack> searchAt(String url, String safeCookie) throws IOException {
        JSONObject root = json(url, safeCookie);
        JSONObject result = root.optJSONObject("result");
        JSONArray songs = result == null ? null : result.optJSONArray("songs");
        ArrayList<OnlineTrack> out = new ArrayList<>();
        if (songs == null) return out;
        for (int i = 0; i < songs.length(); i++) {
            JSONObject o = songs.optJSONObject(i);
            Track t = readTrack(o);
            if (t == null || t.name.isEmpty()) continue;
            int fee = o.optInt("fee", 0);
            out.add(t.metadata(fee == 1));
        }
        return out;
    }

    /** 检索网易云歌手（type=100），仅返回公开元数据与头像。 */
    static List<studio.flow.provider.ArtistInfo> searchArtists(String keyword, int limit, String cookie) throws IOException {
        if (keyword == null || keyword.trim().isEmpty()) return Collections.emptyList();
        int cap = Math.max(1, Math.min(12, limit));
        String encoded = URLEncoder.encode(keyword.trim(), "UTF-8");
        String safeCookie = PlaylistLink.cookie(cookie);
        JSONObject root = json(BASE + "/api/cloudsearch/get/web?s=" + encoded
            + "&type=100&limit=" + cap + "&offset=0", safeCookie);
        JSONObject result = root.optJSONObject("result");
        JSONArray artists = result == null ? null : result.optJSONArray("artists");
        ArrayList<studio.flow.provider.ArtistInfo> out = new ArrayList<>();
        if (artists == null) return out;
        for (int i = 0; i < artists.length(); i++) {
            JSONObject a = artists.optJSONObject(i);
            if (a == null) continue;
            long id = a.optLong("id", 0);
            String name = a.optString("name", "").trim();
            if (id <= 0 || name.isEmpty()) continue;
            String pic = a.optString("img1v1Url", a.optString("picUrl", ""));
            if (pic.startsWith("http://")) pic = "https://" + pic.substring(7);
            studio.flow.provider.ArtistInfo info = new studio.flow.provider.ArtistInfo(
                name, pic, id, "", Library.NETEASE);
            info.neteaseCount = a.optInt("musicSize", 0);
            out.add(info);
        }
        return out;
    }

    /** 获取网易云歌手介绍与热门曲目（无介绍时回退 /api/artist/desc）。 */
    static studio.flow.provider.ArtistInfo artistDetail(long artistId, String rawCookie) throws IOException {
        if (artistId <= 0) throw new IOException("缺少网易云歌手 ID");
        String safeCookie = PlaylistLink.cookie(rawCookie);
        JSONObject root = json(BASE + "/api/v1/artist/" + artistId, safeCookie);
        JSONObject artist = root.optJSONObject("artist");
        String name = artist == null ? "" : artist.optString("name", "").trim();
        String pic = artist == null ? "" : artist.optString("img1v1Url", artist.optString("picUrl", ""));
        if (pic.startsWith("http://")) pic = "https://" + pic.substring(7);
        String bio = artist == null ? "" : artist.optString("briefDesc", "").trim();
        studio.flow.provider.ArtistInfo info = new studio.flow.provider.ArtistInfo(
            name, pic, artistId, "", Library.NETEASE);
        info.neteaseBio = bio;
        JSONArray songs = root.optJSONArray("hotSongs");
        if (songs != null) {
            for (int i = 0; i < songs.length(); i++) {
                JSONObject o = songs.optJSONObject(i);
                Track t = readTrack(o);
                if (t == null || t.name.isEmpty()) continue;
                int fee = o.optInt("fee", 0);
                info.tracks.add(t.metadata(fee == 1));
            }
        }
        info.neteaseCount = info.tracks.size();
        if (info.neteaseBio.isEmpty()) {
            try {
                JSONObject desc = json(BASE + "/api/artist/desc?id=" + artistId, safeCookie);
                String brief = desc.optString("briefDesc", "").trim();
                if (!brief.isEmpty()) info.neteaseBio = brief;
            } catch (Exception ignored) {}
        }
        return info;
    }

    /** 按网易云曲目 ID 补齐真实专辑封面 URL（HTTPS）。 */
    static String fetchTrackCover(long songId, String rawCookie) {
        if (songId <= 0) return "";
        try {
            String ids = URLEncoder.encode("[" + songId + "]", "UTF-8");
            JSONObject detail = json(BASE + "/api/song/detail?ids=" + ids, PlaylistLink.cookie(rawCookie));
            JSONArray songs = detail.optJSONArray("songs");
            if (songs == null || songs.length() == 0) return "";
            Track t = readTrack(songs.optJSONObject(0));
            return t == null || t.coverUrl == null ? "" : t.coverUrl;
        } catch (Exception e) {
            return "";
        }
    }

    /** 验证网易云登录 Cookie，返回 uid 与昵称；未登录或失效返回 null。 */
    static UserAccount fetchAccount(String rawCookie) throws IOException {
        String c = PlaylistLink.cookie(rawCookie);
        if (c.isEmpty()) throw new IOException("请先登录或填写 Cookie");
        JSONObject root = json(BASE + "/api/nuser/account/get", c);
        JSONObject profile = root.optJSONObject("profile");
        JSONObject account = root.optJSONObject("account");
        long uid = profile != null ? profile.optLong("userId", 0) : 0;
        if (uid <= 0 && account != null) uid = account.optLong("id", 0);
        if (uid <= 0) return null;
        String nick = profile == null ? "" : profile.optString("nickname", "");
        return new UserAccount(uid, nick);
    }

    /** 验证网易云登录 Cookie，成功返回昵称，未登录/失效返回 null。 */
    static String verifyAccount(String rawCookie) throws IOException {
        UserAccount ua = fetchAccount(rawCookie);
        if (ua == null || ua.nickname.isEmpty()) return null;
        return ua.nickname;
    }

    /** 读取当前网易云账号创建与收藏的全部歌单（分页读取最多 500 条，保留 subscribed 区分）。 */
    static List<RemotePlaylist> userPlaylists(String rawCookie) throws IOException {
        String c = PlaylistLink.cookie(rawCookie);
        UserAccount ua = fetchAccount(c);
        if (ua == null || ua.uid <= 0) throw new IOException("网易云登录态已失效，请重新登录");
        ArrayList<RemotePlaylist> created = new ArrayList<>();
        ArrayList<RemotePlaylist> subscribed = new ArrayList<>();
        HashSet<Long> seen = new HashSet<>();
        for (int offset = 0; offset < 500; offset += 100) {
            NetworkGate.check();
            JSONObject root = json(BASE + "/api/user/playlist?uid=" + ua.uid + "&limit=100&offset=" + offset, c);
            JSONArray list = root.optJSONArray("playlist");
            if (list == null || list.length() == 0) break;
            for (int i = 0; i < list.length(); i++) {
                JSONObject o = list.optJSONObject(i);
                if (o == null) continue;
                long id = o.optLong("id", 0);
                if (id <= 0 || !seen.add(id)) continue;
                String name = o.optString("name", "网易云歌单");
                int count = o.optInt("trackCount", 0);
                String cover = o.optString("coverImgUrl", "");
                if (cover.startsWith("http://")) cover = "https://" + cover.substring(7);
                JSONObject creator = o.optJSONObject("creator");
                long creatorId = creator == null ? ua.uid : creator.optLong("userId", ua.uid);
                String creatorName = creator == null ? "" : creator.optString("nickname", "");
                boolean isSub = o.optBoolean("subscribed", false) || (creatorId > 0 && creatorId != ua.uid);
                RemotePlaylist rp = new RemotePlaylist(OnlineTrack.Platform.NETEASE, id, name, creatorName, cover, count, isSub);
                if (isSub) subscribed.add(rp);
                else created.add(rp);
            }
            if (!root.optBoolean("more", false) && list.length() < 100) break;
        }
        created.addAll(subscribed);
        return created;
    }

    /** 过滤目标歌单中已存在的网易云 ID，保持候选原顺序并去重（纯函数，便于单测）。 */
    static List<Long> filterWriteIds(Collection<Long> existing, List<Long> candidates) {
        HashSet<Long> seen = new HashSet<>();
        if (existing != null) seen.addAll(existing);
        ArrayList<Long> fresh = new ArrayList<>();
        if (candidates == null) return fresh;
        for (Long id : candidates) {
            if (id != null && id > 0 && seen.add(id)) fresh.add(id);
        }
        return fresh;
    }

    /** 获取网易云歌单既有 trackIds（写回前幂等去重，避免重试重复添加）。 */
    static Set<Long> fetchPlaylistTrackIds(long playlistId, String rawCookie) throws IOException {
        String c = PlaylistLink.cookie(rawCookie);
        JSONObject root = json(BASE + "/api/v6/playlist/detail?id=" + playlistId + "&n=0", c);
        JSONObject p = root.optJSONObject("playlist");
        if (p == null) throw new IOException("无法读取目标歌单详情");
        HashSet<Long> out = new HashSet<>();
        JSONArray ids = p.optJSONArray("trackIds");
        if (ids != null) {
            for (int i = 0; i < ids.length(); i++) {
                JSONObject item = ids.optJSONObject(i);
                if (item != null && item.optLong("id", 0) > 0) out.add(item.optLong("id"));
            }
        }
        return out;
    }

    /** 向用户自建的网易云歌单按 50 首/批追加曲目（写前去重，重试安全）。 */
    static WriteResult addTracksToPlaylist(long playlistId, List<Long> candidates, String rawCookie) throws IOException {
        if (playlistId <= 0) throw new IOException("无效的目标歌单 ID");
        String cookie = PlaylistLink.cookie(rawCookie);
        if (cookie.isEmpty()) throw new IOException("请先登录网易云账号");
        Set<Long> existing = fetchPlaylistTrackIds(playlistId, cookie);
        List<Long> fresh = filterWriteIds(existing, candidates);
        int skipped = Math.max(0, (candidates == null ? 0 : candidates.size()) - fresh.size());
        if (fresh.isEmpty()) return new WriteResult(0, skipped, 0, "");
        String csrf = extractCsrf(cookie);
        int added = 0, failed = 0;
        String lastErr = "";
        for (int i = 0; i < fresh.size(); i += 50) {
            NetworkGate.check();
            List<Long> batch = fresh.subList(i, Math.min(fresh.size(), i + 50));
            StringBuilder ids = new StringBuilder("[");
            for (int j = 0; j < batch.size(); j++) {
                if (j > 0) ids.append(',');
                ids.append(batch.get(j));
            }
            ids.append(']');
            String body = "op=add&pid=" + playlistId + "&trackIds=" + URLEncoder.encode(ids.toString(), "UTF-8");
            String url = BASE + "/api/playlist/manipulate/tracks" + (csrf.isEmpty() ? "" : "?csrf_token=" + URLEncoder.encode(csrf, "UTF-8"));
            try {
                JSONObject root = postForm(url, body, cookie);
                int code = root.optInt("code", 0);
                if (code == 200 || code == 0) {
                    added += batch.size();
                } else {
                    failed += batch.size();
                    lastErr = root.optString("message", "接口返回 " + code);
                }
            } catch (IOException e) {
                failed += batch.size();
                lastErr = e.getMessage();
            }
        }
        return new WriteResult(added, skipped, failed, lastErr);
    }

    private static String extractCsrf(String cookie) {
        if (cookie == null) return "";
        for (String part : cookie.split(";")) {
            String t = part.trim();
            if (t.startsWith("__csrf=")) return t.substring(7).trim();
        }
        return "";
    }

    /** 获取网易云歌词（含译文），失败或纯音乐返回 Lyrics.EMPTY。 */
    static Lyrics.Sheet fetchLyrics(long songId, String rawCookie) {
        if (songId <= 0) return Lyrics.EMPTY;
        String cacheKey = "ne:" + songId;
        Lyrics.Sheet hit = Lyrics.getCached(cacheKey);
        if (hit != null) return hit;
        try {
            String url = BASE + "/api/song/lyric?id=" + songId + "&lv=1&tv=1";
            JSONObject root = json(url, PlaylistLink.cookie(rawCookie));
            JSONObject lrc = root.optJSONObject("lrc");
            JSONObject tlyric = root.optJSONObject("tlyric");
            String mainLrc = lrc == null ? "" : lrc.optString("lyric", "");
            String transLrc = tlyric == null ? "" : tlyric.optString("lyric", "");
            Lyrics.Sheet sheet = Lyrics.parse(mainLrc, transLrc);
            if(!sheet.isEmpty())Lyrics.putCached(cacheKey, sheet);
            return sheet;
        } catch (Exception e) {
            return Lyrics.EMPTY;
        }
    }

    /** 将网易云歌单详情转换为在线歌曲列表（用于外部歌单预览与直播）。 */
    static List<OnlineTrack> playlistTracks(long id, String rawCookie) throws IOException {
        Playlist p = playlist(String.valueOf(id), PlaylistLink.cookie(rawCookie));
        ArrayList<OnlineTrack> out = new ArrayList<>(p.tracks.size());
        for (Track t : p.tracks) {
            out.add(t.metadata(t.vipOnly));
        }
        return out;
    }

    interface Page {void append(List<OnlineTrack> tracks,int total,boolean complete)throws IOException;}
    static Playlist playlist(String input,String cookie)throws IOException{return playlist(input,cookie,null);}
    static final class Recent {
        private final Map<Long,Track> values=new LinkedHashMap<Long,Track>(512,.75f,true){
            protected boolean removeEldestEntry(Map.Entry<Long,Track> e){return size()>4096;}
        };
        synchronized Track get(long id){return values.get(id);}
        synchronized void add(List<Track> page){for(Track t:page)values.put(t.id,t);}
    }
    static Playlist playlist(String input,String cookie,Page page)throws IOException {
        return playlist(input,cookie,page,null);
    }
    static Playlist playlist(String input,String cookie,Page page,Recent recent)throws IOException {
        long id = PlaylistLink.playlistId(input);
        if (id < 0) throw new IOException("请粘贴网易云歌单链接（含 playlist?id=…）或歌单 ID");
        JSONObject root = json(BASE + "/api/v6/playlist/detail?id=" + id + "&n="+(page==null?1000:64), cookie);
        JSONObject p = root.optJSONObject("playlist");
        if (p == null) throw new IOException("歌单不存在或无法访问");
        Playlist out = new Playlist();
        out.id = id;
        out.name = p.optString("name", "网易云歌单");
        out.declaredTotal = p.optInt("trackCount", 0);
        Map<Long, Track> byId = new LinkedHashMap<>();
        JSONArray tracks = p.optJSONArray("tracks");
        if (tracks != null) {
            for (int i = 0; i < tracks.length(); i++) {
                Track t = readTrack(tracks.optJSONObject(i));
                if (t != null) byId.put(t.id, t);
            }
        }
        ArrayList<Long> order = new ArrayList<>();
        JSONArray ids = p.optJSONArray("trackIds");
        if (ids != null) {
            for (int i = 0; i < ids.length() && order.size() < MAX_TRACKS; i++) {
                JSONObject item = ids.optJSONObject(i);
                if (item != null && item.optLong("id", 0) > 0) order.add(item.optLong("id"));
            }
        } else if (tracks != null) {
            for (int i = 0; i < tracks.length() && order.size() < MAX_TRACKS; i++) {
                JSONObject item = tracks.optJSONObject(i);
                if (item != null && item.optLong("id", 0) > 0) order.add(item.optLong("id"));
            }
        }
        if (order.isEmpty()) order.addAll(byId.keySet());
        // The detail response sometimes already contains part (or all) of the first page.
        // Publish its contiguous prefix immediately. Never let a slow gap reorder the list.
        final int total=Math.max(out.declaredTotal,order.size());
        PageWindow.Emit<List<Track>> publish=(batch,last)->{
            NetworkGate.check();
            out.tracks.addAll(batch);
            if(recent!=null)recent.add(batch);
            if(page!=null){
                List<OnlineTrack> added=new ArrayList<>(batch.size());
                for(Track t:batch)added.add(t.metadata(t.vipOnly));
                page.append(added,total,last&&!out.tracks.isEmpty());
            }
        };
        int first=0;
        if(page!=null){
            if(recent!=null)for(long key:order)if(!byId.containsKey(key)){
                Track cached=recent.get(key);
                if(cached!=null)byId.put(key,cached);
            }
            ArrayList<Track> ready=new ArrayList<>();
            while(first<order.size()&&first<64){
                Track t=byId.get(order.get(first));
                if(t==null||t.name.isEmpty())break;
                ready.add(t);first++;
            }
            if(first>0)publish.send(ready,first==order.size());
        }
        // Each worker owns its response map. DownloadService remains sequential.
        PageWindow.run(first,order.size(),120,page==null?1:3,(from,to)->{
            Map<Long,Track> fetched=new HashMap<>();
            StringBuilder list=new StringBuilder("[");
            for(int i=from;i<to;i++){
                long key=order.get(i);
                if(byId.containsKey(key))continue;
                if(list.length()>1)list.append(',');
                list.append(key);
            }
            if(list.length()>1){
                JSONObject detail=json(BASE+"/api/song/detail?ids="+URLEncoder.encode(list.append(']').toString(),"UTF-8"),cookie);
                JSONArray songs=detail.optJSONArray("songs");
                if(songs==null)throw new IOException("平台未返回这批曲目");
                for(int i=0;i<songs.length();i++){
                    Track t=readTrack(songs.optJSONObject(i));
                    if(t!=null)fetched.put(t.id,t);
                }
            }
            List<Track> batch=new ArrayList<>(to-from);
            for(int i=from;i<to;i++){
                long key=order.get(i);
                Track t=byId.get(key);
                if(t==null)t=fetched.get(key);
                if(t!=null&&!t.name.isEmpty())batch.add(t);
            }
            return batch;
        },publish);
        if (out.tracks.isEmpty()) throw new IOException("歌单里没有可读取的歌曲");
        return out;
    }

    private static Track readTrack(JSONObject o) {
        if (o == null) return null;
        long id = o.optLong("id", 0);
        if (id <= 0) return null;
        Track t = new Track();
        t.id = id;
        t.name = o.optString("name", "");
        if(o.opt("isrc") instanceof String)t.isrc=o.optString("isrc");
        if(o.opt("genre") instanceof String)t.genre=o.optString("genre");
        long published=o.optLong("publishTime",0);
        if(published>=100000000000L&&published<=System.currentTimeMillis())
            t.year=Integer.toString(java.time.Instant.ofEpochMilli(published).atZone(java.time.ZoneId.of("Asia/Shanghai")).getYear());
        JSONArray artists = o.optJSONArray("ar");
        if (artists == null) artists = o.optJSONArray("artists");
        if (artists != null) {
            StringBuilder names = new StringBuilder();
            for (int i = 0; i < artists.length(); i++) {
                JSONObject a = artists.optJSONObject(i);
                String name = a == null ? "" : a.optString("name", "");
                if (name.isEmpty()) continue;
                if (names.length() > 0) names.append(" / ");
                names.append(name);
            }
            t.artist = names.toString();
        }
        JSONObject album = o.optJSONObject("al");
        if (album == null) album = o.optJSONObject("album");
        if (album != null) {
            t.album = album.optString("name", "");
            String pic = album.optString("picUrl", "");
            if (pic.startsWith("http://")) pic = "https://" + pic.substring(7);
            t.coverUrl = pic;
        }
        t.durationMs = o.optInt("dt", o.optInt("duration", 0));
        t.vipOnly = o.optInt("fee", 0) == 1;
        return t;
    }

    static Source resolve(Track track, String cookie) throws IOException {
        return resolve(track, cookie, DownloadOptions.Quality.EXHIGH, DownloadOptions.Format.ORIGINAL);
    }

    /** 播放专用快速单档解析（避免 Handoff 分级回退时重复发 4×3 次请求导致超时误报没音源）。 */
    static Source resolveForPlayback(Track track, String cookie, DownloadOptions.Quality quality) throws IOException {
        AtomicBoolean trialSeen=new AtomicBoolean();
        String safeCookie = PlaylistLink.cookie(cookie);
        DownloadOptions.Quality q = quality == null ? DownloadOptions.Quality.EXHIGH : quality;
        String targetLevel = q.apiLevel;
        String targetEnc = q.isLosslessOrAbove() ? "flac" : "mp3";
        ArrayList<DownloadOptions.RequestSpec> specs = new ArrayList<>();
        specs.add(new DownloadOptions.RequestSpec(targetLevel, targetEnc));
        if (!"exhigh".equals(targetLevel)) specs.add(new DownloadOptions.RequestSpec("exhigh", "mp3"));
        if (!"standard".equals(targetLevel)) specs.add(new DownloadOptions.RequestSpec("standard", "mp3"));
        IOException lastErr = null;
        for (DownloadOptions.RequestSpec spec : specs) {
            try {
                Source s = fetchPlayUrl(track.id, safeCookie, spec.level, spec.encodeType, targetLevel,trialSeen);
                if (s != null) return s;
            } catch (IOException e) {
                lastErr = e;
            }
        }
        if (trialSeen.get()) throw new IOException("仅提供试听片段（需要登录或会员）");
        if (lastErr != null) throw lastErr;
        throw new IOException("没有可用的完整音源（可能无版权或已下架）");
    }

    static Source single(long id,String cookie,DownloadOptions.Quality q)throws IOException{
        AtomicBoolean trial=new AtomicBoolean();
        Source s=fetchPlayUrl(id,PlaylistLink.cookie(cookie),q.apiLevel,q.isLosslessOrAbove()?"flac":"mp3",q.apiLevel,trial);
        if(s==null)throw new IOException(trial.get()?"仅提供试听片段":"此音质暂不可用");
        return s;
    }

    private static Source fetchPlayUrl(long trackId, String cookie, String level, String encodeType, String targetLevel,AtomicBoolean trial) throws IOException {
        String ids = URLEncoder.encode("[" + trackId + "]", "UTF-8");
        JSONObject root = json(BASE + "/api/song/enhance/player/url/v1?ids=" + ids
                + "&level=" + level + "&encodeType=" + encodeType, cookie);
        JSONArray data = root.optJSONArray("data");
        if (data == null || data.length() == 0) return null;
        JSONObject item = data.optJSONObject(0);
        if (item == null) return null;
        String url = item.optString("url", "");
        if (url == null || url.isEmpty()) return null;
        if (!item.isNull("freeTrialInfo")) { trial.set(true); return null; }
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        if (!url.startsWith("https://")) return null;
        Source source = new Source();
        source.url = url;
        source.level = item.optString("level", level);
        source.type = item.optString("type", encodeType).toLowerCase(Locale.ROOT);
        source.fellBack = !source.level.equalsIgnoreCase(targetLevel);
        source.size = item.optLong("size", 0);
        source.br = item.optInt("br", 0);
        return source;
    }

    static Source resolve(Track track, String cookie,
                          DownloadOptions.Quality quality, DownloadOptions.Format format) throws IOException {
        AtomicBoolean trialSeen=new AtomicBoolean();
        String safeCookie = PlaylistLink.cookie(cookie);
        List<DownloadOptions.RequestSpec> plan = DownloadOptions.requestPlan(quality, format);
        String targetLevel = quality == null ? DownloadOptions.Quality.EXHIGH.apiLevel : quality.apiLevel;
        for (DownloadOptions.RequestSpec spec : plan) {
            Source source = fetchPlayUrl(track.id, safeCookie, spec.level, spec.encodeType, targetLevel,trialSeen);
            if (source != null) return source;
        }
        throw new IOException(trialSeen.get() ? "仅提供试听片段（需要登录或会员）" : "没有可下载的完整音源（可能已下架或无版权）");
    }

    // Playback URLs and the streaming cache are never export grants.
    static Source downloadGrant(long id,String cookie,DownloadOptions.Quality q)throws IOException{
        NetworkGate.check();
        int br=q==DownloadOptions.Quality.STANDARD?128000:q==DownloadOptions.Quality.EXHIGH?320000:
            q==DownloadOptions.Quality.LOSSLESS?999000:1999000;
        JSONObject response=json(BASE+"/api/song/enhance/download/url?id="+id+"&br="+br,PlaylistLink.cookie(cookie));
        JSONObject item=response.optJSONObject("data");
        if(response.optInt("code")!=200||item==null||item.optInt("code")!=200||item.optLong("id")!=id
            ||item.optInt("fee",-1)!=0||!item.isNull("freeTrialInfo")||item.optBoolean("trial")
            ||!item.optString("type").matches("(?i)mp3|flac|m4a|wav|ogg")||item.optLong("size")<=0)return null;
        Source src=new Source();
        src.url=item.optString("url").replaceFirst("^http://","https://");
        if(!src.url.startsWith("https://"))return null;
        src.br=item.optInt("br");src.size=item.optLong("size");src.level=item.optString("level",q.apiLevel);
        src.fellBack=!src.level.equals(q.apiLevel);return src;
    }

    static long download(String url, String cookie, File destination) throws IOException {
        return download(url, cookie, destination, null);
    }

    static long download(String url, String cookie, File destination, AtomicBoolean cancelled) throws IOException {
        return download(url,cookie,destination,cancelled,null);
    }
    interface Progress {void bytes(long total)throws IOException;}
    static long download(String url,String cookie,File destination,AtomicBoolean cancelled,Progress progress)throws IOException{
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) throw new IOException("音频地址无效");
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        HttpURLConnection connection = null;
        try {
            connection = openFollowingRedirects(url, "", 60000, "audio/*,*/*;q=0.8", cancelled);
            int code = connection.getResponseCode();
            if (code != 200) throw new IOException("音频下载失败（HTTP " + code + "）");
            long expected = connection.getContentLengthLong();
            if (expected > MAX_AUDIO) throw new IOException("音频文件过大");
            long total = 0;
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(destination)) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    if (cancelled != null && cancelled.get()) throw new IOException("任务已取消");
                    NetworkGate.check();total += n;
                    if (total > MAX_AUDIO) throw new IOException("音频文件过大");
                    out.write(buffer, 0, n);
                    if(progress!=null)progress.bytes(total);
                }
            }
            if (total == 0) throw new IOException("音频内容为空");
            if (expected > 0 && total != expected) throw new IOException("音频下载不完整");
            return total;
        } finally {
            if (connection != null) NetworkGate.release(connection);
        }
    }

    private static JSONObject json(String url, String cookie) throws IOException {
        HttpURLConnection connection = null;
        try {
            connection = openFollowingRedirects(url, cookie, 15000, "application/json, text/plain, */*", null, true);
            int code = connection.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            String body = text(in, connection.getContentEncoding(), 8 * 1024 * 1024);
            if (code != 200) throw new IOException("网易云接口返回 HTTP " + code);
            if (body.startsWith("\ufeff")) body = body.substring(1);
            JSONObject root = new JSONObject(body.trim());
            int apiCode = root.optInt("code", 0);
            if (apiCode != 0 && apiCode != 200) throw new IOException("网易云接口返回错误（" + apiCode + "）");
            return root;
        } catch (JSONException e) {
            throw new IOException("网易云接口返回内容无法解析", e);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("网络连接失败", e);
        } finally {
            if (connection != null) NetworkGate.release(connection);
        }
    }

    private static JSONObject postForm(String url, String formBody, String cookie) throws IOException {
        URL parsed = new URL(url);
        if (!"https".equalsIgnoreCase(parsed.getProtocol()) || !isNeteaseHost(parsed.getHost())) {
            throw new IOException("拒绝向非网易云域名发送写入请求");
        }
        HttpURLConnection connection = null;
        try {
            connection = open(parsed, cookie, 15000, "application/json, text/plain, */*", true);
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");
            byte[] payload = formBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream out = connection.getOutputStream()) { out.write(payload); }
            int code = connection.getResponseCode();
            InputStream in = code >= 200 && code < 300 ? connection.getInputStream() : connection.getErrorStream();
            String body = text(in, connection.getContentEncoding(), 2 * 1024 * 1024);
            if (code != 200) throw new IOException("写入接口返回 HTTP " + code);
            if (body.startsWith("\ufeff")) body = body.substring(1);
            return new JSONObject(body.trim());
        } catch (JSONException e) {
            throw new IOException("写入响应无法解析", e);
        } finally {
            if (connection != null) NetworkGate.release(connection);
        }
    }

    private static boolean isNeteaseHost(String host) {
        if (host == null) return false;
        String lower = host.toLowerCase(Locale.ROOT);
        return lower.equals("music.163.com") || lower.endsWith(".music.163.com");
    }

    /** 手动跟随重定向，确保 Cookie 永远不会随 302 泄露给非 music.163.com 域名或明文 HTTP。 */
    private static HttpURLConnection openFollowingRedirects(String startUrl, String cookie, int readTimeout,
                                                            String accept, AtomicBoolean cancelled) throws IOException {
        return openFollowingRedirects(startUrl, cookie, readTimeout, accept, cancelled, false);
    }

    private static HttpURLConnection openFollowingRedirects(String startUrl, String cookie, int readTimeout,
                                                            String accept, AtomicBoolean cancelled, boolean allowGzip) throws IOException {
        String current = startUrl;
        for (int hops = 0; hops < 6; hops++) {
            if (cancelled != null && cancelled.get()) throw new IOException("任务已取消");
            URL parsed = new URL(current);
            if (!"https".equalsIgnoreCase(parsed.getProtocol())) throw new IOException("仅允许 HTTPS 连接");
            String scopedCookie = isNeteaseHost(parsed.getHost()) ? cookie : "";
            HttpURLConnection conn = open(parsed, scopedCookie, readTimeout, accept, allowGzip);
            int code;
            try{code=conn.getResponseCode();}
            catch(IOException ex){NetworkGate.release(conn);throw ex;}
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                NetworkGate.release(conn);
                if (loc == null || loc.trim().isEmpty()) throw new IOException("重定向目标缺失");
                URL next = new URL(parsed, loc.trim());
                String nextUrl = next.toString();
                if (nextUrl.startsWith("http://")) nextUrl = "https://" + nextUrl.substring(7);
                current = nextUrl;
                continue;
            }
            return conn;
        }
        throw new IOException("重定向次数过多");
    }

    private static HttpURLConnection open(URL url, String cookie, int readTimeout, String accept, boolean allowGzip) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        NetworkGate.register(connection);
        connection.setConnectTimeout(NetworkGate.timeout(url.getPath().contains("lyric")?4000:10000));
        connection.setReadTimeout(NetworkGate.timeout(url.getPath().contains("lyric")?6000:readTimeout));
        connection.setInstanceFollowRedirects(false);
        connection.setUseCaches(false);
        connection.setRequestProperty("User-Agent", UA);
        connection.setRequestProperty("Referer", "https://music.163.com/");
        connection.setRequestProperty("Accept", accept);
        connection.setRequestProperty("Accept-Encoding", allowGzip ? "gzip" : "identity");
        if (cookie != null && !cookie.isEmpty()) connection.setRequestProperty("Cookie", cookie);
        return connection;
    }

    static String decodeTextStream(InputStream in, String encoding, int limit) throws IOException {
        if (in == null) return "";
        InputStream src = encoding != null && encoding.toLowerCase(Locale.ROOT).contains("gzip")
            ? new GZIPInputStream(in) : in;
        try (InputStream input = src; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = input.read(buffer)) > 0) {
                out.write(buffer, 0, n);
                if (out.size() > limit) throw new IOException("响应内容过大");
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String text(InputStream in, String encoding, int limit) throws IOException {
        return decodeTextStream(in, encoding, limit);
    }

    static List<RemotePlaylist> discover(String raw){
        String cookie=PlaylistLink.cookie(raw);
        List<RemotePlaylist> result=new ArrayList<>();
        try{
            JSONObject root=json(BASE+"/api/v3/discovery/recommend/songs",cookie),data=root.optJSONObject("data");
            JSONArray songs=data==null?root.optJSONArray("recommend"):data.optJSONArray("dailySongs");
            RemotePlaylist day=new RemotePlaylist(OnlineTrack.Platform.NETEASE,0,"每日推荐","网易云","",0,false);
            if(songs!=null)for(int i=0;i<songs.length();i++){
                Track t=readTrack(songs.optJSONObject(i));if(t==null)continue;
                day.tracks.add(t.metadata(t.vipOnly));
            }
            if(!day.tracks.isEmpty()){day.trackCount=day.tracks.size();day.coverUrl=day.tracks.get(0).coverUrl;result.add(day);}
        }catch(Exception ignored){}
        try{
            JSONArray rows=json(BASE+"/api/personalized/playlist?limit=6",cookie).optJSONArray("result");
            if(rows!=null)for(int i=0;i<rows.length()&&result.size()<6;i++){
                JSONObject row=rows.optJSONObject(i);if(row==null||row.optLong("id")<=0)continue;
                result.add(new RemotePlaylist(OnlineTrack.Platform.NETEASE,row.optLong("id"),row.optString("name"),"网易云",row.optString("picUrl"),row.optInt("trackCount"),false));
            }
        }catch(Exception ignored){}
        return result;
    }
}
