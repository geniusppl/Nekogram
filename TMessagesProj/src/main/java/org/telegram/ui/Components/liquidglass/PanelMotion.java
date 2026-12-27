package org.telegram.ui.Components.liquidglass;

/** M3 motion that needs no Android classes. */
public final class PanelMotion {
    // glass-dialog.tsx: scale .6s linear(...), the demo's sampled spring, from 0.92 to 1
    private static final float[] DIALOG_IN = {0, .094f, .303f, .54f, .752f, .914f, 1.02f, 1.076f, 1.094f, 1.089f,
            1.07f, 1.048f, 1.027f, 1.011f, 1, .993f, .991f, .991f, .993f, .995f, 1};
    public static final float DIALOG_FROM = .92f, DIALOG_TO = .97f;
    public static final long DIALOG_IN_MS = 600, DIALOG_OUT_MS = 150;

    public static float dialogIn(float t) {
        if (t <= 0) return 0;
        if (t >= 1) return 1;
        final float at = t * (DIALOG_IN.length - 1);
        final int i = (int) at;
        return DIALOG_IN[i] + (DIALOG_IN[i + 1] - DIALOG_IN[i]) * (at - i);
    }

    /** Press lift: springs up with a little overshoot, lets go quickly without one. */
    public static final class Press {
        private final BarMotion.Spring spring = new BarMotion.Spring();
        private long last;
        private boolean down, moving;
        public float value;

        public void set(boolean pressed) {
            if (down != pressed) {
                down = pressed;
                if (!moving) last = 0;
                moving = true;
            }
        }

        /** True while another frame is needed. */
        public boolean step(long now) {
            final float dt = last == 0 ? 1f / 60 : Math.min(.05f, Math.max(0, (now - last) * 1e-9f));
            last = now;
            if (moving) moving = spring.omega(down ? 1 : 0, down ? 16 : 30, down ? .6f : 1f, dt, 100);
            value = spring.x;
            return moving;
        }
    }

    private PanelMotion() {}
}
