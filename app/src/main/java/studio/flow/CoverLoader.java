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
    private static final LruCache<String, Bitmap> MEMORY = new LruCache<String, Bitmap>(8 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) {
            return Math.max(1, value.getByteCount() / 1024);
        }
    };
    // Keep small row thumbnails independent of large player art. Avoid evicting
    // a full viewport whenever high-resolution images arrive during a scroll.
    private static final LruCache<String,Bitmap> LARGE=new LruCache<String,Bitmap>(8*1024){
        @Override protected int sizeOf(String key,Bitmap b){return Math.max(1,b.getByteCount()/1024);}
    };
    private static final Set<String> IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final Set<Song> LOCAL_IN_FLIGHT = ConcurrentHashMap.newKeySet();
    private static final LruCache<String,Long> FAILED=new LruCache<>(512);
    private static final LruCache<Song,Boolean> EMPTY=new LruCache<>(256);
    private static final java.util.Map<Bitmap,PerceptualPalette.Swatch> COLORS=java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.concurrent.ThreadPoolExecutor POOL=new java.util.concurrent.ThreadPoolExecutor(
        3,3,30,java.util.concurrent.TimeUnit.SECONDS,new java.util.concurrent.ArrayBlockingQueue<>(42));
    private static boolean offer(Runnable job){
        try{POOL.execute(NetworkGate.scoped(job));return true;}
        catch(java.util.concurrent.RejectedExecutionException e){return false;}
    }
    private static boolean failed(String key){
        Long t=FAILED.get(key);return t!=null&&android.os.SystemClock.elapsedRealtime()<t;
    }
    private static void fail(String key){FAILED.put(key,android.os.SystemClock.elapsedRealtime()+30000);}
    static void detach(Runnable owner){if(owner==listener)listener=null;}
    static PerceptualPalette.Swatch palette(Song song) {
        if (song.art >= 0) return null;
        Bitmap bitmap = Files.art.get(song);
        return bitmap == null ? null : COLORS.get(bitmap);
    }

    // Decode workers only. Sample the same centre crop as the cover, never a full-size copy.
    static void sample(Bitmap b) {
        int grid = PerceptualPalette.GRID;
        int side = Math.min(b.getWidth(), b.getHeight());
        int left = (b.getWidth() - side) / 2, top = (b.getHeight() - side) / 2;
        int[] pixels = new int[grid * grid];
        for (int y = 0; y < grid; y++) for (int x = 0; x < grid; x++)
            pixels[y * grid + x] = b.getPixel(left + (2*x+1)*side/(2*grid), top + (2*y+1)*side/(2*grid));
        COLORS.put(b, PerceptualPalette.fromPixels(pixels));
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Context appCtx;
    private static volatile Runnable listener;
    private static boolean notifyQueued;
    private static final java.util.concurrent.atomic.AtomicLong lastTrim=new java.util.concurrent.atomic.AtomicLong();
    private static final LruCache<String,String> thumbUrls=new LruCache<>(384);
    private static final LruCache<String,String> fullUrls=new LruCache<>(96);

    private CoverLoader() {}

    static void init(Context ctx, Runnable onReady) {
        if (ctx != null) appCtx = ctx.getApplicationContext();
        listener = onReady;
    }

    static void clearFailed() {
        FAILED.evictAll();
    }

    static Bitmap peek(String url) {
        String key = normalize(url, false);
        if (key.isEmpty()) return null;
        return MEMORY.get(key);
    }

    static Bitmap peekOrLoad(String url, boolean big) {
        String key = normalize(url, big);
        if (key.isEmpty()) return null;
        LruCache<String,Bitmap> tier=big?LARGE:MEMORY;
        Bitmap cached=tier.get(key);
        if(cached!=null)return cached;
        Bitmap fallback=big?MEMORY.get(normalize(url,false)):LARGE.get(normalize(url,true));
        if(!big&&fallback!=null)return fallback;
        Context ctx=appCtx;
        String task=big?"large:"+key:key;
        if(ctx==null||failed(task)||!IN_FLIGHT.add(task))return fallback;
        if(!offer(() -> {
            try {
                if(tier.get(key)!=null)return;
                Bitmap bm = readDisk(ctx, key, big ? 640 : 240);
                if (bm == null&&!isOffline(ctx)) {
                    byte[] raw = fetch(key);
                    if (raw != null && raw.length > 64) {
                        bm = decode(raw, big ? 640 : 240);
                        if (bm != null) writeDisk(ctx, key, raw);
                    }
                }
                if (bm != null) {
                    sample(bm);tier.put(key,bm);
                    scheduleNotify();
                } else {
                    if(!isOffline(ctx))fail(task);
                }
            } catch (Exception error) {
                if (!isOffline(ctx)) {
                    Diagnostics.PROCESS.failure(Diagnostics.Site.COVER, error);
                    fail(task);
                }
            } finally {
                IN_FLIGHT.remove(task);
            }
        }))IN_FLIGHT.remove(task);
        return fallback;
    }

    /** 懒加载资料库歌曲封面：优先本地内嵌图，其次已知 coverUrl，最后按网易云 ID 补齐封面 URL。 */
    static void requestSongCover(Song s) {
        Context ctx = appCtx;
        if (ctx == null || s == null || s.demo() || Files.art.get(s) != null) return;
        if (!s.files.isEmpty()&&EMPTY.get(s)==null) {
            if (!LOCAL_IN_FLIGHT.add(s)) return;
            final String uri = s.files.get(0).uri;
            if(!offer(() -> {
                try {
                    if (uri != null && uri.startsWith("content://")) {
                        Files.loadCover(ctx, s, uri);
                        Bitmap local=Files.art.get(s);
                        if(local==null)EMPTY.put(s,true);
                        scheduleNotify();
                    }else EMPTY.put(s,true);
                } finally {
                    LOCAL_IN_FLIGHT.remove(s);
                }
            }))LOCAL_IN_FLIGHT.remove(s);
            return;
        }
        if (s.coverUrl != null && !s.coverUrl.isEmpty()) {
            Bitmap bm = peekOrLoad(s.coverUrl, false);
            if (bm != null) {
                Files.art.put(s, bm);
            }
            return;
        }
        if (s.neteaseId > 0&&!isOffline(ctx)) {
            final String flag = "ne-meta:" + s.neteaseId;
            if (failed(flag) || !IN_FLIGHT.add(flag)) return;
            if(!offer(() -> {
                try {
                    if (isOffline(ctx)) return;
                    String cookie = AuthManager.get(ctx).cookie(OnlineTrack.Platform.NETEASE);
                    String url = Netease.fetchTrackCover(s.neteaseId, cookie);
                    if (url != null && !url.isEmpty()) {
                        s.coverUrl = url;
                        Bitmap bm = peekOrLoad(s.coverUrl, false);
                        if (bm != null) Files.art.put(s, bm);
                        scheduleNotify();
                    } else {
                        fail(flag);
                    }
                } catch (Exception error) {
                    if (!isOffline(ctx)) Diagnostics.PROCESS.failure(Diagnostics.Site.COVER, error);
                    fail(flag);
                } finally {
                    IN_FLIGHT.remove(flag);
                }
            }))IN_FLIGHT.remove(flag);
        }
    }

    static String normalize(String raw, boolean big) {
        if (raw == null) return "";
        LruCache<String,String> urls=big?fullUrls:thumbUrls;
        String known=urls.get(raw);
        if(known!=null)return known;
        String url = raw.trim();
        if (url.isEmpty()) return "";
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        if (!url.startsWith("https://")) return "";
        // 网易云图片 CDN 支持 param 参数裁剪，缩略图与大图分开按需拉取，省流量省内存
        if ((url.contains(".music.126.net/") || url.contains("music.126.net/")) && !url.contains("param=")) {
            int sz = big ? 640 : 240;
            url = url + (url.contains("?") ? "&" : "?") + "param=" + sz + "y" + sz;
        }
        if(raw.length()<=2048)urls.put(raw,url);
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
                NetworkGate.register(conn);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setInstanceFollowRedirects(false);
                conn.setUseCaches(false);
                conn.setRequestProperty("User-Agent", UA);
                if (current.contains("qq.com") || current.contains("gtimg.cn") || current.contains("qpic.cn") || current.contains("gtimg.com")) {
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
                        NetworkGate.check();out.write(buf, 0, n);
                        if (out.size() > MAX_BYTES) return null;
                    }
                    return out.toByteArray();
                }
            } finally {
                NetworkGate.release(conn);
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
            for (int i = 0; i < 16; i++) {
                sb.append(Character.forDigit((digest[i]&255)>>>4,16));
                sb.append(Character.forDigit(digest[i]&15,16));
            }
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
            long now = System.currentTimeMillis();
            if (now - f.lastModified() > 3_600_000L) f.setLastModified(now);
            return decode(out.toByteArray(), maxSide);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void writeDisk(Context ctx, String key, byte[] raw) {
        File f = diskFile(ctx, key);
        File tmp = new File(f.getParentFile(), f.getName() + "." + Thread.currentThread().getId()+".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(raw);
        } catch (Exception e) {
            tmp.delete();
            return;
        }
        if (!tmp.renameTo(f)) tmp.delete();
        long now = System.currentTimeMillis();
        long prev=lastTrim.get();
        if (now - prev > 60_000L&&lastTrim.compareAndSet(prev,now)) {
            trimDisk(diskDir(ctx));
        }
    }

    private static void trimDisk(File dir) {
        File[] files = dir.listFiles((folder,name)->name.endsWith(".img"));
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
