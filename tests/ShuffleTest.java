package studio.flow;

import java.util.*;

public final class ShuffleTest {
    private static int start(Library l, int id) {
        l.current = id;
        l.shuffle.started(l.now().uid);
        return id;
    }
    private static int step(Library l, int dir) { return start(l, l.adjacent(dir)); }

    public static void main(String[] args) {
        Library l = new Library();
        l.setMode(2,true);
        assert step(l,-1) == 0;
        int b=step(l,1), c=step(l,1);
        assert b!=0 && c!=b;
        assert step(l,-1)==b && step(l,-1)==0 && step(l,1)==b;
        List<String> saved=l.shuffle.snapshot();
        int pos=l.shuffle.position();
        l=new Library();
        l.setMode(2,false);
        l.shuffle.restore(l,saved,pos);
        l.current=b;
        l.setQueue(Arrays.asList(3,2,1,0));
        assert step(l,1)==c;
        assert step(l,-1)==b;
        l.shuffle.started(l.now().uid);
        assert step(l,1)==c;
        // Force A,B,C then remove B and verify both directions.
        l.shuffle.clear();
        start(l,0); start(l,1); start(l,2);
        l.setQueue(Arrays.asList(0,2,3));
        assert step(l,-1)==0 && step(l,1)==2;
        l.setQueue(Arrays.asList(0,1,2,3));
        assert step(l,-1)==0;
        l.current=l.adjacent(1); // failed preparation must not commit
        assert l.current==2 && l.shuffle.position()==0;
        l.shuffle.cancelMove();
        start(l,3);
        assert l.shuffle.snapshot().equals(Arrays.asList("demo-0","demo-3"));
        assert step(l,-1)==0 && step(l,1)==3;
        l.setQueue(Arrays.asList(1,2));
        assert l.shuffle.snapshot().isEmpty();
        start(l,1);
        assert step(l,-1)==1 && step(l,1)==2;
        l.setQueue(Collections.singletonList(2));
        assert step(l,-1)==2 && step(l,1)==2;
        l.setQueue(Arrays.asList(0,1,2,3));
        l.setMode(0,true);
        assert l.shuffle.snapshot().isEmpty() && l.adjacent(-1)==1 && l.adjacent(1)==3;
        l.setMode(1,true);
        assert l.adjacent(1)==3 && l.adjacent(-1)==1;
        l.setMode(2,true);
        assert step(l,-1)==2;
        for(int i=0;i<600;i++)start(l,i%4);
        assert l.shuffle.snapshot().size()==ShuffleHistory.LIMIT;
        l.shuffle.restore(l,Collections.singletonList("unknown"),99);
        assert l.shuffle.snapshot().isEmpty();
        System.out.println("PASS shuffle: actual starts, forward, repeat, failed request, queue edits, restart, modes, cap");
    }
}
