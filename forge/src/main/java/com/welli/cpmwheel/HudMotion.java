package com.welli.cpmwheel;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * 1.9.3: tilts and lags the on-screen panels (radial wheel, edit wheel, active-item list, trigger notices,
 * eye-aim marker, look debug marker). The 3D player model is not touched.
 *
 * <p>Both switches default off, so nothing here runs until they are turned on: no extra flush, no matrix.
 * The tilt is a perspective matrix on the GUI projection (the buffer drops W, so a pose-only rotate cannot
 * make a trapezoid). Mouse hits use the inverse, so dragging the HUD and the wheel slots still lands on
 * the pixels you see.
 */
public final class HudMotion {
    private HudMotion() {}

    private static final HudMotionMath.Motion MOTION = new HudMotionMath.Motion();
    private static final float[] MAT = new float[16];
    private static final HudMotionMath.Xform IDENTITY = new HudMotionMath.Xform();

    private static long lastNs;
    private static boolean haveNs;
    private static float prevX, prevY, prevZ;
    private static boolean havePos;
    private static float angleAmt, inertiaAmt; // 0..1, already gated by the switches

    private static Matrix4f savedProj;
    private static VertexSorting savedSort;
    private static boolean active;

    /** once per frame, before any GUI. Safe to call again: a second call in the same frame does not step twice. */
    public static void beginFrame(Minecraft mc, float partialTick) {
        long now = System.nanoTime();
        float dt = haveNs ? (now - lastNs) / 1e9f : 0f;
        haveNs = true;
        lastNs = now;
        if (dt > 0.4f) dt = 0f; // alt-tab / hitch: settle in place instead of a kick
        WheelConfig c = null;
        try { c = WheelConfig.get(); } catch (Throwable ignored) {}
        boolean ang = c != null && c.hudAngle && c.hudAngleAmt > 0;
        boolean in = c != null && c.hudInertia && c.hudInertiaAmt > 0;
        angleAmt = ang ? Mth.clamp(c.hudAngleAmt, 0, 100) / 100f : 0f;
        inertiaAmt = in ? Mth.clamp(c.hudInertiaAmt, 0, 100) / 100f : 0f;
        if (!ang && !in) { MOTION.init = false; return; }
        var p = mc == null ? null : mc.player;
        if (p == null) { MOTION.init = false; havePos = false; return; }
        float pt = Mth.clamp(partialTick, 0f, 1f);
        float yaw = HudMotionMath.lerpAngle(pt, p.yRotO, p.getYRot());
        float pitch = p.xRotO + (p.getXRot() - p.xRotO) * pt;
        Vec3 mv = p.getDeltaMovement();
        if (p.isPassenger()) {
            Entity v = p.getVehicle();
            if (v != null) mv = mv.add(v.getDeltaMovement());
        }
        float sy = Mth.sin(yaw * Mth.DEG_TO_RAD), cy = Mth.cos(yaw * Mth.DEG_TO_RAD);
        float right = (float) (mv.x * -cy + mv.z * -sy) * 20f; // blocks/second, player's right
        float up = (float) mv.y * 20f;
        boolean jump = false;
        if (havePos) {
            float dx = (float) (p.getX() - prevX), dy = (float) (p.getY() - prevY), dz = (float) (p.getZ() - prevZ);
            jump = dx * dx + dy * dy + dz * dz > 64f; // 8 blocks: teleport, respawn, dimension
        }
        prevX = (float) p.getX(); prevY = (float) p.getY(); prevZ = (float) p.getZ(); havePos = true;
        if (!jump && MOTION.init) {
            float dyaw = Math.abs(HudMotionMath.wrap(yaw - MOTION.lagYaw));
            // a real teleport turns the body by a lot in one frame; a fast look does not
            if (dyaw > 120f) jump = true;
        }
        HudMotionMath.step(MOTION, yaw, pitch, right, up, dt, jump);
    }

    public static boolean enabled() { return angleAmt > 0f || inertiaAmt > 0f; }

    public static HudMotionMath.Xform xform(float cx, float cy, float sw, float sh) {
        if (!enabled() || sw < 2f || sh < 2f) return IDENTITY;
        return HudMotionMath.compose(MOTION, cx, cy, sw, sh, angleAmt, inertiaAmt);
    }

    /** screen pixel under the cursor, in the panel's own (untilted) pixels */
    public static void local(double mx, double my, float cx, float cy, float sw, float sh, float[] out) {
        HudMotionMath.Xform x = xform(cx, cy, sw, sh);
        if (x.idle()) { out[0] = (float) mx; out[1] = (float) my; return; }
        HudMotionMath.unproject(x, cx, cy, (float) mx, (float) my, out);
    }

    /**
     * Draw {@code draw}'s GUI pixels with this panel's tilt and lag. Flushes around the change so the rest of the
     * frame keeps the normal projection. Does nothing when the effect is off or the panel is face-on and still.
     */
    public static void begin(GuiGraphics g, float cx, float cy, float sw, float sh) {
        if (active) end(g);
        HudMotionMath.Xform x = xform(cx, cy, sw, sh);
        if (x.idle()) return;
        g.flush();
        savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        savedSort = RenderSystem.getVertexSorting();
        HudMotionMath.store(x, MAT);
        Matrix4f p = new Matrix4f();
        p.set(MAT);
        Matrix4f t = new Matrix4f();
        t.translate(cx + x.ox, cy + x.oy, 0f);
        t.mul(p);
        t.translate(-cx, -cy, 0f);
        Matrix4f proj = new Matrix4f(savedProj);
        proj.mul(t);
        RenderSystem.setProjectionMatrix(proj, savedSort);
        active = true;
    }

    public static void end(GuiGraphics g) {
        if (!active) return;
        g.flush();
        RenderSystem.setProjectionMatrix(savedProj, savedSort);
        savedProj = null;
        active = false;
    }
}
