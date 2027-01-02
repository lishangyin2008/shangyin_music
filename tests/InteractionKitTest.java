package studio.flow;

public final class InteractionKitTest {
    public static void main(String[] args) {
        assert InteractionKit.ticks("toggleAutoSync");
        assert InteractionKit.ticks("audioLevel");
        assert InteractionKit.ticks("plPlatform:3");
        assert !InteractionKit.ticks("eq:1");
        assert !InteractionKit.ticks("dismiss");
        assert InteractionKit.fraction(-1)==0;
        assert InteractionKit.fraction(.4f)==.4f;
        assert InteractionKit.fraction(3)==1;
        System.out.println("InteractionKitTest OK");
    }
}
