import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Verify the same demo's heart on a clean 412 x 892 mdpi API 28 emulator. */
class CheckFavorite {
    private static boolean liked(File file) throws Exception {
        BufferedImage image = ImageIO.read(file);
        // screencap can include black bars on both sides of the overridden display.
        double scale = image.getHeight() / 892.0;
        int x0 = (int) Math.round((image.getWidth() - 412 * scale) / 2);
        int red = 0;
        for (int y = 724; y <= 742; ++y) {
            for (int x = 273; x <= 291; ++x) {
                int pixel = image.getRGB(x0 + (int) Math.round(x * scale),
                                         (int) Math.round(y * scale));
                int r = (pixel >> 16) & 255, g = (pixel >> 8) & 255, b = pixel & 255;
                if (r > 195 && g < 100 && b < 135) ++red;
            }
        }
        System.out.println(file.getName() + " favorite pixels = " + red);
        return red >= 65;
    }

    public static void main(String[] args) throws Exception {
        if (liked(new File(args[0], "initial.png"))
                || !liked(new File(args[0], "baseline.png"))
                || !liked(new File(args[0], "prior.png"))
                || !liked(new File(args[0], "previous.png"))
                || !liked(new File(args[0], "upgraded.png"))) {
            throw new AssertionError("Expected empty and then four filled mini player hearts");
        }
        System.out.println("PASS favorite persisted across the signed upgrade");
    }
}
