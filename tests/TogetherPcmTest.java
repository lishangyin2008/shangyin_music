package studio.flow;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

public final class TogetherPcmTest {
    public static void main(String[] args) {
        TogetherAlignment alignment = new TogetherAlignment();
        assert TogetherAlignment.MAX_ERROR_MS == 120;
        assert TogetherAlignment.settleMs(177,30000) == 823;
        assert TogetherAlignment.settleMs(1400,30000) == 0;
        assert TogetherAlignment.settleMs(32,800) == 0;
        for (int delay : new int[]{51, 143, 260, -143}) {
            int seek = alignment.next(2000, 0, 30000, true, 0);
            assert seek == 2000;
            int next = alignment.next(2400, seek + 400 - delay, 30000, true, 1);
            assert next - delay == 2400;
            assert alignment.next(2800, next + 400 - delay, 30000, true, 2) == 2800 + delay;
        }
        assert alignment.next(1400, 0, 30000, false, 1) == 1400;
        assert alignment.next(29990, 28000, 30000, true, 1) == 29999;
        assert alignment.next(30, 1500, 30000, true, 2) == 0;
        assert alignment.next(2000, 500, 30000, true, 0) == 2000;
        System.out.println("PASS bounded alignment for 51ms, 143ms, 260ms, overshoot, pause, ends and restart");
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
