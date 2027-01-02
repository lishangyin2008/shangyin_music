package studio.flow;

import static studio.flow.Icons.*;
import static studio.flow.Theme.*;
import studio.flow.provider.ArtistInfo;

/** Single settings directory. Only navigation state lives here. */
final class SettingsPage {
    private static final String[] TITLES = {"设置", "个人与平台", "外观与交互", "播放体验", "文件与设备", "备份与关于"};
    private static final String[] SUBTITLES = {
        "账号、外观、播放与本机数据",
        "管理已授权账号、歌单同步与音源优先级",
        "调整强调色、动效强度与触觉反馈",
        "选择音质偏好、播放歌词行为与音效输出",
        "管理下载队列、输出格式、传输与缓存",
        "备份恢复资料库、查看诊断与验证安装包"
    };
    private static final String[] SYMBOLS = {USER, STAR, HEAD, DEVICE, LIB};
    private static final String[] TIERS = {"", "HD", "无损", "Hi-Res"};
    private static final String BACK = "M 15 4 L 7 12 L 15 20";
    private static final float MARGIN = 20f;
    private static final float CARD_R = 20f;
    private static final float DIR_ROW_H = 78f;
    private static final float DETAIL_ROW_H = 50f;
    private static final int CHAMPAGNE = 0xffdfcbaa;
    private static final int CHAMPAGNE_BG = 0x16d8c5a6;

    private int section;
    private float directoryScroll, detailScroll;
    private boolean child;

    void open() {
        section = 0;
        directoryScroll = detailScroll = 0;
        child = false;
    }

    void select(Studio u, int index) {
        if (index < 1 || index >= TITLES.length) return;
        directoryScroll = u.sheetScroll;
        section = index;
        u.sheetScroll = 0;
    }

    void transition(Studio u, String to) {
        if (to.isEmpty()) {
            child = false;
            return;
        }
        if ("settings".equals(u.sheet) && section != 0) {
            detailScroll = u.sheetScroll;
            child = "sound".equals(to) || "quality".equals(to) || "playOptions".equals(to) || "downloads".equals(to);
        }
    }

    boolean back(Studio u) {
        if (child) {
            child = false;
            u.renderSheet = u.sheet = "settings";
            u.sheetScroll = detailScroll;
            return true;
        }
        if (!"settings".equals(u.sheet) || section == 0) return false;
        section = 0;
        u.sheetScroll = directoryScroll;
        return true;
    }

    private String summary(Studio u, int i) {
        switch (i) {
            case 1:
                String bind = u.neteaseBound && u.qqBound ? "双平台已绑定"
                    : u.neteaseBound ? "已绑定网易云"
                    : u.qqBound ? "已绑定 QQ 音乐" : "尚未绑定";
                return bind + " · " + Studio.sourceOrderLabel(u.globalSourceOrder);
            case 2:
                return Theme.accentLabel(u.accentMode) + " · " + (u.sound.reduceMotion ? "减少动态效果" : u.motionLabel());
            case 3:
                return tier(u) + " · " + (u.lyricDelay > 0 ? "歌词自动沉浸" : "手动查看歌词");
            case 4:
                int active = u.downloadQueue.activeCount(), fail = u.downloadQueue.failedCount();
                String dl = fail > 0 ? fail + " 失败" : active > 0 ? active + " 进行中" : u.downloadQueue.items.size() + " 项下载";
                return "离线音频 " + safe(u.offlineCacheText, "0 MB") + " · " + dl;
            default:
                return "数据备份与恢复 · " + safe(u.versionLabel, "");
        }
    }

    private String tier(Studio u) {
        return TIERS[Math.max(1, Math.min(3, u.lib.prefer))];
    }

    private static String safe(String s, String fallback) {
        return s == null || s.trim().isEmpty() ? fallback : s.trim();
    }

    /** 按实际排版计算内容总高度，保证窄屏及大列表末行永远可完整滚入可视区。 */
    private float contentHeight() {
        switch (section) {
            case 0:
                // 副标题(24) + 分组1标题(22)+3行(234)+间距(20) + 分组2标题(22)+2行(156)+底部注脚(48)
                return 24f + 22f + DIR_ROW_H * 3 + 20f + 22f + DIR_ROW_H * 2 + 52f;
            case 1:
                // 副标题(28) + 账号组(22+100+18) + 同步组(22+150) + 未接入说明(40) + 底部留白(28)
                return 28f + 22f + DETAIL_ROW_H * 2 + 18f + 22f + DETAIL_ROW_H * 3 + 42f + 28f;
            case 2:
                // 副标题(28) + 强调色标签(22) + 48dp分段(62) + 动效组(22+150) + 提示(34) + 底部留白(28)
                return 28f + 22f + 62f + 22f + DETAIL_ROW_H * 3 + 36f + 28f;
            case 3:
                // 副标题(28) + 播放组(22+150) + 底部留白(28)
                return 28f + 22f + DETAIL_ROW_H * 3 + 28f;
            case 4:
                // 副标题(28) + 下载传输组(22+200+18) + 整理缓存组(22+100) + 底部留白(28)
                return 28f + 22f + DETAIL_ROW_H * 4 + 18f + 22f + DETAIL_ROW_H * 2 + 28f;
            default:
                // 副标题(28) + 备份组(22+150+18) + 更新组(22+100) + 版本与状态(76)
                return 28f + 22f + DETAIL_ROW_H * 3 + 18f + 22f + DETAIL_ROW_H * 2 + 78f;
        }
    }

    void draw(Studio u, float open, float foot) {
        Brush g = u.g;
        float w = u.w, h = u.h, y = u.top + 30;
        u.sheetY = u.top;
        u.upper = 0;
        g.save();
        g.translate(0, (1 - open) * h);
        // 深蓝黑底克制渐变，避免整屏玻璃模糊
        g.gradient(0, 0, w, h, 0, 0xff0d131f, 0xff07090d);

        if (section == 0) {
            u.left(TITLES[0], MARGIN + 2, y, 28, true, TEXT_PRIMARY, w - 92);
            u.round(w - 38, y, 36, "dismiss");
            u.icon(X, w - 38, y, 16, 1.9f, TEXT_SECONDARY);
            InteractionKit.highlight(u, "dismiss", w - 62, y - 24, 48, 48);
            u.hit(w - 62, y - 24, 48, 48, "dismiss", "关闭设置");
        } else {
            // 保留 (32, 56) 处返回命中区，兼容现有手势与回归断言
            InteractionKit.highlight(u, "dismiss", 8, y - 24, 48, 48);
            u.icon(BACK, 32, y, 20, 2.0f, TEXT_PRIMARY);
            u.hit(8, y - 24, 48, 48, "dismiss", "返回设置");
            boolean showDiag = section == 5;
            u.left(TITLES[section], 62, y, 22, true, TEXT_PRIMARY, w - (showDiag ? 164 : 84));
            if (showDiag) {
                InteractionKit.highlight(u, "diagnostics", w - 96, y - 24, 82, 48);
                u.right("脱敏诊断", w - MARGIN - 2, y, 13, true, u.accent(), 72);
                u.hit(w - 96, y - 24, 82, 48, "diagnostics", "查看脱敏诊断");
            }
        }

        u.upper = y + 36;
        u.lower = h - foot - 12;
        float viewportH = Math.max(1f, u.lower - u.upper);
        u.sheetMax = Math.max(0f, contentHeight() - viewportH);
        u.sheetScroll = Spring.clamp(u.sheetScroll, 0f, u.sheetMax);

        if (u.sheetScroll > 2f) {
            u.hairline(MARGIN, u.upper - 0.6f, w - MARGIN * 2);
        }

        g.clip(0, u.upper, w, viewportH, 0);
        float t = u.upper + 8f - u.sheetScroll;
        if (section == 0) directory(u, t);
        else detail(u, t);
        g.restore();
        u.upper = 0;
        u.lower = h;
    }

    private void groupHeader(Studio u, String label, float y) {
        u.left(label, MARGIN + 6, y + 9, 11.8f, true, TEXT_TERTIARY, u.w - MARGIN * 2 - 12);
    }

    private void directory(Studio u, float y) {
        float w = u.w, cardW = w - MARGIN * 2;
        u.left(SUBTITLES[0], MARGIN + 2, y + 6, 12.2f, false, TEXT_SECONDARY, cardW - 4);
        y += 24f;

        // 分组一：常规与体验
        groupHeader(u, "常规与体验", y);
        y += 22f;
        u.glass(MARGIN, y, cardW, DIR_ROW_H * 3, CARD_R, SURFACE_CARD, 0x10131922);
        for (int i = 1; i <= 3; i++) {
            dirRow(u, y, cardW, i, i < 3);
            y += DIR_ROW_H;
        }
        y += 20f;

        // 分组二：存储与维护
        groupHeader(u, "存储与维护", y);
        y += 22f;
        u.glass(MARGIN, y, cardW, DIR_ROW_H * 2, CARD_R, SURFACE_CARD, 0x10131922);
        for (int i = 4; i <= 5; i++) {
            dirRow(u, y, cardW, i, i < 5);
            y += DIR_ROW_H;
        }
        y += 22f;

        String ver = safe(u.versionLabel, "");
        u.center(ver.isEmpty() ? "ShangyinMusic" : "ShangyinMusic  ·  " + ver,
            w * 0.5f, y + 10f, 11.5f, false, TEXT_TERTIARY, cardW);
    }

    private void dirRow(Studio u, float y, float cardW, int index, boolean divider) {
        String key = "settingsSection:" + index;
        float mid = y + DIR_ROW_H * 0.5f;
        InteractionKit.highlight(u, key, MARGIN + 4, y + 4, cardW - 8, DIR_ROW_H - 8);
        u.g.fill(MARGIN + 15, mid - 19, 38, 38, 12, CHAMPAGNE_BG);
        u.icon(SYMBOLS[index - 1], MARGIN + 34, mid, 19, 1.75f, CHAMPAGNE);
        u.left(TITLES[index], MARGIN + 68, mid - 10, 15.8f, true, TEXT_PRIMARY, cardW - 106);
        u.left(summary(u, index), MARGIN + 68, mid + 13, 12.0f, false, TEXT_SECONDARY, cardW - 102);
        u.icon(RIGHT, MARGIN + cardW - 21, mid, 14, 1.9f, TEXT_TERTIARY);
        if (divider) u.hairline(MARGIN + 68, y + DIR_ROW_H - 0.6f, cardW - 84);
        u.hit(MARGIN, y, cardW, DIR_ROW_H, key, TITLES[index]);
    }

    private void detail(Studio u, float y) {
        float b = u.w - MARGIN * 2;
        u.left(SUBTITLES[section], MARGIN + 2, y + 7, 12.2f, false, TEXT_SECONDARY, b - 4);
        y += 28f;

        switch (section) {
            case 1:
                groupHeader(u, "已支持账号", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 2, CARD_R, SURFACE_CARD, 0x10131922);
                u.settingsRow(MARGIN, y, b, "网易云音乐", u.neteaseBound ? "● 已绑定" : "未绑定", "accounts", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H, b, "QQ 音乐", u.qqBound ? "● 已绑定" : "未绑定", "accounts", false, true);
                y += DETAIL_ROW_H * 2 + 18f;

                groupHeader(u, "同步与音源优先级", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 3, CARD_R, SURFACE_CARD, 0x10131922);
                u.toggleRow(MARGIN, y, b, "自动同步外部歌单", u.autoSyncPlaylists, "toggleAutoSync", true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H, b, "歌手介绍优先级",
                    u.artistBioPriority == ArtistInfo.BIO_QQ_FIRST ? "QQ 音乐优先" : "网易云优先", "cycleBioPriority", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H * 2, b, "全局音源顺序",
                    Studio.sourceOrderLabel(u.globalSourceOrder), "cycleSourceOrder", false, true);
                y += DETAIL_ROW_H * 3 + 16f;
                u.left("酷狗音乐、汽水音乐待官方授权接入后开放", MARGIN + 6, y + 8, 11.4f, false, TEXT_TERTIARY, b - 12);
                break;

            case 2:
                groupHeader(u, "主题强调色", y);
                y += 22f;
                u.glass(MARGIN, y, b, 48, 24, 0x14ffffff, 0x0bffffff);
                float sw = (b - 6) / 3f;
                int acc = u.accent();
                for (int i = 0; i < 3; i++) {
                    float x = MARGIN + 3 + i * sw;
                    boolean active = i == u.accentMode;
                    String key = "accent:" + i;
                    if (active) u.liquidCapsule(x, y + 3, sw, 42, 21);
                    InteractionKit.highlight(u, key, x + 4, y + 6, sw - 8, 36);
                    u.center(Theme.ACCENT_LABELS[i], x + sw * 0.5f, y + 24, 13, active, active ? acc : TEXT_SECONDARY, sw - 10);
                    u.hit(x, y, sw, 48, key, Theme.ACCENT_LABELS[i]);
                }
                y += 62f;

                groupHeader(u, "动态与触感", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 3, CARD_R, SURFACE_CARD, 0x10131922);
                u.settingsRow(MARGIN, y, b, "动效与玻璃", u.motionLabel(), "motion", true, true);
                u.toggleRow(MARGIN, y + DETAIL_ROW_H, b, "减少动态效果", u.sound.reduceMotion, "audioMotion", true);
                u.toggleRow(MARGIN, y + DETAIL_ROW_H * 2, b, "触觉反馈", u.hapticsEnabled, "toggleHaptics", false);
                y += DETAIL_ROW_H * 3 + 14f;
                if (u.sound.reduceMotion) {
                    u.left("已开启减少动态效果，按压保留静态高光", MARGIN + 6, y + 8, 11.4f, false, TEXT_TERTIARY, b - 12);
                }
                break;

            case 3:
                groupHeader(u, "音质与听感", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 3, CARD_R, SURFACE_CARD, 0x10131922);
                u.settingsRow(MARGIN, y, b, "音质偏好", tier(u), "quality", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H, b, "播放与歌词", u.directPlay ? "点歌即播" : "点歌时询问", "playOptions", true, true);
                String soundVal = u.sound.bypass ? "已旁路"
                    : !u.sound.autoEqName.isEmpty() ? u.sound.autoEqName : "均衡器";
                u.settingsRow(MARGIN, y + DETAIL_ROW_H * 2, b, "听感与输出", soundVal, "sound", false, true);
                break;

            case 4:
                groupHeader(u, "下载与传输", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 4, CARD_R, SURFACE_CARD, 0x10131922);
                int active = u.downloadQueue.activeCount(), fail = u.downloadQueue.failedCount();
                String dlVal = active > 0 ? active + " 进行中" : fail > 0 ? fail + " 失败" : u.downloadQueue.items.size() + " 项";
                u.settingsRow(MARGIN, y, b, "下载任务", dlVal, "downloads", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H, b, "默认下载音质", safe(u.defaultQualityLabel, ""), "downloadQuality", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H * 2, b, "默认输出格式", safe(u.defaultFormatLabel, ""), "downloadFormat", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H * 3, b, "设备与传输", "", "settingsDevice", false, true);
                y += DETAIL_ROW_H * 4 + 18f;

                groupHeader(u, "整理与缓存", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 2, CARD_R, SURFACE_CARD, 0x10131922);
                u.settingsRow(MARGIN, y, b, "撤销最近合并",
                    u.lib.mergeHistory.isEmpty() ? "无记录" : u.lib.mergeHistory.size() + " 条可撤销", "undoMerge", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H, b, "清理临时缓存", safe(u.cacheSizeText, "0 MB"), "clearCache", false, true);
                break;

            case 5:
                groupHeader(u, "数据备份", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 3, CARD_R, SURFACE_CARD, 0x10131922);
                u.settingsRow(MARGIN, y, b, "导出备份", "JSON", "backupExport", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H, b, "恢复备份", "兼容 v1/v2", "backupImport", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H * 2, b, "清空播放历史", u.lib.history.size() + " 条", "clearHistory", false, true);
                y += DETAIL_ROW_H * 3 + 18f;

                groupHeader(u, "更新与校验", y);
                y += 22f;
                u.glass(MARGIN, y, b, DETAIL_ROW_H * 2, CARD_R, SURFACE_CARD, 0x10131922);
                u.settingsRow(MARGIN, y, b, "在 GitHub 查看更新", "", "updates", true, true);
                u.settingsRow(MARGIN, y + DETAIL_ROW_H, b, "检查本地安装包", "签名与版本", "verifyApp", false, true);
                y += DETAIL_ROW_H * 2 + 24f;

                u.center("ShangyinMusic  " + safe(u.versionLabel, ""), u.w * 0.5f, y + 8f, 12.2f, true, TEXT_SECONDARY, b);
                u.center(safe(u.backupStatusText, "资料库保存在本机"), u.w * 0.5f, y + 30f, 11.6f, false, TEXT_TERTIARY, b);
                break;
        }
    }
}
