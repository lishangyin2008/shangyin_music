package studio.flow;

/** Local to one handoff. Estimate seek and output latency from the last muted trial. */
final class TogetherAlignment {
    static final int MAX_ERROR_MS = 120;
    private int correction;

    static int settleMs(int clock, int duration) {
        if (duration < 2000) return 0;
        return Math.max(0, 1000 - Math.max(0, clock));
    }

    int next(int clock, int standby, int duration, boolean moving, int attempt) {
        if (!moving || attempt == 0) {
            correction = 0;
        } else {
            // Add residual error to the previous lead to avoid alternating seeks.
            long measured = (long)correction + clock - standby;
            correction = (int)Math.max(-450L, Math.min(450L, measured));
        }
        return (int)Math.max(0L, Math.min(duration - 1L, (long)clock + correction));
    }
}
