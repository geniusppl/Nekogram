package org.telegram.ui.Components.liquidglass;

/** Search-only visual timing. Sources: liquid-glass GlassSearch (quick), engine.ts BUD and SPRINGS. */
public final class SearchMotion {
    public static final int MAX_DROPS = 4, WAIT_MS = 2000, MELT_MS = 91;
    public static final int DROP_DP = 44, GAP_DP = 8, MIN_BODY_DP = 120;
    public static final int OPEN_MS = 250, CLOSE_MS = 200;
    private final BarMotion.Spring body = new BarMotion.Spring();
    private final BarMotion.Spring[] drops = {new BarMotion.Spring(), new BarMotion.Spring(),
            new BarMotion.Spring(), new BarMotion.Spring()};
    private long previous, started;
    private boolean apart, running;

    public void setApart(boolean next, long now) {
        if (next == apart) return;
        apart = next;
        running = true;
        previous = started = now;
    }

    public void reset() {
        apart = running = false;
        previous = started = 0;
        body.snap(0);
        for (BarMotion.Spring drop : drops) drop.snap(0);
    }

    static int delay(int i) {
        return i == 0 ? 117 : 167 + (i - 1) * 20;
    }

    public boolean step(long now, int count) {
        if (!running) return false;
        if (previous == 0) previous = now;
        float dt = Math.min(.033f, Math.max(0, now - previous) / 1000f);
        previous = now;
        boolean moving = body.omega(apart ? 1 : 0, apart ? 9 : 31.46, apart ? .6f : 1f, dt, 100);
        for (int i = 0; i < drops.length; i++) {
            if (i >= count) {
                drops[i].snap(0);
                continue;
            }
            final boolean out = apart && now - started >= delay(i);
            moving |= drops[i].omega(out ? 1 : 0, out ? 10.8 : 31.46, out ? .75f : 1f, dt, 100);
            moving |= apart && !out;
        }
        return running = moving;
    }

    public float body() { return clamp(body.x); }
    public boolean startedBudding() { return apart || running; }
    public float travel(int i) { return Math.max(0, Math.min(1.06f, drops[i].x)); }
    public static float icon(float t) { return clamp((t - .7f) / .29f); }
    public static float size(int i, float t) {
        float s = clamp(t / (.55f + i * .05f));
        return .35f + .65f * s * s * (3 - 2 * s);
    }

    // Normalized critically damped step: quick reaches ~98% at 250/200 ms. Snap at end to release the clip.
    public static float panel(float t, boolean opening) {
        if (t >= 1) return 1;
        double x = clamp(t) * (opening ? .250 * Math.sqrt(545) : .200 * Math.sqrt(841));
        return (float) (1 - (1 + x) * Math.exp(-x));
    }

    private static float clamp(float value) { return Math.max(0, Math.min(1, value)); }
}
