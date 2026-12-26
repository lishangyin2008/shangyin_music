package studio.flow;
public final class FlowTest {
    public static void main(String[] args){
        Library lib=new Library();
        Studio ui=new Studio(lib);
        assert ui.lib.deck.size()==4;
        assert lib.adjacent(-1)==3;
        assert lib.adjacent(1)==1;
        System.out.println("Flow smoke test passed.");
    }
}
