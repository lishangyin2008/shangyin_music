package studio.flow;

import static studio.flow.CompletionEvidence.Kind.*;

public final class CompletionTest {
    public static void main(String[] args) {
        CompletionEvidence e = new CompletionEvidence();
        assert e.summary().isEmpty();
        assert e.completed(false, -1, 30000) == UNKNOWN;
        assert e.completed(false, 15000, -1) == UNKNOWN;
        assert e.completed(false, 300, 15000) == SHORT;
        assert e.completed(false, 26999, 30000) == GAP;
        assert e.completed(false, 27000, 30000) == NEAR_END;
        e.seek();
        assert e.completed(true, 29800, 30000) == NEAR_END;
        assert e.summary().contains("sought=true repeat=true");
        assert e.completed(true, 29900, 30000) == NEAR_END;
        assert e.summary().contains("sought=false repeat=true");
        e.error(false, 23500, 40000);
        e.unavailable();
        assert e.summary().contains("RECOVERY_FAILED=1");
        e.error(false, -1, -1);
        e.completed(false, 25000, 30000);
        assert e.summary().contains("afterError=true");
        e.seek();
        e.begin();
        e.completed(false, 15000, 15001);
        assert e.summary().contains("sought=false repeat=false afterError=false");
        assert e.summary().length() < 320;
        System.out.println("PASS completion observations: unknown, short, near, gap, seek, repeat, error, recovery and reset");
    }
}
