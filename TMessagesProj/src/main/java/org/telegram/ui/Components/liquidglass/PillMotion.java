package org.telegram.ui.Components.liquidglass;

/** Visual-only spring; all distances and velocities are in px and px/s. */
public final class PillMotion {
    private static final float TRAVEL = 246.74f, FOLLOW = 1024f, SETTLE = 157.91f;
    private final Spring x = new Spring(), width = new Spring(), lift = new Spring();
    private long last, downAt;
    private boolean initialized, settling, held, lowering;
    public float center, radiusX, radiusY, elevation;

    public void reset() {
        initialized = settling = held = lowering = false;
        last = 0;
    }

    public boolean update(long now, float target, float halfWidth, float halfHeight,
                          boolean follow, boolean down, boolean animate, boolean bottom, float density) {
        if (!initialized || !animate) {
            x.snap(target);
            width.snap(halfWidth);
            lift.snap(0);
            initialized = true;
            settling = held = lowering = false;
        }
        if (animate && down && !held) downAt = now;
        if (animate && held && !down) {
            settling = true;
            lowering = false;
        }
        held = animate && down;
        final float dt = last == 0 ? 1f / 60 : Math.min(.05f, Math.max(0, (now - last) * 1e-9f));
        last = now;
        final float k = follow ? FOLLOW : settling ? SETTLE : TRAVEL;
        final float damping = follow ? .90f : settling ? .68f : .85f;
        final float stop = density * .12f;
        boolean moving = x.step(target, dt, k, damping, stop);
        moving |= width.step(halfWidth, dt, k, damping, stop);
        final float near = bottom ? 8 * density : Math.max(density, halfWidth * .12f);
        final boolean nearTarget = Math.abs(x.value - target) < near;
        if (settling && nearTarget && (!bottom || now - downAt >= 220_000_000L)) lowering = true;
        final boolean glidesClear = animate && !bottom && !nearTarget;
        final boolean raised = held || settling && !lowering || glidesClear;
        moving |= lift.step(raised ? 1 : 0, dt,
                held ? FOLLOW : SETTLE, held ? .90f : .68f, .003f);
        if (settling && !lowering) moving = true;
        if (settling && !moving) settling = false;
        float speed = Math.min(1f, Math.abs(x.velocity) / (900 * density));
        center = x.value;
        radiusX = Math.max(density, width.value) * (1 + .20f * speed);
        radiusY = halfHeight * (1 - .15f * speed) * (1 + .07f * lift.value);
        elevation = Math.max(0, Math.min(1, lift.value));
        return moving;
    }

    public static float rubberBand(float x, float min, float max, float span) {
        final float edge = Math.max(min, Math.min(max, x));
        final float delta = x - edge;
        final float limit = Math.max(1, span);
        return edge + delta * limit / (limit + Math.abs(delta));
    }

    private static final class Spring {
        float value, velocity;
        void snap(float target) { value = target; velocity = 0; }
        boolean step(float target, float dt, float k, float damping, float stop) {
            double a = value - target;
            if (Math.abs(a) < stop && Math.abs(velocity) < stop * 10) {
                snap(target);
                return false;
            }
            // Exact underdamped step for a piecewise-constant target.
            double w = Math.sqrt(k), decay = damping * w;
            double oscillation = w * Math.sqrt(1 - damping * damping);
            double b = (velocity + decay * a) / oscillation;
            double sin = Math.sin(oscillation * dt), cos = Math.cos(oscillation * dt);
            double env = Math.exp(-decay * dt), offset = a * cos + b * sin;
            value = target + (float) (env * offset);
            velocity = (float) (env * (oscillation * (-a * sin + b * cos) - decay * offset));
            return true;
        }
    }
}
