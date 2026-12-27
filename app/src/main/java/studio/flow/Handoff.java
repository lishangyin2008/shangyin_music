package studio.flow;

import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.net.Uri;
import java.io.File;
import java.io.FileInputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import studio.flow.Library.*;
import studio.flow.provider.*;
import studio.flow.auth.AuthManager;

/** Single owner of the standby decoder. Only the main looper may adopt it. */
final class Handoff {
    private static final String STREAM_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private final Playback host;
    private final ExecutorService resolver = Executors.newFixedThreadPool(2);
    private Future<?> work;
    private AtomicBoolean activeCancel = new AtomicBoolean(false);
    private MediaPlayer standby;
    private FileInputStream standbyFd;
    private long generation;
    private int nextId = -1;
    private long nextQueue;
    private Runnable timeout;
    private boolean hot;
    private Song song;
    private ArrayDeque<QualityPlan.Choice> plan;
    private int desired;
    private boolean preloading;
    private long deadline;
    volatile String lastError = "";
    private final Map<Integer, MusicProvider.StreamSource> resolved = new HashMap<>();

    Handoff(Playback p) { host = p; }
    void close() { cancel(); resolver.shutdownNow(); }

    void cancel() {
        generation++;
        activeCancel.set(true);
        if (timeout != null) { host.main.removeCallbacks(timeout); timeout = null; }
        if (work != null) { work.cancel(true); work = null; }
        if (nextId != -1 && host.player != null) {
            try { host.player.setNextMediaPlayer(null); } catch (Exception ignored) {}
        }
        nextId = -1; preloading = false;
        if (standby != null) { try { standby.release(); } catch (Exception ignored) {} standby = null; }
        closeFd();
        host.switching = false;
    }

    private void closeFd() {
        if (standbyFd != null) {
            try { standbyFd.close(); } catch (Exception ignored) {}
            standbyFd = null;
        }
    }

    void begin(boolean swap) {
        cancel();
        hot = swap;
        lastError = "";
        deadline = android.os.SystemClock.elapsedRealtime() + 36000;
        resolved.clear();
        song = host.lib.now();
        desired = host.lib.prefer;
        ArrayList<QualityPlan.Choice> list = new ArrayList<>(QualityPlan.options(host.lib, song, Prefs.get(host).globalSourceOrder));
        // 若存在用户已主动缓存的离线完整音频，作为本地高优先级候选（即使处于仅本地离线模式也直接可播）
        File cached = StreamCache.find(host, song);
        if (cached != null && !song.demo()) {
            QualityPlan.Choice cacheChoice = new QualityPlan.Choice(-100, 0, extTier(StreamCache.formatExt(cached)));
            if (Prefs.get(host).globalSourceOrder == 3 || song.preferredSource == Library.LOCAL || song.files.isEmpty()) {
                list.add(0, cacheChoice);
            } else {
                list.add(cacheChoice);
            }
        }
        plan = new ArrayDeque<>(list);
        host.switching = hot;
        advance();
    }

    private static int extTier(String ext) {
        if ("flac".equals(ext) || "alac".equals(ext) || "wav".equals(ext)) return 2;
        return 1;
    }

    private void advance() {
        final boolean swap = hot;
        cancel();
        host.switching = swap;
        if (host.lib.now() != song) { host.switching = false; return; }
        if (plan.isEmpty()) {
            host.switching = false;
            if (swap && host.ready) { host.changedQuality(false); return; }
            host.unavailable(); return;
        }
        QualityPlan.Choice c = plan.remove();
        final long g = generation;
        if (c.provider == 0) {
            if (c.index == -100) {
                File cached = StreamCache.find(host, song);
                if (cached == null) { retry(g); return; }
                String ext = StreamCache.formatExt(cached).toUpperCase(Locale.ROOT);
                prepareLocalFile(g, c, cached, "本地缓存", ext.isEmpty() ? "音频" : ext, extTier(StreamCache.formatExt(cached)));
                return;
            }
            if (swap && !host.online && host.lib.activeFile == c.index && host.ready) {
                host.switching = false; host.changedQuality(true); return;
            }
            FileRef f = song.fileAt(c.index);
            if (f == null) { retry(g); return; }
            prepare(g, c, null, song.demo() ? "内置试听" : "本地", f.details(), QualityPlan.tier(f), false);
            return;
        }
        if (Prefs.get(host).globalSourceOrder == 3) { retry(g); return; }
        final MusicProvider provider = c.provider == 2 ? QqMusic.provider() : Netease.provider();
        final String auth = AuthManager.get(host).cookie(provider.platform());
        final OnlineTrack track = new OnlineTrack();
        track.title = song.name; track.artist = song.artist; track.album = song.album; track.durationMs = song.time;
        track.neteaseId = song.neteaseId; track.qqMid = song.qqMid;
        if (!swap) host.activeSourceLabel = "正在连接 " + provider.displayName();
        host.refresh();
        MusicProvider.StreamSource cached = resolved.get(c.provider * 10 + c.quality);
        if (cached != null) { accept(g, c, provider, cached); return; }
        if (android.os.SystemClock.elapsedRealtime() >= deadline) {
            if (lastError.isEmpty()) lastError = "连接超时，请稍后重试";
            retry(g); return;
        }
        limit(g, 12000);
        work = resolver.submit(() -> {
            try {
                DownloadOptions.Quality q = DownloadOptions.Quality.values()[Math.max(0, Math.min(3, c.quality))];
                final MusicProvider.StreamSource s;
                if (c.provider == 1) {
                    Netease.Track nt = new Netease.Track();
                    nt.id = track.neteaseId; nt.name = track.title;
                    Netease.Source ns = Netease.resolveForPlayback(nt, auth, q);
                    s = new MusicProvider.StreamSource(ns.url, ns.level, ns.type, ns.br, ns.fellBack);
                } else {
                    s = provider.resolve(track, auth, q.apiLevel, c.quality > 1 ? "flac" : "mp3");
                }
                host.main.post(() -> {
                    if (g != generation) return;
                    if (s == null || !s.url.startsWith("https://") || Prefs.get(host).globalSourceOrder == 3) {
                        retry(g); return;
                    }
                    accept(g, c, provider, s);
                });
            } catch (Exception e) {
                String msg = e.getMessage();
                if (msg != null && !msg.trim().isEmpty()) {
                    lastError = provider.displayName() + "：" + msg.trim();
                } else if (lastError.isEmpty()) {
                    lastError = provider.displayName() + "：暂无法获取音源";
                }
                retry(g);
            }
        });
    }

    private void accept(long g, QualityPlan.Choice c, MusicProvider provider, MusicProvider.StreamSource s) {
        int actual = QualityPlan.tier(s);
        // 仅当后续计划里确实还存在更匹配的更高档本地/他家候选时才暂存等待，绝不丢弃唯一可用的 128k 音源！
        if (actual < c.quality && hasBetterTierPending(actual)) {
            int slot = actual > 0 ? actual : 0;
            resolved.put(c.provider * 10 + slot, s);
            retry(g); return;
        }
        String description = s.ext.toUpperCase(Locale.ROOT) + (s.br > 0 ? " · " + s.br / 1000 + " kbps" : "");
        prepare(g, c, s, provider.displayName(), description, actual, false);
    }

    private boolean hasBetterTierPending(int actual) {
        for (QualityPlan.Choice other : plan) {
            if (other.provider == 0 && other.quality > actual) return true;
        }
        return false;
    }

    private void limit(long g, int ms) {
        if (timeout != null) host.main.removeCallbacks(timeout);
        timeout = () -> {
            if (g == generation) {
                if (lastError.isEmpty()) lastError = "连接超时，请检查网络";
                advance();
            }
        };
        host.main.postDelayed(timeout, ms);
    }

    private void retry(long g) { host.main.post(() -> { if (g == generation) advance(); }); }

    private Map<String, String> streamHeaders(int providerId) {
        HashMap<String, String> headers = new HashMap<>();
        headers.put("User-Agent", STREAM_UA);
        headers.put("Referer", providerId == 2 ? "https://y.qq.com/" : "https://music.163.com/");
        // 绝不把账号 Cookie 发给第三方音频 CDN
        return headers;
    }

    private void localData(MediaPlayer p, Song s, int index) throws Exception {
        String file = s.files.get(index).uri;
        if (s.demo()) {
            try (AssetFileDescriptor afd = host.getAssets().openFd(file.substring(6))) {
                p.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            }
        } else if (file.startsWith("content://")) {
            p.setDataSource(host, Uri.parse(file));
        } else {
            throw new java.io.IOException();
        }
    }

    private void prepareLocalFile(long g, QualityPlan.Choice c, File file, String label, String details, int tier) {
        if (g != generation) return;
        limit(g, 12000);
        try {
            closeFd();
            final MediaPlayer p = new MediaPlayer();
            standby = p;
            p.setAudioAttributes(host.attrs);
            p.setOnErrorListener((m, a, b) -> { if (g == generation && m == standby) retry(g); return true; });
            p.setOnPreparedListener(m -> onPrepared(g, m, c, null, label, details, tier, true));
            standbyFd = new FileInputStream(file);
            p.setDataSource(standbyFd.getFD());
            p.prepareAsync();
        } catch (Exception e) {
            retry(g);
        }
    }

    private void prepare(long g, QualityPlan.Choice c, MusicProvider.StreamSource source, String label, String details, int tier, boolean fromFallbackCache) {
        if (g != generation) return;
        limit(g, source == null ? 10000 : 18000);
        try {
            final MediaPlayer p = new MediaPlayer();
            standby = p;
            p.setAudioAttributes(host.attrs);
            p.setOnErrorListener((m, a, b) -> {
                if (g == generation && m == standby) {
                    if (source != null && !fromFallbackCache) {
                        fallbackCacheAndPlay(g, c, source, label, details, tier);
                    } else {
                        if (lastError.isEmpty()) lastError = label + "：音频流解码失败";
                        retry(g);
                    }
                }
                return true;
            });
            p.setOnPreparedListener(m -> onPrepared(g, m, c, source, label, details, tier, fromFallbackCache));
            if (source == null) {
                localData(p, song, c.index);
            } else {
                p.setDataSource(host, Uri.parse(source.url), streamHeaders(c.provider));
            }
            p.prepareAsync();
        } catch (Exception e) {
            if (source != null && !fromFallbackCache) {
                fallbackCacheAndPlay(g, c, source, label, details, tier);
            } else {
                if (lastError.isEmpty()) lastError = label + "：无法打开音频流";
                retry(g);
            }
        }
    }

    /** 直链流式 prepare 失败时，带 UA/Referer（零 Cookie）拉取到临时缓存文件后以本地 FD 播放。 */
    private void fallbackCacheAndPlay(long g, QualityPlan.Choice c, MusicProvider.StreamSource source,
                                      String label, String details, int tier) {
        if (g != generation || Prefs.get(host).globalSourceOrder == 3) { retry(g); return; }
        if (standby != null) { try { standby.release(); } catch (Exception ignored) {} standby = null; }
        closeFd();
        if (!hot) { host.activeSourceLabel = "正在缓冲 " + label; host.refresh(); }
        limit(g, 24000);
        final AtomicBoolean cancelFlag = new AtomicBoolean(false);
        activeCancel = cancelFlag;
        final String ext = (source.ext == null || source.ext.isEmpty()) ? "mp3" : source.ext.toLowerCase(Locale.ROOT);
        final File temp = new File(host.getCacheDir(), "online_stream_" + c.provider + "_" + Math.abs(source.url.hashCode()) + "." + ext);
        work = resolver.submit(() -> {
            try {
                if (!temp.isFile() || temp.length() < 4096) {
                    StreamCache.downloadToTemp(host, source.url, c.provider, temp, cancelFlag);
                }
                if (cancelFlag.get() || g != generation) return;
                host.main.post(() -> {
                    if (g != generation || cancelFlag.get()) return;
                    trimTempStreamCache(temp);
                    prepareLocalFile(g, c, temp, label + " · 缓存流", details, tier);
                });
            } catch (Exception e) {
                temp.delete();
                if (!cancelFlag.get()) {
                    if (lastError.isEmpty()) lastError = label + "：流媒体缓冲失败";
                    retry(g);
                }
            }
        });
    }

    private void trimTempStreamCache(File keep) {
        File[] files = host.getCacheDir().listFiles();
        if (files == null) return;
        long total = 0;
        ArrayList<File> list = new ArrayList<>();
        for (File f : files) {
            if (f.isFile() && f.getName().startsWith("online_stream_")) {
                total += f.length();
                if (!f.equals(keep)) list.add(f);
            }
        }
        if (total <= 64L * 1024 * 1024) return;
        list.sort(Comparator.comparingLong(File::lastModified));
        for (File f : list) {
            if (total <= 40L * 1024 * 1024) break;
            long len = f.length();
            if (f.delete()) total -= len;
        }
    }

    private void onPrepared(long g, MediaPlayer m, QualityPlan.Choice c, MusicProvider.StreamSource source,
                            String label, String details, int tier, boolean fromCache) {
        if (g != generation || standby != m) return;
        try {
            int duration = m.getDuration();
            if (duration <= 0) { retry(g); return; }
            // 仅拦截真正的短试听片段（30s/45s 预览），允许正常版本间 4–6 秒元数据偏差
            if (source != null && ((duration <= 46000 && song.time >= 65000) || (song.time >= 60000 && duration < song.time * 0.55f))) {
                lastError = label + "：仅返回试听片段";
                retry(g); return;
            }
            if (hot && host.duration() > 0 && Math.abs(duration - host.duration()) > 4500) {
                retry(g); return;
            }
            for (MediaPlayer.TrackInfo info : m.getTrackInfo()) {
                if (info.getTrackType() == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO) {
                    align(g, m, c, label, details, tier, 0); return;
                }
            }
            retry(g);
        } catch (RuntimeException e) {
            retry(g);
        }
    }

    private void align(long g, MediaPlayer mp, QualityPlan.Choice c, String label, String details, int tier, int tries) {
        if (g != generation || standby != mp) return;
        try {
            int target = Math.max(0, Math.min(mp.getDuration() - 1, hot ? host.pos() : host.pendingSeek));
            int curPos = mp.getCurrentPosition();
            if (target == 0 && curPos <= 350) {
                // 起播 0 点无需对网络流强制 seek，减少假失败
            } else if (tries >= 3 && Math.abs(curPos - target) > 650) {
                retry(g); return;
            } else if (tries < 3 && Math.abs(curPos - target) > (tries == 0 ? 15 : 180)) {
                mp.setOnSeekCompleteListener(m -> align(g, m, c, label, details, tier, tries + 1));
                mp.seekTo(target, MediaPlayer.SEEK_CLOSEST); return;
            }
            if (c.provider != 0 && Prefs.get(host).globalSourceOrder == 3) { retry(g); return; }
            mp.setOnSeekCompleteListener(null);
            standby = null;
            boolean wasHot = hot;
            FileInputStream fdKeep = standbyFd;
            standbyFd = null;
            cancel();
            host.adopt(mp, c, label, details, tier, wasHot, false);
            if (fdKeep != null) host.attachFd(fdKeep);
        } catch (RuntimeException e) {
            retry(g);
        }
    }

    void recover() { hot = false; deadline = android.os.SystemClock.elapsedRealtime() + 24000; advance(); }

    void preload() {
        Library l = host.lib;
        if (preloading || host.switching || !host.ready || !host.playing || !host.rack.profile.gapless || l.mode != 0 || l.queue.size() < 2) return;
        int id = l.adjacent(1);
        Song next = l.songs.get(id);
        List<QualityPlan.Choice> choices = QualityPlan.options(l, next, Prefs.get(host).globalSourceOrder);
        if (choices.isEmpty() || choices.get(0).provider != 0) return;
        cancel(); long g = generation;
        nextId = id; preloading = true; nextQueue = l.queueVersion;
        int file = choices.get(0).index;
        try {
            final MediaPlayer p = new MediaPlayer(); standby = p;
            p.setAudioSessionId(host.player.getAudioSessionId());
            p.setAudioAttributes(host.attrs); host.rack.volume(p, host.duck);
            p.setOnErrorListener((m, a, b) -> { if (g == generation) cancel(); return true; });
            p.setOnPreparedListener(m -> {
                if (g != generation || m != standby) return;
                try {
                    if (!host.playing || l.mode != 0 || l.queueVersion != nextQueue) { cancel(); return; }
                    host.player.setNextMediaPlayer(m);
                    nextFile = file;
                } catch (Exception e) { cancel(); }
            });
            nextFile = -1; localData(p, next, file); p.prepareAsync();
        } catch (Exception ignored) { cancel(); }
    }

    private int nextFile = -1;
    boolean takeNext() {
        Library l = host.lib;
        if (nextId < 0 || standby == null || nextFile < 0 || l.queueVersion != nextQueue || l.mode != 0 || l.adjacent(1) != nextId) return false;
        MediaPlayer p = standby; standby = null;
        int id = nextId; nextId = -1; generation++; preloading = false; resolved.clear();
        l.current = id; host.pendingSeek = 0; host.trackMetadata(id);
        song = l.now(); desired = l.prefer; plan = new ArrayDeque<>(QualityPlan.options(l, song, Prefs.get(host).globalSourceOrder));
        QualityPlan.Choice choice = plan.remove();
        FileRef f = l.now().files.get(nextFile);
        host.adopt(p, choice, l.now().demo() ? "内置试听" : "本地", f.details(), QualityPlan.tier(f), false, true);
        return true;
    }
}
