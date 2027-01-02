package studio.flow;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashSet;
import javax.imageio.ImageIO;

/**
 * SettingsPage 布局、窄屏滚动可达性、原 action key 与减少动态效果静态高光回归测试。
 * 独立执行：java -ea -Djava.awt.headless=true -cp out/check studio.flow.SettingsPageTest
 * 导出对比图：java -ea -Djava.awt.headless=true -cp out/check studio.flow.SettingsPageTest --render docs/ui/gemini-0200
 */
public final class SettingsPageTest {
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

    private static void renderBoard(File outDir, String prefix) throws Exception {
        outDir.mkdirs();
        int w = 412, h = 892, sc = 2, cols = 3, rows = 2, pad = 16;
        BufferedImage sheet = new BufferedImage(cols * w * sc + (cols + 1) * pad, rows * h * sc + (rows + 1) * pad, BufferedImage.TYPE_INT_RGB);
        Graphics2D sg = sheet.createGraphics();
        sg.setColor(new java.awt.Color(0x05070b));
        sg.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        for (int s = 0; s <= 5; s++) {
            BufferedImage tile = new BufferedImage(w * sc, h * sc, BufferedImage.TYPE_INT_RGB);
            Graphics2D tg = tile.createGraphics();
            tg.scale(sc, sc);
            Preview b = new Preview(tg);
            Studio u = new Studio(new Library());
            u.sheet = "settings";
            u.renderSheet = "settings";
            u.sheetOpen = 1f;
            u.neteaseBound = true;
            u.accountActive = true;
            u.cacheSizeText = "24.8 MB";
            u.offlineCacheText = "128.4 MB";
            u.versionLabel = "0.20.0-dev";
            u.backupStatusText = "资料库保存在本机";
            u.preferences.open();
            if (s > 0) u.preferences.select(u, s);
            u.draw(b, w, h, 26, 14);
            tg.dispose();
            int cx = pad + (s % cols) * (w * sc + pad);
            int cy = pad + (s / cols) * (h * sc + pad);
            sg.drawImage(tile, cx, cy, null);
        }
        sg.dispose();
        ImageIO.write(sheet, "png", new File(outDir, prefix + ".png"));

        // 窄屏 350x660 + 长文本 + 末行滚到底 + 减少动态效果按压静态高光
        int nw = 350, nh = 660;
        BufferedImage edge = new BufferedImage(3 * nw * sc + 4 * pad, nh * sc + 2 * pad, BufferedImage.TYPE_INT_RGB);
        Graphics2D eg = edge.createGraphics();
        eg.setColor(new java.awt.Color(0x05070b));
        eg.fillRect(0, 0, edge.getWidth(), edge.getHeight());
        for (int idx = 0; idx < 3; idx++) {
            BufferedImage tile = new BufferedImage(nw * sc, nh * sc, BufferedImage.TYPE_INT_RGB);
            Graphics2D tg = tile.createGraphics();
            tg.scale(sc, sc);
            Preview b = new Preview(tg);
            Studio u = new Studio(new Library());
            u.sheet = "settings";
            u.renderSheet = "settings";
            u.sheetOpen = 1f;
            u.versionLabel = "0.20.0-very-long-preview-channel-build-999";
            u.backupStatusText = "最近备份：2027-01-02 15:00 已校验完成 · 本机路径脱敏显示";
            u.offlineCacheText = "1284.6 MB";
            u.cacheSizeText = "92.3 MB";
            u.preferences.open();
            if (idx == 0) {
                u.preferences.select(u, 4);
                u.draw(b, nw, nh, 26, 14);
                u.sheetScroll = u.sheetMax;
                u.draw(b, nw, nh, 26, 14);
            } else if (idx == 1) {
                u.sound.reduceMotion = true;
                u.pressedKey = "accent:1";
                u.preferences.select(u, 2);
                u.draw(b, nw, nh, 26, 14);
            } else {
                u.preferences.select(u, 5);
                u.draw(b, nw, nh, 26, 14);
                u.sheetScroll = u.sheetMax;
                u.draw(b, nw, nh, 26, 14);
            }
            tg.dispose();
            eg.drawImage(tile, pad + idx * (nw * sc + pad), pad, null);
        }
        eg.dispose();
        ImageIO.write(edge, "png", new File(outDir, prefix + "-edge.png"));
    }

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static boolean hasKey(Studio u, String key) {
        for (Studio.Hit h : u.hits) if (key.equals(h.key)) return true;
        return false;
    }

    private static boolean hitAtCenter(Studio u, String key) {
        for (Studio.Hit h : u.hits) {
            if (key.equals(h.key)) return key.equals(u.at(h.x + h.w * 0.5f, h.y + h.h * 0.5f));
        }
        return false;
    }

    public static void main(String[] args) throws Exception {
        ensureCovers();
        int[][] viewports = {{320, 620}, {360, 680}, {412, 892}, {490, 940}};
        for (int[] vp : viewports) {
            int vw = vp[0], vh = vp[1];
            BufferedImage img = new BufferedImage(vw, vh, BufferedImage.TYPE_INT_RGB);
            Preview b = new Preview(img.createGraphics());
            try {
                Studio u = new Studio(new Library());
                u.sheet = "settings";
                u.renderSheet = "settings";
                u.sheetOpen = 1f;
                u.sheetScroll = 0f;
                u.versionLabel = "0.20.0-long-preview-channel-build-999";
                u.backupStatusText = "最近备份：2027-01-02 15:00 已校验完成 · 本机路径已脱敏";
                u.offlineCacheText = "128.4 MB";
                u.cacheSizeText = "24.8 MB";
                u.sound.autoEqName = "Sony IER-M9 Reference Target Profile";
                u.preferences.open();

                // 1. 目录页：隐藏破坏性与细节动作，全部 5 个入口可滚至并命中
                u.draw(b, vw, vh, 26, 14);
                check(!hasKey(u, "clearHistory") && !hasKey(u, "accent:0"), "directory hides detail controls");
                for (int s = 1; s <= 5; s++) {
                    String k = "settingsSection:" + s;
                    boolean ok = false;
                    for (float sc = 0; sc <= u.sheetMax + 1f; sc += 40f) {
                        u.sheetScroll = Math.min(u.sheetMax, sc);
                        u.draw(b, vw, vh, 26, 14);
                        if (hitAtCenter(u, k)) { ok = true; break; }
                        if (sc >= u.sheetMax) break;
                    }
                    check(ok, "directory section reachable: " + k + " @" + vw + "x" + vh);
                }

                // 2. 各二级页面：返回热区覆盖 (32,56)，末行可滚至并点击，accent 触控 >= 48dp
                String[][] expectedLast = {
                    {"accounts", "toggleAutoSync", "cycleBioPriority", "cycleSourceOrder"},
                    {"accent:0", "accent:1", "accent:2", "motion", "audioMotion", "toggleHaptics"},
                    {"quality", "playOptions", "sound"},
                    {"downloads", "downloadQuality", "downloadFormat", "settingsDevice", "undoMerge", "clearCache"},
                    {"diagnostics", "backupExport", "backupImport", "clearHistory", "updates", "verifyApp"}
                };
                for (int s = 1; s <= 5; s++) {
                    u.preferences.open();
                    u.preferences.select(u, s);
                    u.sheetScroll = 0f;
                    u.draw(b, vw, vh, 26, 14);
                    check("dismiss".equals(u.at(32, 56)), "detail back target covers (32,56) for section " + s);

                    HashSet<String> seen = new HashSet<>();
                    for (float sc = 0; sc <= u.sheetMax + 1f; sc += 40f) {
                        u.sheetScroll = Math.min(u.sheetMax, sc);
                        u.draw(b, vw, vh, 26, 14);
                        for (Studio.Hit h : u.hits) {
                            seen.add(h.key);
                            if (h.key.startsWith("accent:")) {
                                check(h.h >= 47.9f, "accent touch target >= 48dp @" + vw + "x" + vh);
                            }
                            check(h.y + h.h <= vh + 0.5f, "hit clipped within viewport @" + vw + "x" + vh + ": " + h.key);
                        }
                        if (sc >= u.sheetMax) break;
                    }
                    for (String k : expectedLast[s - 1]) {
                        check(seen.contains(k), "missing key " + k + " in section " + s + " @" + vw + "x" + vh);
                    }
                }

                // 3. 减少动态效果 + 按压态静态高光绘制无异常
                u.sound.reduceMotion = true;
                u.pressedKey = "accent:1";
                u.preferences.open();
                u.preferences.select(u, 2);
                u.sheetScroll = 0f;
                u.draw(b, vw, vh, 26, 14);
                check(hitAtCenter(u, "accent:1"), "reduced motion pressed accent still hit");
            } finally {
                b.g.dispose();
            }
        }
        if (args.length >= 2 && "--render".equals(args[0])) {
            renderBoard(new File(args[1]), args.length >= 3 ? args[2] : "settings-after");
        }
        System.out.println("SettingsPageTest OK");
    }
}
