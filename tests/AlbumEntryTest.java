package studio.flow;

import java.awt.image.BufferedImage;

/** Same logical viewport and system bars as smoke-api28. Final playback is checked by MediaSession. */
public final class AlbumEntryTest {
    private static void frame(Studio u) {
        BufferedImage image = new BufferedImage(412, 892, BufferedImage.TYPE_INT_RGB);
        Preview brush = new Preview(image.createGraphics());
        try { u.draw(brush, 412, 892, 24, 48); }
        finally { brush.g.dispose(); }
    }

    private static void hit(Studio u, int x, int y, String expected) {
        String actual = u.at(x,y);
        if (!expected.equals(actual)) {
            for (Studio.Hit h : u.hits) if (expected.equals(h.key))
                System.err.println(expected + " center " + (h.x+h.w/2) + " " + (h.y+h.h/2));
            throw new AssertionError(expected + " instead got " + actual);
        }
    }

    public static void main(String[] args) {
        Preview.covers = new BufferedImage(256,256,BufferedImage.TYPE_INT_RGB);
        Studio u = new Studio(new Library());
        u.player = u.playing = u.sound.reduceMotion = true;
        u.sheet = "quality";
        frame(u);
        System.out.println("API28 legacy menu coordinate selects " + u.at(202,737));
        hit(u,202,801,"saveAlbum");
        u.albums.add(CollectionView.key(u.lib.now()));
        u.sleeves.add(0);
        u.sheet = "records";
        frame(u);
        hit(u,194,270,"sleeve:0");
        u.collection.openSleeve(u,0);
        frame(u);
        hit(u,122,647,"albumSong:1");
        System.out.println("PASS API28 menu, record sleeve and second song bounds");
    }
}
