package studio.flow;

import java.util.List;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.kugou.KugouShare;

/** Offline contract tests, plus an opt-in live smoke against a real official public playlist. */
public final class KugouShareTest {
    private static void eq(Object expected, Object actual, String message) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(message + ": expected=" + expected + " actual=" + actual);
        }
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static String fixture() {
        return "<html><head><title>合成测试歌单_精选集_乐库频道</title></head><body>"
                + "<script>var specialInfo = {\"name\":\"合成测试歌单\",\"nickname\":\"分享者\","
                + "\"image\":\"http://imge.kugou.com/soft/collection/150/test.jpg\"};</script>"
                + "<script>var data=["
                + "{\"songname\":\"第一首 &amp; 原样\",\"singername\":\"歌手甲\",\"album_name\":\"专辑一\","
                + "\"timelength\":201250,\"hash\":\"ABCDEF0123456789ABCDEF0123456789\","
                + "\"trans_param\":{\"union_cover\":\"http://imge.kugou.com/stdmusic/{size}/a.jpg\"}},"
                + "{\"songname\":\"第二首\",\"singername\":\"歌手乙\",\"album_name\":\"专辑二\","
                + "\"timelength\":180000,\"hash\":\"11111111111111111111111111111111\","
                + "\"trans_param\":{\"union_cover\":\"https://imge.kugou.com/stdmusic/240/b.jpg\"}},"
                + "{\"songname\":\"重复\",\"singername\":\"歌手乙\",\"album_name\":\"专辑二\","
                + "\"timelength\":180000,\"hash\":\"11111111111111111111111111111111\"},"
                + "{\"songname\":\"\",\"singername\":\"无标题应跳过\",\"hash\":\"2222\"}"
                + "];</script></body></html>";
    }

    private static void urls() {
        String shared = "我在酷狗分享了歌单，快来听！https://m.kugou.com/plist/list/cfu1a2/#frag。";
        eq("https://m.kugou.com/plist/list/cfu1a2/", KugouShare.extractUrl(shared),
                "strip fragment and Chinese punctuation");
        eq("https://www.kugou.com/yy/special/single/1.html",
                KugouShare.extractUrl("x http://www.kugou.com/yy/special/single/1.html"),
                "upgrade official http link");
        eq("", KugouShare.extractUrl("https://evil-kugou.com/playlist/1"), "reject suffix trap");
        eq("", KugouShare.extractUrl("https://kugou.com.evil.test/playlist/1"), "reject prefix trap");
        eq("", KugouShare.extractUrl("https://www.kugou.com@evil.test/playlist/1"), "reject userinfo");
        eq("", KugouShare.extractUrl("file:///sdcard/playlist.html"), "reject file scheme");
        eq("", KugouShare.extractUrl("没有链接"), "no link");
    }

    private static void parser() throws Exception {
        KugouShare.SharedPlaylist playlist = KugouShare.parsePage(fixture(),
                "http://www.kugou.com/yy/special/single/1.html?from=share");
        eq("合成测试歌单", playlist.title, "playlist title");
        eq("分享者", playlist.owner, "owner");
        eq("https://imge.kugou.com/soft/collection/150/test.jpg", playlist.coverUrl, "cover https");
        eq("https://www.kugou.com/yy/special/single/1.html?from=share",
                playlist.sourceUrl, "source normalized");
        eq(2, playlist.tracks.size(), "skip empty title and dedupe hash");
        KugouShare.Track first = playlist.tracks.get(0);
        eq("第一首 &amp; 原样", first.title, "literal entities are not decoded twice");
        eq("歌手甲", first.artist, "artist");
        eq("专辑一", first.album, "album");
        eq(201250, first.durationMs, "duration");
        eq("https://imge.kugou.com/stdmusic/400/a.jpg", first.coverUrl, "cover size and https");
        eq("ABCDEF0123456789ABCDEF0123456789", first.hash, "hash retained");
        eq("第二首", playlist.tracks.get(1).title, "order retained");

        try {
            KugouShare.parsePage("<html>private page looks like an error</html>",
                    "https://www.kugou.com/");
            throw new AssertionError("page without public rows must fail");
        } catch (java.io.IOException expected) {
            check(expected.getMessage().contains("没有公开"), "clear no-metadata message");
        }
    }

    private static void metadataOnlyLibrary() throws Exception {
        KugouShare.SharedPlaylist source = KugouShare.parsePage(fixture(),
                "https://www.kugou.com/yy/special/single/1.html");
        Library lib = new Library();
        int before = lib.songs.size();
        Library.Playlist playlist = lib.createPlaylist("酷狗分享 · 合成测试歌单");
        int added = 0;
        for (KugouShare.Track item : source.tracks) {
            OnlineTrack track = new OnlineTrack();
            track.origins = KugouShare.ORIGIN;
            track.title = item.title;
            track.artist = item.artist;
            track.album = item.album;
            track.durationMs = item.durationMs;
            track.coverUrl = item.coverUrl;
            int index = lib.addOnline(track);
            check(index >= 0 && index < lib.songs.size(), "library accepted row");
            if (!playlist.songIds.contains(index)) {
                playlist.songIds.add(index);
                added++;
            }
        }
        eq(2, added, "all unique rows imported");
        eq(before + 2, lib.songs.size(), "metadata rows appended");
        eq(2, playlist.songIds.size(), "playlist references imported rows");
        for (int index : playlist.songIds) {
            Library.Song song = lib.songs.get(index);
            check(!song.playable(), "metadata-only import must not become playable");
            check(song.hasOnline() == false, "import must not invent provider IDs");
            check(song.sources().contains("酷狗分享（仅元数据）"), "origin label distinguishes metadata");
        }
    }

    private static void live(String url) throws Exception {
        KugouShare.SharedPlaylist playlist = KugouShare.fetch(url);
        check(!playlist.title.isEmpty(), "live title");
        check(!playlist.tracks.isEmpty(), "live rows");
        check(playlist.tracks.size() <= KugouShare.MAX_TRACKS, "live row cap");
        KugouShare.Track first = playlist.tracks.get(0);
        System.out.println("LIVE official-public-share title=" + playlist.title
                + " owner=" + playlist.owner
                + " tracks=" + playlist.tracks.size()
                + " first=" + first.title + " / " + first.artist
                + " durationMs=" + first.durationMs
                + " source=" + playlist.sourceUrl);
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 2 && "--live".equals(args[0])) {
            live(args[1]);
            System.out.println("PASS KugouShareTest live public metadata");
            return;
        }
        if (args.length != 0) throw new IllegalArgumentException("usage: KugouShareTest [--live URL]");
        urls();
        parser();
        metadataOnlyLibrary();
        System.out.println("PASS KugouShareTest 3 suites: URL safety, public page parser, metadata-only library");
    }
}
