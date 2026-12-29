package tw.nekomimi.nekogram.glass;

/** Position and press springs for the compact Switch. Times are in seconds. */
public final class SwitchMotion {
    public float position;
    public float press;
    public float size;
    private float velocity, pressVelocity, sizeVelocity, age;
    private boolean raised, heldLast;

    public SwitchMotion(float position) {
        reset(position);
    }

    public void reset(float position) {
        this.position = position;
        press = velocity = pressVelocity = size = sizeVelocity = age = 0;
        raised = heldLast = false;
    }

    public boolean step(float target, boolean held, float dt) {
        if (NekoGlass.isGlassHq()) return stepHq(target, held, dt);
        // The old position decides if this frame is still part of the trip.
        float pressTarget = held || Math.abs(position - target) > .08f ? 1f : 0f;
        spring(false, target, 15, .7, dt);
        spring(true, pressTarget, 16, .6, dt);
        return position != target || velocity != 0 || press != pressTarget || pressVelocity != 0
                || (!held && press != 0);
    }

    private boolean stepHq(float target, boolean held, float dt) {
        if (held && !heldLast) {
            age = 0;
            final double w = 2 * Math.PI / .27;
            if (!raised) sizeVelocity += (float) (w * w * .032);
            raised = true;
        }
        heldLast = held;
        age += dt;
        if (raised && !held && age >= .22f) {
            final double w = 2 * Math.PI / .5;
            sizeVelocity -= (float) (w * w * .016);
            raised = false;
        }
        final float goal = raised ? 1 : 0;
        integrate(0, target, 2 * Math.PI / .30, 1, dt);
        integrate(1, goal, 2 * Math.PI / (raised ? .27 : .40), raised ? .625 : 1, dt);
        integrate(2, goal, 2 * Math.PI / (raised ? .27 : .50), raised ? .625 : .7, dt);
        return !held && raised || position != target || press != goal || size != goal
                || velocity != 0 || pressVelocity != 0 || sizeVelocity != 0;
    }

    private void spring(boolean lens, float target, double omega, double damping, double dt) {
        integrate(lens ? 1 : 0, target, omega, damping, dt);
    }

    private void integrate(int axis, float target, double omega, double damping, double dt) {
        double d = (axis == 2 ? size : axis == 1 ? press : position) - target;
        double v = axis == 2 ? sizeVelocity : axis == 1 ? pressVelocity : velocity;
        if (d == 0 && v == 0) return;
        final double k = damping * omega, decay = Math.exp(-k * dt);
        double x;
        if (damping >= 1) {
            final double b = v + k * d;
            x = (d + b * dt) * decay;
            v = decay * b - k * x;
        } else {
            final double wd = omega * Math.sqrt(1 - damping * damping);
            final double b = (v + k * d) / wd;
            final double cos = Math.cos(wd * dt), sin = Math.sin(wd * dt);
            x = (d * cos + b * sin) * decay;
            v = decay * wd * (b * cos - d * sin) - k * x;
        }
        if (Math.abs(x) < .0005 && Math.abs(v) < .005) {
            x = v = 0;
        }
        if (axis == 2) {
            size = target + (float) x;
            sizeVelocity = (float) v;
        } else if (axis == 1) {
            press = target + (float) x;
            pressVelocity = (float) v;
        } else {
            position = target + (float) x;
            velocity = (float) v;
        }
    }
}
