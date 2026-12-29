package studio.flow;

import java.io.PrintWriter;
import java.util.function.LongSupplier;

/**
 * One process-local, bounded request history. Only monotonic offsets, counters and
 * fixed classifications go into dumpsys. A source retry is not another user skip.
 */
final class PlaybackMetrics {
    enum Source { UNKNOWN, LOCAL, OFFLINE, ONLINE, SEGMENT, PRELOAD }
    enum Failure { FOCUS, SOURCE, TIMEOUT, DECODER, START }
    static final int CAPACITY = 128;

    private static final class Request {
        long id, origin, resolved, data, prepared, started, rendered, end, bufferingSince, stalledMs;
        int requested, actual, stalls, attempts;
        long cacheBytes, networkBytes;
        int retries;
        Source source;
        Failure failure;
        boolean cancelled;

        void reset(long token, int tier, long now) {
            id = token;
            origin = now;
            requested = tier;
            cacheBytes = networkBytes = retries = -1;
            actual = attempts = stalls = 0;
            source = Source.UNKNOWN;
            failure = null;
            cancelled = false;
            resolved = data = prepared = started = rendered = end = bufferingSince = -1;
            stalledMs = 0;
        }

        long offset(long now) { return Math.max(0, now - origin); }

        long pending(long offset) {
            return bufferingSince < 0 ? 0 : Math.max(0, offset - bufferingSince);
        }

        void finishBuffering(long offset) {
            stalledMs += pending(offset);
            bufferingSince = -1;
        }

        String line(long now) {
            String state = failure != null ? failure.name() : cancelled ? "CANCELLED" :
                end >= 0 ? "ENDED" : started >= 0 ? "PLAYING_OR_PAUSED" : "PENDING";
            return "FlowPlayback id=" + id + " requested=" + requested + " actual=" + actual
                + " source=" + source + " attempts=" + attempts + " resolvedMs=" + resolved
                + " dataMs=" + data + " preparedMs=" + prepared + " startedMs=" + started
                + " renderedMs=" + rendered + " stalls=" + stalls
                + " stalledMs=" + (stalledMs + pending(offset(now))) + " endMs=" + end
                + " cacheBytes=" + cacheBytes + " networkBytes=" + networkBytes
                + " retries=" + retries + " state=" + state;
        }
    }

    private final Request[] ring = new Request[CAPACITY];
    private final LongSupplier time;
    private Request current;
    private long sequence;

    PlaybackMetrics() { this(() -> System.nanoTime() / 1_000_000L); }
    PlaybackMetrics(LongSupplier clock) { time = clock; }

    synchronized long begin(int requestedTier) {
        long now = time.getAsLong();
        if (current != null && current.end < 0) {
            current.end = current.offset(now);
            current.finishBuffering(current.end);
            current.cancelled = current.started < 0;
        }
        int slot = (int)(sequence % CAPACITY);
        if (ring[slot] == null) ring[slot] = new Request();
        current = ring[slot];
        current.reset(++sequence, requestedTier, now);
        return sequence;
    }

    private boolean accepts(long id) {
        return current != null && id == current.id && current.end < 0;
    }

    private long offset() { return current.offset(time.getAsLong()); }

    synchronized void resolved(long id, int actualTier, Source source) {
        if (!accepts(id)) return;
        current.attempts++;
        current.actual = actualTier;
        current.source = source;
        // On fallback, describe the pipeline which led to the first start.
        // After start, preserve timing while still recording the active source.
        if (current.started < 0) {
            current.resolved = offset();
            current.data = current.prepared = -1;
        }
    }

    synchronized void data(long id) {
        if (accepts(id) && current.data < 0 && current.started < 0) current.data = offset();
    }

    synchronized void prepared(long id) {
        if (accepts(id) && current.prepared < 0 && current.started < 0) current.prepared = offset();
    }

    synchronized void started(long id) {
        if (accepts(id) && current.started < 0) current.started = offset();
    }

    // Only a confirmed audio rendering signal may populate this field. Never
    // substitute start(), a video frame event, or a MediaSession state update.
    synchronized void rendered(long id) {
        if (accepts(id) && current.started >= 0 && current.rendered < 0) current.rendered = offset();
    }

    synchronized void buffering(long id, boolean active) {
        if (!accepts(id) || current.started < 0) return;
        if (active) {
            if (current.bufferingSince >= 0) return;
            current.bufferingSince = offset();
            current.stalls++;
        } else if (current.bufferingSince >= 0) current.finishBuffering(offset());
    }

    // Cumulative counters for the current SegmentSource. Repeated samples
    // replace prior values. Uninstrumented paths remain unknown, not zero.
    synchronized void traffic(long id, long cacheBytes, long networkBytes, int retries) {
        if (!accepts(id)) return;
        current.cacheBytes = cacheBytes;
        current.networkBytes = networkBytes;
        current.retries = retries;
    }

    synchronized void fail(long id, Failure reason) {
        if (!accepts(id)) return;
        current.failure = reason;
        end(id);
    }

    synchronized void end(long id) {
        if (!accepts(id)) return;
        current.end = offset();
        current.finishBuffering(current.end);
        current.cancelled = current.failure == null && current.started < 0;
    }

    void dump(PrintWriter out) {
        // No binder/file writes while an audio callback might need the lock.
        String[] lines;
        synchronized (this) {
            int count = (int)Math.min(CAPACITY, sequence);
            lines = new String[count];
            long now = time.getAsLong();
            for (int i = 0; i < count; i++)
                lines[i] = ring[(int)((sequence - count + i) % CAPACITY)].line(now);
        }
        for (String line : lines) out.println(line);
    }
}
