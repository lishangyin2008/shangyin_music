package studio.flow;

import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.zip.CRC32;

/** Repeat on the same JVM and font set. Compare hit geometry independently of pixels. */
public final class ArchitectureBaselineTest {
    private static final CRC32 pixels = new CRC32();
    private static final CRC32 bounds = new CRC32();
    private static int diagnosticTargets;

    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }

    private static void target(Studio ui, String key, String label) {
        for (Studio.Hit h : ui.hits) {
            if (h.key.equals(key) && h.label.equals(label) && h.h >= 44 && h.w >= 44
                    && key.equals(ui.at(h.x + h.w / 2, h.y + h.h / 2))) return;
        }
        throw new AssertionError(key + " on " + ui.w + "x" + ui.h);
    }

    private static void frame(Studio ui, int w, int h) {
        BufferedImage image = Preview.screen(ui, w, h, 1);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = image.getRGB(x, y);
                pixels.update(c >> 16);
                pixels.update(c >> 8);
                pixels.update(c);
            }
        }
        for (Studio.Hit hit : ui.hits) {
            // This is the only new action. Pin its geometry separately from the 0.14.5 set.
            if ("diagnostics".equals(hit.key)) {
                require(hit.x == w - 92 && hit.y == ui.top + 6 && hit.w == 84 && hit.h == 48,
                    "diagnostics button bounds");
                diagnosticTargets++;
                continue;
            }
            String name = hit.key + "|" + hit.label + "|" + hit.x + "|" + hit.y + "|" + hit.w + "|" + hit.h + "\n";
            bounds.update(name.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
    }

    private static void exercise(int w, int h) {
        Studio ui = new Studio(new Library());
        frame(ui, w, h);
        target(ui, "search", "搜索音乐");
        target(ui, "deckPlay", "播放或暂停推荐曲目");
        target(ui, "nextCard", "下一张卡片");
        ui.lib.history.addAll(Arrays.asList(3, 2, 1, 0));
        ui.playing = true;
        for (float pos : new float[]{-.28f, .55f, 3.73f}) {
            ui.deckPos = pos;
            frame(ui, w, h);
            target(ui, "deck", "打开推荐卡片");
        }
        ui.scroll = ui.maxScroll;
        frame(ui, w, h);
        target(ui, "history:0", ui.lib.songs.get(0).name + " " + ui.lib.songs.get(0).artist);
        float scroll = ui.scroll;
        ui.navigation.go(ui, Navigation.SEARCH);
        ui.query = "海风";
        ui.globalSourceOrder = 3;
        frame(ui, w, h);
        target(ui, "row:0", ui.lib.songs.get(0).name + " " + ui.lib.songs.get(0).artist);
        ui.navigation.back(ui);
        require(ui.tab == Navigation.HOME_PAGE && ui.scroll == scroll, "restore home");
        ui.navigation.go(ui, Navigation.SHELF);
        frame(ui, w, h);
        target(ui, "search", "搜索音乐");
        ui.navigation.go(ui, Navigation.MINE);
        frame(ui, w, h);
        target(ui, "profile", "个人主页、编辑资料与管理平台账号");
        target(ui, "settings", "设置与账号");
        ui.sheet = "settings";
        ui.preferences.open();
        frame(ui, w, h);
        target(ui, "settingsSection:5", "备份与关于");
        ui.preferences.select(ui, 5);
        frame(ui, w, h);
        target(ui, "verifyApp", "检查本地安装包");
        target(ui, "diagnostics", "查看脱敏诊断");
        require(ui.preferences.back(ui) && !ui.preferences.back(ui), "one return per level");
    }

    private static void aboutEdges(int width, int height) {
        Studio ui = new Studio(new Library());
        ui.navigation.go(ui, Navigation.MINE);
        ui.sheet = "settings";
        ui.preferences.open();
        ui.preferences.select(ui, 5);
        Preview.screen(ui, width, height, 1);
        target(ui, "diagnostics", "查看脱敏诊断");
        target(ui, "backupExport", "导出备份");
        ui.sheetScroll = ui.sheetMax;
        Preview.screen(ui, width, height, 1);
        target(ui, "diagnostics", "查看脱敏诊断");
        target(ui, "dismiss", "返回设置");
        target(ui, "verifyApp", "检查本地安装包");
    }

    public static void main(String[] args) {
        Preview.covers = new BufferedImage(256, 256, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 256; y++)
            for (int x = 0; x < 256; x++) Preview.covers.setRGB(x, y, (x << 16) | (y << 8) | (x ^ y));
        exercise(350, 650);
        exercise(384, 854);
        exercise(448, 998);
        aboutEdges(300, 520);
        aboutEdges(320, 460);
        aboutEdges(640, 360);
        require(diagnosticTargets == 3, "exactly one diagnostics button per about page");
        require(bounds.getValue() == 0x19da7d35L, "0.14.5 semantic hit regions changed");
        System.out.printf("PASS architecture baseline 30 frames, bounds=%08x pixels=%08x%n",
            bounds.getValue(), pixels.getValue());
    }
}
