package studio.flow;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.concurrent.atomic.AtomicLong;

public final class PlaybackMetricsTest {
    private static int checks;
    private static void check(boolean ok) {
        checks++;
        if (!ok) throw new AssertionError("playback metrics check " + checks);
    }

    private static String[] lines(PlaybackMetrics metrics) {
        StringWriter output = new StringWriter();
        metrics.dump(new PrintWriter(output));
        return output.toString().split("\\r?\\n");
    }

    public static void main(String[] args) {
        AtomicLong clock = new AtomicLong(1_000_000);
        PlaybackMetrics stats = new PlaybackMetrics(clock::get);
        stats.end(0);
        long a = stats.begin(3);
        stats.resolved(a, 3, PlaybackMetrics.Source.ONLINE);
        stats.data(a);
        stats.buffering(a, true);
        clock.addAndGet(17);
        stats.resolved(a, 3, PlaybackMetrics.Source.SEGMENT);
        clock.addAndGet(4);
        stats.data(a);
        clock.addAndGet(7);
        stats.prepared(a);
        stats.started(a);
        stats.buffering(a, true);
        clock.addAndGet(12);
        stats.buffering(a, true);
        check(lines(stats)[0].contains("stalls=1 stalledMs=12"));
        stats.buffering(a, false);
        stats.buffering(a, false);
        clock.addAndGet(5);
        stats.started(a);
        stats.buffering(a, true);
        clock.addAndGet(3);
        stats.traffic(a, 12, 75, 0);
        stats.traffic(a, 15, 80, 1);
        long b = stats.begin(2);
        stats.traffic(a, 100, 300, 4);
        stats.buffering(a, true);
        stats.fail(a, PlaybackMetrics.Failure.DECODER);
        stats.rendered(a);
        stats.prepared(a);
        String[] first = lines(stats);
        check(first.length == 2);
        check(first[0].equals("FlowPlayback id=1 requested=3 actual=3 source=SEGMENT attempts=2 resolvedMs=17 dataMs=21 preparedMs=28 startedMs=28 renderedMs=-1 stalls=2 stalledMs=15 endMs=48 cacheBytes=15 networkBytes=80 retries=1 state=ENDED"));
        check(first[1].contains("cacheBytes=-1 networkBytes=-1 retries=-1"));
        check(first[1].contains("preparedMs=-1 startedMs=-1 renderedMs=-1 stalls=0"));
        stats.fail(b, PlaybackMetrics.Failure.TIMEOUT);
        stats.started(b);
        check(lines(stats)[1].endsWith("state=TIMEOUT"));
        for (int i = 0; i < 10000; i++) {
            long id = stats.begin(1);
            stats.started(id - 1);
            if (i == 9999) {
                stats.resolved(id, 1, PlaybackMetrics.Source.PRELOAD);
                stats.started(id);
                clock.addAndGet(3);
                stats.rendered(id);
                clock.addAndGet(5);
                stats.rendered(id);
            }
        }
        String[] tail = lines(stats);
        check(tail.length == PlaybackMetrics.CAPACITY);
        check(tail[0].startsWith("FlowPlayback id=" + (10003 - tail.length) + " "));
        for (int i = 0; i < tail.length - 1; i++) check(tail[i].endsWith("state=CANCELLED"));
        check(tail[tail.length - 1].contains("startedMs=0 renderedMs=3"));
        System.out.println("PASS PlaybackMetricsTest " + checks + " checks");
    }
}
