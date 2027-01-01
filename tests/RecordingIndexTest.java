package studio.flow;
import java.util.*;
import static studio.flow.Library.*;
import static studio.flow.RecordingIndex.*;
import studio.flow.provider.*;

public class RecordingIndexTest {
    static Song song(String name,int origin){
        return new Song(name,"林风","春日",180000,-1,origin);
    }
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static RecordingIndex index(Song... songs){
        Snapshot snap=new Snapshot();
        for(Song song:songs)snap.song(song,Collections.emptyList());
        return new RecordingIndex(snap,Collections.emptySet());
    }
    public static void main(String[] args){
        Studio u=new Studio(new Library());
        check(capture(u,true).rows.isEmpty());
        Song a=song("Ａ 风",NETEASE),b=song("a  风",QQ),c=song("a 风",LOCAL);
        a.neteaseId=4;b.qqMid="4";a.liked=true;
        c.time+=500;
        check(index(a,b,c).duplicates==1);
        for(String version:new String[]{" (Live)"," (现场)"," 翻唱"," 重制版"," (Remix)"," 伴奏"}){
            check(index(a,song(a.name+version,QQ)).duplicates==0);
        }
        b.artist="林峰";check(index(a,b).duplicates==0);
        b.artist="";check(index(a,b).duplicates==0);
        b.artist="林风";b.album="";check(index(a,b).duplicates==0);
        b.album=a.album;b.time=0;check(index(a,b).duplicates==0);
        b.time=181300;check(index(a,c,b).duplicates==0);
        b.time=a.time;
        check(index(a,b,song(a.name,QQ)).duplicates==0);
        a.isrc="CN-A12-24-12345";b.isrc="cna122412345";
        b.album="";check(index(a,b).duplicates==1);
        b.isrc="CNA122412346";check(index(a,b).duplicates==0);
        b.isrc="broken";check(index(a,b).duplicates==0);
        b.isrc=a.isrc;b.album=a.album;
        check(index(a,b,c).groups.size()==2);
        List<Song> csv=parse("title,artist,duration_ms,ISRC\nStar,Test,123000,USZZZ2400001",QQ);
        check(csv.get(0).isrc.equals("USZZZ2400001"));
        u.lib.songs.addAll(Arrays.asList(a,b,c));
        u.lib.playlists.add(new Playlist("p","旧歌单",0));
        u.lib.playlists.get(0).songIds.add(4);
        RemotePlaylist r=new RemotePlaylist();r.name="收藏来源";
        r.tracks.add(OnlineTrack.netease(4,a.name,a.artist,a.album,a.time,"",false));
        r.tracks.add(OnlineTrack.netease(5,"另一首","风","声",40000,"",false));
        u.neteaseSubscribed.add(r);
        check(capture(u,true).rows.size()==3);
        u.neteaseBound=true;
        Snapshot snap=capture(u,true);
        check(snap.rows.size()==4&&snap.rows.get("n:4").lists.size()==2);
        check(new RecordingIndex(snap,Collections.singleton("q:4")).duplicates==0);
        check(new RecordingIndex(snap,Collections.emptySet()).duplicates==1);
        check(a.liked&&u.lib.playlists.get(0).songIds.equals(Arrays.asList(4))&&r.tracks.size()==2);
        for(int i=0;i<5000;i++)u.lib.songs.add(song("合成曲目"+i,LOCAL));
        snap=capture(u,true);
        RecordingIndex big=new RecordingIndex(snap,Collections.emptySet());
        check(big.groups.size()==5003&&big.groups.stream().filter(g->g.matches("合成曲目4999")).count()==1);
        System.out.println("PASS recording index: 5004 sources, ISRC, ambiguity, versions, account boundary, split/restore, unchanged originals");
    }
}
