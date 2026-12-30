package studio.flow;

/** Interleaved little-endian signed PCM16. A convex mean in 32 bits cannot clip. */
final class TogetherPcm {
    static int mix(byte[] in, int offset, int bytes, int channels, byte[] out) {
        if ((channels != 1 && channels != 2) || offset < 0 || bytes < 0 ||
                offset > in.length - bytes || bytes % (channels * 2) != 0 ||
                bytes / (channels * 2) > out.length / 4 || in == out)
            throw new IllegalArgumentException("PCM frame");
        int n = 0;
        for (int i = offset; i < offset + bytes; i += channels * 2) {
            int left = (in[i] & 255) | (in[i+1] << 8);
            int right = channels == 1 ? left : (in[i+2] & 255) | (in[i+3] << 8);
            int mono = (left + right) / 2;
            out[n] = out[n+2] = (byte)mono;
            out[n+1] = out[n+3] = (byte)(mono >> 8);
            n += 4;
        }
        return n;
    }
}
