package studio.flow;

/** Compute envelope phase from the decoder clock so a late callback never extends the tail. */
final class Overlap {
    static int seconds(int value) { return Math.max(0, Math.min(12, value)); }
    static int window(int seconds, int outgoing, int incoming) {
        return Math.min(seconds(seconds)*1000, Math.max(0, Math.min(outgoing, incoming)/2));
    }
    static float phase(int remaining, int span) {
        return span<=0 ? 0f : Math.max(0f, Math.min(1f, 1f-remaining/(float)span));
    }
    static float gain(float phase) { return (float)Math.sin(phase * Math.PI * .5); }
}
