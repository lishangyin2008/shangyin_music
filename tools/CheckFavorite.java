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
        if (args.length == 2) {
            boolean shortcut = "--after-0211".equals(args[1]);
            boolean seed43 = shortcut || "--seed-0210".equals(args[1]);
            boolean desktop = seed43 || "--after-0210".equals(args[1]);
            boolean seed42 = desktop || "--seed-0201".equals(args[1]);
            boolean patch = seed42 || "--after-0201".equals(args[1]);
            boolean seed41 = patch || "--seed-0200".equals(args[1]);
            boolean updated = seed41 || "--after-0200".equals(args[1]);
            boolean seed40 = updated || "--seed-0181".equals(args[1]);
            boolean system = seed40 || "--after-0181".equals(args[1]);
            boolean seed39 = system || "--seed-0180".equals(args[1]);
            boolean smart = seed39 || "--after-0180".equals(args[1]);
            boolean seed38 = smart || "--seed-0170".equals(args[1]);
            boolean latest = seed38 || "--after-0170".equals(args[1]);
            boolean seed37 = latest || "--seed-0160".equals(args[1]);
            boolean current = seed37 || "--after-0160".equals(args[1]);
            boolean seed = current || "--seed-0147".equals(args[1]);
            boolean successor = seed || "--after-0147".equals(args[1]);
            boolean after = successor || "--after-0146".equals(args[1]);
            if (!after && !"--seed-0145".equals(args[1])) throw new IllegalArgumentException("unknown stage");
            if (!liked(new File(args[0], "v0145.png"))
                    || liked(new File(args[0], "v0145Off.png"))
                    || !liked(new File(args[0], "v0145Restart.png"))) {
                throw new AssertionError("0.14.5 favorite was not toggled and restored after restart");
            }
            if (after && (!liked(new File(args[0], "v0146.png"))
                    || !liked(new File(args[0], "v0146Restart.png")))) {
                throw new AssertionError("favorite lost in candidate or after its restart");
            }
            if (successor && (!liked(new File(args[0], "v0147.png"))
                    || !liked(new File(args[0], "v0147Restart.png")))) {
                throw new AssertionError("favorite lost after 0.14.7 upgrade or restart");
            }
            if (seed && (liked(new File(args[0], "v0147Off.png"))
                    || !liked(new File(args[0], "v0147Seed.png")))) {
                throw new AssertionError("0.14.7 favorite write failed");
            }
            if (current && (!liked(new File(args[0], "v0160.png"))
                    || !liked(new File(args[0], "v0160Restart.png")))) {
                throw new AssertionError("favorite lost after 0.16.0 upgrade or restart");
            }
            if (seed37 && (liked(new File(args[0], "v0160Off.png"))
                    || !liked(new File(args[0], "v0160Seed.png")))) {
                throw new AssertionError("0.16.0 favorite write failed");
            }
            if (latest && (!liked(new File(args[0], "v0170.png"))
                    || !liked(new File(args[0], "v0170Restart.png")))) {
                throw new AssertionError("favorite lost after 0.17.0 upgrade or restart");
            }
            if (seed38 && (liked(new File(args[0], "v0170Off.png"))
                    || !liked(new File(args[0], "v0170Seed.png")))) {
                throw new AssertionError("0.17.0 favorite write failed");
            }
            if (smart && (!liked(new File(args[0], "v0180.png"))
                    || !liked(new File(args[0], "v0180Restart.png")))) {
                throw new AssertionError("favorite lost after 0.18.0 upgrade or restart");
            }
            if (seed39 && (liked(new File(args[0], "v0180Off.png"))
                    || !liked(new File(args[0], "v0180Seed.png")))) {
                throw new AssertionError("0.18.0 favorite write failed");
            }
            if (system && (!liked(new File(args[0], "v0181.png"))
                    || !liked(new File(args[0], "v0181Restart.png")))) {
                throw new AssertionError("favorite lost after 0.18.1 upgrade or restart");
            }
            if (seed40 && (liked(new File(args[0], "v0181Off.png"))
                    || !liked(new File(args[0], "v0181Seed.png")))) {
                throw new AssertionError("0.18.1 favorite write failed");
            }
            if (updated && (!liked(new File(args[0], "v0200.png"))
                    || !liked(new File(args[0], "v0200Restart.png")))) {
                throw new AssertionError("favorite lost after 0.20.0 upgrade or restart");
            }
            if (seed41 && (liked(new File(args[0], "v0200Off.png"))
                    || !liked(new File(args[0], "v0200Seed.png")))) {
                throw new AssertionError("0.20.0 favorite write failed");
            }
            if (patch && (!liked(new File(args[0], "v0201.png"))
                    || !liked(new File(args[0], "v0201Restart.png")))) {
                throw new AssertionError("favorite lost after 0.20.1 upgrade or restart");
            }
            if (seed42 && (liked(new File(args[0], "v0201Off.png")) || !liked(new File(args[0], "v0201Seed.png"))))
                throw new AssertionError("0.20.1 favorite write failed");
            if (desktop && (!liked(new File(args[0], "v0210.png")) || !liked(new File(args[0], "v0210Restart.png"))))
                throw new AssertionError("favorite lost after 0.21.0 upgrade or restart");
            if(seed43 && (liked(new File(args[0],"v0210Off.png")) || !liked(new File(args[0],"v0210Seed.png"))))throw new AssertionError("0.21.0 seed");
            if(shortcut && (!liked(new File(args[0],"v0211.png")) || !liked(new File(args[0],"v0211Restart.png"))))throw new AssertionError("0.21.1 restart");
            System.out.println(after ? "PASS candidate favorite retained across restart"
                : "PASS 0.14.5 fixture written and verified after restart");
            return;
        }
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
