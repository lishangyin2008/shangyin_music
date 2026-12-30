package studio.flow;

import java.awt.image.BufferedImage;

public final class NowPlayingTest {
    public static void main(String[] args) {
        Preview.covers = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
        for (int accent = 0; accent < 3; accent++) {
            for (int width : new int[]{360, 850}) {
                Studio u = new Studio(new Library());
                u.player = true;
                u.position = 21000;
                u.length = 42000;
                u.accentMode = accent;
                u.sound.reduceMotion = accent == 2;
                u.lib.mode = accent;
                BufferedImage image = Preview.screen(u, width, width == 360 ? 800 : 395, 1);
                int c = image.getRGB(Math.round(u.seekStart + (u.seekEnd-u.seekStart)*.25f), Math.round(u.seekY));
                if (c != 0xfff2f2f2) throw new AssertionError("progress " + width + " " + Integer.toHexString(c));
                Studio.Hit mode = u.hits.stream().filter(hit -> "mode".equals(hit.key)).findFirst().get();
                if (mode.w < 48 || mode.h < 48 || !"mode".equals(u.at(mode.x+mode.w/2, mode.y+mode.h/2)))
                    throw new AssertionError("mode hit");
                u.sheet = u.renderSheet = "quality";
                u.sheetOpen = 1;
                int height = width == 360 ? 800 : 395;
                Preview.screen(u, width, height, 1);
                u.sheetScroll = Math.min(u.sheetMax, 120);
                Preview.screen(u, width, height, 1);
                Studio.Hit together = u.hits.stream().filter(hit -> "together".equals(hit.key)).findFirst().get();
                assert together.h >= 48 && "开启一起听".equals(together.label);
                assert "together".equals(u.at(together.x+together.w/2,together.y+together.h/2));
                u.sheetScroll = u.sheetMax;
                Preview.screen(u, width, height, 1);
                Studio.Hit last = u.hits.stream().filter(hit -> "playOptions".equals(hit.key)).findFirst().get();
                assert last.h >= 48 && "playOptions".equals(u.at(last.x+last.w/2,last.y+last.h/2));
            }
        }
        if ((Theme.SEEK_PREVIEW>>>24) >= 255 || Theme.PLAYER_SELECTED != 0xffffffff ||
                Theme.PLAYER_IDLE == Theme.PLAYER_SELECTED) throw new AssertionError("palette");
        System.out.println("PASS silver controls on both orientations across three accents");
    }
}
