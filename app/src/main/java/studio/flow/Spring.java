package studio.flow;

/**
 * 纯 Java 二阶阻尼弹簧与缓动工具（无 Android 依赖，供端上 120Hz Choreographer 与桌面预览共用）。
 * 支持与 iOS SwiftUI .spring(response:dampingFraction:) 完全等价的物理参数推导，
 * 采用固定小步长子迭代保证任意刷新率（60/90/120Hz）下均稳定收敛、无时间抖动。
 */
final class Spring {
    // 兼容旧常量：按 Apple Fluid 标准曲线调优，利落跟手、无僵硬卡顿与黏糊拖尾
    static final float STIFF_SNAPPY = 438f, DAMP_SNAPPY = 34.3f;  // response 0.30, damping 0.82
    static final float STIFF_CARD = 341f, DAMP_CARD = 32.5f;      // response 0.34, damping 0.88
    static final float STIFF_SHEET = 273f, DAMP_SHEET = 29.8f;    // response 0.38, damping 0.90
    static final float STIFF_SMOOTH = 195f, DAMP_SMOOTH = 27.9f;  // response 0.45, damping 1.00
    static final float STIFF_PRESS = 815f, DAMP_PRESS = 44.5f;    // response 0.22, damping 0.78

    // Frame timestamps, never callback arrival times. Ignore stale or suspended time.
    static float frameSeconds(long previous,long now,float hz) {
        if(previous==0)return 1f/clamp(hz>0?hz:60,30,240);
        return clamp((now-previous)*1e-9f,0,.064f);
    }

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

    /** 按 SwiftUI/UIKit 标准 (response 秒, dampingRatio) 构建物理弹簧。 */
    static Spring fromResponse(float initial, float response, float dampingRatio, float eps) {
        float omega = (float) (2.0 * Math.PI / Math.max(0.05f, response));
        float k = omega * omega;
        float c = 2f * dampingRatio * omega;
        return new Spring(initial, k, c, eps);
    }

    void setResponse(float response, float dampingRatio) {
        float omega = (float) (2.0 * Math.PI / Math.max(0.05f, response));
        this.stiffness = omega * omega;
        this.damping = 2f * dampingRatio * omega;
    }

    // Keep the remaining distance and the release velocity consistent, including
    // when a finger stops right at the target or reverses during a transition.
    void settleCard(int card, float speed) {
        setResponse(.39f, 1f);
        setTarget(card);
        float remaining = card - value;
        float limit = Math.min(7f, 12f * Math.abs(remaining));
        velocity = speed * remaining > 0 ? clamp(speed, -limit, limit) : 0;
    }

    // Bounded Hermite travel. Repeated UI syncs must not restart the clock.
    private float travel, elapsed, origin, initialSlope;
    // 340 ms × 0.85 at normal speed. Leave the return gesture clock alone.
    void settlePlayer(boolean open) {
        float next = open ? 1 : 0;
        if (travel > 0 && target == next) return;
        if (next == value) { snap(next); return; }
        origin = value;
        target = next;
        elapsed = 0;
        travel = (open ? .289f : .30f) * (.35f + .65f * (float)Math.sqrt(Math.abs(next - origin)));
        initialSlope = clamp(velocity * travel / (next - origin), 0, 2.6f);
    }

    void snap(float v) {
        travel = 0;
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
        return travel == 0 && Math.abs(value - target) <= eps && Math.abs(velocity) <= eps * 1.5f;
    }

    /** 推进弹簧 dt 秒；返回 true 表示仍在运动。 */
    boolean step(float dt) { return step(dt,null); }
    boolean step(float dt,MotionStyle style) {
        if(style!=null)dt*=style.speed();
        if (dt <= 0f) return !settled();
        float remaining = Math.min(dt, 0.08f);
        if (travel > 0) {
            elapsed += remaining;
            if (elapsed >= travel - .000001f) { snap(target); return false; }
            float t = elapsed / travel, inv = 1 - t;
            float q = t*t*(3 - 2*t) + initialSlope*t*inv*inv;
            // Ease into a tap more gently. A closing panel still has a small downward
            // speed when the dock takes over. Preserve the measured release slope.
            float dq=inv*(6*t+initialSlope*(1-3*t));
            float ease=.55f*(1-initialSlope/2.6f);
            float landing=target==0?.13f:0;
            q-=ease*t*t*inv*inv*(1-2*t)+landing*t*t*inv;
            dq-=2*ease*t*inv*(1-5*t*inv)+landing*t*(2-3*t);
            // Shape the ease without overshooting or changing endpoint velocities.
            float bend=style==null?0:(1-style.damping())*3;
            float slope=1+2*bend*q*(1-q)*(1-2*q);
            q+=bend*q*q*(1-q)*(1-q);
            value = lerp(origin, target, q);
            velocity = slope * (target - origin) * dq / travel;
            return true;
        }
        float dragCoefficient=style==null?damping:damping*style.damping();
        final float maxStep = 1f / 360f;
        while (remaining > 0f) {
            float h = Math.min(remaining, maxStep);
            float force = -stiffness * (value - target);
            float drag = -dragCoefficient * velocity;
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

    /** 单步齿轮目标计算：轻拨达到距离或速度阈值即可咬合下一齿，杜绝残留半张。 */
    static int gearStep(float dx, float vxDp, float distThreshold, float velThreshold) {
        if (dx <= -distThreshold || vxDp <= -velThreshold) return 1;
        if (dx >= distThreshold || vxDp >= velThreshold) return -1;
        return 0;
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
