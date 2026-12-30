package studio.flow;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** Compare the pre-extraction Studio sheets with stable local and remote fixtures. */
public final class PlaylistSheetTest {
    private static final CRC32 geometry = new CRC32(), pixels = new CRC32();

    private static void frame(Studio ui, int width, int height, String... keys) {
        BufferedImage image = Preview.screen(ui, width, height, 1);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) {
            int rgb = image.getRGB(x, y);
            pixels.update(rgb >> 16);
            pixels.update(rgb >> 8);
            pixels.update(rgb);
        }
        for (Studio.Hit hit : ui.hits) {
            String line = hit.key + "|" + hit.label + "|" + hit.x + "|" + hit.y + "|" + hit.w + "|" + hit.h + "\n";
            geometry.update(line.getBytes(StandardCharsets.UTF_8));
        }
        for (String key : keys) {
            boolean reachable = false;
            for (Studio.Hit hit : ui.hits) {
                if (key.equals(hit.key) && key.equals(ui.at(hit.x + hit.w/2, hit.y + hit.h/2))) reachable = true;
            }
            if (!reachable) throw new AssertionError(ui.sheet + " missing " + key + " at " + width);
        }
    }

    private static void exercise(int w, int h) {
        Library lib = new Library();
        Studio ui = new Studio(lib);
        for (int i = 0; i < 151; i++) lib.playlists.add(new Library.Playlist("p"+i, "合成"+i, 1));
        Library.Playlist first = lib.playlists.get(0);
        ui.activePlaylistId = first.id;
        ui.sheet = "playlistView";
        frame(ui, w, h, "dismiss", "playPlaylist", "renamePlaylist", "syncLocal", "deletePlaylist");
        for (int i = 0; i < 80; i++) first.songIds.add(i % 4);
        frame(ui, w, h, "plRow:0");
        ui.sheetScroll = ui.sheetMax;
        frame(ui, w, h, "plRow:3");
        ui.sheetScroll = 0;
        ui.pendingPickSongIdx = 2;
        ui.sheet = "pickPlaylist";
        frame(ui, w, h, "newPlaylist", "pickPl:p0");
        ui.sheetScroll = ui.sheetMax;
        frame(ui, w, h, "pickPl:p150");

        ui.sheetScroll = 0;
        ui.sheet = "extPlaylist";
        RemotePlaylist list = new RemotePlaylist(OnlineTrack.Platform.NETEASE, 17, "合成", "", "", 151, true);
        ui.activeExtPlaylist = list;
        ui.extTracksLoading = true;
        frame(ui, w, h, "bookmark", "refreshTracks", "extDownload", "selectMode");
        ui.extTracksLoading = false;
        ui.extRetry = true;
        for (int i = 0; i < 151; i++) {
            list.tracks.add(OnlineTrack.netease(1+i, "合成"+i, "测试", "", 3000, "", false));
        }
        frame(ui, w, h, "retryTracks", "extTrack:0", "extPlayAll");
        ui.extRetry = false;
        ui.sheetScroll = ui.sheetMax;
        frame(ui, w, h, "extTrack:150");
        ui.fusion.selecting = true;
        frame(ui, w, h, "selectTrack:150", "pickLoaded", "reviewMix");
        ui.fusion.selecting = false;
        list.id = 0;
        frame(ui, w, h, "saveRemote");
        if (lib.playlists.size() != 151 || first.songIds.size() != 80 || list.tracks.size() != 151
                || lib.current != 0 || ui.playing) throw new AssertionError("drawing mutated content");
    }

    public static void main(String[] args) {
        Preview.covers = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
        exercise(350, 650);
        exercise(412, 892);
        if (geometry.getValue() != 0x7a2086efL) throw new AssertionError("playlist targets changed");
        System.out.printf("PASS playlist sheets 20 frames, bounds=%08x pixels=%08x%n",
            geometry.getValue(), pixels.getValue());
    }
}
