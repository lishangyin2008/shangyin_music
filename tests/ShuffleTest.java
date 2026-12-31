package studio.flow;

import java.util.*;

public final class ShuffleTest {
    private static int start(Library l, int id) {
        l.current = id;
        l.shuffle.started(l);
        return id;
    }
    private static int step(Library l, int dir) { return start(l, l.adjacent(dir)); }

    private static Library fixture(int n) {
        Library l = new Library();
        for (int i=l.songs.size(); i<n; i++) {
            Library.Song s=new Library.Song("tone", "", "", 4000, i, Library.DEMO);
            s.files.add(new Library.FileRef("asset:fixture.wav","audio/wav",44100,16,0));
            l.songs.add(s);
            l.queue.add(i);
        }
        l.setMode(2,true);
        return l;
    }

    public static void main(String[] args) {
        Library l=fixture(5);
        List<String> fixed=Arrays.asList("demo-0","demo-3","demo-1","demo-4","demo-2");
        l.shuffle.restore(l,fixed,0);
        long assembled = l.queueVersion;
        l.selectPlaylistTrack(4, true, assembled);
        assert assembled == l.queueVersion && fixed.equals(l.shuffle.snapshot());
        Library changed = fixture(5);
        changed.selectPlaylistTrack(4,false,changed.queueVersion);
        assert changed.queue.equals(Collections.singletonList(4));
        changed.setQueue(Arrays.asList(0,1,2,3,4));
        changed.selectPlaylistTrack(1,true,changed.queueVersion-1);
        assert changed.queue.equals(Collections.singletonList(1));
        for(int n=0;n<20;n++){
            start(l,4);
            for(int id:new int[]{1,3,0}) assert step(l,-1)==id;
            for(int id:new int[]{3,1,4,2}) assert step(l,1)==id;
            assert step(l,1)==0 && step(l,-1)==2;
            assert fixed.equals(l.shuffle.snapshot());
        }
        start(l,4);
        // Requests arrive before any of the three decoders has started.
        for(int id:new int[]{1,3,0}) { l.current=l.adjacent(-1); assert l.current==id; }
        assert l.shuffle.position()==3;
        l.shuffle.cancelMove();
        assert l.shuffle.committedSlot(-1)==4 && step(l,1)==2;
        start(l,3);
        l.current=l.adjacent(1);
        assert l.current==1;
        l.shuffle.cancelMove();
        assert l.shuffle.position()==1 && fixed.equals(l.shuffle.snapshot());
        assert l.shuffle.afterFailure(l, s->!s.uid.equals("demo-4"))==2;
        l.shuffle.cancelMove();
        assert l.shuffle.afterFailure(l,s->false)==-1;
        assert step(l,1)==1; // retry from the last committed position
        start(l,4);
        assert step(l,-1)==1;
        l.setQueue(Arrays.asList(4,0,1,3,2,2));
        assert fixed.equals(l.shuffle.snapshot());
        l.setQueue(Arrays.asList(0,1,2,4));
        assert step(l,-1)==0 && step(l,1)==1;
        l.setQueue(Arrays.asList(0,1,2,3,4));
        assert l.shuffle.snapshot().equals(Arrays.asList("demo-0","demo-1","demo-4","demo-2","demo-3"));
        l.setQueue(Arrays.asList(2,3));
        assert l.shuffle.position()==-1;
        start(l,2);
        assert step(l,-1)==3 && step(l,1)==2;
        l.setQueue(Collections.singletonList(2));
        assert step(l,-1)==2 && step(l,1)==2;
        l.songs.get(2).files.clear();
        l.shuffle.queueChanged(l);
        assert l.shuffle.snapshot().isEmpty();
        l.songs.get(2).files.add(new Library.FileRef("asset:fixture.wav","audio/wav",44100,16,0));
        l.shuffle.queueChanged(l);
        assert l.shuffle.snapshot().size()==1;
        l.queue.clear();
        l.queueVersion++;
        assert l.adjacent(1)==2;
        l.setQueue(Arrays.asList(0,1,2,3,4));
        l.setMode(0,true);
        assert l.shuffle.snapshot().isEmpty() && l.adjacent(-1)==1 && l.adjacent(1)==3;
        l.setMode(1,true);
        assert l.adjacent(1)==3 && l.adjacent(-1)==1;
        l.setMode(2,true);
        l.shuffle.restore(l,Arrays.asList("demo-0","gone","demo-2","demo-0"),2);
        assert l.shuffle.committedSlot(-1)==2 && l.shuffle.snapshot().size()==5;
        assert step(l,-1)==0;
        l.shuffle.reshuffle(l,true);
        assert l.shuffle.position()==0 && l.shuffle.snapshot().size()==5;
        l=fixture(15000);
        List<String> order=l.shuffle.snapshot();
        Set<Integer> visited=new HashSet<>();
        for(int i=0;i<15000;i++) assert visited.add(step(l,1));
        assert l.current==0 && l.shuffle.snapshot().equals(order);
        for(int i=0;i<800;i++) step(l,1);
        Library restored=fixture(15000);
        Collections.swap(restored.songs, 0, 1);
        restored.shuffle.restore(restored,order,l.shuffle.position());
        restored.current=restored.shuffle.committedSlot(-1);
        assert restored.now().uid.equals(order.get(800));
        for(int i=801;i<=15000;i++){
            step(restored,1);
            assert restored.now().uid.equals(order.get(i%15000));
        }
        assert restored.current==1;
        System.out.println("PASS fixed shuffle: A-D-B-E-C, burst, manual, failure, edits, wrap, migration, 15000 stable IDs");
    }
}
