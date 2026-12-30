package studio.flow;

import android.media.*;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 音频格式转换器（Android 原生 MediaExtractor + MediaCodec 解码，零 NDK）：
 * - MP3：纯 Java jump3r（LAME 移植）真编码并写入 ID3v2.3 UTF-16 中文标签；
 * - M4A：Android 硬件加速 AAC MediaCodec + MediaMuxer；
 * - WAV：标准 RIFF/WAVE 16-bit PCM 封装；
 * - FLAC：仅对本身为 FLAC 的音源直出，绝不将有损源伪升采样为无损。
 */
final class AudioTranscoder {
    private static final long TIMEOUT_US = 10000L;

    interface PcmSink extends Closeable {
        void onFormat(int sampleRate, int channels) throws IOException;
        void write(byte[] pcm16, int offset, int length) throws IOException;
        void finish() throws IOException;
    }

    private AudioTranscoder() {}

    static File convert(File input, String targetExt, int bitrateKbps,
                        String title, String artist, String album,
                        File cacheDir, AtomicBoolean cancelled) throws IOException {
        return convert(input,targetExt,bitrateKbps,title,artist,album,cacheDir,cancelled,null);
    }

    interface Progress { void decoded(long positionUs, long durationUs); }

    static File convert(File input, String targetExt, int bitrateKbps,
                        String title, String artist, String album,
                        File cacheDir, AtomicBoolean cancelled, Progress progress) throws IOException {
        if ("mp3".equals(targetExt)) return toMp3(input, bitrateKbps, title, artist, album, cacheDir, cancelled, progress);
        if ("wav".equals(targetExt)) return toWav(input, cacheDir, cancelled, progress);
        if ("m4a".equals(targetExt)) return toM4a(input, bitrateKbps, cacheDir, cancelled, progress);
        throw new IOException("暂不支持转换为格式：" + targetExt);
    }

    private static File toMp3(File input, int kbps, String title, String artist, String album,
                              File cacheDir, AtomicBoolean cancelled, Progress progress) throws IOException {
        File out = File.createTempFile("flow-mp3-", ".mp3", cacheDir);
        boolean ok = false;
        try (FileOutputStream fos = new FileOutputStream(out)) {
            final int effKbps = kbps <= 160 ? 128 : 320;
            decodeToPcm(input, cancelled, progress, new PcmSink() {
                Mp3Encoder encoder;
                @Override public void onFormat(int sampleRate, int channels) throws IOException {
                    encoder = new Mp3Encoder(fos, sampleRate, channels, effKbps, title, artist, album);
                }
                @Override public void write(byte[] pcm16, int offset, int length) throws IOException {
                    if (encoder != null) encoder.writePcm16(pcm16, offset, length);
                }
                @Override public void finish() throws IOException {
                    if (encoder != null) encoder.finish();
                }
                @Override public void close() throws IOException {
                    if (encoder != null) encoder.close();
                }
            });
            fos.flush();
            if (out.length() == 0) throw new IOException("MP3 转码结果为空");
            ok = true;
            return out;
        } finally {
            if (!ok) out.delete();
        }
    }

    private static File toWav(File input, File cacheDir, AtomicBoolean cancelled, Progress progress) throws IOException {
        File out = File.createTempFile("flow-wav-", ".wav", cacheDir);
        boolean ok = false;
        try (RandomAccessFile raf = new RandomAccessFile(out, "rw")) {
            raf.write(new byte[44]); // 预留 RIFF/WAVE 文件头
            final int[] meta = {44100, 2};
            final long[] dataBytes = {0L};
            decodeToPcm(input, cancelled, progress, new PcmSink() {
                @Override public void onFormat(int sampleRate, int channels) {
                    meta[0] = sampleRate;
                    meta[1] = channels;
                }
                @Override public void write(byte[] pcm16, int offset, int length) throws IOException {
                    raf.write(pcm16, offset, length);
                    dataBytes[0] += length;
                }
                @Override public void finish() {}
                @Override public void close() {}
            });
            if (dataBytes[0] <= 0 || dataBytes[0] > 0xffffffffL - 36L) throw new IOException("WAV 输出大小异常");
            raf.seek(0);
            raf.write(wavHeader(meta[0], meta[1], (int) dataBytes[0]));
            ok = true;
            return out;
        } finally {
            if (!ok) out.delete();
        }
    }

    static byte[] wavHeader(int sampleRate, int channels, int dataLength) {
        ByteBuffer b = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN);
        int byteRate = sampleRate * channels * 2;
        b.put(new byte[]{'R', 'I', 'F', 'F'});
        b.putInt(36 + dataLength);
        b.put(new byte[]{'W', 'A', 'V', 'E', 'f', 'm', 't', ' '});
        b.putInt(16);
        b.putShort((short) 1); // PCM
        b.putShort((short) channels);
        b.putInt(sampleRate);
        b.putInt(byteRate);
        b.putShort((short) (channels * 2));
        b.putShort((short) 16);
        b.put(new byte[]{'d', 'a', 't', 'a'});
        b.putInt(dataLength);
        return b.array();
    }

    private static File toM4a(File input, int kbps, File cacheDir, AtomicBoolean cancelled, Progress progress) throws IOException {
        File out = File.createTempFile("flow-m4a-", ".m4a", cacheDir);
        boolean ok = false;
        final MediaCodec[] encRef = {null};
        final MediaMuxer[] muxRef = {null};
        try {
            final int[] trackIndex = {-1};
            final boolean[] started = {false};
            final MediaCodec.BufferInfo encInfo = new MediaCodec.BufferInfo();
            final long[] samplesFed = {0L};
            final int[] srCh = {44100, 2};
            final int effBps = Math.max(96, Math.min(320, kbps > 0 ? kbps : 256)) * 1000;

            decodeToPcm(input, cancelled, progress, new PcmSink() {
                @Override public void onFormat(int sampleRate, int channels) throws IOException {
                    srCh[0] = Math.min(48000, Math.max(8000, sampleRate));
                    srCh[1] = channels;
                    MediaFormat encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, srCh[0], srCh[1]);
                    encFmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
                    encFmt.setInteger(MediaFormat.KEY_BIT_RATE, effBps);
                    encFmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 65536);
                    encRef[0] = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
                    encRef[0].configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
                    encRef[0].start();
                    muxRef[0] = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                }
                @Override public void write(byte[] pcm16, int offset, int length) throws IOException {
                    MediaCodec enc = encRef[0];
                    if (enc == null) return;
                    int pos = offset, left = length;
                    while (left > 0) {
                        if (cancelled != null && cancelled.get()) throw new IOException("任务已取消");
                        drainEncoder(enc, muxRef[0], encInfo, trackIndex, started, false);
                        int inIdx = enc.dequeueInputBuffer(TIMEOUT_US);
                        if (inIdx >= 0) {
                            ByteBuffer buf = enc.getInputBuffer(inIdx);
                            int chunk = Math.min(left, buf.capacity());
                            buf.clear();
                            buf.put(pcm16, pos, chunk);
                            long ptsUs = samplesFed[0] * 1_000_000L / srCh[0];
                            enc.queueInputBuffer(inIdx, 0, chunk, ptsUs, 0);
                            samplesFed[0] += chunk / (2L * srCh[1]);
                            pos += chunk;
                            left -= chunk;
                        }
                    }
                }
                @Override public void finish() throws IOException {
                    MediaCodec enc = encRef[0];
                    if (enc == null) return;
                    int inIdx = -1;
                    for (int tries = 0; tries < 50 && inIdx < 0; tries++) {
                        drainEncoder(enc, muxRef[0], encInfo, trackIndex, started, false);
                        inIdx = enc.dequeueInputBuffer(TIMEOUT_US);
                    }
                    if (inIdx >= 0) {
                        long ptsUs = samplesFed[0] * 1_000_000L / srCh[0];
                        enc.queueInputBuffer(inIdx, 0, 0, ptsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    }
                    drainEncoder(enc, muxRef[0], encInfo, trackIndex, started, true);
                }
                @Override public void close() {}
            });
            if (!started[0] || out.length() == 0) throw new IOException("M4A 转码结果为空");
            ok = true;
            return out;
        } finally {
            MediaCodec aac = encRef[0];
            MediaMuxer muxer = muxRef[0];
            if (aac != null) { try { aac.stop(); } catch (Exception ignored) {} try { aac.release(); } catch (Exception ignored) {} }
            if (muxer != null) { try { muxer.stop(); } catch (Exception ignored) {} try { muxer.release(); } catch (Exception ignored) {} }
            if (!ok) out.delete();
        }
    }

    private static void drainEncoder(MediaCodec enc, MediaMuxer muxer, MediaCodec.BufferInfo info,
                                     int[] trackIndex, boolean[] started, boolean waitEos) throws IOException {
        for (int loops = 0; loops < 200; loops++) {
            int status = enc.dequeueOutputBuffer(info, waitEos ? TIMEOUT_US : 0);
            if (status == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!waitEos) break;
            } else if (status == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (started[0]) throw new IOException("AAC 输出格式异常变更");
                trackIndex[0] = muxer.addTrack(enc.getOutputFormat());
                muxer.start();
                started[0] = true;
            } else if (status >= 0) {
                ByteBuffer data = enc.getOutputBuffer(status);
                if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0;
                if (info.size > 0 && started[0] && data != null) {
                    data.position(info.offset);
                    data.limit(info.offset + info.size);
                    muxer.writeSampleData(trackIndex[0], data, info);
                }
                boolean eos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                enc.releaseOutputBuffer(status, false);
                if (eos) break;
            }
        }
    }

    private static void decodeToPcm(File input, AtomicBoolean cancelled, Progress progress, PcmSink sink) throws IOException {
        decodeToPcm(input, null, cancelled, progress, sink, 0);
    }

    static void localPcm(android.content.res.AssetFileDescriptor source, AtomicBoolean cancelled,
                         long budget, PcmSink sink) throws IOException {
        decodeToPcm(null, source, cancelled, null, sink, budget);
    }

    private static void decodeToPcm(File input, android.content.res.AssetFileDescriptor local,
                                    AtomicBoolean cancelled, Progress progress, PcmSink sink, long budget) throws IOException {
        MediaExtractor ex = new MediaExtractor();
        MediaCodec dec = null;
        try {
            if (local == null) ex.setDataSource(input.getAbsolutePath());
            else ex.setDataSource(local);
            int audioTrack = -1;
            MediaFormat format = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat f = ex.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) {
                    audioTrack = i;
                    format = f;
                    break;
                }
            }
            if (audioTrack < 0 || format == null) throw new IOException("未找到可解码的音频轨");
            if (ex.getDrmInitData() != null) throw new IOException("受 DRM 保护的音频暂不支持转换");
            ex.selectTrack(audioTrack);
            long durationUs=progress!=null && format.containsKey(MediaFormat.KEY_DURATION)?format.getLong(MediaFormat.KEY_DURATION):-1;

            String mime = format.getString(MediaFormat.KEY_MIME);
            int sampleRate = format.containsKey(MediaFormat.KEY_SAMPLE_RATE) ? format.getInteger(MediaFormat.KEY_SAMPLE_RATE) : 44100;
            int channels = format.containsKey(MediaFormat.KEY_CHANNEL_COUNT) ? format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) : 2;
            if (local != null) {
                if (channels < 1 || channels > 2 || sampleRate <= 0) throw new IOException("channel count");
                if (format.containsKey(MediaFormat.KEY_DURATION) &&
                        format.getLong(MediaFormat.KEY_DURATION) > budget * 1000000L / (4L * sampleRate))
                    throw new IOException("storage");
                if ("audio/raw".equals(mime)) {
                    if (format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            format.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT)
                        throw new IOException("PCM encoding");
                    sink.onFormat(sampleRate, channels);
                    ByteBuffer raw = ByteBuffer.allocate(1024 * 1024);
                    while (true) {
                        if (cancelled.get()) throw new InterruptedIOException();
                        if (ex.getSampleTime() >= 0 && (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                            throw new IOException("protected sample");
                        raw.clear();
                        int n = ex.readSampleData(raw, 0);
                        if (n < 0) break;
                        sink.write(raw.array(), raw.arrayOffset(), n);
                        if (!ex.advance()) break;
                    }
                    sink.finish();
                    return;
                }
            }
            dec = MediaCodec.createDecoderByType(mime);
            dec.configure(format, null, null, 0);
            dec.start();

            boolean inDone = false, outDone = false, sinkOpened = false;
            int curRate = sampleRate, curCh = Math.min(2, Math.max(1, channels)), pcmEncoding = AudioFormat.ENCODING_PCM_16BIT;
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            byte[] raw = new byte[65536];
            byte[] pcm16 = new byte[65536];

            while (!outDone) {
                if (cancelled != null && cancelled.get()) throw new IOException("任务已取消");
                if (!inDone) {
                    int inIdx = dec.dequeueInputBuffer(TIMEOUT_US);
                    if (inIdx >= 0) {
                        ByteBuffer inBuf = dec.getInputBuffer(inIdx);
                        if (local != null && ex.getSampleTime() >= 0 && (ex.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_ENCRYPTED) != 0)
                            throw new IOException("protected sample");
                        int n = ex.readSampleData(inBuf, 0);
                        if (n < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inDone = true;
                        } else {
                            dec.queueInputBuffer(inIdx, 0, n, ex.getSampleTime(), 0);
                            ex.advance();
                        }
                    }
                }
                int outIdx = dec.dequeueOutputBuffer(info, TIMEOUT_US);
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (local != null && sinkOpened) throw new IOException("format change");
                    MediaFormat outFmt = dec.getOutputFormat();
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) curRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) curCh = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                    if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) pcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING);
                } else if (outIdx >= 0) {
                    if (local != null && (curCh < 1 || curCh > 2 ||
                            (pcmEncoding != AudioFormat.ENCODING_PCM_16BIT && pcmEncoding != AudioFormat.ENCODING_PCM_FLOAT) ||
                            info.size % (curCh * (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT ? 4 : 2)) != 0))
                        throw new IOException("PCM layout");
                    if (!sinkOpened) {
                        sink.onFormat(curRate, Math.min(2, Math.max(1, curCh)));
                        sinkOpened = true;
                    }
                    ByteBuffer outBuf = dec.getOutputBuffer(outIdx);
                    if (info.size > 0 && outBuf != null) {
                        if (raw.length < info.size) raw = new byte[info.size];
                        outBuf.position(info.offset);
                        outBuf.limit(info.offset + info.size);
                        outBuf.get(raw, 0, info.size);
                        int outCh = Math.min(2, Math.max(1, curCh));
                        int nBytes = toS16StereoOrMono(raw, info.size, pcmEncoding, curCh, outCh, pcm16);
                        if (nBytes < 0) {
                            pcm16 = new byte[-nBytes];
                            nBytes = toS16StereoOrMono(raw, info.size, pcmEncoding, curCh, outCh, pcm16);
                        }
                        if (nBytes > 0) sink.write(pcm16, 0, nBytes);
                        if (progress!=null) progress.decoded(info.presentationTimeUs,durationUs);
                    }
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
                    dec.releaseOutputBuffer(outIdx, false);
                }
            }
            if (sinkOpened) sink.finish();
        } finally {
            try { sink.close(); } catch (Exception ignored) {}
            if (dec != null) { try { dec.stop(); } catch (Exception ignored) {} try { dec.release(); } catch (Exception ignored) {} }
            ex.release();
        }
    }

    /** 将解码器输出（16-bit / Float PCM / 多声道）统一转为 16-bit signed LE 单声道或立体声。 */
    private static int toS16StereoOrMono(byte[] src, int len, int encoding, int inCh, int outCh, byte[] dst) {
        if (inCh <= 0) inCh = 2;
        int bps = (encoding == AudioFormat.ENCODING_PCM_FLOAT) ? 4 : 2;
        int frames = len / (bps * inCh);
        int needed = frames * outCh * 2;
        if (dst.length < needed) return -needed;
        if (encoding == AudioFormat.ENCODING_PCM_16BIT && inCh == outCh) {
            System.arraycopy(src, 0, dst, 0, needed);
            return needed;
        }
        int di = 0;
        for (int f = 0; f < frames; f++) {
            int base = f * inCh * bps;
            for (int c = 0; c < outCh; c++) {
                int sc = Math.min(c, inCh - 1);
                int off = base + sc * bps;
                short s;
                if (encoding == AudioFormat.ENCODING_PCM_FLOAT) {
                    int bits = (src[off] & 0xff) | ((src[off + 1] & 0xff) << 8)
                             | ((src[off + 2] & 0xff) << 16) | ((src[off + 3] & 0xff) << 24);
                    float v = Float.intBitsToFloat(bits);
                    if (v > 1f) v = 1f;
                    if (v < -1f) v = -1f;
                    s = (short) Math.round(v * 32767f);
                } else {
                    s = (short) ((src[off] & 0xff) | (src[off + 1] << 8));
                }
                dst[di++] = (byte) (s & 0xff);
                dst[di++] = (byte) ((s >>> 8) & 0xff);
            }
        }
        return di;
    }
}
