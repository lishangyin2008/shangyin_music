package studio.flow;

import java.util.Arrays;
import studio.flow.PerceptualPalette.Swatch;
import studio.flow.probe.CoverFixtures;

final class CoverLightTest {
    static Swatch sample(int id) {
        int[] image = CoverFixtures.image(id);
        int n = PerceptualPalette.GRID;
        int[] grid = new int[n*n];
        for (int y=0; y<n; y++) for (int x=0; x<n; x++)
            grid[y*n+x] = image[(2*y+1)*400/(2*n)*400+(2*x+1)*400/(2*n)];
        return PerceptualPalette.fromPixels(grid);
    }
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static double contrast(int light, int dark) {
        return (PerceptualPalette.luminance(light)+.05)/(PerceptualPalette.luminance(dark)+.05);
    }
    private static void bounds() {
        int[] gray = new int[81];
        Arrays.fill(gray,0xffeeeeee);
        gray[0]=0xffff0000;
        check(PerceptualPalette.fromPixels(gray)==PerceptualPalette.NEUTRAL,"isolated logo");
        check(PerceptualPalette.fromPixels(new int[]{0x00ff0055,0xffffffff,0xff000000})==
              PerceptualPalette.NEUTRAL,"transparent or extreme");
        for(int hue=0;hue<360;hue++) {
            Swatch s=PerceptualPalette.fromPixels(new int[]{PerceptualPalette.hslToRgb(hue,.94f,.5f)});
            check(PerceptualPalette.luminance(s.ambient)<=.044,"ambient bound");
            check(PerceptualPalette.luminance(s.glow)<=.115,"glow bound");
            check(contrast(s.accent,s.ambient)>4.5,"cover accent");
            check(contrast(Theme.TEXT_PRIMARY,s.glow)>4.5,"title over glow");
            check(contrast(Theme.TEXT_SECONDARY,s.ambient)>4.5,"secondary text on sky");
            check(contrast(Theme.PLAYER_IDLE,s.glow)>3,"silver controls");
        }
    }

    public static void main(String[] args) {
        bounds();
        Swatch[] colors={sample(0),sample(1),sample(2),sample(3)};
        float hue=PerceptualPalette.rgbToHsl(colors[0].glow)[0];
        check(hue>165 && hue<225,"sea, not small sun");
        check(colors[3].accent==Theme.SILVER,"monochrome");
        for(int hz:new int[]{60,90,120}) {
            Studio u=new Studio(new Library());
            CoverLight c=u.light;
            c.source=s->colors[s.art];
            u.deckPos=0; c.prepare(u);
            check(c.sky==colors[0].ambient,"home");
            u.deckPos=.5f; c.prepare(u);
            check(c.accent==Spring.lerpColor(colors[0].accent,colors[1].accent,.5f),"deck accent midpoint");
            u.deckPos=1;u.playerOpen=1;c.prepare(u);
            check(c.sky==colors[0].ambient,"player keeps its song");
            u.lib.current=2;c.prepare(u);
            check(c.moving() && c.sky==colors[0].ambient,"no first-frame pop");
            for(int i=0;i<hz/10;i++){c.step(1f/hz,u);c.prepare(u);}
            int sky=c.sky,glow=c.glow,accent=c.accent;
            u.lib.current=1;c.prepare(u);
            check(sky==c.sky && glow==c.glow && accent==c.accent,"continuous interruption");
            for(int i=0;i<hz;i++){c.step(1f/hz,u);c.prepare(u);}
            check(!c.moving()&&c.sky==colors[1].ambient,"settles");
            u.sound.reduceMotion=true;u.lib.current=3;c.prepare(u);
            check(!c.moving() && c.accent==Theme.SILVER,"reduced motion");
            u.playerOpen=0;u.w=900;u.h=400;c.prepare(u);
            check(c.sky==colors[3].ambient,"landscape keeps track palette");
            u.accentMode=Theme.ACCENT_CORAL;
            check(u.accent()==Theme.CORAL,"explicit override");
            u.lib.now().art=-1;c.source=s->null;c.prepare(u);
            check(c.sky==PerceptualPalette.NEUTRAL.ambient,"missing artwork");
        }
        System.out.println("PASS 360 hues, four covers, interruptions at 60/90/120 Hz, reduced motion, landscape");
    }
}
