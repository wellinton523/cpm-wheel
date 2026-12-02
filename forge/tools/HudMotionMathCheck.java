// javac -d /tmp/hm src/main/java/com/welli/cpmwheel/HudMotionMath.java tools/HudMotionMathCheck.java && java -cp /tmp/hm HudMotionMathCheck
import com.welli.cpmwheel.HudMotionMath;
import com.welli.cpmwheel.HudMotionMath.Motion;
import com.welli.cpmwheel.HudMotionMath.Xform;

/** 1.9.3 offline check of the on-screen panel angle + movement lag (no Minecraft). */
public class HudMotionMathCheck {
    static int fails, n;
    static void ok(String what, boolean v) { n++; if (!v) { fails++; System.out.println("FAIL " + what); } else System.out.println("OK   " + what); }
    static boolean near(float a, float b, float e) { return Math.abs(a - b) <= e; }

    static Motion run(float yaw0, float yawRate, float pitch0, float pitchRate, float vRight, float vUp, int frames, float dt) {
        Motion m = new Motion();
        for (int i = 0; i < frames; i++) {
            float yaw = yaw0 + yawRate * dt * i;
            float pitch = pitch0 + pitchRate * dt * i;
            HudMotionMath.step(m, yaw, pitch, vRight, vUp, dt, false);
        }
        return m;
    }

    public static void main(String[] a) {
        float sw = 480, sh = 270;
        Motion rest = new Motion(); rest.init = true;
        Xform mid = HudMotionMath.compose(rest, sw / 2f, sh / 2f, sw, sh, 1f, 1f);
        ok("center of the screen stays face-on", near(mid.yaw, 0, 0.01f) && near(mid.pitch, 0, 0.01f) && mid.idle());
        Xform right = HudMotionMath.compose(rest, sw - 8, sh / 2f, sw, sh, 1f, 0f);
        ok("a panel on the right yaws so its outer edge recedes", right.yaw > 12f && right.yaw < 17f);
        Xform left = HudMotionMath.compose(rest, 8, sh / 2f, sw, sh, 1f, 0f);
        ok("a panel on the left yaws the other way", left.yaw < -12f);
        Xform low = HudMotionMath.compose(rest, sw / 2f, sh - 8, sw, sh, 1f, 0f);
        ok("a panel along the bottom pitches", low.pitch > 12f);
        Xform off = HudMotionMath.compose(rest, 8, 8, sw, sh, 0f, 0f);
        ok("amount 0 is the old flat panel", off.idle());
        Xform mild = HudMotionMath.compose(rest, 8, sh / 2f, sw, sh, 0.35f, 0f);
        ok("35% angle is a light lean (under half of full)", Math.abs(mild.yaw) > 3f && Math.abs(mild.yaw) < Math.abs(left.yaw) * 0.5f);

        // trapezoid: the far edge of a yawed panel is shorter than the near edge
        float[] p = new float[2];
        float cx = sw - 40, cy = sh / 2f;
        Xform pan = HudMotionMath.compose(rest, cx, cy, sw, sh, 1f, 0f);
        HudMotionMath.project(pan, cx, cy, cx + 60, cy - 24, p); float farTop = p[1];
        HudMotionMath.project(pan, cx, cy, cx + 60, cy + 24, p); float farBot = p[1];
        HudMotionMath.project(pan, cx, cy, cx - 60, cy - 24, p); float nearTop = p[1];
        HudMotionMath.project(pan, cx, cy, cx - 60, cy + 24, p); float nearBot = p[1];
        float farH = Math.abs(farBot - farTop), nearH = Math.abs(nearBot - nearTop);
        ok("perspective: the outer edge is shorter than the inner edge", farH < nearH * 0.92f && farH > nearH * 0.6f);

        // inverse hits the pixel that was drawn, including in the corners of a leaned panel
        boolean round = true;
        float worst = 0;
        for (float x = cx - 70; x <= cx + 70; x += 10) for (float y = cy - 30; y <= cy + 30; y += 6) {
            HudMotionMath.project(pan, cx, cy, x, y, p);
            float sx = p[0], sy = p[1];
            HudMotionMath.unproject(pan, cx, cy, sx, sy, p);
            float e = Math.abs(p[0] - x) + Math.abs(p[1] - y);
            if (e > worst) worst = e;
            if (e > 0.05f) round = false;
        }
        ok("mouse inverse lands back on the drawn pixel (worst " + worst + " px)", round);
        HudMotionMath.unproject(off, cx, cy, 12, 34, p);
        ok("flat panel: the cursor is not moved", near(p[0], 12, 1e-4f) && near(p[1], 34, 1e-4f));

        // look right -> panel slides left, then settles once the look stops
        Motion look = run(0, 90f, 0, 0, 0, 0, 30, 1f / 60f);
        ok("looking right slides the panel left", look.ox < -4f);
        float heldYaw = 90f * (1f / 60f) * 29f;
        Motion held = look;
        for (int i = 0; i < 90; i++) HudMotionMath.step(held, heldYaw, 0, 0, 0, 1f / 60f, false);
        ok("after the look stops, the panel settles", Math.abs(held.ox) < 0.2f && Math.abs(held.oy) < 0.2f && Math.abs(held.yaw) < 0.2f);
        Motion settle = run(0, 90f, 0, 0, 0, 0, 20, 1f / 60f);
        float yStop = 90f * (1f / 60f) * 19f;
        boolean mono = true; float prev = Math.abs(settle.ox);
        for (int i = 0; i < 80; i++) {
            HudMotionMath.step(settle, yStop, 0, 0, 0, 1f / 60f, false);
            float ax = Math.abs(settle.ox);
            if (ax > prev + 0.02f) mono = false;
            prev = ax;
        }
        ok("settling does not bounce back", mono && Math.abs(settle.ox) < 0.25f);

        // walk: constant speed settles; stopping kicks the other way, then settles
        Motion walk = new Motion();
        for (int i = 0; i < 20; i++) HudMotionMath.step(walk, 0, 0, 4.3f * i / 20f, 0, 1f / 60f, false);
        ok("starting to walk lags the panel behind", walk.ox < -1f);
        for (int i = 0; i < 100; i++) HudMotionMath.step(walk, 0, 0, 4.3f, 0, 1f / 60f, false);
        ok("constant walking settles back", Math.abs(walk.ox) < 0.3f);
        float kick = 0;
        for (int i = 0; i < 8; i++) { HudMotionMath.step(walk, 0, 0, 0, 0, 1f / 60f, false); if (walk.ox > kick) kick = walk.ox; }
        ok("stopping carries the panel forward", kick > 1.5f);
        for (int i = 0; i < 100; i++) HudMotionMath.step(walk, 0, 0, 0, 0, 1f / 60f, false);
        ok("after the stop, it settles", Math.abs(walk.ox) < 0.2f);

        // jump: upward speed slides the panel up (negative oy), then settles; landing kicks down
        Motion jump = new Motion();
        HudMotionMath.step(jump, 0, 0, 0, 0, 1f / 60f, false); // already on the ground
        for (int i = 0; i < 6; i++) HudMotionMath.step(jump, 0, 0, 0, 8f, 1f / 60f, false);
        ok("a jump lifts the lag upward", jump.oy < -3f);
        for (int i = 0; i < 80; i++) HudMotionMath.step(jump, 0, 0, 0, 8f, 1f / 60f, false);
        ok("holding a steady rise settles", Math.abs(jump.oy) < 0.35f);
        float land = 0;
        for (int i = 0; i < 8; i++) { HudMotionMath.step(jump, 0, 0, 0, 0, 1f / 60f, false); if (jump.oy > land) land = jump.oy; }
        ok("landing kicks the panel downward", land > 1.5f);

        // look down -> panel slides up
        Motion down = run(0, 0, 0, 60f, 0, 0, 20, 1f / 60f);
        ok("looking down slides the panel up", down.oy < -2f);

        // teleport: a huge turn in one frame does not fling the panel
        Motion tp = run(0, 30f, 0, 0, 0, 0, 10, 1f / 60f);
        HudMotionMath.step(tp, tp.lagYaw + 180f, 0, 0, 0, 1f / 60f, true);
        ok("a reset starts from rest", tp.ox == 0f && tp.oy == 0f && tp.init);

        // frame rate: 60 fps and 20 fps of the same turn agree
        Motion a60 = run(0, 80f, 0, 0, 0, 0, 30, 1f / 60f);
        Motion a20 = run(0, 80f, 0, 0, 0, 0, 10, 1f / 20f);
        ok("60 fps and 20 fps lag within a pixel", Math.abs(a60.ox - a20.ox) < 1.2f);

        // no sign chatter while a smooth turn is held
        Motion chatter = new Motion();
        int flips = 0; float last = 0;
        for (int i = 1; i <= 40; i++) {
            HudMotionMath.step(chatter, 40f * i / 40f, 0, 0, 0, 1f / 60f, false);
            if (i > 2 && Math.signum(chatter.ox) != Math.signum(last) && Math.abs(chatter.ox) > 0.05f) flips++;
            last = chatter.ox;
        }
        ok("a smooth look does not flicker the lag", flips == 0 && chatter.ox < 0f);

        // inertia amount scales the slide; angle amount does not move a centered panel
        Motion sliding = run(0, 90f, 0, 0, 0, 0, 30, 1f / 60f);
        Xform full = HudMotionMath.compose(sliding, sw / 2f, sh / 2f, sw, sh, 0f, 1f);
        Xform half = HudMotionMath.compose(sliding, sw / 2f, sh / 2f, sw, sh, 0f, 0.35f);
        ok("inertia amount scales the slide", near(half.ox, full.ox * 0.35f, 0.05f) && Math.abs(half.ox) < Math.abs(full.ox));
        ok("centered panel gets bank from the lag, not from the angle", Math.abs(full.yaw) > 1f && Math.signum(full.yaw) == -Math.signum(full.ox));

        System.out.println(fails == 0 ? "ALL " + n + " PASSED" : fails + " FAILED of " + n);
        if (fails != 0) System.exit(1);
    }
}
