package studio.flow;

import java.util.*;
import studio.flow.provider.OnlineTrack;
import studio.flow.provider.RemotePlaylist;

public final class DailyMixTest {
    private static Library.Song file(Library lib,String title){
        Library.Song s=new Library.Song(title,"Synth","",62000,-lib.songs.size()-1,Library.LOCAL);
        s.files.add(new Library.FileRef("content://synthetic/"+lib.songs.size(),"audio/mpeg",44100,16,192));
        lib.songs.add(s);
        return s;
    }
    public static void main(String[] args){
        Studio u=new Studio(new Library());Library lib=u.lib;
        DailyMix mix=new DailyMix();
        long day=21182;
        file(lib,"Not in a playlist");
        mix.update(u,day,false);assert mix.ids.isEmpty();
        Library.Playlist list=lib.createPlaylist("本机合成");
        RemotePlaylist ne=new RemotePlaylist(OnlineTrack.Platform.NETEASE,8,"合成收藏","","",6,true);
        RemotePlaylist qq=new RemotePlaylist(OnlineTrack.Platform.QQ,9,"合成创建","","",2,false);
        u.neteaseBound=u.qqBound=true;u.neteaseSubscribed.add(ne);u.qqPlaylists.add(qq);
        file(lib,"Match by ID").neteaseId=43;
        file(lib,"Match by title");
        file(lib,"Ambiguous");file(lib,"Ambiguous");
        ne.tracks.add(OnlineTrack.netease(43,"Other label","","",0,"",false));
        ne.tracks.add(OnlineTrack.netease(44,"Metadata only","Synth","",62000,"",false));
        ne.tracks.add(OnlineTrack.netease(45,"Ambiguous","Synth","",62000,"",false));
        qq.tracks.add(OnlineTrack.qq("sample","Match by title","Synth","",62000,"",false));
        mix.invalidate();mix.update(u,day,false);
        assert mix.ids.size()==2&&mix.ids.containsAll(Arrays.asList(5,6));
        assert mix.source(5).contains("网易云")&&mix.source(6).contains("QQ 音乐");
        int start=lib.songs.size();
        for(int i=0;i<47;i++){
            file(lib,"Synth "+i);list.songIds.add(start+i);
        }
        list.songIds.add(start);list.songIds.add(-1);
        List<Integer> original=new ArrayList<>(list.songIds),queue=new ArrayList<>(lib.queue);
        int songs=lib.songs.size();mix.invalidate();mix.update(u,day,false);
        List<Integer> first=new ArrayList<>(mix.ids);
        assert new HashSet<>(first).size()==15&&first.contains(5)&&first.contains(6)&&!first.contains(4);
        lib.remember(start);mix.update(u,day,false);assert mix.ids.equals(first);
        mix.invalidate();mix.update(u,day,false);assert mix.ids.equals(first);
        mix.update(u,day,true);assert Collections.disjoint(first,mix.ids);
        List<Integer> second=new ArrayList<>(mix.ids);
        mix.update(u,day,false);assert mix.ids.equals(second);
        mix.update(u,day+1,false);assert mix.round==0&&!mix.ids.equals(first);
        assert original.equals(list.songIds)&&queue.equals(lib.queue)&&songs==lib.songs.size();
        assert ne.tracks.size()==3&&qq.tracks.size()==1&&lib.songs.get(6).qqMid.isEmpty();
        lib.setQueue(first,true);
        for(int order=0;order<4;order++)
            assert QualityPlan.options(lib,lib.songs.get(5),order).stream().allMatch(c->c.provider==0);
        lib.setQueue(queue);
        assert !lib.localQueue&&QualityPlan.options(lib,lib.songs.get(5),1).stream().anyMatch(c->c.provider!=0);
        u.qqBound=u.neteaseBound=false;mix.invalidate();mix.update(u,day,false);
        assert !mix.ids.contains(5)&&!mix.ids.contains(6);
        u.tab=Navigation.SHELF;
        u.shelf.change(u,2);u.shelf.mix.update(u,day,false);
        assert !u.shelf.mix.ids.isEmpty();
        u.navigation.go(u,Navigation.MINE);
        lib.deletePlaylist(list.id);
        u.navigation.go(u,Navigation.SHELF);u.shelf.mix.update(u,day,false);
        assert u.shelf.mix.ids.isEmpty();
        System.out.println("PASS daily playlist records, three sources, stable date, rotate, dedupe, no mutation");
    }
}
