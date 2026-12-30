package studio.flow;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.SocketTimeoutException;
import java.text.ParseException;
import java.util.concurrent.atomic.AtomicLong;
import static studio.flow.Diagnostics.Site;
import static studio.flow.Diagnostics.Reason;

final class DiagnosticsTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static String dump(Diagnostics d) {
        StringWriter out = new StringWriter();
        d.dump(new PrintWriter(out));
        return out.toString();
    }

    public static void main(String[] args) throws Exception {
        AtomicLong clock = new AtomicLong(4000000000L);
        Diagnostics d = new Diagnostics(clock::get);
        check(d.summary().contains("暂无记录"), "initially empty");
        String fake = "fixture-only /test/file synthetic_song https://example.invalid/?token=test";
        d.failure(Site.NETEASE_SEARCH, new IOException(fake, new SocketTimeoutException(fake)));
        d.failure(Site.QQ_SEARCH, new IOException(fake, new ParseException(fake, 0)));
        d.failure(Site.QUEUE, new SecurityException(fake));
        d.failure(Site.QUEUE, new java.util.concurrent.CancellationException(fake));
        d.failure(Site.SOURCE, new IOException(fake));
        d.record(Site.PLAYER, Reason.DECODE);
        d.failure(Site.COVER, new RuntimeException(fake) {
            @Override public String getMessage() { throw new AssertionError("message inspected"); }
            @Override public String toString() { throw new AssertionError("exception serialized"); }
            @Override public Throwable getCause() { return this; }
        });
        clock.addAndGet(2200000000L);
        d.record(Site.PLAYER, Reason.DECODE);
        String raw = dump(d);
        check(raw.contains("site=NETEASE_SEARCH reason=TIMEOUT")
            && raw.contains("site=QQ_SEARCH reason=PARSE") && raw.contains("site=QUEUE reason=PERMISSION")
            && raw.contains("site=QUEUE reason=CANCELLED") && raw.contains("site=SOURCE reason=IO")
            && raw.contains("site=PLAYER reason=DECODE count=2 lastSec=2")
            && raw.contains("site=COVER reason=OTHER"), "bounded categories and monotonic time");
        for (String forbidden : fake.split(" ")) {
            check(!raw.contains(forbidden) && !d.summary().contains(forbidden), "no private fields");
        }
        SearchController.Request request = new SearchController.Request(new Studio(new Library()));
        IOException marker = new SocketTimeoutException(fake);
        try {
            request.read(Site.QQ_SEARCH, () -> { throw marker; });
            throw new AssertionError("expected error");
        } catch (IOException expected) {
            check(expected == marker, "provider exception unchanged");
        }
        String counted = dump(Diagnostics.PROCESS);
        check(counted.contains("site=QQ_SEARCH reason=TIMEOUT count=1"), "active lookup counted");
        request.scope.cancel();
        try {
            request.read(Site.NETEASE_SEARCH, () -> { throw new AssertionError("cancelled lookup"); });
            throw new AssertionError("expected cancellation");
        } catch (IOException expected) {
            check(counted.equals(dump(Diagnostics.PROCESS)), "cancelled lookup excluded");
        }
        Thread[] writers = new Thread[4];
        for (int i = 0; i < writers.length; i++) {
            writers[i] = new Thread(() -> {
                for (int j = 0; j < 25000; j++) d.record(Site.PLAYER, Reason.DECODE);
            });
            writers[i].start();
        }
        for (Thread writer : writers) writer.join();
        check(dump(d).contains("count=100002 lastSec=2"), "concurrent totals");
        for (Site site : Site.values()) for (Reason reason : Reason.values()) d.record(site, reason);
        String[] lines = dump(d).split("\\R");
        check(lines.length == Diagnostics.CAPACITY + 1 && lines.length == 43, "fixed capacity");
        for (int i = 1; i < lines.length; i++) {
            check(lines[i].matches("FlowDiagnostic site=[A-Z_]+ reason=[A-Z_]+ count=[0-9]+ lastSec=[0-9]+"),
                "fixed schema");
        }
        check(new Diagnostics(clock::get).summary().contains("暂无记录"), "no persistent history");
        System.out.println("PASS diagnostics: 42 fixed slots, 100000 concurrent events, nested errors, no raw fields");
    }
}
