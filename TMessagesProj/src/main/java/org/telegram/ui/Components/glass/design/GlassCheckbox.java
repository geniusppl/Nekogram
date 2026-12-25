package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;

import org.telegram.ui.ActionBar.Theme;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Animated Liquid Glass checkbox with translucent glass rim, tinted check fill,
 * and smooth checkmark stroke reveal driven by spring physics.
 */
public class GlassCheckbox extends View {

    public interface OnCheckedChangeListener {
        void onCheckedChanged(GlassCheckbox view, boolean isChecked);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF boxRect = new RectF();
    private final Path checkPath = new Path();
    private final Path drawPath = new Path();
    private final PathMeasure pathMeasure = new PathMeasure();

    private boolean checked;
    private float progress;
    private OnCheckedChangeListener listener;
    private final SpringAnimation progressSpring;

    private static final FloatPropertyCompat<GlassCheckbox> PROGRESS_PROP = new FloatPropertyCompat<>("glassCheckboxProgress") {
        @Override
        public float getValue(GlassCheckbox view) {
            return view.progress;
        }

        @Override
        public void setValue(GlassCheckbox view, float value) {
            view.progress = value;
            view.invalidate();
        }
    };

    public GlassCheckbox(@NonNull Context context) {
        this(context, null);
    }

    public GlassCheckbox(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;

        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dpf2(1.4f));

        checkPaint.setStyle(Paint.Style.STROKE);
        checkPaint.setStrokeCap(Paint.Cap.ROUND);
        checkPaint.setStrokeJoin(Paint.Join.ROUND);
        checkPaint.setStrokeWidth(dpf2(2.2f));
        checkPaint.setColor(Color.WHITE);

        progressSpring = new SpringAnimation(this, PROGRESS_PROP, 0f);
        progressSpring.setSpring(GlassMotion.createToggleSpring(0f));

        setClickable(true);
        setFocusable(true);
        GlassMotion.attachPressFeedback(this, null, 0.90f);
        setOnClickListener(v -> {
            setChecked(!checked, true);
            if (listener != null) {
                listener.onCheckedChanged(this, checked);
            }
        });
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

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int size = dp(24);
        setMeasuredDimension(resolveSize(size, widthMeasureSpec), resolveSize(size, heightMeasureSpec));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        final boolean isDark = GlassMaterial.isDarkTheme(resourcesProvider);
        final float pad = dp(2);
        boxRect.set(pad, pad, getWidth() - pad, getHeight() - pad);
        final float r = dp(7);
        final float t = Math.max(0f, Math.min(1f, progress));

        final int accent = Theme.getColor(Theme.key_checkbox, resourcesProvider);
        final int uncheckedFill = isDark ? 0x1EFFFFFF : 0x14000000;
        fillPaint.setColor(ColorUtils.blendARGB(uncheckedFill, accent, t));
        canvas.drawRoundRect(boxRect, r, r, fillPaint);

        if (NekoConfig.liquidGlassEnabled && NekoConfig.strokeOnViews) {
            GlassSurfaceDrawable.drawTopSheen(canvas, boxRect, r, isDark, 0.45f);
        }

        int offRim = isDark ? 0x55FFFFFF : 0x42000000;
        int onRim = ColorUtils.setAlphaComponent(Color.WHITE, isDark ? 70 : 120);
        rimPaint.setColor(ColorUtils.blendARGB(offRim, onRim, t));
        canvas.drawRoundRect(boxRect, r, r, rimPaint);

        if (t > 0.05f) {
            float cx = boxRect.centerX();
            float cy = boxRect.centerY();
            float s = boxRect.width() * 0.24f;
            checkPath.rewind();
            checkPath.moveTo(cx - s * 1.15f, cy + s * 0.05f);
            checkPath.lineTo(cx - s * 0.25f, cy + s * 0.9f);
            checkPath.lineTo(cx + s * 1.2f, cy - s * 0.85f);
            pathMeasure.setPath(checkPath, false);
            drawPath.rewind();
            pathMeasure.getSegment(0f, pathMeasure.getLength() * t, drawPath, true);
            checkPaint.setAlpha(Math.round(255f * Math.min(1f, t * 1.4f)));
            canvas.drawPath(drawPath, checkPaint);
        }
    }
}
