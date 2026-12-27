package studio.flow;

import android.content.Context;
import java.io.File;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import studio.flow.Library.Song;

/**
 * 应用私有离线下载缓存管理（与临时流缓存 online_stream_* 分离）。
 * 仅用于保存用户主动触发缓存且平台允许返回的普通完整音频，绝不向音频 CDN 发送 Cookie。
 */
final class StreamCache {
    private static final String DIR = "cached_audio";
    private static final String[] EXTS = {"flac", "mp3", "m4a", "wav", "ogg"};

    private StreamCache() {}

    static File folder(Context ctx) {
        File d = new File(ctx.getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static String baseName(Song s) {
        if (s == null || s.demo()) return "";
        if (s.neteaseId > 0) return "ne_" + s.neteaseId;
        if (s.qqMid != null && !s.qqMid.isEmpty()) return "qq_" + s.qqMid.replaceAll("[^A-Za-z0-9_-]", "");
        return "";
    }

    static File find(Context ctx, Song s) {
        String base = baseName(s);
        if (base.isEmpty()) return null;
        File dir = folder(ctx);
        for (String ext : EXTS) {
            File f = new File(dir, base + "." + ext);
            if (f.isFile() && f.length() > 1024) return f;
        }
        return null;
    }

    static boolean isCached(Context ctx, Song s) {
        return find(ctx, s) != null;
    }

    static String formatExt(File f) {
        if (f == null) return "";
        String n = f.getName().toLowerCase(Locale.ROOT);
        int dot = n.lastIndexOf('.');
        return dot < 0 ? "" : n.substring(dot + 1);
    }

    static File saveFrom(Context ctx, Song s, File tempAudio, String ext) throws Exception {
        String base = baseName(s);
        if (base.isEmpty()) throw new IllegalArgumentException("无法识别曲目编号");
        String safeExt = (ext == null || ext.isEmpty()) ? "mp3" : ext.toLowerCase(Locale.ROOT);
        File dir = folder(ctx);
        File target = new File(dir, base + "." + safeExt);
        File part = new File(dir, base + ".part");
        // 若已有同曲旧档位缓存先保留直至新文件落盘成功
        if (part.exists()) part.delete();
        if (!tempAudio.renameTo(part)) {
            try (java.io.InputStream in = new java.io.FileInputStream(tempAudio);
                 java.io.OutputStream out = new java.io.FileOutputStream(part)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            }
        }
        for (String oldExt : EXTS) {
            if (!oldExt.equals(safeExt)) {
                File old = new File(dir, base + "." + oldExt);
                if (old.isFile()) old.delete();
            }
        }
        if (target.exists()) target.delete();
        if (!part.renameTo(target)) throw new java.io.IOException("写入缓存文件失败");
        return target;
    }

    static long downloadToTemp(Context ctx, String url, int platform, File dest, AtomicBoolean cancelled) throws Exception {
        if (platform == 2) return QqMusic.downloadStream(url, dest);
        return Netease.download(url, "", dest, cancelled);
    }

    static long totalBytes(Context ctx) {
        long sum = 0;
        File[] files = folder(ctx).listFiles();
        if (files != null) for (File f : files) if (f.isFile()) sum += f.length();
        return sum;
    }

    static int clearAll(Context ctx) {
        int removed = 0;
        File[] files = folder(ctx).listFiles();
        if (files != null) {
            for (File f : files) if (f.isFile() && f.delete()) removed++;
        }
        return removed;
    }
}
