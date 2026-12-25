package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;

import org.telegram.ui.ActionBar.Theme;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Liquid Glass slider with translucent glass track, tinted active fill,
 * and a droplet thumb that swells gently while dragging.
 */
public class GlassSlider extends View {

    public interface OnValueChangeListener {
        void onValueChanged(GlassSlider slider, float progress, boolean fromUser, boolean finished);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF activeRect = new RectF();
    private final RectF thumbRect = new RectF();

    private float progress = 0.5f;
    private float dragSwell;
    private boolean dragging;
    private OnValueChangeListener listener;
    private final SpringAnimation swellSpring;

    private static final FloatPropertyCompat<GlassSlider> SWELL_PROP = new FloatPropertyCompat<>("glassSliderSwell") {
        @Override
        public float getValue(GlassSlider view) {
            return view.dragSwell;
        }

        @Override
        public void setValue(GlassSlider view, float value) {
            view.dragSwell = value;
            view.invalidate();
        }
    };

    public GlassSlider(@NonNull Context context) {
        this(context, null);
    }

    public GlassSlider(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        thumbRimPaint.setStyle(Paint.Style.STROKE);
        thumbRimPaint.setStrokeWidth(dpf2(0.75f));

        swellSpring = new SpringAnimation(this, SWELL_PROP, 0f);
        swellSpring.setSpring(GlassMotion.createPressSpring(0f));
    }

    public void setOnValueChangeListener(@Nullable OnValueChangeListener listener) {
        this.listener = listener;
    }

    public float getProgress() {
        return progress;
    }

    public void setProgress(float progress) {
        float clamped = MathUtils.clamp(progress, 0f, 1f);
        if (Math.abs(this.progress - clamped) > 0.0005f) {
            this.progress = clamped;
            invalidate();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(
                resolveSize(dp(200), widthMeasureSpec),
                resolveSize(dp(40), heightMeasureSpec)
        );
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        float left = getPaddingLeft() + dp(14);
        float right = getWidth() - getPaddingRight() - dp(14);
        float span = Math.max(1f, right - left);
        float newProgress = MathUtils.clamp((event.getX() - left) / span, 0f, 1f);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragging = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                if (!GlassMotion.isReducedMotion()) {
                    swellSpring.animateToFinalPosition(1f);
                }
                updateFromTouch(newProgress, false);
                return true;
            case MotionEvent.ACTION_MOVE:
                if (dragging) {
                    updateFromTouch(newProgress, false);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                swellSpring.animateToFinalPosition(0f);
                updateFromTouch(newProgress, true);
                performClick();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private void updateFromTouch(float newProgress, boolean finished) {
        this.progress = newProgress;
        invalidate();
        if (listener != null) {
            listener.onValueChanged(this, progress, true, finished);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        final boolean isDark = GlassMaterial.isDarkTheme(resourcesProvider);
        final float cy = getHeight() * 0.5f;
        final float trackH = dp(6);
        final float left = getPaddingLeft() + dp(14);
        final float right = getWidth() - getPaddingRight() - dp(14);
        final float r = trackH * 0.5f;

        trackRect.set(left, cy - r, right, cy + r);
        trackPaint.setColor(isDark ? 0x30FFFFFF : 0x1E000000);
        canvas.drawRoundRect(trackRect, r, r, trackPaint);

        float thumbX = left + (right - left) * progress;
        activeRect.set(left, cy - r, Math.max(left + r, thumbX), cy + r);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider);
        activePaint.setColor(ColorUtils.setAlphaComponent(accent, isDark ? 225 : 235));
        canvas.drawRoundRect(activeRect, r, r, activePaint);

        // Droplet pill thumb widens subtly while dragged for Liquid Glass tactility.
        float thumbW = dp(24) + dragSwell * dp(8);
        float thumbH = dp(18) + dragSwell * dp(4);
        thumbRect.set(thumbX - thumbW * 0.5f, cy - thumbH * 0.5f, thumbX + thumbW * 0.5f, cy + thumbH * 0.5f);
        float thumbR = thumbH * 0.5f;

        int fill = ColorUtils.blendARGB(Color.WHITE, isDark ? 0xC8FFFFFF : 0xDEFFFFFF, dragSwell * 0.75f);
        thumbPaint.setColor(fill);
        thumbPaint.setShadowLayer(dpf2(3.0f), 0f, dpf2(1.2f), isDark ? 0x52000000 : 0x2C000000);
        canvas.drawRoundRect(thumbRect, thumbR, thumbR, thumbPaint);
        thumbPaint.clearShadowLayer();

        if (NekoConfig.liquidGlassEnabled && NekoConfig.strokeOnViews) {
            GlassSurfaceDrawable.drawTopSheen(canvas, thumbRect, thumbR, false, 0.6f);
            thumbRimPaint.setColor(isDark ? 0x60FFFFFF : 0xD0FFFFFF);
            canvas.drawRoundRect(thumbRect, thumbR, thumbR, thumbRimPaint);
        }
    }
}
