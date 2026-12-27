package tw.nekomimi.nekogram.glass;

/** Position and press springs for the compact Switch. Times are in seconds. */
public final class SwitchMotion {
    public float position;
    public float press;
    private float velocity, pressVelocity;

    public SwitchMotion(float position) {
        reset(position);
    }

    public void reset(float position) {
        this.position = position;
        press = velocity = pressVelocity = 0;
    }

    public boolean step(float target, boolean held, float dt) {
        // The old position decides if this frame is still part of the trip.
        float pressTarget = held || Math.abs(position - target) > .08f ? 1f : 0f;
        spring(false, target, 15, .7, dt);
        spring(true, pressTarget, 16, .6, dt);
        return position != target || velocity != 0 || press != pressTarget || pressVelocity != 0
                || (!held && press != 0);
    }

    private void spring(boolean lens, float target, double omega, double damping, double dt) {
        double d = (lens ? press : position) - target;
        double v = lens ? pressVelocity : velocity;
        if (d == 0 && v == 0) return;
        double wd = omega * Math.sqrt(1 - damping * damping);
        double b = (v + damping * omega * d) / wd;
        double e = Math.exp(-damping * omega * dt);
        double cos = Math.cos(wd * dt), sin = Math.sin(wd * dt);
        double x = (d * cos + b * sin) * e;
        v = e * wd * (b * cos - d * sin) - damping * omega * x;
        if (Math.abs(x) < .0005 && Math.abs(v) < .005) {
            x = v = 0;
        }
        if (lens) {
            press = target + (float) x;
            pressVelocity = (float) v;
        } else {
            position = target + (float) x;
            velocity = (float) v;
        }
    }
}
