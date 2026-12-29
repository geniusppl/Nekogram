package tw.nekomimi.nekogram.glass;

import android.animation.ValueAnimator;
import android.graphics.RectF;
import android.os.Build;
import android.view.View;

import static tw.nekomimi.nekogram.glass.GlassPopupGooey.clamp;
import static tw.nekomimi.nekogram.glass.GlassPopupGooey.lerp;
import static tw.nekomimi.nekogram.glass.GlassPopupGooey.smooth;
import static tw.nekomimi.nekogram.glass.GlassPopupGooey.stepSpring;

/**
 * GlassMenu (opening: grow), adapted from Liquid Glass UI's glass-popup.tsx and engine.ts MENU.
 * Uses the same MIT-licensed spring integrator and attribution as GlassPopupGooey.
 * A single outline travels from the trigger to the menu: edge and size spring independently.
 */
public final class GlassMenuMotion {
    public static final int GAP_DP = 8;
    private static final float TAU = (float) (2 * Math.PI);
    private final GlassPopupGooey.Spring pace = new GlassPopupGooey.Spring();
    private final GlassPopupGooey.Spring alongEdge = new GlassPopupGooey.Spring();
    private final GlassPopupGooey.Spring alongSize = new GlassPopupGooey.Spring();
    private final GlassPopupGooey.Spring crossEdge = new GlassPopupGooey.Spring();
    private final GlassPopupGooey.Spring crossSize = new GlassPopupGooey.Spring();
    private final GlassPopupGooey.Spring zoom = new GlassPopupGooey.Spring();
    private final GlassPopupGooey.Spring blur = new GlassPopupGooey.Spring();
    private final GlassPopupGooey.Spring melt = new GlassPopupGooey.Spring();
    private boolean openingLast;
    private float age, zoomStart = 1.65f;
    public float listAlpha;
    public boolean alongY, forward;
    public float radius;

    public static boolean enabled() {
        return Build.VERSION.SDK_INT >= 33 && ValueAnimator.areAnimatorsEnabled()
                && NekoGlass.usesAdvancedGlass() && LguiDebug.menuFlowOn();
    }

    public void reset(boolean open) {
        openingLast = open;
        age = 0;
        zoom.x = blur.x = melt.x = zoom.v = blur.v = melt.v = 0;
        pace.x = alongEdge.x = alongSize.x = crossEdge.x = crossSize.x = listAlpha = open ? 1f : 0f;
        pace.v = alongEdge.v = alongSize.v = crossEdge.v = crossSize.v = 0f;
    }

    /** Retarget without resetting velocities, including when dismissed half way through the throw. */
    public boolean step(boolean opening, float dt) {
        if (NekoGlass.isGlassHq()) return stepHq(opening, dt);
        final float goal = opening ? 1f : 0f;
        final float closeOmega = TAU / .56f, closeZeta = .90f;
        boolean moving = stepSpring(pace, goal, opening ? TAU / .94f : closeOmega, opening ? .82f : closeZeta, dt);
        moving |= stepSpring(alongEdge, goal, opening ? TAU / .43f : closeOmega, opening ? .53f : closeZeta, dt);
        moving |= stepSpring(alongSize, goal, opening ? TAU / .33f : closeOmega, opening ? 1f : closeZeta, dt);
        moving |= stepSpring(crossEdge, goal, opening ? TAU / .54f : closeOmega, opening ? .72f : closeZeta, dt);
        moving |= stepSpring(crossSize, goal, opening ? TAU / .58f : closeOmega, opening ? .80f : closeZeta, dt);
        final float follows = smooth(.30f, .70f, progress());
        listAlpha = opening ? follows : Math.min(follows, Math.max(0f, listAlpha - dt / .12f));
        if (!opening && pace.x <= .012f && Math.abs(pace.v) <= .15f
                && Math.abs(alongEdge.x) < .016f && Math.abs(alongSize.x) < .016f
                && Math.abs(crossEdge.x) < .016f && Math.abs(crossSize.x) < .016f) {
            reset(false);
            return false;
        }
        if (opening && Math.abs(pace.x - 1f) < .012f && Math.abs(pace.v) < .085f && !movingShape()) {
            reset(true); // discard the invisible tail before handing back to the resting surface
            return false;
        }
        return moving;
    }

    /** Glass HQ controls/morph.ts timing on the existing Android popup and its content. */
    private boolean stepHq(boolean opening, float dt) {
        if (opening != openingLast) {
            openingLast = opening;
            age = 0;
        }
        age += dt;
        final float goal = opening ? 1f : 0f;
        final float omega = TAU / (opening ? .35f : .49f), damping = opening ? .75f : .8f;
        boolean moving = stepSpring(pace, goal, omega, damping, dt);
        moving |= stepSpring(alongEdge, goal, omega, damping, dt);
        moving |= stepSpring(crossEdge, goal, omega, damping, dt);
        moving |= stepSpring(alongSize, goal, omega, damping, dt);
        moving |= stepSpring(crossSize, goal, omega, damping, dt);
        final boolean emerge = opening && age >= .07f;
        moving |= stepSpring(zoom, emerge ? 0f : 1f, TAU / (emerge ? .315f : .21f), emerge ? .8f : 1, dt);
        moving |= stepSpring(blur, emerge ? 0f : 1f, TAU / (emerge ? .315f : .21f), emerge ? .8f : 1, dt);
        final boolean attached = age < (opening ? .21f : .07f);
        moving |= stepSpring(melt, attached ? 1f : 0f, TAU / (attached ? .07f : .42f), 1f, dt);
        listAlpha = opening ? smooth(.12f, .67f, progress()) : smooth(.66f, .97f, progress());
        if ((!opening && progress() < .006f || opening && progress() > .994f)
                && Math.abs(pace.v) < .07f && (!opening || melt.x < .005f && zoom.x < .005f && blur.x < .005f)) {
            reset(opening);
            return false;
        }
        return moving;
    }

    public float meltDp(float anchorHeightDp) {
        return NekoGlass.isGlassHq() ? 20f * clamp(anchorHeightDp / 64f) * clamp(melt.x) : 0f;
    }

    public float contentBlurDp() {
        return NekoGlass.isGlassHq() ? 4f * clamp(blur.x) : 8f * (1f - listAlpha);
    }

    private boolean movingShape() {
        return !nearRest(alongEdge) || !nearRest(alongSize) || !nearRest(crossEdge) || !nearRest(crossSize);
    }

    private static boolean nearRest(GlassPopupGooey.Spring spring) {
        return Math.abs(spring.x - 1f) < .007f && Math.abs(spring.v) < .08f;
    }

    public float progress() { return clamp(pace.x); }
    public float iconAlpha() {
        return 1f - smooth(.01f, NekoGlass.isGlassHq() ? .38f : .12f, progress());
    }
    public float frost() { return smooth(0f, .30f, progress()); }
    public float listZoom() {
        if (NekoGlass.isGlassHq()) return lerp(1f, zoomStart, clamp(zoom.x));
        final float far = clamp((progress() - .45f) / .55f);
        return 1f + .22f * (1f - far) * (float) Math.sqrt(1f - far);
    }

    public void shape(RectF start, RectF end, float panelRadius, RectF out) {
        final boolean apartY = end.top >= start.bottom - .5f || end.bottom <= start.top + .5f;
        final boolean apartX = end.left >= start.right - .5f || end.right <= start.left + .5f;
        final float dx = end.centerX() - start.centerX(), dy = end.centerY() - start.centerY();
        alongY = apartY == apartX ? Math.abs(dy) / Math.max(end.height(), 1f) >= Math.abs(dx) / Math.max(end.width(), 1f) : apartY;
        forward = (alongY ? dy : dx) >= 0;
        axis(start.centerX(), start.width() / 2f, dx, end.width() / 2f,
                alongY ? crossEdge.x : alongEdge.x, alongY ? crossSize.x : alongSize.x, out, true);
        axis(start.centerY(), start.height() / 2f, dy, end.height() / 2f,
                alongY ? alongEdge.x : crossEdge.x, alongY ? alongSize.x : crossSize.x, out, false);
        final float half = Math.min(out.width(), out.height()) / 2f;
        if (NekoGlass.isGlassHq()) {
            zoomStart = lerp(1.65f, 1.2f, clamp((end.height() / org.telegram.messenger.AndroidUtilities.density - 215f) / 305f));
            radius = Math.min(half, lerp(Math.min(start.width(), start.height()) / 2f,
                    panelRadius, smooth(.13f, .79f, progress())));
            return;
        }
        final float own = lerp(Math.min(start.width(), start.height()) / 2f, Math.min(panelRadius, half), progress());
        radius = Math.min(half, lerp(half, own, smooth(.55f, .85f, progress())));
    }

    private static void axis(float center, float half, float delta, float finalHalf, float edge, float size, RectF out, boolean x) {
        final float dh = finalHalf - half;
        final float weight = clamp(Math.abs(delta) / Math.max(Math.abs(dh), 1f));
        final float q = lerp(edge, size, weight);
        final float mid = center + delta * edge + weight * Math.signum(delta) * dh * (edge - q);
        final float h = Math.max(.5f, half + dh * q);
        if (x) { out.left = mid - h; out.right = mid + h; }
        else { out.top = mid - h; out.bottom = mid + h; }
    }

    /** A few RenderEffects per surface, reused during the 120ms fade rather than allocated each frame. */
    public static final class SoftFocus {
        private final android.graphics.RenderEffect[] effects = new android.graphics.RenderEffect[9];
        private int last;

        public void set(View view, float dp) {
            final int step = Math.max(0, Math.min(8, Math.round(dp)));
            if (step == last) return;
            if (step > 0 && effects[step] == null) {
                final float px = Math.max(1f, view.getResources().getDisplayMetrics().density * step);
                effects[step] = android.graphics.RenderEffect.createBlurEffect(px, px, android.graphics.Shader.TileMode.DECAL);
            }
            view.setRenderEffect(effects[step]);
            last = step;
        }
    }
}
