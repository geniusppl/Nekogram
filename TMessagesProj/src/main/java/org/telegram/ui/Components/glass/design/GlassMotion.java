package org.telegram.ui.Components.glass.design;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Shared spring physics and restrained motion helpers for the Nekogram Liquid Glass Design System.
 *
 * Mirrors the physical verbs from Liquid Glass UI:
 *  - Press: subtle swell/compression + illumination boost
 *  - Travel: snappy low-bounce lens slide
 *  - Panel: gentle reveal/dismiss without theatrical overshoot
 *
 * Automatically simplifies to instant/lightweight fades when reduced effects are enabled.
 */
public final class GlassMotion {

    private GlassMotion() {
    }

    public static final float SPRING_PRESS_STIFFNESS = 520f;
    public static final float SPRING_PRESS_DAMPING = 0.72f;

    public static final float SPRING_LENS_STIFFNESS = 380f;
    public static final float SPRING_LENS_DAMPING = 0.78f;

    public static final float SPRING_TOGGLE_STIFFNESS = 460f;
    public static final float SPRING_TOGGLE_DAMPING = 0.68f;

    public static final long PANEL_ENTER_MS = 220L;
    public static final long PANEL_EXIT_MS = 160L;

    public static final Interpolator DECEL_INTERPOLATOR = new DecelerateInterpolator(1.8f);

    public static boolean isReducedMotion() {
        return NekoConfig.liquidGlassReducedEffects || !NekoConfig.liquidGlassEnabled;
    }

    public static SpringForce createPressSpring(float finalPosition) {
        return new SpringForce(finalPosition)
                .setStiffness(SPRING_PRESS_STIFFNESS)
                .setDampingRatio(SPRING_PRESS_DAMPING);
    }

    public static SpringForce createLensSpring(float finalPosition) {
        return new SpringForce(finalPosition)
                .setStiffness(SPRING_LENS_STIFFNESS)
                .setDampingRatio(SPRING_LENS_DAMPING);
    }

    public static SpringForce createToggleSpring(float finalPosition) {
        return new SpringForce(finalPosition)
                .setStiffness(SPRING_TOGGLE_STIFFNESS)
                .setDampingRatio(SPRING_TOGGLE_DAMPING);
    }

    /**
     * Attaches a spring-based press-swell feel to any interactive glass view.
     *
     * @param view          target view
     * @param surface       optional GlassSurfaceDrawable for specular glow boost
     * @param pressedScale  scale factor while pressed (e.g. 0.96f for compact press, 1.03f for swell)
     */
    public static void attachPressFeedback(
            @NonNull View view,
            @Nullable GlassSurfaceDrawable surface,
            float pressedScale
    ) {
        final SpringAnimation scaleX = new SpringAnimation(view, DynamicAnimation.SCALE_X, 1f);
        final SpringAnimation scaleY = new SpringAnimation(view, DynamicAnimation.SCALE_Y, 1f);
        scaleX.setSpring(createPressSpring(1f));
        scaleY.setSpring(createPressSpring(1f));

        final ValueAnimator[] glowAnim = new ValueAnimator[1];

        view.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN && v.isEnabled()) {
                animatePress(view, surface, scaleX, scaleY, glowAnim, true, pressedScale);
            } else if (action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_OUTSIDE) {
                animatePress(view, surface, scaleX, scaleY, glowAnim, false, pressedScale);
            }
            return false;
        });
    }

    private static void animatePress(
            View view,
            @Nullable GlassSurfaceDrawable surface,
            SpringAnimation scaleX,
            SpringAnimation scaleY,
            ValueAnimator[] glowAnim,
            boolean pressed,
            float pressedScale
    ) {
        float targetScale = isReducedMotion() ? 1f : (pressed ? pressedScale : 1f);
        if (isReducedMotion()) {
            scaleX.cancel();
            scaleY.cancel();
            view.setScaleX(1f);
            view.setScaleY(1f);
        } else {
            scaleX.animateToFinalPosition(targetScale);
            scaleY.animateToFinalPosition(targetScale);
        }
        if (surface != null) {
            if (glowAnim[0] != null) {
                glowAnim[0].cancel();
            }
            float start = pressed ? 0f : 1f;
            float end = pressed ? 1f : 0f;
            if (isReducedMotion()) {
                surface.setPressProgress(end);
            } else {
                ValueAnimator anim = ValueAnimator.ofFloat(start, end);
                anim.setDuration(pressed ? 110L : 200L);
                anim.setInterpolator(DECEL_INTERPOLATOR);
                anim.addUpdateListener(a -> surface.setPressProgress((float) a.getAnimatedValue()));
                glowAnim[0] = anim;
                anim.start();
            }
        }
    }

    /** Animates a floating glass panel/menu/dialog entering with restrained scale + alpha. */
    public static void animatePanelEnter(@NonNull View view, float translationYFromPx) {
        view.animate().cancel();
        if (isReducedMotion()) {
            view.setAlpha(1f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            view.setTranslationY(0f);
            view.setVisibility(View.VISIBLE);
            return;
        }
        view.setVisibility(View.VISIBLE);
        view.setAlpha(0f);
        view.setScaleX(0.94f);
        view.setScaleY(0.94f);
        view.setTranslationY(translationYFromPx);
        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(PANEL_ENTER_MS)
                .setInterpolator(DECEL_INTERPOLATOR)
                .setListener(null)
                .start();
    }

    /** Animates a floating glass panel/menu/dialog dismissing cleanly. */
    public static void animatePanelExit(@NonNull View view, float translationYToPx, @Nullable Runnable onEnd) {
        view.animate().cancel();
        if (isReducedMotion()) {
            view.setVisibility(View.GONE);
            if (onEnd != null) {
                onEnd.run();
            }
            return;
        }
        view.animate()
                .alpha(0f)
                .scaleX(0.95f)
                .scaleY(0.95f)
                .translationY(translationYToPx)
                .setDuration(PANEL_EXIT_MS)
                .setInterpolator(DECEL_INTERPOLATOR)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        view.setVisibility(View.GONE);
                        view.setAlpha(1f);
                        view.setScaleX(1f);
                        view.setScaleY(1f);
                        view.setTranslationY(0f);
                        if (onEnd != null) {
                            onEnd.run();
                        }
                    }
                })
                .start();
    }
}
