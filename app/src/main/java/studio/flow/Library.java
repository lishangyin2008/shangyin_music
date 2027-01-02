package studio.flow;
import java.util.*;
import java.text.Normalizer;
import studio.flow.match.TrackMatcher;
import studio.flow.provider.OnlineTrack;

/** Recording identity is independent of providers. Imported catalogue rows carry no play rights. */
final class Library {
    static final int DEMO=1, LOCAL=2, NETEASE=4, QQ=8;
    static final String[] NAMES={"海风来信","红色时差","去山野","月落之前"};
    static final String[] LABELS={"每日推荐","夜间漫游","午后放空","睡前静听"};
    static final String[] MOODS={"梦幻流行","电子","原声","氛围"};
    static class FileRef {
        String uri, codec;
        int rate,bits,kbps;
        FileRef(String u,String c,int r,int b,int k){uri=u;codec=c;rate=r;bits=b;kbps=k;}
        boolean isMP3(){return "audio/mpeg".equals(codec);}
        String tier(){
            if(codec.contains("flac")||codec.contains("alac")||codec.contains("raw"))
                return bits>=24&&rate>48000?"Hi-Res":"无损";
            return kbps>=256?"HD":"";
        }
        String details(){
            String format=isMP3()?"MP3":codec.replace("audio/","").toUpperCase(Locale.ROOT);
            return format+(bits>0?"  ·  "+bits+" bit":"")+(rate>0?"  ·  "+(rate%1000==0?rate/1000+"":rate/1000.0+"")+" kHz":"")+(kbps>0?"  ·  "+kbps+" kbps":"");
        }
    }
    static class Song {
        String uid="";
        String name,artist,album;
        String lyricUri="",isrc="",genre="",year="";
        int time,art,origins;
        boolean liked;
        long neteaseId;
        String qqMid="";
        volatile String coverUrl="";
        int preferredSource; // 0=自动, 2=本地优先, 4=网易云优先, 8=QQ优先
        ArrayList<FileRef> files=new ArrayList<>();
        Song(String n,String a,String b,int ms,int cover,int from){
            name=n==null?"":n;artist=a==null?"":a;album=b==null?"":b;time=Math.max(0,ms);art=cover;origins=from;
            uid=(from&DEMO)!=0?"demo-"+cover:UUID.randomUUID().toString();
        }
        boolean hasOnline(){return neteaseId>0||(qqMid!=null&&!qqMid.isEmpty());}
        boolean playable(){return !files.isEmpty()||hasOnline();}
        boolean demo(){return (origins&DEMO)!=0;}
        FileRef fileAt(int index){
            if(files.isEmpty())return null;
            return files.get(Math.max(0,Math.min(index,files.size()-1)));
        }
        TrackMatcher.Candidate asCandidate(){
            return new TrackMatcher.Candidate(name,artist,album,time,origins,demo());
        }
        String sources(){
            StringBuilder b=new StringBuilder();
            String[] tags={"内置","本地","网易云","QQ音乐"};
            for(int i=0;i<tags.length;i++)if((origins&(1<<i))!=0){if(b.length()>0)b.append(" · ");b.append(tags[i]);}
            return b.toString();
        }
        FileRef exportable(){
            if(!demo())for(FileRef f:files)if(f.isMP3())return f;
            return null;
        }
    }
    static class Playlist {
        String id;
        String name;
        long createdAt;
        final ArrayList<Integer> songIds=new ArrayList<>();
        Playlist(String id,String name,long createdAt){
            this.id=id==null||id.isEmpty()?UUID.randomUUID().toString():id;
            this.name=name==null||name.trim().isEmpty()?"新建歌单":name.trim();
            this.createdAt=createdAt<=0?System.currentTimeMillis():createdAt;
        }
    }
    final ArrayList<Song> songs=new ArrayList<>();
    final ArrayList<Integer> deck=new ArrayList<>(), history=new ArrayList<>(),queue=new ArrayList<>();
    final ArrayList<Playlist> playlists=new ArrayList<>();
    int current,activeFile,mode,prefer=1; // sequential / loop current / shuffle
    Library(){
        for(int i=0;i<4;i++){
            Song s=new Song(NAMES[i],"Shangyin Studio","Shangyin 原声",32000,i,DEMO);
            s.files.add(new FileRef("asset:s"+i+".mp3","audio/mpeg",48000,0,320));
            songs.add(s);deck.add(i);queue.add(i);
        }
    }
    Playlist createPlaylist(String name){
        Playlist p=new Playlist(UUID.randomUUID().toString(),name,System.currentTimeMillis());
        playlists.add(0,p);
        return p;
    }
    Playlist findPlaylist(String id){
        if(id==null)return null;
        for(Playlist p:playlists)if(p.id.equals(id))return p;
        return null;
    }
    boolean renamePlaylist(String id,String newName){
        Playlist p=findPlaylist(id);
        if(p==null||newName==null||newName.trim().isEmpty())return false;
        p.name=newName.trim();
        return true;
    }
    boolean deletePlaylist(String id){
        Playlist p=findPlaylist(id);
        return p!=null&&playlists.remove(p);
    }
    boolean toggleInPlaylist(String playlistId,int songIndex){
        Playlist p=findPlaylist(playlistId);
        if(p==null||songIndex<0||songIndex>=songs.size())return false;
        if(p.songIds.contains(songIndex)){p.songIds.remove(Integer.valueOf(songIndex));return false;}
        p.songIds.add(songIndex);return true;
    }
    int addOnline(OnlineTrack t){
        if(t==null)return -1;
        indexPending();
        Integer ne=t.neteaseId>0?byNe.get(t.neteaseId):null;
        Integer qq=t.qqMid!=null&&!t.qqMid.isEmpty()?byQq.get(t.qqMid):null;
        Integer known=ne==null?qq:qq==null?ne:Integer.valueOf(Math.min(ne,qq));
        if(known!=null){
            Song old=songs.get(known);
            if((old.origins|t.origins)==old.origins&&(old.neteaseId>0||t.neteaseId<=0)&&
                (!old.qqMid.isEmpty()||t.qqMid==null||t.qqMid.isEmpty())&&
                (!old.coverUrl.isEmpty()||t.coverUrl==null||t.coverUrl.isEmpty())&&
                (!old.album.isEmpty()||t.album==null||t.album.isEmpty())&&(old.time>0||t.durationMs<=0))return known;
            mergeOnlineMeta(old,t);
            indexId(known,old);
            mark(known);
            return known;
        }
        Song s=new Song(t.title,t.artist,t.album,t.durationMs,-1,t.origins);
        s.isrc=t.isrc;s.year=t.year;s.genre=t.genre;
        s.neteaseId=t.neteaseId;
        s.qqMid=t.qqMid==null?"":t.qqMid;
        s.coverUrl=t.coverUrl==null?"":t.coverUrl;
        int idx=add(s);
        mergeOnlineMeta(songs.get(idx),t);indexId(idx,songs.get(idx));mark(idx);
        if(!songs.get(idx).demo())songs.get(idx).art=-1-idx;
        return idx;
    }
    // Only merge catalogue metadata. Never overwrite favorites, files, existing IDs or user preferences.
    void applyPlannedSongs(Library draft,int base){
        for(int i=base;i<draft.songs.size();i++)songs.add(draft.songs.get(i));
        for(int i:draft.dirty){
            Song row=draft.songs.get(i);
            if(i<base){
                Song old=songs.get(i);
                old.origins|=row.origins;
                if(old.neteaseId<=0&&row.neteaseId>0)old.neteaseId=row.neteaseId;
                if((old.qqMid==null||old.qqMid.isEmpty())&&row.qqMid!=null&&!row.qqMid.isEmpty())old.qqMid=row.qqMid;
                if((old.coverUrl==null||old.coverUrl.isEmpty())&&row.coverUrl!=null&&!row.coverUrl.isEmpty())old.coverUrl=row.coverUrl;
                if(old.album.isEmpty()&&row.album!=null&&!row.album.isEmpty())old.album=row.album;
                if(old.time<=0&&row.time>0)old.time=row.time;
            }
            indexId(i,songs.get(i));mark(i);
        }
    }
    /** 移除指定歌单内重复槽位或精确同曲，保留首次出现顺序，返回移除数量。 */
    int dedupePlaylist(Playlist p){
        if(p==null||p.songIds.size()<=1)return 0;
        ArrayList<Integer> kept=new ArrayList<>(p.songIds.size());
        HashSet<Integer> seenIdx=new HashSet<>();
        HashMap<String,List<Integer>> bucket=new HashMap<>();
        int removed=0;
        for(int id:p.songIds){
            if(id<0||id>=songs.size()||!seenIdx.add(id)){removed++;continue;}
            Song cur=songs.get(id);
            String key=TrackMatcher.coreKey(cur.name);
            boolean dup=false;
            List<Integer> prev=bucket.get(key);
            if(prev!=null){
                for(int pid:prev){
                    Song other=songs.get(pid);
                    if((cur.neteaseId>0&&cur.neteaseId==other.neteaseId)
                        ||(!cur.qqMid.isEmpty()&&cur.qqMid.equals(other.qqMid))
                        ||same(other,cur)){dup=true;break;}
                }
            }
            if(dup){removed++;continue;}
            kept.add(id);
            bucket.computeIfAbsent(key,k->new ArrayList<>()).add(id);
        }
        if(removed>0){p.songIds.clear();p.songIds.addAll(kept);revision++;}
        return removed;
    }
    List<Integer> candidatesByTitle(String title){
        indexPending();
        return byTitle.getOrDefault(TrackMatcher.coreKey(title),Collections.emptyList());
    }
    private static void mergeOnlineMeta(Song target,OnlineTrack in){
        target.origins|=in.origins;
        if(target.neteaseId<=0&&in.neteaseId>0)target.neteaseId=in.neteaseId;
        if((target.qqMid==null||target.qqMid.isEmpty())&&in.qqMid!=null&&!in.qqMid.isEmpty())target.qqMid=in.qqMid;
        if((target.coverUrl==null||target.coverUrl.isEmpty())&&in.coverUrl!=null&&!in.coverUrl.isEmpty())target.coverUrl=in.coverUrl;
        if(target.album.isEmpty()&&in.album!=null&&!in.album.isEmpty())target.album=in.album;
        if(target.time<=0&&in.durationMs>0)target.time=in.durationMs;
    }
    Song now(){
        if(songs.isEmpty())throw new IllegalStateException("Empty library");
        if(current<0||current>=songs.size())current=0;
        return songs.get(current);
    }
    static String norm(String s){return Normalizer.normalize(s==null?"":s,Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
    static boolean same(Song a,Song b){
        if(a==null||b==null)return false;
        return TrackMatcher.isExactAutoMerge(a.asCandidate(),b.asCandidate());
    }
    private final Map<String,List<Integer>> byTitle=new HashMap<>();
    private final Map<String,Integer> byUri=new HashMap<>();
    private final HashMap<Long,Integer> byNe=new HashMap<>();
    private final HashMap<String,Integer> byQq=new HashMap<>();
    private final HashMap<Integer,String> searchKeys=new HashMap<>();
    final LinkedHashSet<Integer> dirty=new LinkedHashSet<>();
    long revision,queueVersion;
    boolean localQueue;
    int resumeMs;
    void mark(int i){dirty.add(i);searchKeys.remove(i);revision++;}
    static final class MergeRecord {
        final int targetIdx;
        final int priorOrigins, priorTime;
        final long priorNeteaseId;
        final String priorQqMid, priorCoverUrl, priorAlbum;
        final int priorFileCount;
        final Song detachedCopy;
        MergeRecord(int idx, Song old, Song incoming) {
            this.targetIdx = idx;
            this.priorOrigins = old.origins;
            this.priorTime = old.time;
            this.priorNeteaseId = old.neteaseId;
            this.priorQqMid = old.qqMid == null ? "" : old.qqMid;
            this.priorCoverUrl = old.coverUrl == null ? "" : old.coverUrl;
            this.priorAlbum = old.album == null ? "" : old.album;
            this.priorFileCount = old.files.size();
            Song copy = new Song(incoming.name, incoming.artist, incoming.album, incoming.time, -1, incoming.origins);
            copy.uid = (incoming.uid == null || incoming.uid.isEmpty()) ? UUID.randomUUID().toString() : incoming.uid;
            copy.neteaseId = incoming.neteaseId;
            copy.qqMid = incoming.qqMid == null ? "" : incoming.qqMid;
            copy.coverUrl = incoming.coverUrl == null ? "" : incoming.coverUrl;
            copy.isrc=incoming.isrc;copy.year=incoming.year;copy.genre=incoming.genre;
            copy.liked = incoming.liked;
            copy.preferredSource = incoming.preferredSource;
            for (FileRef f : incoming.files) copy.files.add(new FileRef(f.uri, f.codec, f.rate, f.bits, f.kbps));
            this.detachedCopy = copy;
        }
    }
    static final class PendingMerge {
        final int existingIdx;
        final Song candidate;
        final TrackMatcher.Level level;
        final String reason;
        PendingMerge(int existingIdx, Song candidate, TrackMatcher.Level level, String reason) {
            this.existingIdx = existingIdx;
            this.candidate = candidate;
            this.level = level;
            this.reason = reason == null ? "" : reason;
        }
    }
    final ArrayList<MergeRecord> mergeHistory = new ArrayList<>();
    final ArrayList<PendingMerge> pendingMerges = new ArrayList<>();
    private final Map<String,Integer> byUid=new HashMap<>();

    int findByUid(String uid) {
        if (uid == null || uid.isEmpty()) return -1;
        indexPending();
        Integer idx = byUid.get(uid);
        return idx == null ? -1 : idx;
    }

    /** 撤销最近一次自动/手动合并，还原为独立曲目并恢复原有平台来源与元数据。 */
    int undoLastMerge() {
        if (mergeHistory.isEmpty()) return -1;
        MergeRecord rec = mergeHistory.remove(mergeHistory.size() - 1);
        if (rec.targetIdx < 0 || rec.targetIdx >= songs.size()) return -1;
        Song target = songs.get(rec.targetIdx);
        // 清理原有 ID 索引后回滚目标条目
        if (target.neteaseId > 0 && target.neteaseId != rec.priorNeteaseId) byNe.remove(target.neteaseId);
        if (target.qqMid != null && !target.qqMid.isEmpty() && !target.qqMid.equals(rec.priorQqMid)) byQq.remove(target.qqMid);
        target.origins = rec.priorOrigins;
        target.time = rec.priorTime;
        target.neteaseId = rec.priorNeteaseId;
        target.qqMid = rec.priorQqMid;
        target.coverUrl = rec.priorCoverUrl;
        target.album = rec.priorAlbum;
        while (target.files.size() > rec.priorFileCount) {
            FileRef removed = target.files.remove(target.files.size() - 1);
            byUri.remove(removed.uri);
        }
        indexId(rec.targetIdx, target);
        mark(rec.targetIdx);
        // 追加还原独立条目
        Song restored = rec.detachedCopy;
        if (restored.uid == null || restored.uid.isEmpty()) restored.uid = UUID.randomUUID().toString();
        int newIdx = songs.size();
        if (!restored.demo()) restored.art = -1 - newIdx;
        songs.add(restored);
        indexId(newIdx, restored);
        String key = TrackMatcher.coreKey(restored.name);
        byTitle.computeIfAbsent(key, k -> new ArrayList<>()).add(newIdx);
        for (FileRef f : restored.files) byUri.put(f.uri, newIdx);
        indexed = Math.max(indexed, songs.size());
        mark(newIdx);
        return newIdx;
    }

    private void recordMerge(int targetIdx, Song old, Song incoming) {
        if (mergeHistory.size() >= 32) mergeHistory.remove(0);
        mergeHistory.add(new MergeRecord(targetIdx, old, incoming));
    }

    /** 迁移演练副本（不包含 UI 临时引用，供写入前校验与失败回滚）。 */
    Library copyForMigration() {
        Library copy = new Library();
        copy.songs.clear(); copy.deck.clear(); copy.history.clear(); copy.queue.clear(); copy.playlists.clear();
        for (Song s : songs) {
            Song sc = new Song(s.name, s.artist, s.album, s.time, s.art, s.origins);
            sc.isrc=s.isrc;sc.year=s.year;sc.genre=s.genre;
            sc.uid = s.uid; sc.lyricUri = s.lyricUri; sc.liked = s.liked;
            sc.neteaseId = s.neteaseId; sc.qqMid = s.qqMid; sc.coverUrl = s.coverUrl;
            sc.preferredSource = s.preferredSource;
            for (FileRef f : s.files) sc.files.add(new FileRef(f.uri, f.codec, f.rate, f.bits, f.kbps));
            copy.songs.add(sc);
        }
        copy.localQueue=localQueue;
        copy.deck.addAll(deck); copy.history.addAll(history); copy.queue.addAll(queue);
        for (Playlist p : playlists) {
            Playlist pc = new Playlist(p.id, p.name, p.createdAt);
            pc.songIds.addAll(p.songIds);
            copy.playlists.add(pc);
        }
        copy.current = current; copy.activeFile = activeFile; copy.mode = mode; copy.prefer = prefer;
        copy.indexed = 0; copy.indexPending();
        return copy;
    }

    private void indexId(int i,Song song){
        if(song.uid!=null&&!song.uid.isEmpty())byUid.putIfAbsent(song.uid,i);
        if(song.neteaseId>0)byNe.putIfAbsent(song.neteaseId,i);
        if(song.qqMid!=null&&!song.qqMid.isEmpty())byQq.putIfAbsent(song.qqMid,i);
    }
    private String searchKey(int id){
        String key=searchKeys.get(id);
        if(key==null){
            Song s=songs.get(id);
            key=norm(s.name+" "+s.artist+" "+s.album+" "+s.sources());
            searchKeys.put(id,key);
        }
        return key;
    }
    private int indexed=4;
    private void indexPending(){
        while(indexed<songs.size()){
            Song song=songs.get(indexed);indexId(indexed,song);
            String key=TrackMatcher.coreKey(song.name);
            byTitle.computeIfAbsent(key,k->new ArrayList<>()).add(indexed);
            for(FileRef f:song.files)byUri.put(f.uri,indexed);
            indexed++;
        }
    }
    int attachOffline(Song in){
        indexPending();
        Integer index=byNe.get(in.neteaseId);
        if(index==null)return add(in);
        Song s=songs.get(index);
        for(FileRef f:in.files)if(!byUri.containsKey(f.uri)){
            s.files.add(f);byUri.put(f.uri,index);s.origins|=LOCAL;mark(index);
        }
        return index;
    }
    void includeOffline(int index,String source,String title){
        String key="offline:ne:"+source;
        Playlist p=findPlaylist(key);
        if(p==null){p=new Playlist(key,title+" · 离线",System.currentTimeMillis());playlists.add(p);}
        if(!p.songIds.contains(index))p.songIds.add(index);
    }
    int add(Song in){
        indexPending();
        for(FileRef f:in.files)if(byUri.containsKey(f.uri))return byUri.get(f.uri);
        int found=-1;
        int likelyIdx=-1;
        TrackMatcher.Result likelyRes=null;
        TrackMatcher.Candidate incoming=in.asCandidate();
        for(int i:byTitle.getOrDefault(TrackMatcher.coreKey(in.name),Collections.emptyList())){
            Song old=songs.get(i);
            // A tagged import must retain its source row and identifier.
            if(!old.isrc.isEmpty()||!in.isrc.isEmpty()||
                !old.year.equals(in.year)||!old.genre.equals(in.genre))continue;
            TrackMatcher.Result res=TrackMatcher.match(old.asCandidate(),incoming);
            if(res.isAutoMerge())found=found==-1?i:-2;
            else if(res.level==TrackMatcher.Level.LIKELY||res.level==TrackMatcher.Level.AMBIGUOUS){
                if(likelyIdx==-1){likelyIdx=i;likelyRes=res;}
            }
            else if(!in.playable()&&!old.playable()&&old.time==0&&in.time==0&&
                    TrackMatcher.normText(old.name).equals(TrackMatcher.normText(in.name))&&
                    old.artist.equals(in.artist)&&old.album.equals(in.album)&&old.origins==in.origins)return i;
        }
        if(found<0){
            if(in.uid==null||in.uid.isEmpty())in.uid=UUID.randomUUID().toString();
            int newIdx=songs.size();
            songs.add(in);mark(newIdx);
            if(found==-1&&likelyIdx>=0&&likelyRes!=null&&pendingMerges.size()<64){
                pendingMerges.add(new PendingMerge(likelyIdx,in,likelyRes.level,likelyRes.reasons.isEmpty()?"":likelyRes.reasons.get(0)));
            }
            return newIdx;
        }
        Song old=songs.get(found);
        recordMerge(found,old,in);
        old.origins|=in.origins;
        if(old.neteaseId<=0&&in.neteaseId>0)old.neteaseId=in.neteaseId;
        if((old.qqMid==null||old.qqMid.isEmpty())&&in.qqMid!=null&&!in.qqMid.isEmpty())old.qqMid=in.qqMid;
        if((old.coverUrl==null||old.coverUrl.isEmpty())&&in.coverUrl!=null&&!in.coverUrl.isEmpty())old.coverUrl=in.coverUrl;
        for(FileRef f:in.files){
            if(!byUri.containsKey(f.uri)){
                old.files.add(f);
                byUri.put(f.uri,found);
            }
        }
        if(old.album.isEmpty())old.album=in.album;
        if(in.playable()&&in.time>0)old.time=in.time;
        indexId(found,old);mark(found);
        return found;
    }
    /** 生成待导入清单与当前资料库的批量匹配报告，不修改资料库状态。 */
    TrackMatcher.BatchReport previewImport(List<Song> incoming){
        ArrayList<TrackMatcher.Candidate> base=new ArrayList<>(songs.size());
        for(Song s:songs)base.add(s.asCandidate());
        ArrayList<TrackMatcher.Candidate> list=new ArrayList<>(incoming.size());
        for(Song s:incoming)list.add(s.asCandidate());
        return TrackMatcher.matchBatches(base,list);
    }
    ArrayList<Integer> candidates(Song song){
        ArrayList<Integer> ids=new ArrayList<>();
        for(int i=0;i<song.files.size();i++)ids.add(i);
        Collections.sort(ids,(a,b)->Integer.compare(
            QualityPlan.rank(QualityPlan.tier(song.files.get(a)),prefer),
            QualityPlan.rank(QualityPlan.tier(song.files.get(b)),prefer)));
        return ids;
    }
    void remember(int i){
        revision++;history.remove(Integer.valueOf(i));history.add(0,i);
        if(history.size()>100)history.remove(history.size()-1);
    }
    void clearHistory(){revision++;history.clear();}
    ArrayList<Integer> shown(String q,int filter){
        String term=norm(q);
        ArrayList<Integer> res=new ArrayList<>();
        int n=filter==2?history.size():songs.size();
        for(int j=0;j<n;j++){
            int i=filter==2?history.get(j):j;
            if(i<0||i>=songs.size())continue;
            Song s=songs.get(i);
            if(filter==1&&!s.liked||filter==3&&(s.origins&LOCAL)==0||filter==4&&s.exportable()==null)continue;
            if(term.isEmpty()||searchKey(i).contains(term))res.add(i);
        }
        return res;
    }
    final ShuffleHistory shuffle = new ShuffleHistory();
    void setMode(int value, boolean started) {
        if (mode == value) return;
        mode = value;
        if (mode == 2) shuffle.reshuffle(this, started);
        else shuffle.clear();
    }
    // A second tap in an already assembled playlist must not replace it with a one-song queue.
    void selectPlaylistTrack(int id, boolean sameSource, long assembledVersion) {
        if (mode == 2 && sameSource && assembledVersion == queueVersion && queue.contains(id)) return;
        setQueue(Collections.singletonList(id));
    }
    void setQueue(List<Integer> list){setQueue(list,false);}
    void setQueue(List<Integer> list,boolean localOnly){
        ArrayList<Integer> valid=new ArrayList<>();
        for(int id:list)if(id>=0&&id<songs.size()&&songs.get(id).playable())valid.add(id);
        if(!valid.isEmpty()){localQueue=localOnly;queue.clear();queue.addAll(valid);queueVersion++;if(mode==2)shuffle.queueChanged(this);}
    }
    int adjacent(int dir){
        int size=queue.size();
        if(size==0)return current;
        if(mode==2)return shuffle.choose(this,dir);
        int index=queue.indexOf(current);
        if(index<0)return queue.get(0);
        int next=((index+dir)%size+size)%size;
        return queue.get(next);
    }
    static String clock(int ms){int t=Math.max(0,ms/1000);return (t/60)+":"+(t%60<10?"0":"")+(t%60);}
    static List<Song> parse(String csv,int origin){
        ArrayList<List<String>> rows=new ArrayList<>();
        ArrayList<String> row=new ArrayList<>();StringBuilder b=new StringBuilder();
        boolean quote=false;
        for(int i=0;i<=csv.length();i++){
            char c=i==csv.length()?'\n':csv.charAt(i);
            if(c=='\ufeff'&&i==0)continue;
            if(c=='"'){if(quote&&i+1<csv.length()&&csv.charAt(i+1)=='"'){b.append(c);i++;}else quote=!quote;}
            else if(!quote&&(c==','||c=='\n')){
                row.add(b.toString().trim());b.setLength(0);
                if(c=='\n'){rows.add(row);row=new ArrayList<>();}
            }else b.append(c);
            if(rows.size()>2501||row.size()>128)throw new IllegalArgumentException("请分批导入，每次最多 2500 首");
        }
        if(quote||rows.size()<2)throw new IllegalArgumentException("CSV 内容不完整");
        List<String> h=rows.get(0);
        int year=col(h,"year","release_year","发行年份","年份"),genre=col(h,"genre","曲风","流派");
        int isrc=col(h,"isrc","ISRC","录音编码");
        int n=col(h,"song_name","歌名","歌曲名","title"),a=col(h,"artist_names","歌手","artist"),d=col(h,"duration_ms","时长毫秒"),al=col(h,"album_name","专辑","album");
        if(n<0||a<0)throw new IllegalArgumentException("请检查歌名和歌手列");
        ArrayList<Song> data=new ArrayList<>();
        for(int i=1;i<rows.size();i++){
            List<String> r=rows.get(i);String name=field(r,n);if(name.isEmpty())continue;
            int ms=0;try{ms=Math.max(0,Integer.parseInt(field(r,d)));}catch(Exception ignored){}
            Song song=new Song(name,field(r,a),field(r,al),ms,-1,origin);
            song.isrc=field(r,isrc);song.year=field(r,year);song.genre=field(r,genre);
            data.add(song);
        }
        return data;
    }
    static int col(List<String> row,String... keys){for(String key:keys)if(row.contains(key))return row.indexOf(key);return -1;}
    static String field(List<String> r,int k){return k<0||k>=r.size()?"":r.get(k);}
}
