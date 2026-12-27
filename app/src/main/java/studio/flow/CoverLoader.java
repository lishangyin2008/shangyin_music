package studio.flow;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import studio.flow.Library.Song;
import studio.flow.auth.AuthManager;
import studio.flow.provider.OnlineTrack;

/**
 * 异步封面缩略图加载器（内存 LRU + 本机磁盘缓存 + 本地内嵌封面懒加载）。
 * 列表中的歌单、在线搜索结果和本地歌曲无需播放即可自动显示封面。
 * 严格遵守离线模式：开启「仅本地离线」后不发起任何网络请求，也不向图片 CDN 发送 Cookie。
 */
final class CoverLoader {
    private static final String UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final int MAX_BYTES = 3 * 1024 * 1024;
    private static final long MAX_DISK_BYTES = 48L * 1024 * 1024;
    private static final LruCache<String, Bitmap> MEMORY = new LruCache<String, Bitmap>(16 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };
    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final Set<Song> LOCAL_IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Context appCtx;
    private static volatile Runnable listener;
    private static boolean notifyQueued;
    private static long lastTrim;

    private CoverLoader() {}

    static void init(Context ctx, Runnable onReady) {
        if (ctx != null) appCtx = ctx.getApplicationContext();
        listener = onReady;
    }

    static void clearFailed() {
        FAILED.clear();
    }

    static Bitmap peek(String url) {
        String key = normalize(url, false);
        if (key.isEmpty()) return null;
        return MEMORY.get(key);
    }

    static Bitmap peekOrLoad(String url, boolean big) {
        String key = normalize(url, big);
        if (key.isEmpty()) return null;
        Bitmap cached = MEMORY.get(key);
        if (cached != null) return cached;
        if (!big) {
            String bigKey = normalize(url, true);
            Bitmap bigger = MEMORY.get(bigKey);
            if (bigger != null) return bigger;
        }
        Context ctx = appCtx;
        if (ctx == null || isOffline(ctx) || FAILED.contains(key)) return null;
        if (!IN_FLIGHT.add(key)) return null;
        POOL.execute(() -> {
            try {
                if (isOffline(ctx)) return;
                Bitmap bm = readDisk(ctx, key, big ? 640 : 280);
                if (bm == null) {
                    byte[] raw = fetch(key);
                    if (raw != null && raw.length > 64) {
                        bm = decode(raw, big ? 640 : 280);
                        if (bm != null) writeDisk(ctx, key, raw);
                    }
                }
                if (bm != null) {
                    MEMORY.put(key, bm);
                    if (big) MEMORY.put(normalize(url, false), bm);
                    scheduleNotify();
                } else {
                    FAILED.add(key);
                }
            } catch (Exception ignored) {
                FAILED.add(key);
            } finally {
                IN_FLIGHT.remove(key);
            }
        });
        return null;
    }

    /** 懒加载资料库歌曲封面：优先本地内嵌图，其次已知 coverUrl，最后按网易云 ID 补齐封面 URL。 */
    static void requestSongCover(Song s) {
        Context ctx = appCtx;
        if (ctx == null || s == null || s.demo() || Files.art.get(s) != null) return;
        if (!s.files.isEmpty()) {
            if (!LOCAL_IN_FLIGHT.add(s)) return;
            final String uri = s.files.get(0).uri;
            POOL.execute(() -> {
                try {
                    if (uri != null && uri.startsWith("content://")) {
                        Files.loadCover(ctx, s, uri);
                        if (Files.art.get(s) != null) scheduleNotify();
                    }
                } finally {
                    LOCAL_IN_FLIGHT.remove(s);
                }
            });
            return;
        }
        if (isOffline(ctx)) return;
        if (s.coverUrl != null && !s.coverUrl.isEmpty()) {
            Bitmap bm = peekOrLoad(s.coverUrl, false);
            if (bm != null) {
                Files.art.put(s, bm);
            }
            return;
        }
        if (s.neteaseId > 0) {
            final String flag = "ne-meta:" + s.neteaseId;
            if (FAILED.contains(flag) || !IN_FLIGHT.add(flag)) return;
            POOL.execute(() -> {
                try {
                    if (isOffline(ctx)) return;
                    String cookie = AuthManager.get(ctx).cookie(OnlineTrack.Platform.NETEASE);
                    String url = Netease.fetchTrackCover(s.neteaseId, cookie);
                    if (url != null && !url.isEmpty()) {
                        s.coverUrl = normalize(url, false);
                        Bitmap bm = peekOrLoad(s.coverUrl, false);
                        if (bm != null) Files.art.put(s, bm);
                        scheduleNotify();
                    } else {
                        FAILED.add(flag);
                    }
                } catch (Exception ignored) {
                    FAILED.add(flag);
                } finally {
                    IN_FLIGHT.remove(flag);
                }
            });
        }
    }

    static String normalize(String raw, boolean big) {
        if (raw == null) return "";
        String url = raw.trim();
        if (url.isEmpty()) return "";
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        if (!url.startsWith("https://")) return "";
        // 网易云图片 CDN 支持 param 参数裁剪，缩略图与大图分开按需拉取，省流量省内存
        if ((url.contains(".music.126.net/") || url.contains("music.126.net/")) && !url.contains("?param=")) {
            int sz = big ? 640 : 240;
            url = url + (url.contains("?") ? "&" : "?") + "param=" + sz + "y" + sz;
        }
        return url;
    }

    private static boolean isOffline(Context ctx) {
        return Prefs.get(ctx).globalSourceOrder == 3;
    }

    private static void scheduleNotify() {
        MAIN.post(() -> {
            if (notifyQueued) return;
            notifyQueued = true;
            MAIN.postDelayed(() -> {
                notifyQueued = false;
                Runnable cb = listener;
                if (cb != null) cb.run();
            }, 64);
        });
    }

    private static byte[] fetch(String url) throws Exception {
        String current = url;
        for (int hops = 0; hops < 4; hops++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            try {
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setInstanceFollowRedirects(false);
                conn.setUseCaches(false);
                conn.setRequestProperty("User-Agent", UA);
                if (current.contains("qq.com") || current.contains("gtimg.cn")) {
                    conn.setRequestProperty("Referer", "https://y.qq.com/");
                } else {
                    conn.setRequestProperty("Referer", "https://music.163.com/");
                }
                int code = conn.getResponseCode();
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String loc = conn.getHeaderField("Location");
                    if (loc == null || loc.trim().isEmpty()) return null;
                    URL next = new URL(new URL(current), loc.trim());
                    String ns = next.toString();
                    current = ns.startsWith("http://") ? "https://" + ns.substring(7) : ns;
                    continue;
                }
                if (code != 200) return null;
                try (InputStream in = conn.getInputStream(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > MAX_BYTES) return null;
                    }
                    return out.toByteArray();
                }
            } finally {
                conn.disconnect();
            }
        }
        return null;
    }

    private static Bitmap decode(byte[] raw, int maxSide) {
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(raw, 0, raw.length, op);
        if (op.outWidth <= 0 || op.outHeight <= 0) return null;
        op.inJustDecodeBounds = false;
        op.inSampleSize = 1;
        while (Math.max(op.outWidth, op.outHeight) / op.inSampleSize > maxSide) op.inSampleSize *= 2;
        return BitmapFactory.decodeByteArray(raw, 0, raw.length, op);
    }

    private static File diskDir(Context ctx) {
        File dir = new File(ctx.getCacheDir(), "covers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private static File diskFile(Context ctx, String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(32);
            for (int i = 0; i < 16; i++) sb.append(String.format("%02x", digest[i] & 255));
            return new File(diskDir(ctx), sb + ".img");
        } catch (Exception e) {
            return new File(diskDir(ctx), Integer.toHexString(key.hashCode()) + ".img");
        }
    }

    private static Bitmap readDisk(Context ctx, String key, int maxSide) {
        File f = diskFile(ctx, key);
        if (!f.isFile() || f.length() < 64 || f.length() > MAX_BYTES) return null;
        try (InputStream in = new FileInputStream(f); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            f.setLastModified(System.currentTimeMillis());
            return decode(out.toByteArray(), maxSide);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void writeDisk(Context ctx, String key, byte[] raw) {
        File f = diskFile(ctx, key);
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(raw);
        } catch (Exception e) {
            tmp.delete();
            return;
        }
        if (!tmp.renameTo(f)) tmp.delete();
        long now = System.currentTimeMillis();
        if (now - lastTrim > 60_000L) {
            lastTrim = now;
            trimDisk(diskDir(ctx));
        }
    }

    private static void trimDisk(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        long total = 0;
        for (File f : files) if (f.isFile()) total += f.length();
        if (total <= MAX_DISK_BYTES) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (File f : files) {
            if (total <= MAX_DISK_BYTES * 3 / 4) break;
            if (f.isFile()) {
                long len = f.length();
                if (f.delete()) total -= len;
            }
        }
    }
}
