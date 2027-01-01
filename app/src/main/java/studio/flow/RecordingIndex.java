package studio.flow;

import java.util.*;
import java.util.regex.Pattern;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

/** A read-only projection. A recording never becomes a Library song or a queue item. */
final class RecordingIndex {
    private static final Pattern CODE=Pattern.compile("[A-Z]{2}[A-Z0-9]{3}[0-9]{7}");
    private static final Pattern UNKNOWN=Pattern.compile("unknown( artist| album)?|<unknown>|未知(歌手|艺术家|专辑)?|群星|various artists|佚名|n/a|-");
    static String code(String input){
        String s=clean(input).toUpperCase(Locale.ROOT);
        if(s.matches("[A-Z]{2}-[A-Z0-9]{3}-[0-9]{2}-[0-9]{5}"))s=s.replace("-","");
        return CODE.matcher(s).matches()?s:"";
    }
    private static final Pattern YEAR=Pattern.compile("[12][0-9]{3}(-[0-9]{2}-[0-9]{2})?");
    private static final Pattern NUMBER=Pattern.compile("[()0-9 ]+");
    static String clean(String s){return s==null?"":s.trim();}
    private static boolean known(String s){return !s.isEmpty()&&!UNKNOWN.matcher(s).matches();}
    static final class Source {
        final String id,title,artist,album,isrc;
        final int kind,ms;
        final Set<String> lists=new LinkedHashSet<>();
        boolean saved,liked,conflict;
        String bucket,search,owner="",localUid="",year="",genre="";
        Source(String id,int kind,String title,String artist,String album,int ms,String isrc){
            this.id=id;this.kind=kind;this.title=clean(title);this.artist=clean(artist);
            this.album=clean(album);this.ms=ms;this.isrc=clean(isrc);
        }
        Source tags(String year,String genre){
            this.year=year;this.genre=genre;
            return this;
        }
        private void validate(int currentYear){
            String y=clean(year),g=clean(genre);
            year=genre="";
            if(YEAR.matcher(y).matches()&&Integer.parseInt(y.substring(0,4))<=currentYear)
                year=y.substring(0,4);
            if(!g.isEmpty()&&g.length()<=80&&known(Library.norm(g))&&!NUMBER.matcher(g).matches()
                &&!g.equalsIgnoreCase("null")&&!g.equals("未知曲风"))genre=g;
        }
        String label(){
            return kind==Library.NETEASE?"网易云":kind==Library.QQ?"QQ 音乐":"本地";
        }
        String identity(){
            if(id.startsWith("n:")||id.startsWith("q:"))return label()+" · "+id.substring(2);
            return label()+" · "+id.substring(2,Math.min(10,id.length()))+
                (id.lastIndexOf(':')>1?" #"+id.substring(id.lastIndexOf(':')+1):"");
        }
        // Keep punctuation and edition labels. Never strip artist credits or bracketed text.
        void normalize(){
            String t=Library.norm(title),a=Library.norm(artist),b=Library.norm(album);
            String c=isrc.isEmpty()?"":code(isrc);
            search=t+" "+a+" "+b+" "+Library.norm(label())+" "+c.toLowerCase(Locale.ROOT);
            if(!known(t)||!known(a)||ms<=0||(!isrc.isEmpty()&&c.isEmpty())||(!known(b)&&c.isEmpty())){
                bucket="";return;
            }
            bucket=(c.isEmpty()?"tags":"isrc:"+c)+"|"+t.length()+":"+t+a.length()+":"+a+
                    (c.isEmpty()?b:"");
        }
    }
    static final class Snapshot {
        final Map<String,Source> rows=new LinkedHashMap<>();
        Source put(Source row){
            Source old=rows.get(row.id);
            if(old==null){rows.put(row.id,row);return row;}
            if(!old.title.equals(row.title)||!old.artist.equals(row.artist)||
                (!old.album.isEmpty()&&!row.album.isEmpty()&&!old.album.equals(row.album))||
                Math.abs((long)old.ms-row.ms)>1000||
                (!old.isrc.isEmpty()&&!row.isrc.isEmpty()&&!code(old.isrc).equals(code(row.isrc))))old.conflict=true;
            return old;
        }
        void remote(RemotePlaylist p){
            for(OnlineTrack t:p.tracks){
                String id=PlaylistMix.key(t);
                if(id.isEmpty())continue;
                Source r=put(new Source(id,id.startsWith("n:")?Library.NETEASE:Library.QQ,
                    t.title,t.artist,t.album,t.durationMs,t.isrc).tags(t.year,t.genre));
                r.lists.add(p.name);
            }
        }
        void song(Library.Song s,Collection<String> lists){
            if(s.demo()||s.uid==null||s.uid.isEmpty())return;
            int flags=s.origins;
            if(!s.files.isEmpty())flags|=Library.LOCAL;
            if(s.neteaseId>0)flags|=Library.NETEASE;
            if(!clean(s.qqMid).isEmpty())flags|=Library.QQ;
            for(int kind=Library.LOCAL;kind<=Library.QQ;kind*=2){
                if((flags&kind)==0)continue;
                int count=kind==Library.LOCAL?Math.max(1,s.files.size()):1;
                for(int f=0;f<count;f++){
                    String id=kind==Library.NETEASE&&s.neteaseId>0?"n:"+s.neteaseId:
                        kind==Library.QQ&&!clean(s.qqMid).isEmpty()?"q:"+s.qqMid:
                        kind+":"+s.uid+(kind==Library.LOCAL?":"+(f+1):"");
                    Source r=put(new Source(id,kind,s.name,s.artist,s.album,s.time,s.isrc).tags(s.year,s.genre));
                    if(r.owner.isEmpty()&&kind==Integer.lowestOneBit(flags))r.owner=s.uid;
                    if(kind==Library.LOCAL&&ExportPlan.localFile(s)!=null)r.localUid=s.uid;
                    r.lists.addAll(lists);r.liked|=s.liked;r.saved=true;
                }
            }
        }
    }
    // Capture only current memberships on the UI thread. Never inspect files, cookies or URLs.
    static Snapshot capture(Studio u,boolean includeSession){
        Snapshot out=new Snapshot();
        Map<Integer,Set<String>> names=new HashMap<>();
        for(Library.Playlist p:u.lib.playlists)for(int i:p.songIds)
            names.computeIfAbsent(i,k->new LinkedHashSet<>()).add(p.name);
        for(int i=0;i<u.lib.songs.size();i++)out.song(u.lib.songs.get(i),names.getOrDefault(i,Collections.emptySet()));
        for(int g=1;g<=5;g++){
            if(!includeSession&&g!=5)continue;
            if(g<5&&!(g<=2?u.neteaseBound:u.qqBound))continue;
            for(RemotePlaylist p:u.groupLists(g))out.remote(p);
        }
        return out;
    }
    static final class Group {
        final List<Source> members=new ArrayList<>();
        Group(Source s){members.add(s);}
        String field(int axis){
            String value="",norm="";
            for(Source s:members){
                String label=axis==0?s.artist:axis==1?s.album:axis==2?s.year:s.genre;
                if(label.isEmpty())continue;
                String n=Library.norm(label);
                if(!known(n))continue;
                if(!norm.isEmpty()&&!norm.equals(n))return "";
                value=label;norm=n;
            }
            return value;
        }
        Source first(){return members.get(0);}
        boolean matches(String q){
            if(q.isEmpty())return true;
            for(Source s:members)if(s.search.contains(q)||s.year.contains(q)||(!s.genre.isEmpty()&&s.genre.toLowerCase(Locale.ROOT).contains(q)))return true;
            return false;
        }
    }
    static final String[] AXES={"歌手","专辑","年代","曲风"};
    static final class Folder {
        final String label,key;
        final ArrayList<Group> tracks=new ArrayList<>();
        Folder(String label,String key){this.label=label;this.key=key;}
    }
    final List<Map<String,Folder>> folders=new ArrayList<>();
    private void organize(){
        for(int i=0;i<AXES.length;i++){
            Map<String,Folder> axis=new LinkedHashMap<>();
            Folder unknown=new Folder("未知"+AXES[i],"");
            for(Group g:groups){
                String label=g.field(i);
                if(label.isEmpty()){unknown.tracks.add(g);continue;}
                if(i==1){
                    String artist=g.field(0);
                    label+=" · "+(artist.isEmpty()?"未知歌手":artist);
                }
                if(i==2)label=label.substring(0,3)+"0 年代";
                String key=Library.norm(label);
                Folder folder=axis.get(key);
                if(folder==null){folder=new Folder(label,key);axis.put(key,folder);}
                folder.tracks.add(g);
            }
            if(!unknown.tracks.isEmpty())axis.put("",unknown);
            folders.add(axis);
        }
    }
    static List<Integer> localQueue(Library lib,List<Group> visible){
        Set<Integer> ids=new LinkedHashSet<>();
        for(Group g:visible)for(Source s:g.members){
            if(s.localUid.isEmpty())continue;
            int at=lib.findByUid(s.localUid);
            if(at>=0&&ExportPlan.localFile(lib.songs.get(at))!=null){ids.add(at);break;}
        }
        return new ArrayList<>(ids);
    }
    final ArrayList<Group> groups=new ArrayList<>();
    final Set<String> separate;
    int duplicates;
    RecordingIndex(Snapshot snapshot,Set<String> separate){
        this.separate=separate;
        Map<String,List<Source>> buckets=new LinkedHashMap<>();
        int currentYear=java.time.Year.now().getValue();
        for(Source s:snapshot.rows.values()){
            s.validate(currentYear);
            if(s.bucket==null)s.normalize();
            if(s.conflict||s.bucket.isEmpty()||separate.contains(s.id))groups.add(new Group(s));
            else buckets.computeIfAbsent(s.bucket,k->new ArrayList<>()).add(s);
        }
        for(List<Source> bucket:buckets.values()){
            // Validate the entire set, not adjacent pairs. No transitive duration bridges.
            int min=Integer.MAX_VALUE,max=0,seen=0;
            boolean ambiguous=false;
            Set<String> albums=new HashSet<>();
            for(Source s:bucket){
                min=Math.min(min,s.ms);max=Math.max(max,s.ms);
                if((seen&s.kind)!=0&&s.isrc.isEmpty())ambiguous=true;
                seen|=s.kind;
                if(!s.album.isEmpty())albums.add(Library.norm(s.album));
            }
            if(ambiguous||max-min>Math.min(1000,min/100)||albums.size()>1){
                for(Source s:bucket)groups.add(new Group(s));
            }else{
                Group g=new Group(bucket.get(0));
                g.members.addAll(bucket.subList(1,bucket.size()));
                if(bucket.size()>1)duplicates++;
                groups.add(g);
            }
        }
        organize();
    }
}
