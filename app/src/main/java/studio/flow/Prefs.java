package studio.flow;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 统一应用设置与下载队列持久化（仅存非敏感偏好，账号凭证仍由 AuthManager + Keystore 隔离管理）。
 */
final class Prefs {
    private static final String NAME = "shangyin-prefs";
    private static Prefs instance;

    private final SharedPreferences sp;
    int accentMode;
    boolean hapticsEnabled;
    boolean autoSyncPlaylists;
    volatile int globalSourceOrder; // 0=自动(本地→网易→QQ), 1=网易云优先, 2=QQ优先, 3=仅本地
    int artistBioPriority; // 0=网易云优先, 1=QQ 音乐优先
    int backdropMode; // 0=放大模糊封面, 1=封面真实色系渐变, 2=极简纯黑
    String homeModules = "hero_deck,continue_listen,vinyl_shelf,recommend,calendar,quick_tools";
    String defaultQualityKey;
    String defaultFormatKey;
    final DownloadQueue downloadQueue = new DownloadQueue();

    private Prefs(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(NAME, Context.MODE_PRIVATE);
        accentMode = sp.getInt("accentMode", Theme.ACCENT_COVER);
        hapticsEnabled = sp.getBoolean("haptics", true);
        autoSyncPlaylists = sp.getBoolean("autoSyncPlaylists", true);
        globalSourceOrder = sp.getInt("globalSourceOrder", 0);
        artistBioPriority = sp.getInt("artistBioPriority", 0);
        backdropMode = sp.getInt("backdropMode", 0);
        homeModules = sp.getString("homeModules", "hero_deck,continue_listen,vinyl_shelf,recommend,calendar,quick_tools");
        defaultQualityKey = sp.getString("defaultQuality", "exhigh");
        defaultFormatKey = sp.getString("defaultFormat", "original");
        NetworkGate.offline(globalSourceOrder==3);
        loadQueueJson(sp.getString("downloadQueue", ""));
    }

    static synchronized Prefs get(Context ctx) {
        if (instance == null) instance = new Prefs(ctx);
        return instance;
    }

    void save() {
        sp.edit()
            .putInt("accentMode", accentMode)
            .putBoolean("haptics", hapticsEnabled)
            .putBoolean("autoSyncPlaylists", autoSyncPlaylists)
            .putInt("globalSourceOrder", globalSourceOrder)
            .putInt("artistBioPriority", artistBioPriority)
            .putInt("backdropMode", backdropMode)
            .putString("homeModules", homeModules)
            .putString("defaultQuality", defaultQualityKey)
            .putString("defaultFormat", defaultFormatKey)
            .putString("downloadQueue", queueToJson())
            .apply();
    }

    synchronized void saveQueue() {
        sp.edit().putString("downloadQueue", queueToJson()).apply();
    }

    private String queueToJson() {
        JSONObject root = new JSONObject();
        try {
            root.put("pausedAll", downloadQueue.isPausedAll());
            JSONArray arr = new JSONArray();
            for (DownloadQueue.Task t : downloadQueue.snapshot()) {
                arr.put(new JSONObject()
                    .put("id", t.id).put("uid",t.uid)
                    .put("trackId", t.trackId)
                    .put("title", t.title)
                    .put("artist", t.artist)
                    .put("playlistInput", t.playlistInput)
                    .put("qualityKey", t.qualityKey)
                    .put("formatKey", t.formatKey)
                    .put("directory", t.directory)
                    .put("state", t.state == DownloadQueue.RUNNING ? DownloadQueue.PAUSED : t.state)
                    .put("progress", t.progress)
                    .put("retries", t.retries)
                    .put("message", t.message)
                    .put("updatedAt", t.updatedAt));
            }
            root.put("items", arr);
        } catch (JSONException ignored) {}
        return root.toString();
    }

    private void loadQueueJson(String raw) {
        if (raw == null || raw.trim().isEmpty()) return;
        try {
            JSONObject root = new JSONObject(raw);
            downloadQueue.setPausedAllFlag(root.optBoolean("pausedAll", false));
            JSONArray arr = root.optJSONArray("items");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    DownloadQueue.Task t = new DownloadQueue.Task(o.optString("id", ""));
                    t.uid=o.optString("uid","");
                    t.trackId = o.optLong("trackId", 0);
                    t.title = o.optString("title", "未知歌曲");
                    t.artist = o.optString("artist", "");
                    t.playlistInput = o.optString("playlistInput", "");
                    t.qualityKey = o.optString("qualityKey", "exhigh");
                    t.formatKey = o.optString("formatKey", "original");
                    t.directory = o.optString("directory","");
                    int st = o.optInt("state", DownloadQueue.PAUSED);
                    t.state = st == DownloadQueue.RUNNING || st == DownloadQueue.QUEUED ? DownloadQueue.PAUSED : st;
                    t.progress = Math.max(0, Math.min(100, o.optInt("progress", 0)));
                    t.retries = Math.max(0, o.optInt("retries", 0));
                    t.message = o.optString("message", "");
                    t.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());
                    downloadQueue.restoreTask(t);
                }
            }
        } catch (JSONException ignored) {}
    }

    static String sourceOrderLabel(int order) {
        switch (order) {
            case 1: return "网易云优先";
            case 2: return "QQ 优先";
            case 3: return "仅本地离线";
            default: return "本地 → 网易 → QQ";
        }
    }

    static String artistBioLabel(int priority) {
        return priority == 1 ? "QQ 音乐优先" : "网易云优先";
    }
}
