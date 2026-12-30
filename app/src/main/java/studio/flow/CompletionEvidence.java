package studio.flow;

/** Observations only. Never drives retry, skip, completion or history. No track identifiers. */
final class CompletionEvidence {
    enum Kind { UNKNOWN, SHORT, NEAR_END, GAP, ERROR, RECOVERY_FAILED }

    private final long[] counts = new long[Kind.values().length];
    private boolean sought, recovering;
    private String latest = "";

    synchronized void begin() { sought = recovering = false; }
    synchronized void seek() { sought = true; }

    synchronized void error(boolean repeat, int position, int duration) {
        sample(Kind.ERROR, repeat, position, duration);
        recovering = true;
    }

    synchronized void unavailable() {
        if (recovering) sample(Kind.RECOVERY_FAILED, false, -1, -1);
        begin();
    }

    synchronized Kind completed(boolean repeat, int position, int duration) {
        Kind kind = duration <= 0 || position < 0 ? Kind.UNKNOWN
                : duration <= 15000 ? Kind.SHORT
                : duration - position > 3000 ? Kind.GAP : Kind.NEAR_END;
        sample(kind, repeat, position, duration);
        begin();
        return kind;
    }

    private void sample(Kind kind, boolean repeat, int position, int duration) {
        if (counts[kind.ordinal()] < Long.MAX_VALUE) counts[kind.ordinal()]++;
        latest = kind + " posMs=" + position + " lengthMs=" + duration +
                " sought=" + sought + " repeat=" + repeat + " afterError=" + recovering;
    }

    synchronized String summary() {
        if (latest.isEmpty()) return "";
        StringBuilder out = new StringBuilder("完成观察（仅供排查） ");
        for (Kind kind : Kind.values()) out.append(kind).append('=').append(counts[kind.ordinal()]).append(' ');
        return out.append("\n").append(latest).toString();
    }
}
