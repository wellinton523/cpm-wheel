package com.welli.cpmwheel;

/**
 * 1.9.3 screen motion for on-screen panels (the wheel and the HUD). No Minecraft types, so the offline check can run it.
 *
 * <p>Angle: a panel turns to face the middle of the screen. A panel in the middle stays face-on; one toward a corner
 * leans, and the far edge gets smaller (perspective). Inertia: the panel lags behind looking, walking, jumping and
 * stopping, then eases back. The follow is a plain exponential, so it settles without bouncing or jitter.
 */
public final class HudMotionMath {
    private HudMotionMath() {}

    /** degrees of yaw/pitch at the very edge of the screen when the angle amount is 100% */
    public static final float ANGLE_EDGE_DEG = 16f;
    /** perspective distance in GUI pixels. Closer = a clearer trapezoid for the same angle. */
    public static final float FOCAL = 160f;
    /** how fast the lagged view and the lagged speed catch up (seconds). Same at any FPS. */
    public static final float TAU_LOOK = 0.12f, TAU_MOVE = 0.15f;
    public static final float LOOK_PX_PER_DEG = 0.85f, MOVE_PX_PER_BPS = 2.8f;
    public static final float MAX_OX = 16f, MAX_OY = 14f;
    /** bank (degrees) per pixel of lag, before the inertia amount scales it */
    public static final float BANK = 0.42f;
    public static final float MAX_BANK = 7f;

    /** lagged view and speed, plus the 100% lag in pixels / degrees (the amount sliders scale it later) */
    public static final class Motion {
        public float lagYaw, lagPitch, lagRight, lagUp;
        public float ox, oy, yaw, pitch, roll;
        public boolean init;
    }

    /** one panel's transform. Angles are degrees. focal is GUI pixels. */
    public static final class Xform {
        public float ox, oy, yaw, pitch, roll, focal = FOCAL;
        public boolean idle() {
            return Math.abs(ox) < 0.04f && Math.abs(oy) < 0.04f
                    && Math.abs(yaw) < 0.05f && Math.abs(pitch) < 0.05f && Math.abs(roll) < 0.05f;
        }
    }

    public static float wrap(float d) {
        d %= 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    public static float lerpAngle(float t, float a, float b) { return a + wrap(b - a) * t; }

    private static float expStep(float dt, float tau) {
        if (dt <= 0f) return 0f;
        return 1f - (float) Math.exp(-Math.min(dt, 0.05f) / tau);
    }

    private static float clamp(float v, float a, float b) { return v < a ? a : (v > b ? b : v); }

    /**
     * @param yaw view yaw in degrees (any range)
     * @param pitch view pitch in degrees, positive looking down
     * @param velRight blocks/second toward the player's right
     * @param velUp blocks/second upward
     * @param reset teleport, respawn, or a huge hitch: start from rest, no kick
     */
    public static void step(Motion m, float yaw, float pitch, float velRight, float velUp, float dt, boolean reset) {
        if (!m.init || reset || dt <= 0f) {
            m.lagYaw = yaw; m.lagPitch = pitch; m.lagRight = velRight; m.lagUp = velUp;
            m.ox = m.oy = m.yaw = m.pitch = m.roll = 0f;
            m.init = true;
            return;
        }
        float ky = expStep(dt, TAU_LOOK), kv = expStep(dt, TAU_MOVE);
        m.lagYaw += wrap(yaw - m.lagYaw) * ky;
        m.lagPitch += (pitch - m.lagPitch) * ky;
        m.lagRight += (velRight - m.lagRight) * kv;
        m.lagUp += (velUp - m.lagUp) * kv;
        // lag sits behind the view, so the panel slides the other way, then catches up once the motion is steady
        float lookX = wrap(m.lagYaw - yaw);
        float lookY = m.lagPitch - pitch;
        float moveX = m.lagRight - velRight;
        float moveY = m.lagUp - velUp;
        m.ox = clamp(lookX * LOOK_PX_PER_DEG + moveX * MOVE_PX_PER_BPS, -MAX_OX, MAX_OX);
        m.oy = clamp(lookY * LOOK_PX_PER_DEG + moveY * MOVE_PX_PER_BPS, -MAX_OY, MAX_OY);
        m.yaw = clamp(-m.ox * BANK, -MAX_BANK, MAX_BANK);
        m.pitch = clamp(-m.oy * BANK, -MAX_BANK, MAX_BANK);
        m.roll = clamp(-m.ox * BANK * 0.55f, -MAX_BANK, MAX_BANK);
    }

    /**
     * Panel centered at (cx, cy) on a screen of (sw, sh). Amounts are 0..1.
     * Angle follows where the panel sits; inertia follows the lagged motion. Either can be zero.
     */
    public static Xform compose(Motion m, float cx, float cy, float sw, float sh, float angleAmt, float inertiaAmt) {
        Xform x = new Xform();
        float a = clamp(angleAmt, 0f, 1f), in = clamp(inertiaAmt, 0f, 1f);
        float nx = sw > 1f ? (cx / sw - 0.5f) * 2f : 0f;
        float ny = sh > 1f ? (cy / sh - 0.5f) * 2f : 0f;
        nx = clamp(nx, -1f, 1f); ny = clamp(ny, -1f, 1f);
        x.ox = m.ox * in;
        x.oy = m.oy * in;
        x.yaw = clamp(nx * ANGLE_EDGE_DEG * a + m.yaw * in, -18f, 18f);
        x.pitch = clamp(ny * ANGLE_EDGE_DEG * a + m.pitch * in, -18f, 18f);
        x.roll = clamp(m.roll * in, -MAX_BANK, MAX_BANK);
        x.focal = FOCAL;
        return x;
    }

    /** column-major 4x4 of the centered perspective (translations stay outside, in {@link #project}) */
    public static void store(Xform x, float[] m) {
        for (int i = 0; i < 16; i++) m[i] = 0f;
        float yaw = (float) Math.toRadians(x.yaw), pitch = (float) Math.toRadians(x.pitch), roll = (float) Math.toRadians(x.roll);
        float cr = (float) Math.cos(roll), sr = (float) Math.sin(roll);
        float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float f = Math.max(32f, x.focal);
        m[0] = cr * cy;                 // m00
        m[1] = sr * cp;                 // m01
        m[3] = (cr * sy + sr * sp) / f; // m03, x -> w
        m[4] = -sr * cy;                // m10
        m[5] = cr * cp;                 // m11
        m[7] = (-sr * sy + cr * sp) / f;// m13, y -> w
        m[10] = 1f;                     // m22, keep gui depth
        m[15] = 1f;
    }

    /** screen point of a GUI pixel (px, py) after the panel transform */
    public static void project(Xform x, float cx, float cy, float px, float py, float[] out) {
        float[] m = new float[16];
        store(x, m);
        apply(m, x.ox, x.oy, cx, cy, px, py, out);
    }

    static void apply(float[] m, float ox, float oy, float cx, float cy, float px, float py, float[] out) {
        float lx = px - cx, ly = py - cy;
        float x2 = m[0] * lx + m[4] * ly;
        float y2 = m[1] * lx + m[5] * ly;
        float w = m[3] * lx + m[7] * ly + m[15];
        if (w < 0.3f) w = 0.3f;
        out[0] = cx + ox + x2 / w;
        out[1] = cy + oy + y2 / w;
    }

    /**
     * GUI pixel that lands on the screen point (sx, sy). Inverse of {@link #project}, so a click hits the panel
     * you see, including while it is leaned over or lagging.
     */
    public static void unproject(Xform x, float cx, float cy, float sx, float sy, float[] out) {
        if (x.idle()) { out[0] = sx; out[1] = sy; return; }
        float[] m = new float[16];
        store(x, m);
        float qx = sx - cx - x.ox, qy = sy - cy - x.oy;
        float a = m[0] - qx * m[3], b = m[4] - qx * m[7];
        float c = m[1] - qy * m[3], d = m[5] - qy * m[7];
        float det = a * d - b * c;
        if (Math.abs(det) < 1e-5f) { out[0] = sx - x.ox; out[1] = sy - x.oy; return; }
        float lx = (qx * d - b * qy) / det;
        float ly = (a * qy - qx * c) / det;
        out[0] = cx + lx;
        out[1] = cy + ly;
    }
}
