package studio.flow;

import java.util.*;
import studio.flow.Library.FileRef;
import studio.flow.Library.Song;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** Read-only view of existing playlists. No playlist or provider ID grants access to audio. */
final class ExportPlan {
    static final int LIKED=0, SAVED=1, CREATED=2;
    static final String[] GROUPS={"喜欢","收藏","创建"};

    static final class Source {
        final int platform, group;
        final String title;
        final List<Integer> local;
        final RemotePlaylist remote;

        Source(int platform, int group, String title, List<Integer> local, RemotePlaylist remote) {
            this.platform=platform;
            this.group=group;
            this.title=title;
            this.local=local;
            this.remote=remote;
        }

        int count() {
            return remote==null ? local.size() : Math.max(remote.tracks.size(),remote.trackCount);
        }

        boolean matches(int platform, int group, String query) {
            return this.platform==platform && this.group==group && Library.norm(title).contains(Library.norm(query));
        }
    }

    static boolean liked(RemotePlaylist p) {
        return !p.subscribed && (p.name.equals("我喜欢") || p.name.endsWith("喜欢的音乐"));
    }

    static List<Source> sources(Studio ui) {
        List<Source> result=new ArrayList<>();
        result.add(new Source(Library.LOCAL,LIKED,"我喜欢",ui.lib.shown("",1),null));
        for (Library.Playlist p:ui.lib.playlists)
            result.add(new Source(Library.LOCAL,CREATED,p.name,p.songIds,null));
        for (RemotePlaylist p:ui.bookmarks.items) {
            RemotePlaylist best=p;
            for (List<RemotePlaylist> lists:Arrays.asList(ui.neteaseCreated,ui.neteaseSubscribed,ui.qqPlaylists,ui.qqSubscribed))
                for (RemotePlaylist candidate:lists)
                    if (candidate.platform==p.platform && candidate.id==p.id && candidate.tracks.size()>best.tracks.size())
                        best=candidate;
            result.add(new Source(Library.LOCAL,SAVED,p.name,null,best));
        }
        for (List<RemotePlaylist> lists:Arrays.asList(ui.neteaseCreated,ui.neteaseSubscribed,ui.qqPlaylists,ui.qqSubscribed))
            for (RemotePlaylist p:lists)
                result.add(new Source(p.platform.originBit,p.subscribed?SAVED:liked(p)?LIKED:CREATED,p.name,null,p));
        return result;
    }

    static FileRef localFile(Song s) {
        if (s.demo() || (s.origins & Library.LOCAL)==0) return null;
        FileRef candidate=null;
        for (FileRef f:s.files) {
            if (f.uri==null || !f.uri.startsWith("content://") || f.codec==null || !f.codec.startsWith("audio/")) continue;
            if (f.isMP3()) return f;
            if (candidate==null) candidate=f;
        }
        return candidate;
    }

    static final class Row {
        final String key, title, artist, album, uri, reason, query;
        final boolean mp3;
        final int kbps;
        Row(String id, String name, String artist, String album, FileRef file, String reason) {
            key=id;
            title=name;
            this.artist=artist;
            this.album=album;
            uri=file==null?"":file.uri;
            mp3=file!=null && file.isMP3();
            kbps=file==null?0:file.kbps;
            this.reason=reason;
            query=Library.norm(name+" "+artist+" "+album);
        }

        boolean eligible() { return !uri.isEmpty(); }
    }

    final LinkedHashMap<String,Row> rows=new LinkedHashMap<>();
    final Set<String> selected=new HashSet<>();

    private void append(Row row) {
        Row prior=rows.put(row.key,row);
        if (row.eligible() && (prior==null || !prior.eligible())) selected.add(row.key);
        if (!row.eligible()) selected.remove(row.key);
    }

    private void add(Song s) {
        FileRef file=localFile(s);
        append(new Row(s.uid,s.name,s.artist,s.album,file,
                file!=null?"":s.demo()?"内置试听不可导出":"没有已授权的本地音频"));
    }

    void addLocal(Library lib, Collection<Integer> ids) {
        for (int id:ids) {
            if (id>=0 && id<lib.songs.size()) add(lib.songs.get(id));
            else append(new Row("missing:"+id,"失效曲目","","",null,"曲库记录已失效"));
        }
    }

    // Exact provider identity first. Without it, only accept one unambiguous local
    // recording with identical title/artist and a known matching duration.
    void addRemote(Library lib, List<OnlineTrack> tracks) {
        Map<Long,Song> ne=new HashMap<>();
        Map<String,Song> qq=new HashMap<>();
        Map<String,List<Song>> local=new HashMap<>();
        for (Song s:lib.songs) {
            if (localFile(s)==null) continue;
            if (s.neteaseId>0) ne.put(s.neteaseId,s);
            if (!s.qqMid.isEmpty()) qq.put(s.qqMid,s);
            local.computeIfAbsent(Library.norm(s.name),k->new ArrayList<>()).add(s);
        }
        for (OnlineTrack t:tracks) {
            Song matched=t.neteaseId>0?ne.get(t.neteaseId):qq.get(t.qqMid);
            boolean ambiguous=false;
            if (matched==null && t.durationMs>0 && !Library.norm(t.artist).isEmpty()) {
                for (Song s:local.getOrDefault(Library.norm(t.title),Collections.emptyList())) {
                    if (s.time<=0 || Math.abs(s.time-t.durationMs)>2000 ||
                            !Library.norm(s.artist).equals(Library.norm(t.artist))) continue;
                    if (t.neteaseId>0 && s.neteaseId>0 && s.neteaseId!=t.neteaseId) continue;
                    if (!t.qqMid.isEmpty() && !s.qqMid.isEmpty() && !t.qqMid.equals(s.qqMid)) continue;
                    if (matched!=null) { ambiguous=true; matched=null; break; }
                    matched=s;
                }
            }
            String key=t.neteaseId>0?"ne:"+t.neteaseId:!t.qqMid.isEmpty()?"qq:"+t.qqMid:"meta:"+t.title+"|"+t.artist;
            if (matched!=null) { rows.remove(key); add(matched); }
            else append(new Row(key,t.title,t.artist,t.album,null,
                    ambiguous?"匹配到多个版本，请手动选择本地音频":"仅有歌单信息，请添加本地音频"));
        }
    }

    List<Row> filter(String query) {
        String term=Library.norm(query);
        List<Row> result=new ArrayList<>();
        for (Row row:rows.values()) if (row.query.contains(term)) result.add(row);
        return result;
    }

    void select(Collection<Row> items, boolean on) {
        for (Row row:items) {
            if (on && row.eligible()) selected.add(row.key);
            else selected.remove(row.key);
        }
    }

    List<Row> batch() {
        List<Row> result=new ArrayList<>();
        for (Row row:rows.values()) if (row.eligible() && selected.contains(row.key)) result.add(row);
        return result;
    }
}
