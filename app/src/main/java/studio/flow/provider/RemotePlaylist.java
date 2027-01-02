package studio.flow.provider;

import java.util.ArrayList;

/** 外部平台歌单摘要模型（纯 Java 8，零 Android 依赖，供网易云/QQ 创建与收藏歌单展示）。 */
public final class RemotePlaylist {
    public OnlineTrack.Platform platform = OnlineTrack.Platform.NETEASE;
    public long id;
    public long syncedAt;
    public String name = "";
    public String creator = "";
    public String coverUrl = "";
    public int trackCount;
    public boolean subscribed;
    public final ArrayList<OnlineTrack> tracks = new ArrayList<>();

    public RemotePlaylist() {}

    public RemotePlaylist(OnlineTrack.Platform platform, long id, String name,
                          String creator, String coverUrl, int trackCount, boolean subscribed) {
        this.platform = platform == null ? OnlineTrack.Platform.NETEASE : platform;
        this.id = id;
        this.name = name == null || name.trim().isEmpty() ? "未命名歌单" : name.trim();
        this.creator = creator == null ? "" : creator.trim();
        this.coverUrl = coverUrl == null ? "" : coverUrl.trim();
        this.trackCount = Math.max(0, trackCount);
        this.subscribed = subscribed;
    }

    public String countLabel(){
        if(trackCount>0)return Math.max(trackCount,tracks.size())+" 首";
        if(!tracks.isEmpty())return "已载入 "+tracks.size()+" 首";
        return syncedAt>0?"0 首":"曲数未知";
    }

    public static String qqImage(String raw) {
        if (raw == null) return "";
        String url = raw.trim().replace("&amp;", "&");
        if (url.startsWith("//")) url = "https:" + url;
        if (url.startsWith("http://")) url = "https://" + url.substring(7);
        if (!url.startsWith("https://")) return "";
        try {
            java.net.URI uri = java.net.URI.create(url);
            String host = uri.getHost();
            if (host == null || uri.getUserInfo() != null) return "";
            host = host.toLowerCase(java.util.Locale.ROOT);
            for (String domain : new String[]{"qpic.cn", "gtimg.cn", "gtimg.com", "qq.com"}) {
                if (host.equals(domain) || host.endsWith("." + domain)) return url;
            }
        } catch (IllegalArgumentException ignored) {}
        return "";
    }

    public void useTrackCover(Iterable<OnlineTrack> batch) {
        if (!coverUrl.isEmpty()) return;
        for (OnlineTrack track : batch) {
            if (track != null && track.coverUrl != null && !track.coverUrl.trim().isEmpty()) {
                coverUrl = track.coverUrl.trim();
                return;
            }
        }
    }

    public String badge() {
        String p = platform == OnlineTrack.Platform.NETEASE ? "网易云" : "QQ 音乐";
        return p + " · " + (subscribed ? "我收藏" : "我创建");
    }

    public String shareUrl() {
        if (platform == OnlineTrack.Platform.NETEASE && id > 0) {
            return "https://music.163.com/playlist?id=" + id;
        }
        if (platform == OnlineTrack.Platform.QQ && id > 0) {
            return "https://y.qq.com/n/ryqq/playlist/" + id;
        }
        return "";
    }
}
