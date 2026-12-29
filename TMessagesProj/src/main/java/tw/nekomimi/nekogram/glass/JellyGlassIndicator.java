package tw.nekomimi.nekogram.glass;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * Jelly glass pill for selected-tab indicators: follows the finger with a stiff spring,
 * stretches along the motion and squashes when braking, overdrags with a rubber band at
 * the ends and grows (lifts) under a press, then settles with a soft bounce.
 * <p>
 * Behaviour and constants are ported from prism_ui's NavigationDock
 * (lib/navigation_dock.dart, https://github.com/chen08209/prism_ui, part of FlClash),
 * licensed under GPL-3.0 like Nekogram. Flutter springs are converted with
 * stiffness = (2*pi/duration)^2, damping = 2 * ratio * sqrt(stiffness), mass = 1.
 */
public class JellyGlassIndicator {

    // prism_ui constants
    public static final float JELLY_SPEED = 3f;       // destinations per second for full stretch
    public static final float JELLY_STRETCH = 0.2f;
    public static final float JELLY_BRAKE = 25f;      // destinations per second^2 for full squash
    public static final float JELLY_SQUASH = 0.15f;
    public static final float JELLY_ASPECT = 1.4f;
    public static final float OVERDRAG = 0.35f;
    public static final float PULL_STRETCH = 0.5f;
    public static final float LIFT_SNAP = 0.975f;    // _liftSnap
    public static final float LIFT_RELEASE = 0.04f;  // _liftRelease, in destinations
    public static final float PRESS_GROWTH = 1f / 8f; // ElasticPress _pressGrowth
    public static final float MAX_PRESS_GROWTH_DP = 16f; // _maxPressGrowth

    // springs (stiffness, damping)
    private static final float FOLLOW_K = 1024f, FOLLOW_C = 2f * 0.9f * 32f;          // ratio 0.9
    private static final float TRAVEL_K = 246.74f, TRAVEL_C = 2f * 0.85f * 15.708f;    // 400ms, bounce 0.15
    private static final float SETTLE_K = 157.91f, SETTLE_C = 2f * 0.68f * 12.566f;    // 500ms, bounce 0.32
    private static final float JELLY_K = 100f, JELLY_C = 2f * 0.4f * 10f;              // ratio 0.4
    private static final float PRESS_K = 311f, PRESS_C = 2f * 0.593f * 17.635f;        // ratio 0.593
    private static final float LIFT_K = 631.65f, LIFT_C = 2f * 25.133f;                // 250ms, no bounce
    private static final float TRACK_K = 2741.6f, TRACK_C = 2f * 52.36f;               // 120ms, no bounce

    public static final int MODE_TRAVEL = 0;
    public static final int MODE_FOLLOW = 1;
    public static final int MODE_SETTLE = 2;

    private final View host;
    /** Glass style "Liquid Glass UI": the lens moves as GlassTabBar's (glass-tab-bar-motion.ts). */
    private final boolean lgui;

    private boolean hasValue;
    private float x, vx, w, vw;
    private float targetX, targetW;
    private float jelly, vJelly;
    private float lift, vLift, liftTarget;
    private float pull, vPull, pullTarget;
    private float swell, vSwell, swellTarget;
    private boolean dropping;
    private int mode = MODE_TRAVEL;
    private float pitch = dp(64);
    private long lastFrameTime;
    private float lastAx;

    /*
     * smart-33: a time cap on the springs. Not held by a finger, nothing moves longer than
     * MAX_SETTLE_MS after the last input (target, press, pull): past it everything snaps to rest,
     * so no tail of tiny motion keeps the host (and the glass behind it) redrawing at rest.
     */
    private static final long MAX_SETTLE_MS = 1500;
    private long lastKickAt;
    private boolean held;

    private void kick() {
        lastKickAt = SystemClock.uptimeMillis();
    }

    private void snapToRest() {
        dropping = false;
        if (!held) {
            liftTarget = 0f;
            swellTarget = 0f;
        }
        x = targetX; vx = 0;
        w = targetW; vw = 0;
        jelly = vJelly = 0;
        lift = liftTarget; vLift = 0;
        pull = pullTarget; vPull = 0;
        swell = swellTarget; vSwell = 0;
        clear = liftTarget > 0f ? 1f : 0f; vClear = 0;
        press = liftTarget > 0f ? 1f : 0f; vPress = 0;
        flexReset();
        flexBending = false;
        lastFrameTime = 0;
    }

    public JellyGlassIndicator(View host) {
        this(host, false);
    }

    /**
     * @param segmented glass style "Liquid Glass UI": the lens of Tabs (GlassLens, glass-lens.tsx)
     *                  rather than GlassTabBar's: it slides on SPRINGS.slide (SPRINGS.drag while
     *                  dragged), swells by TRAVEL_W / TRAVEL_H and clears with SPRINGS.press.
     */
    public JellyGlassIndicator(View host, boolean segmented) {
        this.host = host;
        this.lgui = NekoGlass.usesAdvancedGlass();
        this.segmented = lgui && segmented;
    }

    /** Liquid Glass UI: moves as GlassLens (Tabs) does, see {@link #JellyGlassIndicator(View, boolean)}. */
    private final boolean segmented;

    public boolean isSegmented() {
        return segmented;
    }

    public boolean isLgui() {
        return lgui;
    }

    /** Distance between neighbouring destinations, used to normalise jelly speed. */
    public void setPitch(float pitch) {
        if (pitch > 1) {
            this.pitch = pitch;
        }
    }

    public void setTarget(float centerX, float width, int mode) {
        if (!hasValue) {
            hasValue = true;
            x = targetX = centerX;
            w = targetW = width;
            vx = vw = 0;
            lastFrameTime = 0;
            return;
        }
        // smart-37: sub-pixel target changes (float jitter of the host's layout) are ignored
        if (this.mode != mode || Math.abs(targetX - centerX) >= 0.5f || Math.abs(targetW - width) >= 0.5f) {
            kick();
            this.mode = mode;
            targetX = centerX;
            targetW = width;
            host.invalidate();
        }
    }

    public void jumpTo(float centerX, float width) {
        hasValue = true;
        x = targetX = centerX;
        w = targetW = width;
        vx = vw = 0;
        jelly = vJelly = 0;
    }

    public boolean hasValue() {
        return hasValue;
    }

    /** Overshoot (px) of the finger beyond the first/last destination, already rubber-banded. */
    public void setPull(float pullPx) {
        if (pullTarget != pullPx) {
            kick();
            pullTarget = pullPx;
            host.invalidate();
        }
    }

    /**
     * prism_ui FloatingNavigationBar: a press lifts the lens (_liftSpring) and swells the bar
     * (_pressSpring); on release the bar settles at once while the lens stays lifted until it
     * has risen all the way and arrived (_dropLift).
     */
    public void setPressed(boolean pressed) {
        kick();
        held = pressed;
        if (pressed) {
            dropping = false;
            liftTarget = 1f;
            swellTarget = 1f;
            pressTime = SystemClock.uptimeMillis();
        } else if (segmented) {
            // GlassLens: let go, the glass is open only while it still travels
            dropping = false;
            liftTarget = 0f;
            swellTarget = 0f;
        } else {
            dropping = liftTarget > 0f;
            swellTarget = 0f;
        }
        host.invalidate();
    }

    public float getSwell() {
        return swell;
    }

    public float getPull() {
        return pull;
    }

    public float getLift() {
        // GlassLens: p = press, -0.12 … 1.15 (its size with it)
        return segmented ? Math.max(-0.12f, Math.min(1.15f, press)) : lift;
    }

    /** How far the glass is up (TabBarFrame.up): the lift itself in the FlClash style. */
    public float getClear() {
        if (segmented) {
            return Math.max(0f, Math.min(1f, press));
        }
        return lgui ? Math.max(0f, Math.min(1f, clear)) : lift;
    }

    public float getX() {
        return x;
    }

    public float getTargetX() {
        return targetX;
    }

    /** Velocity of the lens in px/s. */
    public float getVelocity() {
        return vx;
    }

    /** prism_ui _rubberBand: limit * (1 - 1 / (|overshoot| * 0.55 / limit + 1)) */
    public static float rubberBand(float overshoot, float limit) {
        if (limit <= 0) {
            return 0;
        }
        final float pull = 1f - 1f / (Math.abs(overshoot) * 0.55f / limit + 1f);
        return limit * pull * Math.signum(overshoot);
    }

    private static float saturate(float v) {
        return (float) (1.0 - 2.0 / (Math.exp(2.0 * v) + 1.0));
    }

    /**
     * Advances the springs to now. Returns true while anything is still moving, in which
     * case the host has been asked for another frame.
     */
    public boolean step() {
        final long now = SystemClock.uptimeMillis();
        float dt = lastFrameTime == 0 ? 1f / 60f : (now - lastFrameTime) / 1000f;
        lastFrameTime = now;
        if (dt <= 0) {
            dt = 1f / 120f;
        }
        dt = Math.min(dt, 0.05f);
        if (!held && lastKickAt != 0 && now - lastKickAt > MAX_SETTLE_MS) {
            lastKickAt = 0;
            snapToRest();
            return false;
        }
        if (segmented) {
            return stepLens(dt);
        }
        if (lgui) {
            return stepLgui(dt, now);
        }

        final float k, c;
        if (mode == MODE_FOLLOW) {
            k = FOLLOW_K;
            c = FOLLOW_C;
        } else if (mode == MODE_SETTLE) {
            k = SETTLE_K;
            c = SETTLE_C;
        } else {
            k = TRAVEL_K;
            c = TRAVEL_C;
        }
        if (dropping && lift >= LIFT_SNAP && Math.abs(targetX - x) <= LIFT_RELEASE * pitch) {
            dropping = false;
            liftTarget = 0f;
        }
        final float liftK = LIFT_K;
        final float liftC = LIFT_C;
        final float pullK = pullTarget == 0f ? PRESS_K : TRACK_K;
        final float pullC = pullTarget == 0f ? PRESS_C : TRACK_C;

        final int steps = Math.max(1, (int) Math.ceil(dt / (1f / 240f)));
        final float h = dt / steps;
        for (int i = 0; i < steps; i++) {
            final float ax = k * (targetX - x) - c * vx;
            vx += ax * h;
            x += vx * h;
            lastAx = ax;

            final float aw = k * (targetW - w) - c * vw;
            vw += aw * h;
            w += vw * h;

            // prism_ui _wobble(): stretch with speed, squash while braking
            final float speed = Math.abs(vx) / pitch;
            final float braking = Math.max(0f, -lastAx * Math.signum(vx)) / pitch;
            final float jellyTarget = JELLY_STRETCH * saturate(speed / JELLY_SPEED) - JELLY_SQUASH * saturate(braking / JELLY_BRAKE);
            final float aj = JELLY_K * (jellyTarget - jelly) - JELLY_C * vJelly;
            vJelly += aj * h;
            jelly += vJelly * h;

            final float al = liftK * (liftTarget - lift) - liftC * vLift;
            vLift += al * h;
            lift += vLift * h;

            final float ap = pullK * (pullTarget - pull) - pullC * vPull;
            vPull += ap * h;
            pull += vPull * h;

            final float as = PRESS_K * (swellTarget - swell) - PRESS_C * vSwell;
            vSwell += as * h;
            swell += vSwell * h;
        }

        final boolean moving = Math.abs(targetX - x) > 0.3f || Math.abs(vx) > 2f
            || Math.abs(targetW - w) > 0.3f || Math.abs(vw) > 2f
            || Math.abs(jelly) > 0.003f || Math.abs(vJelly) > 0.01f
            || Math.abs(liftTarget - lift) > 0.002f || Math.abs(vLift) > 0.01f
            || Math.abs(pullTarget - pull) > 0.3f || Math.abs(vPull) > 2f
            || Math.abs(swellTarget - swell) > 0.002f || Math.abs(vSwell) > 0.01f
            || dropping;
        if (moving) {
            host.postInvalidateOnAnimation();
        } else {
            x = targetX;
            w = targetW;
            vx = vw = 0;
            jelly = vJelly = 0;
            lift = liftTarget;
            vLift = 0;
            pull = pullTarget;
            vPull = 0;
            swell = swellTarget;
            vSwell = 0;
            lastFrameTime = 0;
        }
        return moving;
    }

    /**
     * prism_ui _lensRect: the lens grows by {@code growthPx} on each side when lifted,
     * widens with jelly and flattens by jelly * aspect. (A pull past the ends stretches the
     * whole bar, see _PressTransform, which the host applies to itself.)
     */
    public void getRect(RectF out, float centerY, float height, float growthPx) {
        if (segmented) {
            // GlassLens: hx = mw / 2 × (1 + TRAVEL_W p), hy = mh / 2 × (1 + TRAVEL_H p)
            final float p = getLift();
            final float lw = Math.max(0, w) * (1f + LENS_TRAVEL_W * p);
            final float lh = height * (1f + LENS_TRAVEL_H * p);
            out.set(x - lw / 2f, centerY - lh / 2f, x + lw / 2f, centerY + lh / 2f);
            return;
        }
        if (lgui) {
            // TabBarFrame.lens: (w + lift·size)·flex.width wide, (h + lift·size)·flex.height tall, moved by flex.drift
            final float lw = (Math.max(0, w) + growthPx * 2f * lift) * flexW;
            final float lh = (height + growthPx * 2f * lift) * flexH;
            final float lx = x + flexDrift * flexW;
            out.set(lx - lw / 2f, centerY - lh / 2f, lx + lw / 2f, centerY + lh / 2f);
            return;
        }
        final float growth = growthPx * 2f * lift;
        final float baseW = Math.max(0, w);
        final float lensW = (baseW + growth) * (1f + jelly);
        final float lensH = (height + growth) * Math.max(0.5f, 1f - jelly * JELLY_ASPECT);
        out.set(x - lensW / 2f, centerY - lensH / 2f, x + lensW / 2f, centerY + lensH / 2f);
    }

    // ---------------------------------------------------------------------------------------
    // Glass style "Liquid Glass UI": glass-tab-bar-motion.ts of Liquid Glass UI
    // (https://github.com/bilalgursen/liquid-glass, MIT), whose laws and numbers are those of
    // moerat's Liquid Glass (https://github.com/unzoid/liquid-glass, MIT, Copyright (c) 2026
    // Glass HQ, unzoid, ktiays), on the kit's springs (engine.ts stepSpring). Px of the
    // original are dp here.
    // ---------------------------------------------------------------------------------------

    // TAB_BAR: {response (s), damping}
    private static final float[] TB_SETTLE = {0.4f, 0.85f};
    private static final float[] TB_FOLLOW = {0.2f, 0.85f};
    private static final float[] TB_SIZE = {0.25f, 1f};
    private static final float[] TB_RISE = {0.25f, 1f};
    private static final float[] TB_FADE = {0.4f, 1f};
    /** TAB_BAR.hang: up for this long at the least, however short the press. */
    private static final long TB_HANG_MS = 220;
    /** TAB_BAR.near: let go, the lens stays up until it is this near its tab (px → dp). */
    private static final float TB_NEAR_DP = 8f;
    /** TAB_BAR.lift and .magnify. */
    public static final float LGUI_LIFT_DP = 16f;
    public static final float LGUI_MAGNIFY = 0.16f;

    private long pressTime;
    private float clear, vClear;
    // createFlex
    private float flexW = 1f, vFlexW, flexH = 1f, vFlexH, flexDrift, vFlexDrift;
    private float flexAt = Float.NaN, flexSpeed, flexChange, flexSince;
    private boolean flexSampled;
    private float toW = 1f, toH = 1f, toX = 0f, toResponse = 0.444f, toDamping = 0.56f;

    /** engine.ts stepSpring on {x, v}; returns {x, v} in out. */
    private static void spring(float[] s, float target, float omega, float zeta, float dt) {
        final float d = s[0] - target;
        if (zeta > 0.9995f) {
            final float b = s[1] + omega * d;
            final float e = (float) Math.exp(-omega * dt);
            s[0] = target + (d + b * dt) * e;
            s[1] = (s[1] - omega * b * dt) * e;
        } else {
            final float wd = omega * (float) Math.sqrt(1 - zeta * zeta);
            final float b = (s[1] + zeta * omega * d) / wd;
            final float e = (float) Math.exp(-zeta * omega * dt);
            final float cos = (float) Math.cos(wd * dt);
            final float sin = (float) Math.sin(wd * dt);
            final float x = (d * cos + b * sin) * e;
            s[0] = target + x;
            s[1] = e * wd * (b * cos - d * sin) - zeta * omega * x;
        }
    }

    private final float[] sp = new float[2];

    /** glass-tab-bar-motion.ts step(): a period spring; within a hundredth of a unit, and nearly still, it rests. */
    private boolean period(float[] s, float target, float response, float damping, float dt, float unit) {
        spring(s, target, (float) (2 * Math.PI / response), damping, dt);
        final float scale = Math.max(1f, Math.abs(target));
        final boolean settled = Math.abs(s[0] - target) < 5e-4f * scale && Math.abs(s[1]) < 0.005f * scale;
        if (settled || (Math.abs(s[0] - target) * unit < 0.01f && Math.abs(s[1]) * unit < 0.2f)) {
            s[0] = target;
            s[1] = 0;
            return false;
        }
        return true;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** soft(): past low and high a value goes on only a little further, and ever less. */
    private static float soft(float x, float low, float high) {
        final float edge = Math.max(low, Math.min(high, x));
        final float tail = (high - low) / 3f;
        return tail > 0 ? edge + tail * (float) Math.tanh((0.55f * (x - edge)) / tail) : edge;
    }

    private void flexReset() {
        flexAt = Float.NaN;
        flexSampled = false;
        flexSpeed = flexChange = flexSince = 0;
        flexW = flexH = 1f;
        flexDrift = vFlexW = vFlexH = vFlexDrift = 0;
        toW = toH = 1f;
        toX = 0f;
    }

    /** createFlex().step: the lens gives way to its own speed (sizes in dp, as the original's px). */
    private boolean flexStep(float dt, float xPx, float wPx, float hPx) {
        final float d = Math.max(0.1f, org.telegram.messenger.AndroidUtilities.density);
        final float xd = xPx / d, w = Math.max(1f, wPx / d), h = Math.max(1f, hPx / d);
        flexSince += dt;
        final float drawn = xd + flexDrift * flexW;
        if (Float.isNaN(flexAt) || flexSince > 0.05f + 1e-9f) {
            flexSampled = false;
            flexAt = drawn;
            flexSpeed = flexChange = flexSince = 0;
        } else if (flexSince >= 0.4f / 120f) {
            final float next = flexAt + 0.3f * (drawn - flexAt);
            final float weight = flexSampled ? 0.3f : 1f;
            final float now = flexSpeed + weight * ((next - flexAt) / flexSince - flexSpeed);
            flexChange += weight * ((Math.abs(now) - Math.abs(flexSpeed)) / flexSince - flexChange);
            flexSpeed = now;
            flexAt = next;
            flexSampled = true;
            flexSince = 0;
        }
        sp[0] = flexW; sp[1] = vFlexW;
        final boolean a = period(sp, toW, toResponse, toDamping, dt, w);
        flexW = sp[0]; vFlexW = sp[1];
        sp[0] = flexH; sp[1] = vFlexH;
        final boolean b = period(sp, toH, toResponse, toDamping, dt, h);
        flexH = sp[0]; vFlexH = sp[1];
        sp[0] = flexDrift; sp[1] = vFlexDrift;
        final boolean c = period(sp, toX, toResponse, toDamping, dt, 1f);
        flexDrift = sp[0]; vFlexDrift = sp[1];
        final float t = clamp01((Math.min(w, h) - 37f) / 33f);
        final float room = 10f + 90f * t;
        final float low = 0.9f - 0.15f * t;
        final float high = 1.1f + 0.05f * t;
        final float push = Math.abs(flexChange) < 0.001f ? 0f : flexChange / (2000f + 500f * t);
        final float widest = Math.min(high, 1f + room / w);
        final float thinnest = Math.max(low, 1f - room / h);
        final float sx = soft(1f + push * (widest - 1f), Math.max(low, 1f - room / w), widest);
        final float sy = soft(1f + push * (thinnest - 1f), thinnest, Math.min(high, 1f + room / h));
        toW = sx;
        toH = sy;
        // (drift is in dp; getRect works in px)
        toX = (((1f - sx) * w) / 2f) * (flexSpeed < -0.001f ? -1f : 1f) * d;
        toResponse = 0.444f + 0.056f * t;
        toDamping = 0.56f + 0.34f * t;
        return a || b || c || Math.abs(sx - flexW) > 1e-4f || Math.abs(sy - flexH) > 1e-4f;
    }

    private boolean flexBending;

    private boolean stepLgui(float dt, long now) {
        final float d = Math.max(0.1f, org.telegram.messenger.AndroidUtilities.density);
        final float[] how = mode == MODE_FOLLOW ? TB_FOLLOW : TB_SETTLE;
        sp[0] = x; sp[1] = vx;
        final boolean a = period(sp, targetX, how[0], how[1], dt, 1f / d);
        x = sp[0]; vx = sp[1];
        sp[0] = w; sp[1] = vw;
        final boolean b = period(sp, targetW, TB_SIZE[0], TB_SIZE[1], dt, 1f / d);
        w = sp[0]; vw = sp[1];
        // let go: up until nearly at its tab, and for TAB_BAR.hang at the least
        if (dropping && Math.abs(x - targetX) < dp(TB_NEAR_DP) && now - pressTime >= TB_HANG_MS) {
            dropping = false;
            liftTarget = 0f;
        }
        final boolean raised = liftTarget > 0f;
        sp[0] = lift; sp[1] = vLift;
        final boolean c = period(sp, raised ? 1f : 0f, TB_RISE[0], TB_RISE[1], dt, LGUI_LIFT_DP);
        lift = sp[0]; vLift = sp[1];
        final float[] clearBy = raised ? TB_RISE : TB_FADE;
        sp[0] = clear; sp[1] = vClear;
        final boolean e = period(sp, raised ? 1f : 0f, clearBy[0], clearBy[1], dt, 2f);
        clear = sp[0]; vClear = sp[1];
        // weigh(): the bar's hold and release springs (a phone-wide bar: s = 1)
        final float barS = clamp01((host.getWidth() / d - 44f) / 116f);
        final boolean holding = swellTarget > 0f;
        final float resp = holding ? 0.262f + 0.052f * barS : 0.4f - 0.04f * barS;
        final float damp = holding ? 0.625f : 0.375f + 0.225f * barS;
        sp[0] = pull; sp[1] = vPull;
        final boolean f = period(sp, pullTarget, resp, damp, dt, 1f / d);
        pull = sp[0]; vPull = sp[1];
        sp[0] = swell; sp[1] = vSwell;
        final boolean g = period(sp, swellTarget, resp, damp, dt, Math.max(1f, host.getWidth()));
        swell = sp[0]; vSwell = sp[1];
        if (raised || c || e || flexBending) {
            final float lensW = Math.max(0, w) + dp(LGUI_LIFT_DP) * lift;
            final float lensH = Math.max(1, host.getHeight() - dp(8)) + dp(LGUI_LIFT_DP) * lift;
            flexBending = flexStep(dt, x, lensW, lensH);
        } else {
            flexReset();
        }
        jelly = vJelly = 0;
        final boolean moving = a || b || c || e || f || g || flexBending || dropping;
        if (moving) {
            host.postInvalidateOnAnimation();
        } else {
            lastFrameTime = 0;
        }
        return moving;
    }

    // ---------------------------------------------------------------------------------------
    // Glass style "Liquid Glass UI": the motion of GlassLens (glass-lens.tsx) on the kit's
    // springs (engine.ts SPRINGS, stepSpring).
    // ---------------------------------------------------------------------------------------

    /** TRAVEL_W / TRAVEL_H: the lens swells while it travels, width +12 %, height +35 %. */
    public static final float LENS_TRAVEL_W = 0.12f, LENS_TRAVEL_H = 0.35f;
    // SPRINGS.slide, .drag, .press: {omega, zeta}
    private static final float[] SP_SLIDE = {14f, 0.75f};
    private static final float[] SP_DRAG = {40f, 0.999f};
    private static final float[] SP_PRESS = {16f, 0.6f};

    private float press, vPress;

    /** stepSpring of engine.ts: returns true while moving. */
    private boolean kitSpring(float[] s, float target, float[] how, float dt) {
        spring(s, target, how[0], how[1], dt);
        final float scale = Math.max(1f, Math.abs(target));
        final boolean settled = Math.abs(s[0] - target) < 5e-4f * scale && Math.abs(s[1]) < 0.005f * scale;
        if (settled) {
            s[0] = target;
            s[1] = 0;
        }
        return !settled;
    }

    private boolean stepLens(float dt) {
        final float[] how = mode == MODE_FOLLOW ? SP_DRAG : SP_SLIDE;
        sp[0] = x; sp[1] = vx;
        final boolean a = kitSpring(sp, targetX, how, dt);
        x = sp[0]; vx = sp[1];
        sp[0] = w; sp[1] = vw;
        final boolean c = kitSpring(sp, targetW, how, dt);
        w = sp[0]; vw = sp[1];
        // The lens stays clear until it is within 6 % of an option's size along its axis from its target.
        final boolean dragging = mode == MODE_FOLLOW;
        final boolean traveling = !dragging && Math.abs(x - targetX) > Math.max(1f, targetW) * 0.06f;
        final boolean open = liftTarget > 0f || traveling;
        sp[0] = press; sp[1] = vPress;
        final boolean e = kitSpring(sp, open ? 1f : 0f, SP_PRESS, dt);
        press = sp[0]; vPress = sp[1];
        lift = getLift();
        jelly = vJelly = 0;
        final boolean moving = a || c || e;
        if (moving) {
            host.postInvalidateOnAnimation();
        } else {
            lastFrameTime = 0;
        }
        return moving;
    }
}
