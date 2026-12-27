package studio.flow;

/**
 * 纯 Java 二阶阻尼弹簧与缓动工具（无 Android 依赖，供端上 120Hz 动画与桌面预览共用）。
 * 采用固定小步长子迭代，保证 60/90/120Hz 与偶发掉帧下均稳定收敛不发散。
 */
final class Spring {
    static final float STIFF_SNAPPY = 520f, DAMP_SNAPPY = 34f;
    static final float STIFF_CARD = 360f, DAMP_CARD = 27f;
    static final float STIFF_SHEET = 390f, DAMP_SHEET = 33f;
    static final float STIFF_SMOOTH = 210f, DAMP_SMOOTH = 26f;
    static final float STIFF_PRESS = 680f, DAMP_PRESS = 36f;

    float value;
    float target;
    float velocity;
    float stiffness;
    float damping;
    private final float eps;

    Spring(float initial, float stiffness, float damping) {
        this(initial, stiffness, damping, 0.001f);
    }

    Spring(float initial, float stiffness, float damping, float eps) {
        this.value = initial;
        this.target = initial;
        this.stiffness = stiffness;
        this.damping = damping;
        this.eps = eps;
    }

    void snap(float v) {
        value = v;
        target = v;
        velocity = 0f;
    }

    void setTarget(float t) {
        target = t;
    }

    void configure(float stiffness, float damping) {
        this.stiffness = stiffness;
        this.damping = damping;
    }

    void impulse(float deltaVelocity) {
        velocity += deltaVelocity;
    }

    boolean settled() {
        return Math.abs(value - target) <= eps && Math.abs(velocity) <= eps;
    }

    /** 推进弹簧 dt 秒；返回 true 表示仍在运动。 */
    boolean step(float dt) {
        if (dt <= 0f) return !settled();
        float remaining = Math.min(dt, 0.05f);
        final float maxStep = 1f / 240f;
        while (remaining > 0f) {
            float h = Math.min(remaining, maxStep);
            float force = -stiffness * (value - target);
            float drag = -damping * velocity;
            velocity += (force + drag) * h;
            value += velocity * h;
            remaining -= h;
        }
        if (settled()) {
            value = target;
            velocity = 0f;
            return false;
        }
        return true;
    }

    static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /** 平滑阻尼橡皮筋映射：超出边界后增速递减。 */
    static float rubber(float overflow, float dimension) {
        if (dimension <= 0f || overflow == 0f) return 0f;
        float sign = overflow < 0f ? -1f : 1f;
        float x = Math.abs(overflow) / dimension;
        return sign * dimension * (1f - 1f / (x * 0.55f + 1f));
    }

    /** ARGB 颜色线性插值。 */
    static int lerpColor(int a, int b, float t) {
        t = clamp(t, 0f, 1f);
        int aa = (a >>> 24) & 255, ar = (a >>> 16) & 255, ag = (a >>> 8) & 255, ab = a & 255;
        int ba = (b >>> 24) & 255, br = (b >>> 16) & 255, bg = (b >>> 8) & 255, bb = b & 255;
        return (Math.round(lerp(aa, ba, t)) << 24)
             | (Math.round(lerp(ar, br, t)) << 16)
             | (Math.round(lerp(ag, bg, t)) << 8)
             | Math.round(lerp(ab, bb, t));
    }

    /** 调整颜色透明度（factor 范围 0..1）。 */
    static int withAlpha(int color, float factor) {
        int a = Math.round(((color >>> 24) & 255) * clamp(factor, 0f, 1f));
        return (a << 24) | (color & 0x00ffffff);
    }
}
