package studio.flow;

import android.graphics.Bitmap;
import android.util.LruCache;

/**
 * 真实封面像素取色与低分辨率预模糊缓存（彻底消除按歌名哈希变紫的问题）。
 */
public final class CoverPaletteCache {
    public static final class Result {
        public final int ambient;
        public final int accent;
        public final int glow;
        public final Bitmap softBackdrop;
        Result(int ambient, int accent, int glow, Bitmap softBackdrop) {
            this.ambient = ambient;
            this.accent = accent;
            this.glow = glow;
            this.softBackdrop = softBackdrop;
        }
    }

    public static final Result NEUTRAL = new Result(0xff0d0e12, Theme.SILVER, 0xff26272e, null);

    private static final LruCache<String, Result> CACHE = new LruCache<>(32);

    private CoverPaletteCache() {}

    public static Result get(String key, Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return NEUTRAL;
        String ck = (key == null ? "" : key) + "@" + bitmap.getWidth() + "x" + bitmap.getHeight() + ":" + System.identityHashCode(bitmap);
        Result hit = CACHE.get(ck);
        if (hit != null) return hit;
        try {
            // 下采样至 16×16 提取真实主色系（耗时 < 1ms，纯黑封面严格输出中性深灰）
            Bitmap small = Bitmap.createScaledBitmap(bitmap, 16, 16, true);
            int[] pixels = new int[256];
            small.getPixels(pixels, 0, 16, 0, 0, 16, 16);
            if (small != bitmap) small.recycle();
            PerceptualPalette.Swatch sw = PerceptualPalette.fromPixels(pixels);
            // 同时生成 24×24 柔和预模糊图，供 API 28–30 降级使用
            Bitmap blurred = softBlur(bitmap);
            Result res = new Result(sw.ambient, sw.accent, sw.glow, blurred);
            CACHE.put(ck, res);
            return res;
        } catch (RuntimeException e) {
            return NEUTRAL;
        }
    }

    private static Bitmap softBlur(Bitmap src) {
        try {
            Bitmap tiny = Bitmap.createScaledBitmap(src, 24, 24, true);
            int w = tiny.getWidth(), h = tiny.getHeight();
            int[] pix = new int[w * h];
            int[] out = new int[w * h];
            tiny.getPixels(pix, 0, w, 0, 0, w, h);
            // 两遍 3×3 盒式模糊，避免硬块
            for (int pass = 0; pass < 2; pass++) {
                int[] in = pass == 0 ? pix : out;
                int[] dst = pass == 0 ? out : pix;
                for (int y = 0; y < h; y++) {
                    for (int x = 0; x < w; x++) {
                        int r = 0, g = 0, b = 0, cnt = 0;
                        for (int dy = -1; dy <= 1; dy++) {
                            int ny = Math.max(0, Math.min(h - 1, y + dy));
                            for (int dx = -1; dx <= 1; dx++) {
                                int nx = Math.max(0, Math.min(w - 1, x + dx));
                                int c = in[ny * w + nx];
                                r += (c >>> 16) & 255;
                                g += (c >>> 8) & 255;
                                b += c & 255;
                                cnt++;
                            }
                        }
                        dst[y * w + x] = 0xff000000 | ((r / cnt) << 16) | ((g / cnt) << 8) | (b / cnt);
                    }
                }
            }
            Bitmap result = Bitmap.createBitmap(pix, w, h, Bitmap.Config.ARGB_8888);
            if (tiny != src) tiny.recycle();
            return result;
        } catch (RuntimeException e) {
            return null;
        }
    }
}
