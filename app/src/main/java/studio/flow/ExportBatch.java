package studio.flow;

import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import studio.flow.ExportPlan.Row;

/** One immutable selection, one worker. The UI reads snapshots and may request cancellation. */
final class ExportBatch {
    interface Writer { boolean write(Row row, ExportBatch job) throws IOException; }
    static final class Disconnected extends IOException {}
    final AtomicBoolean cancelled=new AtomicBoolean();
    final List<Row> items;
    final String format;
    final int kbps;
    private final List<Row> errors=new ArrayList<>();
    private final StringBuilder details=new StringBuilder();
    private int done, skipped;
    private String title="", stage="等待设备";
    private long bytes, total=-1, started, activeSince, now, written, writeNs;
    private boolean finished;

    ExportBatch(List<Row> rows, String format, int kbps) {
        if (!Arrays.asList("mp3","m4a","wav").contains(format)) throw new IllegalArgumentException();
        this.items=Collections.unmodifiableList(new ArrayList<>(rows));
        this.format=format;
        this.kbps=kbps==128?128:320;
    }

    void check() throws InterruptedIOException {
        if (cancelled.get()) throw new InterruptedIOException();
    }

    synchronized void phase(String name, long size) {
        stage=name;
        bytes=0;
        total=size;
        activeSince=now=System.nanoTime();
    }

    synchronized void progress(long count) {
        now=System.nanoTime();
        bytes=count;
    }

    synchronized void decoded(long positionUs, long durationUs) {
        if (durationUs>0 && positionUs>=0 && positionUs<=durationUs) {
            total=durationUs;
            progress(positionUs);
        }
    }

    long copy(InputStream src, OutputStream dest, long offset, boolean device) throws IOException {
        byte[] buffer=new byte[65536];
        long count=offset;
        check();
        for (int n;(n=src.read(buffer))!=-1;) {
            check();
            dest.write(buffer,0,n);
            count+=n;
            progress(count);
        }
        dest.flush();
        check();
        if (count==0) throw new EOFException();
        synchronized(this) {
            if (device) {
                written+=count-offset;
                writeNs+=System.nanoTime()-activeSince;
            }
        }
        return count;
    }

    // The source stays at the first unwritten byte on a successful resume.
    long compare(InputStream src, InputStream dest, boolean complete) throws IOException {
        byte[] block=new byte[65536], other=new byte[65536];
        long checked=0;
        DataInputStream source=new DataInputStream(src);
        for (int n;(n=dest.read(block))!=-1;) {
            check();
            try { source.readFully(other,0,n); } catch (EOFException mismatch) { return -1; }
            for (int j=0;j<n;j++) if (block[j]!=other[j]) return -1;
            checked+=n;
            progress(checked);
        }
        check();
        return complete && source.read()!=-1?-1:checked;
    }

    private synchronized void failure(Row row, String reason) {
        errors.add(row);
        if (errors.size()<=12) details.append("\n").append(row.title).append(" · ").append(reason);
    }

    void run(Writer writer) {
        synchronized(this) { started=System.nanoTime(); }
        try {
            for (Row row:items) {
                if (cancelled.get()) break;
                synchronized(this) { title=row.title; phase("准备",-1); }
                try {
                    if (!row.eligible()) throw new IOException();
                    boolean copied=writer.write(row,this);
                    synchronized(this) { if (copied) done++; else skipped++; }
                } catch (Disconnected | SecurityException e) {
                    if (!cancelled.get()) failure(row,"设备断开或目录权限失效，请重新连接或选择目录");
                    break;
                } catch (IOException | RuntimeException e) {
                    if (cancelled.get()) break;
                    failure(row,"读取、转换或校验失败，请检查本地音频、授权与可用空间");
                }
            }
        } finally {
            synchronized(this) { finished=true; }
        }
    }

    final class Snapshot {
        final int completed=done, duplicates=skipped, failed=errors.size();
        final int processed=completed+duplicates+failed, pending=items.size()-processed;
        final boolean ended=finished;
        final String song=title, step=stage;
        final long count=bytes, size=total, phaseTime=now-activeSince;
        final String problems=ended?details.toString():"";
        final double speed=writeNs>0?written*1000.0/writeNs:0;
        final long elapsed=System.nanoTime()-started;
        final long secondsLeft=completed>=3 && failed==0 && duplicates==0 && pending>0 && elapsed>=3000000000L
                ? (elapsed/1000000)*pending/completed/1000 : -1;

        String summary() {
            return "已完成 "+completed+"   跳过 "+duplicates+"   失败 "+failed+"   待处理 "+pending;
        }

        String current() {
            double rate="写入".equals(step) && phaseTime>0 ? count*1000.0/phaseTime : speed;
            String amount=size>0 && count<=size ? (100*count/size)+"%" :
                    count>0 ? String.format(Locale.ROOT,"%.2f MB",count/1e6) : "";
            return step+"  "+amount+(rate>0?String.format(Locale.ROOT,"   写入 %.2f MB/s",rate):"")
                    +(secondsLeft>0?"   约 "+secondsLeft+" 秒":"");
        }
    }
    synchronized Snapshot snapshot() { return new Snapshot(); }

    synchronized List<Row> retry() {
        List<Row> result=new ArrayList<>(errors);
        result.addAll(items.subList(done+skipped+errors.size(),items.size()));
        return result;
    }
}
