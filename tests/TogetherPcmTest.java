package studio.flow;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public final class TogetherPcmTest {
    public static void main(String[] args) {
        ByteBuffer input = ByteBuffer.allocate(48000 * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int t = 0; t < 48000; t++) {
            double phase = 2 * Math.PI * t / 48000;
            input.putShort((short)(12000 * Math.sin(431 * phase)));
            input.putShort((short)(8000 * Math.sin(967 * phase)));
        }
        input.putShort(0, Short.MAX_VALUE).putShort(2, (short)0);
        input.putShort(4, (short)0).putShort(6, Short.MIN_VALUE);
        input.putShort(8, Short.MIN_VALUE).putShort(10, Short.MIN_VALUE);
        input.putShort(12, Short.MAX_VALUE).putShort(14, Short.MAX_VALUE);
        byte[] original = input.array().clone(), out = new byte[original.length];
        for (int pass=0; pass<3; pass++) {
            assert TogetherPcm.mix(input.array(), 0, original.length, 2, out) == original.length;
            ByteBuffer mix = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN);
            for (int i = 0; i < out.length; i += 4) {
                assert mix.getShort(i) == mix.getShort(i+2);
                assert mix.getShort(i) == (input.getShort(i) + input.getShort(i+2)) / 2;
            }
            assert Arrays.equals(original, input.array());
        }
        assert TogetherPcm.mix(new byte[]{1, 1, 3, 5}, 2, 2, 1, out) == 4;
        assert out[0] == 3 && out[1] == 5 && out[2] == 3 && out[3] == 5;
        try {
            TogetherPcm.mix(original, 0, 3, 2, out);
            throw new AssertionError("truncated frame");
        } catch (IllegalArgumentException expected) {}
        System.out.println("PASS 144000 stereo frames, independent tones, impulses, signed limits and unchanged original");
    }
}
