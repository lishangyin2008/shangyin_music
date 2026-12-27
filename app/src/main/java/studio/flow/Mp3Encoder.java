package studio.flow;

import java.io.*;
import java.nio.charset.StandardCharsets;
import de.sciss.jump3r.mp3.*;
import de.sciss.jump3r.mpg.*;

/**
 * 纯 Java MP3 编码器（直接封装 de.sciss:jump3r:1.0.5 核心 mp3/mpg 包，不依赖 javax.sound 与 NDK）。
 * 输出前写入标准 ID3v2.3 UTF-16 标签头，确保中文歌名/歌手/专辑在手机与随身听上显示正常。
 */
final class Mp3Encoder implements Closeable {
    private final Lame lame;
    private final LameGlobalFlags gfp;
    private final int channels;
    private final OutputStream out;
    private int[] left = new int[4096];
    private int[] right = new int[4096];
    private byte[] encoded = new byte[16384];
    private boolean closed;

    Mp3Encoder(OutputStream output, int sampleRate, int channels, int kbps,
               String title, String artist, String album) throws IOException {
        if (sampleRate < 8000 || sampleRate > 192000) throw new IOException("不支持的采样率：" + sampleRate);
        if (channels != 1 && channels != 2) throw new IOException("仅支持单声道或立体声");
        this.out = output;
        this.channels = channels;

        // 若提供了元数据，先写标准 ID3v2.3 UTF-16 标签（中文零乱码）
        byte[] id3Header = buildId3v23(title, artist, album);
        if (id3Header.length > 0) out.write(id3Header);

        lame = new Lame();
        GainAnalysis ga = new GainAnalysis();
        BitStream bs = new BitStream();
        Presets presets = new Presets();
        QuantizePVT qupvt = new QuantizePVT();
        Quantize qu = new Quantize();
        VBRTag vbr = new VBRTag();
        Version ver = new Version();
        ID3Tag id3 = new ID3Tag();
        Reservoir rv = new Reservoir();
        Takehiro tak = new Takehiro();
        MPGLib mpg = new MPGLib();
        Interface intf = new Interface();
        Common common = new Common();

        lame.setModules(ga, bs, presets, qupvt, qu, vbr, ver, id3, mpg);
        bs.setModules(ga, mpg, ver, vbr);
        id3.setModules(bs, ver);
        presets.setModules(lame);
        qu.setModules(bs, rv, qupvt, tak);
        qupvt.setModules(tak, rv, lame.enc.psy);
        rv.setModules(bs);
        tak.setModules(qupvt);
        vbr.setModules(lame, bs, ver);
        mpg.setModules(intf, common);
        intf.setModules(vbr, common);

        gfp = lame.lame_init();
        gfp.num_channels = channels;
        gfp.in_samplerate = sampleRate;
        // MP3 规范最高支持 48 kHz；96/192 kHz Hi-Res 由 LAME 内部重采样至 48 kHz
        gfp.out_samplerate = sampleRate > 48000 ? 48000 : sampleRate;
        int effKbps = sampleRate < 32000 ? Math.min(kbps, 160) : Math.max(64, Math.min(320, kbps));
        gfp.brate = effKbps;
        gfp.mode = channels == 1 ? MPEGMode.MONO : MPEGMode.JOINT_STEREO;
        gfp.quality = effKbps >= 256 ? 2 : 5;
        gfp.write_id3tag_automatic = false;

        int rc = lame.lame_init_params(gfp);
        if (rc < 0) throw new IOException("MP3 编码器初始化失败（" + rc + "）");
    }

    /** 写入 16-bit signed little-endian 交错 PCM 数据。 */
    void writePcm16(byte[] pcm, int offset, int length) throws IOException {
        if (closed || length <= 0) return;
        int frameBytes = channels * 2;
        int frames = length / frameBytes;
        if (frames <= 0) return;
        if (left.length < frames) {
            left = new int[frames];
            right = new int[frames];
        }
        int p = offset;
        if (channels == 2) {
            for (int i = 0; i < frames; i++) {
                int l = ((pcm[p] & 0xff) << 16) | ((pcm[p + 1] & 0xff) << 24);
                int r = ((pcm[p + 2] & 0xff) << 16) | ((pcm[p + 3] & 0xff) << 24);
                left[i] = l;
                right[i] = r;
                p += 4;
            }
        } else {
            for (int i = 0; i < frames; i++) {
                int m = ((pcm[p] & 0xff) << 16) | ((pcm[p + 1] & 0xff) << 24);
                left[i] = m;
                right[i] = m;
                p += 2;
            }
        }
        int needed = Math.max(7200, (int) (1.25 * frames) + 7200);
        if (encoded.length < needed) encoded = new byte[needed];
        int wrote = lame.lame_encode_buffer_int(gfp, left, right, frames, encoded, 0, encoded.length);
        if (wrote < 0) throw new IOException("MP3 帧编码失败（" + wrote + "）");
        if (wrote > 0) out.write(encoded, 0, wrote);
    }

    void finish() throws IOException {
        if (closed) return;
        int wrote = lame.lame_encode_flush(gfp, encoded, 0, encoded.length);
        if (wrote > 0) out.write(encoded, 0, wrote);
    }

    @Override public void close() throws IOException {
        if (closed) return;
        closed = true;
        try {
            lame.lame_close(gfp);
        } catch (Throwable ignored) {}
    }

    /** 构造极简 ID3v2.3 UTF-16LE BOM 标签头（支持中文）。 */
    static byte[] buildId3v23(String title, String artist, String album) {
        ByteArrayOutputStream frames = new ByteArrayOutputStream();
        writeTextFrame(frames, "TIT2", title);
        writeTextFrame(frames, "TPE1", artist);
        writeTextFrame(frames, "TALB", album);
        byte[] body = frames.toByteArray();
        if (body.length == 0) return new byte[0];
        int size = body.length;
        byte[] head = new byte[10 + size];
        head[0] = 'I'; head[1] = 'D'; head[2] = '3';
        head[3] = 3; head[4] = 0; head[5] = 0;
        // syncsafe 整数
        head[6] = (byte) ((size >>> 21) & 0x7f);
        head[7] = (byte) ((size >>> 14) & 0x7f);
        head[8] = (byte) ((size >>> 7) & 0x7f);
        head[9] = (byte) (size & 0x7f);
        System.arraycopy(body, 0, head, 10, size);
        return head;
    }

    private static void writeTextFrame(ByteArrayOutputStream out, String id, String value) {
        if (value == null) return;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return;
        byte[] utf16 = trimmed.getBytes(StandardCharsets.UTF_16LE);
        int payload = 3 + utf16.length; // 1 字节编码标记 + 2 字节 BOM + UTF-16LE 正文
        out.write(id.charAt(0)); out.write(id.charAt(1)); out.write(id.charAt(2)); out.write(id.charAt(3));
        out.write((payload >>> 24) & 0xff);
        out.write((payload >>> 16) & 0xff);
        out.write((payload >>> 8) & 0xff);
        out.write(payload & 0xff);
        out.write(0); out.write(0); // flags
        out.write(1); // UTF-16 with BOM
        out.write(0xff); out.write(0xfe); // LE BOM
        out.write(utf16, 0, utf16.length);
    }
}
