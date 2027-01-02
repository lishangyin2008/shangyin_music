package studio.flow;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashSet;
import javax.imageio.ImageIO;

/**
 * SoundPanel 控制台布局、旁路状态、EQ/滑块交互边界、窄屏滚动末行可达性与减少动态效果测试。
 * 独立执行：java -ea -Djava.awt.headless=true -cp out/check studio.flow.SoundPanelTest
 * 导出对比图：java -ea -Djava.awt.headless=true -cp out/check studio.flow.SoundPanelTest --render docs/ui/gemini-0200
 */
public final class SoundPanelTest {
    private static void ensureCovers() {
        if (Preview.covers != null) return;
        File f = new File("app/src/main/assets/covers.png");
        if (f.exists()) {
            try { Preview.covers = ImageIO.read(f); } catch (Exception ignored) {}
        }
        if (Preview.covers == null) {
            Preview.covers = new BufferedImage(64, 64, BufferedImage.TYPE_INT_RGB);
        }
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static void renderBoard(File outDir) throws Exception {
        outDir.mkdirs();
        int w = 412, h = 892, sc = 2, pad = 16;
        BufferedImage board = new BufferedImage(3 * w * sc + 4 * pad, h * sc + 2 * pad, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = board.createGraphics();
        g.setColor(new java.awt.Color(0x05070b));
        g.fillRect(0, 0, board.getWidth(), board.getHeight());
        for (int i = 0; i < 3; i++) {
            BufferedImage tile = new BufferedImage(w * sc, h * sc, BufferedImage.TYPE_INT_RGB);
            Graphics2D tg = tile.createGraphics();
            tg.scale(sc, sc);
            Preview b = new Preview(tg);
            Studio u = new Studio(new Library());
            u.player = true;
            u.sheet = "sound";
            u.renderSheet = "sound";
            u.sheetOpen = 1f;
            u.output = i == 1 ? "USB DAC · 示例设备" : "机身扬声器";
            u.effects = i == 1 ? "AutoEq 演示曲线" : "均衡器已启用";
            if (i == 0) {
                u.sound.choose(1);
                u.sound.peakDb = 3;
                u.sound.crossfeed = 35;
                u.sound.crossfade = 4;
            } else if (i == 1) {
                u.sound.choose(2);
                u.sound.bypass = true;
                u.sound.reduceMotion = true;
                u.pressedKey = "audioBypass";
            } else {
                u.sound.choose(3);
                u.sound.balance = -28;
                u.sound.crossfeed = 60;
                u.sound.crossfade = 6;
                u.draw(b, w, h, 26, 14);
                u.sheetScroll = u.sheetMax;
            }
            u.draw(b, w, h, 26, 14);
            tg.dispose();
            g.drawImage(tile, pad + i * (w * sc + pad), pad, null);
        }
        g.dispose();
        ImageIO.write(board, "png", new File(outDir, "sound-after.png"));
    }

    public static void main(String[] args) throws Exception {
        // Reproduce the steep +1/+10/0/-10 transition. Every scanline must meet the stroke.
        BufferedImage plot=new BufferedImage(320,120,BufferedImage.TYPE_INT_RGB);
        Preview pen=new Preview(plot.createGraphics());
        SoundProfile profile=new SoundProfile();
        profile.gains[0]=1;profile.gains[1]=10;profile.gains[3]=-10;
        new SoundPanel().drawResponseCurve(pen,profile,10,300,60,0xffffffff);
        for(int y=16;y<=104;y++){
            boolean found=false;
            for(int x=53;x<=117;x++)if((plot.getRGB(x,y)&255)>120)found=true;
            check(found,"gap in EQ stroke at y="+y);
        }
        pen.g.dispose();
        ensureCovers();
        int[][] viewports = {{350, 660}, {412, 892}, {490, 940}};
        String[] requiredKeys = {
            "audioBypass", "preset:0", "preset:1", "preset:2", "preset:3",
            "eq:0", "eq:4", "eq:9", "importAutoEq", "audioReset",
            "peak:0", "peak:1", "peak:2", "peak:3", "peak:4", "peak:5",
            "balance", "crossfeed", "audioHeadroom", "audioLevel",
            "audioGap", "audioFade", "audioVinyl", "crossfade"
        };
        for (int[] vp : viewports) {
            int vw = vp[0], vh = vp[1];
            Preview b = new Preview(new BufferedImage(vw, vh, 1).createGraphics());
            try {
                Studio u = new Studio(new Library());
                u.player = true;
                u.sheet = "sound";
                u.renderSheet = "sound";
                u.sheetOpen = 1f;
                u.sound.choose(1);
                u.output = "超长测试输出设备名称 Bluetooth Studio DAC";
                u.effects = "均衡器已启用";

                HashSet<String> seen = new HashSet<>();
                u.sheetScroll = 0f;
                u.draw(b, vw, vh, 26, 14);
                for (float sc = 0; sc <= u.sheetMax + 1f; sc += 48f) {
                    u.sheetScroll = Math.min(u.sheetMax, sc);
                    u.draw(b, vw, vh, 26, 14);
                    for (Studio.Hit h : u.hits) {
                        seen.add(h.key);
                        check(h.y + h.h <= vh + 0.5f, "hit clipped inside viewport: " + h.key);
                    }
                    if (sc >= u.sheetMax) break;
                }
                for (String k : requiredKeys) {
                    check(seen.contains(k), "missing control key " + k + " @" + vw + "x" + vh);
                }

                // 验证拖拽参数范围与旁路逻辑
                u.sound.bypass = true;
                u.sheetScroll = 0f;
                u.draw(b, vw, vh, 26, 14);
                check(u.sound.response(1000) == 0f, "bypass flattens response");
                u.audio.drag(u.sound, "balance", u.audio.left - 100f, 0f);
                check(u.sound.balance == -100, "balance clamped low");
                u.audio.drag(u.sound, "balance", u.audio.right + 100f, 0f);
                check(u.sound.balance == 100, "balance clamped high");
                u.audio.drag(u.sound, "crossfeed", u.audio.feedRight + 50f, 0f);
                check(u.sound.crossfeed == 100, "crossfeed clamped");
                u.audio.drag(u.sound, "eq:5", 0f, u.audio.mid - 200f);
                check(u.sound.gains[5] == 10 && !u.sound.bypass && u.sound.eq, "dragging EQ exits bypass and clamps");
            } finally {
                b.g.dispose();
            }
        }
        if (args.length >= 2 && "--render".equals(args[0])) {
            renderBoard(new File(args[1]));
        }
        System.out.println("SoundPanelTest OK");
    }
}
