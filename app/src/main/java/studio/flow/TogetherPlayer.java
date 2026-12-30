package studio.flow;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.net.Uri;
import java.io.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** One local decoder. PCM exists only on an unlinked, bounded app-private descriptor. */
final class TogetherPlayer extends MediaPlayer {
    private static final long MAX_BYTES = 128L << 20;
    private static final long RESERVE = 32L << 20;

    void open(Context context, String uri, AtomicBoolean cancelled) throws IOException {
        try (AssetFileDescriptor source = uri.startsWith("asset:")
                    ? context.getAssets().openFd(uri.substring(6))
                    : uri.startsWith("content://")
                    ? context.getContentResolver().openAssetFileDescriptor(Uri.parse(uri), "r") : null;
             RandomAccessFile wave = render(context, source, cancelled)) {
            if (cancelled.get()) throw new InterruptedIOException();
            setDataSource(wave.getFD(), 0, wave.length());
        }
    }

    static RandomAccessFile render(Context context, AssetFileDescriptor source,
                                   AtomicBoolean cancelled) throws IOException {
        if (source == null || source.getLength() <= 0) throw new IOException("local source");
        File dir = context.getCacheDir();
        long budget = Math.min(MAX_BYTES, dir.getUsableSpace() - RESERVE);
        if (budget <= 44) throw new IOException("storage");
        File scratch = File.createTempFile("together-", ".pcm", dir);
        RandomAccessFile wave = new RandomAccessFile(scratch, "rw");
        boolean ready = false;
        try {
            if (!scratch.delete()) throw new IOException("private descriptor");
            wave.seek(44);
            AudioTranscoder.localPcm(source, cancelled, budget - 44, new AudioTranscoder.PcmSink() {
                int rate, channels;
                byte[] mixed = new byte[65536];

                public void onFormat(int hz, int count) throws IOException {
                    if (hz < 8000 || hz > 192000 || count < 1 || count > 2)
                        throw new IOException("unsupported format");
                    rate = hz;
                    channels = count;
                }

                public void write(byte[] pcm, int offset, int bytes) throws IOException {
                    if (cancelled.get() || Thread.currentThread().isInterrupted())
                        throw new InterruptedIOException();
                    int size = bytes / channels * 2;
                    if (wave.getFilePointer() + size > budget) throw new IOException("storage");
                    if (mixed.length < size) mixed = new byte[size];
                    int n = TogetherPcm.mix(pcm, offset, bytes, channels, mixed);
                    wave.write(mixed, 0, n);
                }

                public void finish() throws IOException {
                    long bytes = wave.getFilePointer() - 44;
                    if (bytes <= 0 || cancelled.get()) throw new IOException("empty");
                    wave.seek(0);
                    wave.write(AudioTranscoder.wavHeader(rate, 2, (int)bytes));
                    wave.seek(0);
                }

                public void close() {}
            });
            if (wave.length() <= 44 || wave.getFilePointer() != 0) throw new IOException("invalid wave");
            ready = true;
            return wave;
        } finally {
            if (!ready) wave.close();
        }
    }
}
