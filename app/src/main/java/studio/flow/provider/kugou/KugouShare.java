package studio.flow.provider.kugou;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

/**
 * Reads metadata that a user deliberately shared from Kugou Music.
 *
 * This is NOT account authorization. It only GETs an official public playlist page,
 * sends no cookies or authorization headers, and never resolves audio/playback URLs.
 * The legacy desktop page publishes its rows in {@code var data=[...]}. Some mobile
 * share links contain the numeric specialid needed to request that same public page.
 */
public final class KugouShare {
    /** Metadata-only origin marker. Kept far above the existing platform source bits. */
    public static final int ORIGIN = 1 << 20;
    public static final int MAX_TRACKS = 2000;
    private static final int MAX_HTML_BYTES = 8 * 1024 * 1024;
    private static final int MAX_REDIRECTS = 5;
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 15000;
    private static final String USER_AGENT =
            "ShangyinMusic-Experimental/0.20.1-deepseek (Android; Kugou public playlist metadata)";

    private static final Pattern URL = Pattern.compile("https?://[^\\s<>\"']+",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern SPECIAL_ID = Pattern.compile("specialid\\s*:\\s*(\\d{1,12})");
    private static final Pattern HTML_TITLE = Pattern.compile(
            "<title[^>]*>([^<]+)</title>", Pattern.CASE_INSENSITIVE);

    private KugouShare() {}

    public static final class Track {
        public final String title;
        public final String artist;
        public final String album;
        public final int durationMs;
        public final String coverUrl;
        public final String hash;

        Track(String title, String artist, String album, int durationMs,
              String coverUrl, String hash) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.durationMs = durationMs;
            this.coverUrl = coverUrl;
            this.hash = hash;
        }
    }

    public static final class SharedPlaylist {
        public final String title;
        public final String owner;
        public final String coverUrl;
        public final String sourceUrl;
        public final List<Track> tracks;

        SharedPlaylist(String title, String owner, String coverUrl, String sourceUrl,
                       List<Track> tracks) {
            this.title = title;
            this.owner = owner;
            this.coverUrl = coverUrl;
            this.sourceUrl = sourceUrl;
            this.tracks = tracks;
        }
    }

    /**
     * Returns the first official Kugou link in shared text, normalized to HTTPS.
     * Non-Kugou links, links with embedded credentials and other schemes are ignored.
     */
    public static String extractUrl(String sharedText) {
        if (sharedText == null) return "";
        Matcher matcher = URL.matcher(sharedText);
        while (matcher.find()) {
            String candidate = trimTrailingPunctuation(matcher.group());
            String normalized = normalizeOfficialUrl(candidate);
            if (!normalized.isEmpty()) return normalized;
        }
        return "";
    }

    private static String trimTrailingPunctuation(String raw) {
        int end = raw.length();
        while (end > 0) {
            char c = raw.charAt(end - 1);
            if (c == '.' || c == ',' || c == ';' || c == ':' || c == '!' || c == '?'
                    || c == ')' || c == ']' || c == '}' || c == '"' || c == '\''
                    || c == '。' || c == '，' || c == '；' || c == '！' || c == '？'
                    || c == '）' || c == '】' || c == '》' || c == '」' || c == '』') {
                end--;
            } else {
                break;
            }
        }
        return raw.substring(0, end);
    }

    private static boolean officialHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.ROOT);
        return h.equals("kugou.com") || h.endsWith(".kugou.com");
    }

    private static String normalizeOfficialUrl(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        try {
            URI uri = new URI(raw.trim());
            String scheme = uri.getScheme();
            if (scheme == null) return "";
            scheme = scheme.toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) return "";
            if (uri.getRawUserInfo() != null) return "";
            String host = uri.getHost();
            if (!officialHost(host)) return "";
            int port = uri.getPort();
            if (port != -1 && port != 80 && port != 443) return "";
            // Never preserve a fragment: it is never sent to the server and may hold
            // tracking data unrelated to the public playlist.
            String upgraded = raw.trim();
            int fragment = upgraded.indexOf('#');
            if (fragment >= 0) upgraded = upgraded.substring(0, fragment);
            if (upgraded.regionMatches(true, 0, "http://", 0, 7)) {
                upgraded = "https://" + upgraded.substring(7);
            }
            return new URI(upgraded).toASCIIString();
        } catch (URISyntaxException | IllegalArgumentException e) {
            return "";
        }
    }

    /** Resolves shared text, follows only official HTTPS redirects and parses the public rows. */
    public static SharedPlaylist fetch(String sharedText) throws IOException {
        String url = extractUrl(sharedText);
        if (url.isEmpty()) {
            throw new IOException("分享内容中没有可识别的酷狗官方歌单链接");
        }
        return fetchNormalized(url, 0);
    }

    private static SharedPlaylist fetchNormalized(String normalizedUrl, int pageDepth)
            throws IOException {
        if (pageDepth > 2) throw new IOException("官方分享页跳转次数过多");
        String url = normalizedUrl;
        for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
            HttpURLConnection connection = null;
            try {
                URL target = new URL(url);
                if (!"https".equalsIgnoreCase(target.getProtocol())
                        || !officialHost(target.getHost())) {
                    throw new IOException("只支持酷狗官方 HTTPS 分享链接");
                }
                connection = (HttpURLConnection) target.openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
                connection.setReadTimeout(READ_TIMEOUT_MS);
                connection.setRequestMethod("GET");
                connection.setRequestProperty("User-Agent", USER_AGENT);
                connection.setRequestProperty("Accept", "text/html,application/xhtml+xml");
                connection.setRequestProperty("Accept-Encoding", "identity");
                int status = connection.getResponseCode();
                if (status >= 300 && status <= 399) {
                    String location = connection.getHeaderField("Location");
                    if (location == null || location.trim().isEmpty()) {
                        throw new IOException("官方分享页重定向缺少目标");
                    }
                    String next = normalizeOfficialUrl(new URL(target, location).toString());
                    if (next.isEmpty()) {
                        throw new IOException("官方分享页跳转到了不受支持的地址");
                    }
                    url = next;
                    continue;
                }
                if (status != 200) {
                    throw new IOException("官方公开歌单页返回 HTTP " + status);
                }
                String html = readBody(connection);
                if (!html.contains("var data") ) {
                    Matcher specialId = SPECIAL_ID.matcher(html);
                    if (specialId.find()) {
                        // A mobile share page exposes only a preview. The same public
                        // playlist has a desktop page keyed by this numeric specialid.
                        return fetchNormalized("https://www.kugou.com/yy/special/single/"
                                + specialId.group(1) + ".html", pageDepth + 1);
                    }
                }
                return parsePage(html, url);
            } finally {
                if (connection != null) connection.disconnect();
            }
        }
        throw new IOException("官方分享页重定向次数过多");
    }

    private static String readBody(HttpURLConnection connection) throws IOException {
        String encoding = connection.getContentEncoding();
        InputStream input = connection.getInputStream();
        if (encoding != null && encoding.toLowerCase(Locale.ROOT).contains("gzip")) {
            input = new GZIPInputStream(input);
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int total = 0;
            while (true) {
                int read = input.read(buffer);
                if (read < 0) break;
                total += read;
                if (total > MAX_HTML_BYTES) {
                    throw new IOException("官方分享页过大，无法在本机解析");
                }
                out.write(buffer, 0, read);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            input.close();
        }
    }

    /** Parses a fetched official HTML page. Public only so the parser can be tested offline. */
    public static SharedPlaylist parsePage(String html, String sourceUrl) throws IOException {
        if (html == null || !html.contains("var data")) {
            throw new IOException("该分享页没有公开的歌曲清单，无法导入元数据");
        }
        String dataText = jsonAssignment(html, "var data", '[');
        if (dataText == null) {
            throw new IOException("官方分享页的歌曲清单格式已变化");
        }
        List<Object> rows = KugouJson.asArray(KugouJson.parse(dataText));
        if (rows.isEmpty()) throw new IOException("这个分享歌单没有公开歌曲");
        if (rows.size() > MAX_TRACKS) throw new IOException("分享歌单超过 " + MAX_TRACKS + " 首，暂不导入");

        Map<String, Object> info = new LinkedHashMap<>();
        String infoText = jsonAssignment(html, "var specialInfo", '{');
        if (infoText != null) {
            try {
                info = KugouJson.asObject(KugouJson.parse(infoText));
            } catch (IOException ignored) {
                // The playlist rows are sufficient; metadata text falls back to <title>.
            }
        }

        LinkedHashMap<String, Track> unique = new LinkedHashMap<>();
        for (Object row : rows) {
            Map<String, Object> song = KugouJson.asObject(row);
            String title = clean(KugouJson.str(song, "songname"));
            if (title.isEmpty()) continue;
            String artist = clean(KugouJson.str(song, "singername"));
            String album = clean(KugouJson.str(song, "album_name"));
            long duration = KugouJson.longVal(song, "timelength", 0L);
            int durationMs = (int) Math.max(0L, Math.min(Integer.MAX_VALUE, duration));
            String hash = clean(KugouJson.idStr(song, "hash"));
            String cover = coverUrl(KugouJson.asObject(song.get("trans_param")));
            Track track = new Track(title, artist, album, durationMs, cover, hash);
            String key = hash.isEmpty()
                    ? title + "\n" + artist + "\n" + album + "\n" + durationMs
                    : hash;
            if (!unique.containsKey(key)) unique.put(key, track);
        }
        if (unique.isEmpty()) throw new IOException("官方分享页中没有包含歌名的曲目");

        String title = clean(KugouJson.str(info, "name"));
        if (title.isEmpty()) title = titleFromHtml(html);
        if (title.isEmpty()) title = "酷狗分享歌单";
        String owner = clean(KugouJson.str(info, "nickname"));
        String cover = httpsCover(KugouJson.str(info, "image"));
        String source = normalizeOfficialUrl(sourceUrl);
        if (source.isEmpty()) source = "https://www.kugou.com/";
        return new SharedPlaylist(title, owner, cover, source,
                new ArrayList<>(unique.values()));
    }

    private static String titleFromHtml(String html) {
        Matcher matcher = HTML_TITLE.matcher(html);
        if (!matcher.find()) return "";
        String title = matcher.group(1).replace("&amp;", "&").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&quot;", "\"");
        int cut = title.indexOf("_精选集_");
        if (cut < 0) cut = title.indexOf(" - 酷狗音乐");
        if (cut > 0) title = title.substring(0, cut);
        return clean(title);
    }

    private static String coverUrl(Map<String, Object> trans) {
        return httpsCover(KugouJson.str(trans, "union_cover"));
    }

    private static String httpsCover(String raw) {
        String value = raw == null ? "" : raw.trim();
        if (value.startsWith("http://")) value = "https://" + value.substring(7);
        if (!value.startsWith("https://")) return "";
        return value.replace("{size}", "400");
    }

    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('\0', ' ').replaceAll("\\s+", " ").trim();
    }

    /**
     * Finds {@code key = <open>...<close>} and returns the JSON value without executing JS.
     * Brackets inside JSON strings and escaped quotes are ignored.
     */
    private static String jsonAssignment(String source, String key, char open) {
        int from = 0;
        while (true) {
            int at = source.indexOf(key, from);
            if (at < 0) return null;
            int i = at + key.length();
            while (i < source.length() && Character.isWhitespace(source.charAt(i))) i++;
            if (i >= source.length() || source.charAt(i) != '=') {
                from = at + key.length();
                continue;
            }
            i++;
            while (i < source.length() && Character.isWhitespace(source.charAt(i))) i++;
            if (i >= source.length() || source.charAt(i) != open) {
                from = at + key.length();
                continue;
            }
            int start = i;
            int depth = 0;
            boolean quoted = false;
            boolean escaped = false;
            for (; i < source.length(); i++) {
                char c = source.charAt(i);
                if (quoted) {
                    if (escaped) escaped = false;
                    else if (c == '\\') escaped = true;
                    else if (c == '"') quoted = false;
                } else if (c == '"') {
                    quoted = true;
                } else if (c == '[' || c == '{') {
                    depth++;
                } else if (c == ']' || c == '}') {
                    depth--;
                    if (depth == 0) return source.substring(start, i + 1);
                }
            }
            return null;
        }
    }
}
