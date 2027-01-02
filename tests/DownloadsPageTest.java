package studio.flow;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/**
 * DownloadsPage 空状态、混合状态、失败重试、长文本、虚拟化裁剪与 48dp 操作热区回归测试。
 * 独立执行：java -ea -Djava.awt.headless=true -cp out/check studio.flow.DownloadsPageTest
 * 导出对比图：java -ea -Djava.awt.headless=true -cp out/check studio.flow.DownloadsPageTest --render docs/ui/gemini-0200
 */
public final class DownloadsPageTest {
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

    private static DownloadQueue.Task task(String id, String title, String artist, int state, int progress, String msg) {
        DownloadQueue.Task t = new DownloadQueue.Task(id);
        t.title = title;
        t.artist = artist;
        t.state = state;
        t.progress = progress;
        t.message = msg;
        return t;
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
            u.sheet = "downloads";
            u.renderSheet = "downloads";
            u.sheetOpen = 1f;
            if (i == 0) {
                // 空状态
            } else if (i == 1) {
                u.downloadRunning = true;
                u.downloadQueue.restoreTask(task("t:1", "海风来信", "Shangyin Studio", DownloadQueue.RUNNING, 62, "转码 MP3"));
                u.downloadQueue.restoreTask(task("t:2", "红色时差", "Shangyin Studio", DownloadQueue.DONE, 100, "FLAC"));
                u.downloadQueue.restoreTask(task("t:3:extra", "超长标题测试 Very Long Track Title For Narrow Card", "示例艺人", DownloadQueue.FAILED, 0, "需要会员授权或版权限制"));
                u.downloadQueue.restoreTask(task("t:4", "雨夜电台", "示例乐队", DownloadQueue.PAUSED, 28, "已暂停"));
                u.downloadQueue.restoreTask(task("t:5", "北纬三十度", "示例歌手", DownloadQueue.QUEUED, 0, "等待下载"));
                u.sound.reduceMotion = true;
                u.pressedKey = "dlTask:t:3:extra";
            } else {
                // 窄屏 350x660 单独成画布 + 滚至底部显示最后一项
                tg.dispose();
                BufferedImage narrowTile = new BufferedImage(350 * sc, 660 * sc, BufferedImage.TYPE_INT_RGB);
                Graphics2D ng = narrowTile.createGraphics();
                ng.scale(sc, sc);
                Preview nb = new Preview(ng);
                for (int k = 0; k < 20; k++) {
                    int st = k % 5 == 0 ? DownloadQueue.FAILED : k % 3 == 0 ? DownloadQueue.DONE : DownloadQueue.QUEUED;
                    u.downloadQueue.restoreTask(task("b:" + k, "列表曲目 " + k + " 长标题测试", "艺人",
                        st, st == DownloadQueue.DONE ? 100 : 0, st == DownloadQueue.FAILED ? "网络超时" : ""));
                }
                u.draw(nb, 350, 660, 26, 14);
                u.sheetScroll = u.sheetMax;
                u.draw(nb, 350, 660, 26, 14);
                ng.dispose();
                int dx = pad + i * (w * sc + pad) + (w - 350) * sc / 2;
                int dy = pad + (h - 660) * sc / 2;
                g.drawImage(narrowTile, dx, dy, null);
                continue;
            }
            u.draw(b, w, h, 26, 14);
            tg.dispose();
            g.drawImage(tile, pad + i * (w * sc + pad), pad, null);
        }
        g.dispose();
        ImageIO.write(board, "png", new File(outDir, "downloads-after.png"));
    }

    public static void main(String[] args) throws Exception {
        ensureCovers();
        int[][] viewports = {{350, 660}, {412, 892}, {490, 940}};
        for (int[] vp : viewports) {
            int vw = vp[0], vh = vp[1];
            Preview b = new Preview(new BufferedImage(vw, vh, 1).createGraphics());
            try {
                // 1. 空状态：无任务命中，保留批量按钮
                Studio empty = new Studio(new Library());
                empty.sheet = "downloads"; empty.renderSheet = "downloads"; empty.sheetOpen = 1f;
                empty.draw(b, vw, vh, 26, 14);
                check(empty.hits.stream().noneMatch(h -> h.key.startsWith("dlTask:")), "empty has no task hits");
                check(empty.hits.stream().anyMatch(h -> h.key.equals("pauseDownload"))
                    && empty.hits.stream().anyMatch(h -> h.key.equals("dlRetryAll"))
                    && empty.hits.stream().anyMatch(h -> h.key.equals("dlClearDone")), "batch tiles present");

                // 2. 混合任务：完整展示失败原因，操作热区高度 >= 48dp（未裁剪时），DONE 文案为移除记录
                Studio mixed = new Studio(new Library());
                mixed.sheet = "downloads"; mixed.renderSheet = "downloads"; mixed.sheetOpen = 1f;
                mixed.downloadQueue.restoreTask(task("ne:1:ok", "完成曲目", "Artist", DownloadQueue.DONE, 100, "FLAC"));
                mixed.downloadQueue.restoreTask(task("ne:2:fail:extra", "失败曲目 Long Title", "Artist", DownloadQueue.FAILED, 0, "需要会员"));
                mixed.draw(b, vw, vh, 26, 14);
                Studio.Hit doneHit = mixed.hits.stream().filter(h -> h.key.equals("dlTask:ne:1:ok")).findFirst().orElse(null);
                check(doneHit != null && "移除记录".equals(doneHit.label), "done label preserved");
                check(doneHit.h >= 47.9f, "task action hit target >= 48dp @" + vw + "x" + vh);

                // 3. 400 项虚拟化：仅渲染视口内行，末项可达，无越界命中
                Studio bulk = new Studio(new Library());
                bulk.sheet = "downloads"; bulk.renderSheet = "downloads"; bulk.sheetOpen = 1f;
                for (int i = 0; i < 400; i++) {
                    bulk.downloadQueue.restoreTask(task("ne:" + i, "Track " + i, "Artist", i % 6, i % 6 == 3 ? 100 : 0, i % 6 == 4 ? "超时" : ""));
                }
                bulk.draw(b, vw, vh, 26, 14);
                long visible = bulk.hits.stream().filter(h -> h.key.startsWith("dlTask:")).count();
                check(visible > 0 && visible < 25, "virtualized rows bounded: " + visible);
                check(bulk.sheetMax > 2000f, "bulk scrollable range");
                bulk.sheetScroll = bulk.sheetMax;
                bulk.draw(b, vw, vh, 26, 14);
                check(bulk.hits.stream().anyMatch(h -> h.key.equals("dlTask:ne:399")), "last item reachable @" + vw + "x" + vh);
                check(bulk.hits.stream().noneMatch(h -> h.key.startsWith("dlTask:") && (h.y + h.h <= 0 || h.y >= vh)), "no out-of-bounds hits");
            } finally {
                b.g.dispose();
            }
        }
        if (args.length >= 2 && "--render".equals(args[0])) {
            renderBoard(new File(args[1]));
        }
        System.out.println("DownloadsPageTest OK");
    }
}
