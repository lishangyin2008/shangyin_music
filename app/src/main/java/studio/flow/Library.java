package studio.flow;
import java.util.*;
import java.text.Normalizer;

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
        String name,artist,album;
        int time,art,origins;
        boolean liked;
        ArrayList<FileRef> files=new ArrayList<>();
        Song(String n,String a,String b,int ms,int cover,int from){
            name=n;artist=a;album=b;time=ms;art=cover;origins=from;
        }
        boolean playable(){return !files.isEmpty();}
        boolean demo(){return (origins&DEMO)!=0;}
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
    final ArrayList<Song> songs=new ArrayList<>();
    final ArrayList<Integer> deck=new ArrayList<>(), history=new ArrayList<>(),queue=new ArrayList<>();
    int current,activeFile,mode,prefer=1; // sequential / loop current / shuffle
    Library(){
        for(int i=0;i<4;i++){
            Song s=new Song(NAMES[i],"Flow Studio","流音原声",32000,i,DEMO);
            s.files.add(new FileRef("asset:s"+i+".mp3","audio/mpeg",48000,0,320));
            songs.add(s);deck.add(i);queue.add(i);
        }
    }
    Song now(){return songs.get(current);}
    static String norm(String s){return Normalizer.normalize(s,Normalizer.Form.NFKC).trim().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");}
    static boolean same(Song a,Song b){
        return !a.demo()&&!b.demo()&&a.time>0&&b.time>0&&Math.abs((long)a.time-b.time)<=2000
            &&!a.artist.isEmpty()&&!b.artist.isEmpty()&&norm(a.artist).equals(norm(b.artist))
            &&norm(a.name).equals(norm(b.name))&&(a.album.isEmpty()||b.album.isEmpty()||norm(a.album).equals(norm(b.album)));
    }
    private final Map<String,List<Integer>> byTitle=new HashMap<>();
    private final Map<String,Integer> byUri=new HashMap<>();
    private int indexed=4;
    private void indexPending(){
        while(indexed<songs.size()){
            Song song=songs.get(indexed);
            byTitle.computeIfAbsent(norm(song.name),key->new ArrayList<>()).add(indexed);
            for(FileRef f:song.files)byUri.put(f.uri,indexed);
            indexed++;
        }
    }
    int add(Song in){
        indexPending();
        for(FileRef f:in.files)if(byUri.containsKey(f.uri))return byUri.get(f.uri);
        int found=-1;
        for(int i:byTitle.getOrDefault(norm(in.name),Collections.emptyList())){
            Song old=songs.get(i);
            if(same(old,in))found=found==-1?i:-2;
            else if(!in.playable()&&!old.playable()&&old.time==0&&in.time==0&&
                    old.artist.equals(in.artist)&&old.album.equals(in.album)&&old.origins==in.origins)return i;
        }
        if(found<0){songs.add(in);return songs.size()-1;}
        Song old=songs.get(found);
        old.origins|=in.origins;old.files.addAll(in.files);
        for(FileRef f:in.files)byUri.put(f.uri,found);
        if(old.album.isEmpty())old.album=in.album;
        if(in.playable())old.time=in.time;
        return found;
    }
    ArrayList<Integer> candidates(Song song){
        ArrayList<Integer> ids=new ArrayList<>();
        for(int i=0;i<song.files.size();i++)ids.add(i);
        String tier=new String[]{"","HD","无损","Hi-Res"}[prefer];
        if(prefer!=0)Collections.sort(ids,(a,b)->Boolean.compare(song.files.get(b).tier().equals(tier),song.files.get(a).tier().equals(tier)));
        return ids;
    }
    void remember(int i){
        history.remove(Integer.valueOf(i));history.add(0,i);
        if(history.size()>100)history.remove(history.size()-1);
    }
    ArrayList<Integer> shown(String q,int filter){
        String term=norm(q);
        ArrayList<Integer> res=new ArrayList<>();
        int n=filter==2?history.size():songs.size();
        for(int j=0;j<n;j++){
            int i=filter==2?history.get(j):j;
            Song s=songs.get(i);
            if(filter==1&&!s.liked||filter==3&&(s.origins&LOCAL)==0||filter==4&&s.exportable()==null)continue;
            if(term.isEmpty()||norm(s.name+" "+s.artist+" "+s.album+" "+s.sources()).contains(term))res.add(i);
        }
        return res;
    }
    void setQueue(List<Integer> list){
        ArrayList<Integer> valid=new ArrayList<>();
        for(int id:list)if(songs.get(id).playable())valid.add(id);
        if(!valid.isEmpty()){queue.clear();queue.addAll(valid);}
    }
    int adjacent(int dir){
        int index=queue.indexOf(current);
        if(mode==2&&queue.size()>1&&dir>0)dir=1+(int)(Math.random()*(queue.size()-1));
        return queue.get((index+dir+queue.size())%queue.size());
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
        int n=col(h,"song_name","歌名","歌曲名","title"),a=col(h,"artist_names","歌手","artist"),d=col(h,"duration_ms","时长毫秒"),al=col(h,"album_name","专辑","album");
        if(n<0||a<0)throw new IllegalArgumentException("请检查歌名和歌手列");
        ArrayList<Song> data=new ArrayList<>();
        for(int i=1;i<rows.size();i++){
            List<String> r=rows.get(i);String name=field(r,n);if(name.isEmpty())continue;
            int ms=0;try{ms=Math.max(0,Integer.parseInt(field(r,d)));}catch(Exception ignored){}
            data.add(new Song(name,field(r,a),field(r,al),ms,-1,origin));
        }
        return data;
    }
    static int col(List<String> row,String... keys){for(String key:keys)if(row.contains(key))return row.indexOf(key);return -1;}
    static String field(List<String> r,int k){return k<0||k>=r.size()?"":r.get(k);}
}
