package studio.flow;

import java.util.*;
import static studio.flow.Icons.*;
import studio.flow.provider.ArtistInfo;
import studio.flow.provider.RemotePlaylist;
import studio.flow.Library.Song;
import studio.flow.provider.OnlineTrack;

/** Search owns ephemeral results. Opening it never adds tracks to the library. */
final class SearchPage {
    static final int HISTORY_LIMIT=6;
    static void remember(List<String> history,String input){
        String term=input.trim(),key=Library.norm(term);
        if(key.isEmpty())return;
        history.removeIf(previous->Library.norm(previous).equals(key));
        history.add(0,term);
        while(history.size()>HISTORY_LIMIT)history.remove(history.size()-1);
    }

    // browseItems replaces the list on every library revision, term or source change.
    // Only suppress exact provider IDs already visible in this result, never similar titles.
    private List<Integer> indexed;
    private final Set<Long> netease=new HashSet<>();
    private final Set<String> qq=new HashSet<>();

    ArrayList<OnlineTrack> online(Studio u){
        ArrayList<OnlineTrack> result=new ArrayList<>();
        if(u.tab!=Navigation.SEARCH||u.query.trim().isEmpty()||u.source==Library.LOCAL
            ||u.globalSourceOrder==3||u.onlineResults.isEmpty())return result;
        List<Integer> rows=u.browseItems();
        if(rows!=indexed){
            indexed=rows;
            netease.clear();qq.clear();
            for(int id:rows){
                Song song=u.lib.songs.get(id);
                if(song.neteaseId>0)netease.add(song.neteaseId);
                if(song.qqMid!=null&&!song.qqMid.isEmpty())qq.add(song.qqMid);
            }
        }
        for(OnlineTrack track:u.onlineResults){
            if(u.source!=0&&(track.origins&u.source)==0)continue;
            if(netease.contains(track.neteaseId)||qq.contains(track.qqMid))continue;
            result.add(track);
        }
        return result;
    }

    static final int SONG=0, ARTIST=1, ALBUM=2, PLAYLIST=3;
    private static final String[] TYPES={"单曲","歌手","专辑","歌单"};
    private static final String[] HINTS={"搜索歌名、歌手或专辑","搜索歌手","搜索库内专辑","搜索已有歌单"};
    private static final int[] MASKS={0,Library.LOCAL,Library.NETEASE,Library.QQ};
    private static final String[] SOURCES={"全部","本地","网易云","QQ 音乐"};
    int type;
    boolean filters,loading;
    final ArrayList<String> suggestions=new ArrayList<>();
    private final float[] offsets=new float[4];
    private final ArrayList<Group> groups=new ArrayList<>();
    private List<Integer> grouped;
    private int groupType;
    Group detail;

    static final class Group {
        final String name,subtitle;
        final ArrayList<Integer> tracks=new ArrayList<>();
        Group(String name,String subtitle){this.name=name;this.subtitle=subtitle;}
    }

    void reset(Studio u){
        detail=null;filters=false;
        Arrays.fill(offsets,0);u.scroll=0;
        grouped=null;groups.clear();indexed=null;netease.clear();qq.clear();
        directoryVersion=Long.MIN_VALUE;lists.clear();listNames.clear();
    }
    void choose(Studio u,int next){
        if(next<0||next>=TYPES.length)return;
        if(detail==null)offsets[type]=u.scroll;
        detail=null;filters=false;type=next;
        u.scroll=offsets[type];
    }
    boolean back(Studio u){
        if(filters){filters=false;return true;}
        if(detail==null)return false;
        detail=null;u.scroll=offsets[type];return true;
    }
    boolean open(Studio u,int index){
        if(index<0||index>=groups.size())return false;
        offsets[type]=u.scroll;
        detail=groups.get(index);u.scroll=0;
        return true;
    }
    List<Integer> queue(Studio u){return detail!=null?detail.tracks:u.browseItems();}
    boolean canSearchOnline(Studio u){
        return u.tab==Navigation.SEARCH&&type<=ARTIST&&u.source!=Library.LOCAL
            &&u.globalSourceOrder!=3&&!u.query.trim().isEmpty();
    }
    String hint(){
        return HINTS[type];
    }

    private void group(Studio u){
        List<Integer> matches=u.browseItems();
        if(grouped==matches&&groupType==type)return;
        grouped=matches;groupType=type;
        groups.clear();
        String term=Library.norm(u.query);
        Map<String,Group> byName=new LinkedHashMap<>();
        for(int id:matches){
            Song song=u.lib.songs.get(id);
            String name=type==ARTIST?song.artist:song.album;
            String key=Library.norm(name);
            if(key.isEmpty()||!key.contains(term))continue;
            if(type==ALBUM)key+="\n"+Library.norm(song.artist);
            Group g=byName.get(key);
            if(g==null){
                g=new Group(name,type==ARTIST?"资料库":song.artist);
                byName.put(key,g);groups.add(g);
            }
            g.tracks.add(id);
        }
    }

    private static final class ListHit {
        final String name,label,action,cover;
        ListHit(String name,String label,String action,String cover){
            this.name=name;this.label=label;this.action=action;this.cover=cover;
        }
    }
    private final ArrayList<ListHit> lists=new ArrayList<>();
    private final Map<String,String> listNames=new HashMap<>();
    private String listTerm="",listQuery="";
    private boolean match(String name){
        if(listNames.size()>4096)listNames.clear();
        return listNames.computeIfAbsent(name,Library::norm).contains(listTerm);
    }
    // Re-read the small playlist directory on changes. Never fetch a playlist's contents here.
    private long directoryVersion=Long.MIN_VALUE;
    private void playlists(Studio u){
        long version=u.source+31L*u.globalSourceOrder;
        for(Library.Playlist p:u.lib.playlists)
            version=31*version+System.identityHashCode(p)+p.name.hashCode()+p.songIds.size();
        for(int g=1;g<=5;g++)for(int i=0;i<u.groupCount(g);i++){
            RemotePlaylist p=u.groupLists(g).get(i);
            version=31*version+System.identityHashCode(p)+p.name.hashCode()+31L*p.trackCount+p.tracks.size()+p.syncedAt;
        }
        if(version==directoryVersion&&listQuery.equals(u.query))return;
        directoryVersion=version;listQuery=u.query;listTerm=Library.norm(listQuery);
        lists.clear();
        if(u.source==0||u.source==Library.LOCAL)for(Library.Playlist p:u.lib.playlists)
            if(match(p.name))lists.add(new ListHit(p.name,"本机  ·  "+p.songIds.size()+" 首","pl:"+p.id,""));
        if(u.source==Library.LOCAL||u.globalSourceOrder==3)return;
        Set<String> seen=new HashSet<>();
        for(int g=1;g<=5;g++)for(int i=0;i<u.groupCount(g);i++){
            RemotePlaylist p=u.groupLists(g).get(i);
            if((u.source!=0&&u.source!=p.platform.originBit)||!match(p.name))continue;
            if(p.id>0&&!seen.add(p.platform+"/"+p.id))continue;
            lists.add(new ListHit(p.name,p.platform.label+"  ·  "+p.countLabel(),
                "extPl:"+Studio.GROUP_KEYS[g]+":"+i,p.coverUrl));
        }
    }

    final Spring selection=Spring.fromResponse(0,.26f,.88f,.002f);
    private boolean sourceMode;
    private int scope(int source){
        for(int i=0;i<MASKS.length;i++)if(source==MASKS[i])return i;
        return 0;
    }
    boolean animate(Studio u,float dt){
        int target=filters?scope(u.source):type;
        if(sourceMode!=filters||u.sound.reduceMotion||u.tab!=Navigation.SEARCH){
            selection.snap(target);
            sourceMode=filters;
            return false;
        }
        selection.setTarget(target);
        return selection.step(dt);
    }
    void draw(Studio u){
        float w=u.w,y=u.top+68;
        int scope=scope(u.source);
        String filter=scope==0?"筛选":SOURCES[scope];
        u.g.fill(w-152,u.top+13,88,34,17,filters||scope!=0?0x22ffffff:0x10ffffff);
        InteractionKit.highlight(u,"searchFilter",w-152,u.top+13,88,34);
        u.center(filter,w-117,u.top+30,13,true,scope!=0?u.accent():Theme.TEXT_PRIMARY,62);
        u.icon(DOWN,w-79,u.top+30,12,1.7f,Theme.TEXT_SECONDARY);
        u.hit(w-154,u.top+6,92,48,"searchFilter","音源筛选，当前"+SOURCES[scope]);
        u.glass(20,y,w-40,46,23,0x20ffffff,0x12ffffff,false);
        if(u.editing)u.g.edge(20,y,w-40,46,23,1,Spring.withAlpha(u.accent(),.65f));
        u.icon(FIND,44,y+23,18,1.8f,Theme.TEXT_SECONDARY);
        boolean empty=u.query.trim().isEmpty();
        if(!u.editing)u.left(empty?hint():u.query,66,y+23,14,false,empty?Theme.TEXT_TERTIARY:Theme.TEXT_PRIMARY,w-136);
        u.hit(20,y-1,w-40,48,"input","输入搜索内容");
        if(!u.query.isEmpty()){
            InteractionKit.highlight(u,"clear",w-61,y+6,34,34);
            u.icon(X,w-44,y+23,16,1.9f,Theme.TEXT_SECONDARY);
            u.hit(w-68,y-1,48,48,"clear","清空关键词");
        }
        y+=51;
        float unit=(w-40)/4;
        float index=selection.target==(filters?scope:type)?Spring.clamp(selection.value,0,3):(filters?scope:type);
        u.g.fill(20,y+4,w-40,40,20,0x0effffff);
        u.liquidCapsule(23+index*unit,y+7,unit-6,34,17);
        for(int i=0;i<4;i++){
            float x=20+i*unit;
            boolean chosen=filters?scope==i:type==i;
            String label=filters?SOURCES[i]:TYPES[i];
            InteractionKit.highlight(u,filters?"source:"+MASKS[i]:"searchType:"+i,x+3,y+7,unit-6,34);
            u.center(label,x+unit/2,y+24,13.5f,chosen,chosen?Theme.TEXT_PRIMARY:Theme.TEXT_SECONDARY,unit);
            u.hit(x,y,unit,48,filters?"source:"+MASKS[i]:"searchType:"+i,label+(chosen?"，已选":""));
        }
        y+=48;
        if(empty)landing(u,y);
        else if(detail!=null)tracks(u,y,detail.tracks,Collections.emptyList());
        else if(type==SONG)tracks(u,y,u.browseItems(),u.filteredOnline());
        else directory(u,y);
    }
    private float begin(Studio u,float y,float height){
        u.upper=y;
        u.maxScroll=Math.max(0,height+y-u.lower+12);
        u.scroll=Math.min(u.scroll,u.maxScroll);
        u.g.save();u.g.clip(0,y,u.w,Math.max(1,u.paintEnd()-y),0);
        return y-u.scroll+u.overscrollY;
    }
    private void end(Studio u){u.g.restore();u.upper=0;}
    private void addSuggestion(Studio u,String text){
        if(text.isEmpty()||text.length()>120||suggestions.contains(text))return;
        for(String old:u.recentQueries)if(Library.norm(old).equals(Library.norm(text)))return;
        suggestions.add(text);
    }
    private void landing(Studio u,float y){
        suggestions.clear();
        if(type==PLAYLIST){
            playlists(u);
            for(ListHit item:lists){
                addSuggestion(u,item.name);
                if(suggestions.size()>=4)break;
            }
        }else{
            if(u.lib.history.isEmpty()&&!u.lib.songs.isEmpty()){
                Song current=u.lib.now();
                if(u.source==0||(current.origins&u.source)!=0)
                    addSuggestion(u,type==ARTIST?current.artist:type==ALBUM?current.album:current.name);
            }
            for(int id:u.lib.history){
                if(id<0||id>=u.lib.songs.size())continue;
                Song s=u.lib.songs.get(id);
                if(u.source!=0&&(s.origins&u.source)==0)continue;
                addSuggestion(u,type==ARTIST?s.artist:type==ALBUM?s.album:s.name);
                if(suggestions.size()>=4)break;
            }
        }
        int recent=Math.min(HISTORY_LIMIT,u.recentQueries.size());
        // On short IME viewports keep the final pair of history chips fully reachable.
        boolean compact=u.lower-y<190;
        if(compact&&suggestions.size()>2)suggestions.subList(2,suggestions.size()).clear();
        int heading=compact?30:48;
        float height=(recent==0?0:48+48*((recent+1)/2))+(suggestions.isEmpty()?0:heading+48*((suggestions.size()+1)/2));
        float pos=begin(u,y,height);
        if(recent>0){
            u.left("搜索历史",22,pos+24,16,true,Theme.TEXT_PRIMARY,u.w-110);
            InteractionKit.highlight(u,"forgetQueries",u.w-86,pos+6,66,36);
            u.right("清空",u.w-22,pos+24,13,false,Theme.TEXT_SECONDARY,64);
            u.hit(u.w-86,pos,66,48,"forgetQueries","清空搜索历史");
            pos=chips(u,pos+48,u.recentQueries.subList(0,recent),"recentQuery:");
        }
        if(!suggestions.isEmpty()){
            u.left(type==PLAYLIST?"已有歌单":"试试搜索",22,pos+heading/2f,15,true,Theme.TEXT_PRIMARY,u.w-44);
            chips(u,pos+heading,suggestions,"suggest:");
        }
        end(u);
    }
    private float chips(Studio u,float y,List<String> terms,String action){
        float width=(u.w-52)/2;
        for(int i=0;i<terms.size();i++){
            float x=22+(i%2)*(width+8),t=y+(i/2)*48;
            u.g.fill(x,t+6,width,36,18,0x12ffffff);
            InteractionKit.highlight(u,action+i,x,t+6,width,36);
            u.icon(FIND,x+17,t+24,13,1.6f,Theme.TEXT_TERTIARY);
            u.left(terms.get(i),x+31,t+24,13,false,Theme.TEXT_SECONDARY,width-43);
            u.hit(x,t,width,48,action+i,terms.get(i));
        }
        return y+48*((terms.size()+1)/2);
    }
    private float summary(Studio u,float y,int count){
        String text;
        if(detail!=null){
            text="‹  "+detail.name+"  ·  "+count+" 首";
            u.hit(20,y,u.w-40,48,"searchUp","返回"+TYPES[type]+"列表");
        }else{
            String state=u.globalSourceOrder==3?"离线 · 已存记录":u.source==Library.LOCAL?"本地":
                type==PLAYLIST?"已有歌单":type==ALBUM?"库内专辑":u.onlineStatus;
            text=(count>0?count+" "+(type==SONG?"首":"项"):(loading?"搜索中":"没有找到相关"+TYPES[type]))
                +(state.isEmpty()?"":"  ·  "+state);
        }
        float h=detail==null?32:48;
        u.left(text,22,y+h/2,detail==null?12.5f:15,detail!=null,Theme.TEXT_SECONDARY,u.w-44);
        return y+h;
    }
    private void tracks(Studio u,float y,List<Integer> rows,List<OnlineTrack> online){
        y=summary(u,y,rows.size()+online.size());
        if(!online.isEmpty()){u.folderBar(y,false);y+=54;}
        float base=begin(u,y,rows.size()*66f+(online.isEmpty()?0:30+online.size()*66f));
        for(int i=Math.max(0,(int)((u.upper-base)/66));i<rows.size()&&base+i*66<u.paintEnd();i++)
            u.row(rows.get(i),base+i*66,"row",false,i+1<rows.size());
        if(!online.isEmpty()){
            float pos=base+rows.size()*66;
            u.left("在线歌曲",22,pos+14,12.5f,true,Theme.TEXT_SECONDARY,u.w-44);
            for(int i=0;i<online.size();i++)u.onlineRow(online.get(i),"online:"+i,pos+30+i*66,i+1<online.size());
        }
        end(u);
    }
    private void directory(Studio u,float y){
        if(type==PLAYLIST)playlists(u);else group(u);
        List<ArtistInfo> artists=type==ARTIST?u.filteredArtists():Collections.emptyList();
        int local=type==PLAYLIST?lists.size():groups.size(),count=local+artists.size();
        y=summary(u,y,count);
        float base=begin(u,y,count*64f);
        for(int i=Math.max(0,(int)((u.upper-base)/64));i<count&&base+i*64<u.paintEnd();i++){
            float row=base+i*64;
            if(type==PLAYLIST){
                ListHit item=lists.get(i);
                u.groupedPlaylistRow(LIB,0xff293749,item.cover,Integer.MIN_VALUE,item.name,item.label,item.action,row,i+1<count);
            }else if(i<local){
                Group item=groups.get(i);
                u.groupedPlaylistRow(type==ARTIST?USER:MUSIC,0xff293749,"",Integer.MIN_VALUE,item.name,
                    item.subtitle+"  ·  "+item.tracks.size()+" 首","searchGroup:"+i,row,i+1<count);
            }else{
                ArtistInfo artist=artists.get(i-local);
                u.groupedPlaylistRow(USER,0xff293749,artist.avatarUrl,Integer.MIN_VALUE,artist.name,
                    "在线  ·  "+artist.sourceLabel(),"artist:"+(i-local),row,i+1<count);
            }
        }
        end(u);
    }
}
