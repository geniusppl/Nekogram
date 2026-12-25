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
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;

import org.telegram.ui.ActionBar.Theme;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Liquid Glass toggle switch.
 * Features a translucent glass track and a droplet thumb that swells while pressed
 * or toggled and settles smoothly with spring physics.
 */
public class GlassSwitch extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(GlassSwitch switchView, boolean isChecked);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF thumbRect = new RectF();

    private boolean checked;
    private float progress;
    private float pressSwell;
    private OnCheckedChangeListener listener;

    private final SpringAnimation progressSpring;
    private final SpringAnimation swellSpring;

    private static final FloatPropertyCompat<GlassSwitch> PROGRESS_PROP = new FloatPropertyCompat<>("glassSwitchProgress") {
        @Override
        public float getValue(GlassSwitch view) {
            return view.progress;
        }

        @Override
        public void setValue(GlassSwitch view, float value) {
            view.progress = value;
            view.invalidate();
        }
    };

    private static final FloatPropertyCompat<GlassSwitch> SWELL_PROP = new FloatPropertyCompat<>("glassSwitchSwell") {
        @Override
        public float getValue(GlassSwitch view) {
            return view.pressSwell;
        }

        @Override
        public void setValue(GlassSwitch view, float value) {
            view.pressSwell = value;
            view.invalidate();
        }
    };

    public GlassSwitch(@NonNull Context context) {
        this(context, null);
    }

    public GlassSwitch(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        trackStrokePaint.setStyle(Paint.Style.STROKE);
        trackStrokePaint.setStrokeWidth(dpf2(0.75f));
        thumbRimPaint.setStyle(Paint.Style.STROKE);
        thumbRimPaint.setStrokeWidth(dpf2(0.65f));

        progressSpring = new SpringAnimation(this, PROGRESS_PROP, 0f);
        progressSpring.setSpring(GlassMotion.createToggleSpring(0f));

        swellSpring = new SpringAnimation(this, SWELL_PROP, 0f);
        swellSpring.setSpring(GlassMotion.createPressSpring(0f));

        setClickable(true);
        setFocusable(true);
        updateColors();
    }

    public void setOnCheckedChangeListener(@Nullable OnCheckedChangeListener listener) {
        this.listener = listener;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean checked, boolean animated) {
        if (this.checked == checked) {
            return;
        }
        this.checked = checked;
        float target = checked ? 1f : 0f;
        if (!animated || GlassMotion.isReducedMotion()) {
            progressSpring.cancel();
            progress = target;
            invalidate();
        } else {
            progressSpring.animateToFinalPosition(target);
        }
    }

    public void updateColors() {
        invalidate();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(
                resolveSize(dp(50), widthMeasureSpec),
                resolveSize(dp(30), heightMeasureSpec)
        );
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) {
            return false;
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            if (!GlassMotion.isReducedMotion()) {
                swellSpring.animateToFinalPosition(1f);
            }
        } else if (action == MotionEvent.ACTION_UP) {
            swellSpring.animateToFinalPosition(0f);
            setChecked(!checked, true);
            if (listener != null) {
                listener.onCheckedChanged(this, checked);
            }
            performClick();
        } else if (action == MotionEvent.ACTION_CANCEL) {
            swellSpring.animateToFinalPosition(0f);
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        final boolean isDark = GlassMaterial.isDarkTheme(resourcesProvider);
        final float w = getWidth();
        final float h = getHeight();
        final float trackH = dp(28);
        final float trackTop = (h - trackH) * 0.5f;
        trackRect.set(dp(1), trackTop, w - dp(1), trackTop + trackH);
        final float trackR = trackH * 0.5f;

        final int accent = Theme.getColor(Theme.key_switchTrackChecked, resourcesProvider);
        final int offTrack = isDark ? 0x45FFFFFF : 0x26000000;
        final int onTrack = ColorUtils.setAlphaComponent(accent, isDark ? 215 : 225);
        trackPaint.setColor(ColorUtils.blendARGB(offTrack, onTrack, Math.max(0f, Math.min(1f, progress))));
        canvas.drawRoundRect(trackRect, trackR, trackR, trackPaint);

        if (NekoConfig.strokeOnViews && NekoConfig.liquidGlassEnabled) {
            trackStrokePaint.setColor(isDark ? 0x28FFFFFF : 0x38FFFFFF);
            canvas.drawRoundRect(trackRect, trackR, trackR, trackStrokePaint);
        }

        // Droplet thumb expands slightly horizontally when pressed (Liquid Glass stretch).
        final float baseSize = dp(22);
        final float swell = pressSwell * dp(4.5f);
        final float thumbW = baseSize + swell;
        final float thumbH = baseSize + pressSwell * dp(1.5f);
        final float pad = dp(4);
        final float minX = pad;
        final float maxX = w - pad - thumbW;
        final float t = Math.max(0f, Math.min(1f, progress));
        final float left = minX + (maxX - minX) * t;
        final float top = (h - thumbH) * 0.5f;
        thumbRect.set(left, top, left + thumbW, top + thumbH);
        final float thumbR = thumbH * 0.5f;

        // Subtle translucent glass droplet when pressed, crisp white at rest.
        int thumbFill = ColorUtils.blendARGB(Color.WHITE, isDark ? 0xD8FFFFFF : 0xE8FFFFFF, pressSwell * 0.85f);
        thumbPaint.setColor(thumbFill);
        thumbPaint.setShadowLayer(dpf2(2.4f), 0f, dpf2(1f), isDark ? 0x45000000 : 0x2A000000);
        canvas.drawRoundRect(thumbRect, thumbR, thumbR, thumbPaint);
        thumbPaint.clearShadowLayer();

        if (NekoConfig.strokeOnViews && NekoConfig.liquidGlassEnabled) {
            GlassSurfaceDrawable.drawTopSheen(canvas, thumbRect, thumbR, false, 0.55f);
            thumbRimPaint.setColor(isDark ? 0x55FFFFFF : 0xCCFFFFFF);
            canvas.drawRoundRect(thumbRect, thumbR, thumbR, thumbRimPaint);
        }
    }
}
