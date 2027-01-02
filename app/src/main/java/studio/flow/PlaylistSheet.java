package studio.flow;

import java.util.List;
import studio.flow.Library.Playlist;
import studio.flow.provider.RemotePlaylist;
import static studio.flow.Icons.*;

/** Stateless sheet bodies. Studio owns the common header, gesture state and scroll offset. */
final class PlaylistSheet {
    private PlaylistSheet() {}

    private static float begin(Studio u, float y, float foot, int count, int step) {
        u.upper = y;
        u.lower = u.h - foot - 10;
        u.sheetMax = Math.max(0, y + count * step - u.lower);
        u.g.save();
        u.g.clip(0, y, u.w, Math.max(1, u.lower - y), 0);
        return y - Math.min(u.sheetMax, u.sheetScroll);
    }

    private static void end(Studio u) {
        u.g.restore();
        u.upper = 0;
        u.lower = u.h;
    }

    static void picker(Studio u, float y, float foot) {
        int rows = (u.lib.playlists.size() + 2) / 2;
        float base = begin(u, y, foot, rows, 84);
        float gap = 10f, tw = (u.w - 40 - gap) / 2f;
        u.bentoTile(20, base, tw, 74, PLUS, "新建歌单", "创建并自动加入", 0x20ffffff, "newPlaylist", true);
        for (int i = 0; i < u.lib.playlists.size(); i++) {
            Playlist p = u.lib.playlists.get(i);
            int slot = i + 1;
            float tx = 20 + (slot % 2) * (tw + gap);
            float ty = base + (slot / 2) * 84;
            boolean has = u.pendingPickSongIdx >= 0 && p.songIds.contains(u.pendingPickSongIdx);
            u.bentoTile(tx, ty, tw, 74, has ? CHECK : LIB, p.name, p.songIds.size() + " 首歌曲",
                has ? 0x2effffff : 0x1cffffff, "pickPl:" + p.id, false);
        }
        end(u);
    }

    private static final String EDIT="M 4 20 L 5 15 L 16 4 L 20 8 L 9 19 Z M 13 7 L 17 11";
    private static final String TRASH="M 4 6 L 20 6 M 9 3 L 15 3 M 6 9 L 7 21 L 17 21 L 18 9 M 10 10 L 10 17 M 14 10 L 14 17";
    private static final String[] LOCAL={"重命名","整合同步","删除歌单"};
    private static final String[] LOCAL_KEYS={"renamePlaylist","syncLocal","deletePlaylist"};
    private static final String[] LOCAL_ICONS={EDIT,REPEAT,TRASH};
    private static final String[] REMOTE={"刷新","存为快照","下载歌单"};
    private static final String[] REMOTE_KEYS={"refreshTracks","saveRemote","extDownload"};
    private static final String[] REMOTE_ICONS={REPEAT,LIB,ADD};

    private static void actions(Studio u,float y,boolean local){
        float unit=(u.w-40)/3f;
        String[] labels=local?LOCAL:REMOTE, keys=local?LOCAL_KEYS:REMOTE_KEYS;
        String[] icons=local?LOCAL_ICONS:REMOTE_ICONS;
        for(int i=0;i<3;i++){
            float x=20+i*unit;
            int color=local&&i==2?Theme.DANGER:Theme.TEXT_PRIMARY;
            float font=unit<92?12:13;
            float text=u.g.measure(labels[i],font,true);
            boolean showIcon=text+32<=unit;
            float cx=x+unit/2;
            u.g.fill(x+3,y+1,unit-6,36,13,0x10ffffff);
            InteractionKit.highlight(u,keys[i],x+3,y+1,unit-6,36);
            if(showIcon)u.icon(icons[i],cx-text/2-3,y+19,15,1.7f,color);
            u.center(labels[i],cx+(showIcon?10:0),y+19,font,true,color,unit-(showIcon?28:10));
            u.hit(x,y,unit,40,keys[i],labels[i]);
        }
    }

    static void local(Studio u, float y, float foot, List<Integer> items) {
        u.button(20, y, u.w - 40, "播放全部  ·  " + items.size() + " 首", "playPlaylist", true);
        y += 54;
        actions(u,y,true);
        float base = begin(u, y + 46, foot, items.size(), 66);
        for (int i = Math.max(0, (int)((u.upper - base) / 66)); i < items.size() && base + 66*i < u.lower; i++) {
            u.row(items.get(i), base + 66*i, "plRow", false, i < items.size() - 1);
        }
        if (items.isEmpty()) u.center("歌单为空，去搜索页添加歌曲", u.w/2, base + 38, 13, false,
            Theme.TEXT_TERTIARY, u.w - 44);
        end(u);
    }

    static void remote(Studio u, float y, float foot, RemotePlaylist rp) {
        float w = u.w;
        String count = rp.tracks.size() + " 首";
        if (u.extTracksLoading) {
            count = rp.trackCount > rp.tracks.size() ? "已载入 " + rp.tracks.size() + " / " + rp.trackCount
                : "正在载入 · " + count;
        } else if (u.extRetry) count = "中断 · " + count;
        u.left(rp.platform.label + "  ·  " + count, 24, y-6, 12, false, Theme.TEXT_SECONDARY, w-(u.extRetry?128:48));
        if (u.extRetry) {
            InteractionKit.highlight(u,"retryTracks",w-92,y-23,72,36);
            u.right("重试", w-26, y-6, 13, true, u.accent(), 64);
            u.hit(w-92, y-23, 72, 36, "retryTracks", "重新同步歌单");
        }
        y += 14;
        float bw = (w - 50) / 2f;
        if (u.fusion.selecting) {
            u.button(20, y, bw, "全选已载入", "pickLoaded", false);
            u.button(30+bw, y, bw, "融合预览 · " + u.fusion.size(), "reviewMix", true);
        } else {
            u.button(20, y, bw, "播放全部", "extPlayAll", true);
            if (rp.id > 0) u.button(30+bw, y, bw, u.bookmarks.find(rp)==null ? "收藏歌单" : "取消收藏", "bookmark", false);
            else u.button(30+bw, y, bw, "保存今日快照", "saveRemote", false);
        }
        y += 52;
        if (!u.fusion.selecting && rp.id > 0) {
            actions(u,y,false);
            y += 44;
        }
        u.folderBar(y, u.fusion.selecting);
        float base = begin(u, y + 52, foot, rp.tracks.size(), 66);
        if (rp.tracks.isEmpty()) {
            u.center(u.extTracksLoading ? "正在同步歌单曲目…" : "歌单暂无可读取曲目",
                w/2, base+48, 13.5f, false, Theme.TEXT_SECONDARY, w-44);
        } else {
            for (int i = Math.max(0, (int)((u.upper-base)/66)); i < rp.tracks.size() && base+66*i < u.lower; i++) {
                u.onlineRow(rp.tracks.get(i), "extTrack:" + i, base+66*i, i < rp.tracks.size()-1);
            }
        }
        end(u);
    }
}
