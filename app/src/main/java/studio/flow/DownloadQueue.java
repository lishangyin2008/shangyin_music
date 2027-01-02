package studio.flow;

import java.util.ArrayList;
import java.util.List;

/**
 * 纯 Java 下载任务队列状态机（零 Android / org.json 依赖，供 DownloadService、Studio 与桌面测试共用）。
 * JSON 持久化由 Android 侧 Prefs.java 负责。
 */
final class DownloadQueue {
    static final int QUEUED = 0;
    static final int RUNNING = 1;
    static final int PAUSED = 2;
    static final int DONE = 3;
    static final int FAILED = 4;
    static final int CANCELLED = 5;

    private static final int MAX_ITEMS = 5000;

    static final class Task {
        final String id;
        String uid="";
        boolean cache(){return id.contains(":cache:");}
        long trackId;
        String title = "";
        String artist = "";
        String playlistInput = "";
        String qualityKey = "exhigh";
        String formatKey = "original";
        String directory="";
        int state = QUEUED;
        int progress;
        int retries;
        String message = "";
        long updatedAt;

        Task(String id) {
            this.id = id == null || id.isEmpty() ? ("t-" + System.nanoTime()) : id;
            this.updatedAt = System.currentTimeMillis();
        }

        String stateLabel() {
            switch (state) {
                case RUNNING: return progress > 0 ? progress + "%" : "下载中";
                case PAUSED: return "已暂停";
                case DONE: return "已完成";
                case FAILED: return "失败";
                case CANCELLED: return "已取消";
                default: return "排队中";
            }
        }
    }

    final ArrayList<Task> items = new ArrayList<>();
    private boolean pausedAll;

    synchronized boolean isPausedAll() {
        return pausedAll;
    }

    synchronized void setPausedAllFlag(boolean paused) {
        this.pausedAll = paused;
    }

    synchronized void setPausedAll(boolean paused) {
        this.pausedAll = paused;
        for (Task t : items) {
            if(t.cache())continue;
            if (paused && t.state == QUEUED) {
                t.state = PAUSED;
                t.message = "等待继续";
                t.updatedAt = System.currentTimeMillis();
            } else if (!paused && t.state == PAUSED) {
                t.state = QUEUED;
                t.message = "等待下载";
                t.updatedAt = System.currentTimeMillis();
            }
        }
    }

    synchronized Task upsertTrack(long trackId, String title, String artist, String playlistInput,
                                  DownloadOptions.Quality q, DownloadOptions.Format f, boolean unused) {
        String qk = q == null ? "exhigh" : q.apiLevel;
        String fk = f == null ? "original" : f.key;
        String id = "ne:" + trackId + ":" + fk + ":" + qk;
        Task existing = find(id);
        if (existing != null) {
            existing.title = title == null ? existing.title : title;
            existing.artist = artist == null ? existing.artist : artist;
            existing.playlistInput = playlistInput == null ? existing.playlistInput : playlistInput;
            if (existing.state != DONE) existing.state = pausedAll ? PAUSED : QUEUED;
            existing.updatedAt = System.currentTimeMillis();
            return existing;
        }
        Task t = new Task(id);
        t.trackId = trackId;
        t.title = title == null ? "未知歌曲" : title;
        t.artist = artist == null ? "" : artist;
        t.playlistInput = playlistInput == null ? "" : playlistInput;
        t.qualityKey = qk;
        t.formatKey = fk;
        t.state = pausedAll ? PAUSED : QUEUED;
        t.message = pausedAll ? "等待继续" : "等待下载";
        items.add(t);
        trim();
        return t;
    }

    synchronized void restoreTask(Task t) {
        if (t == null || items.size() >= MAX_ITEMS) return;
        items.add(t);
    }

    synchronized Task find(String id) {
        if (id == null) return null;
        for (Task t : items) if (id.equals(t.id)) return t;
        return null;
    }

    synchronized void update(String id, int state, int progress, String message) {
        Task t = find(id);
        if (t == null) return;
        t.state = state;
        t.progress = Math.max(0, Math.min(100, progress));
        if (message != null) t.message = message;
        t.updatedAt = System.currentTimeMillis();
    }

    synchronized boolean paused(String id){Task t=find(id);return t!=null&&t.state==PAUSED;}
    synchronized void destination(Task t,String tree){t.directory=tree;}
    synchronized boolean togglePause(String id) {
        Task t = find(id);
        if (t == null) return false;
        if (t.state == QUEUED || t.state == RUNNING) {
            t.state = PAUSED;
            t.message = "已暂停";
            t.updatedAt = System.currentTimeMillis();
            return true;
        }
        if (t.state == PAUSED) {
            t.state = QUEUED;
            t.message = "等待下载";
            t.updatedAt = System.currentTimeMillis();
            return true;
        }
        return false;
    }

    synchronized boolean retry(String id) {
        Task t = find(id);
        if (t == null || (t.state != FAILED && t.state != CANCELLED && t.state != PAUSED)) return false;
        t.state = QUEUED;
        t.progress = 0;
        t.retries++;
        t.message = "等待重试";
        t.updatedAt = System.currentTimeMillis();
        return true;
    }

    synchronized int retryAllFailed() {
        int n = 0;
        for (Task t : items) {
            if (t.state == FAILED || t.state == CANCELLED) {
                t.state = QUEUED;
                t.progress = 0;
                t.retries++;
                t.message = "等待重试";
                t.updatedAt = System.currentTimeMillis();
                n++;
            }
        }
        if (n > 0) pausedAll = false;
        return n;
    }

    synchronized boolean remove(String id) {
        Task t = find(id);
        return t != null && items.remove(t);
    }

    synchronized int clearCompleted() {
        int before = items.size();
        items.removeIf(t -> t.state == DONE);
        return before - items.size();
    }

    synchronized void pauseActiveOnStop() {
        for (Task t : items) {
            if (!t.cache() && (t.state == RUNNING || t.state == QUEUED)) {
                t.state = PAUSED;
                t.message = "已中断，可继续";
                t.updatedAt = System.currentTimeMillis();
            }
        }
    }

    synchronized int activeCount() {
        int c = 0;
        for (Task t : items) if (t.state == RUNNING || t.state == QUEUED) c++;
        return c;
    }

    synchronized int failedCount() {
        int c = 0;
        for (Task t : items) if (t.state == FAILED) c++;
        return c;
    }

    synchronized int doneCount() {
        int c = 0;
        for (Task t : items) if (t.state == DONE) c++;
        return c;
    }

    synchronized List<Task> snapshot() {
        ArrayList<Task> copy = new ArrayList<>(items.size());
        for (Task t : items) {
            Task c = new Task(t.id);
            c.uid=t.uid;c.trackId = t.trackId; c.title = t.title; c.artist = t.artist;
            c.playlistInput = t.playlistInput; c.qualityKey = t.qualityKey;
            c.formatKey = t.formatKey; c.directory=t.directory;
            c.state = t.state; c.progress = t.progress; c.retries = t.retries;
            c.message = t.message; c.updatedAt = t.updatedAt;
            copy.add(c);
        }
        return copy;
    }

    private void trim() {
        while (items.size() > MAX_ITEMS) {
            int drop = -1;
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).state == DONE || items.get(i).state == CANCELLED) { drop = i; break; }
            }
            if(drop<0)for(int i=0;i<items.size();i++)if(!items.get(i).cache()){drop=i;break;}
            items.remove(drop>=0?drop:0);
        }
    }

    synchronized boolean enqueueCache(Task t){
        remove(t.id);
        if(items.size()>=MAX_ITEMS){
            for(Task old:snapshot())if(old.state==DONE||old.state==CANCELLED){remove(old.id);break;}
        }
        if(items.size()>=MAX_ITEMS)return false;
        items.add(t);return true;
    }
}
