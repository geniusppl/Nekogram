package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

/**
 * Compact circular or pill Liquid Glass icon button for headers, chat input bar,
 * and floating actions. Includes optional badge counter and spring press-swell feedback.
 */
public class GlassActionButton extends FrameLayout {

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private final ImageView iconView;
    private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint badgeTextPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private GlassMaterial.Variant variant;
    private int badgeCount;
    private int customIconColor;
    private boolean hasCustomIconColor;

    public GlassActionButton(@NonNull Context context) {
        this(context, GlassMaterial.Variant.CLEAR, null);
    }

    public GlassActionButton(
            @NonNull Context context,
            @NonNull GlassMaterial.Variant variant,
            @Nullable Theme.ResourcesProvider resourcesProvider
    ) {
        super(context);
        this.variant = variant;
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(variant, resourcesProvider).setPill(true);

        setClickable(true);
        setFocusable(true);
        setWillNotDraw(false);
        setBackground(glassDrawable);

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        addView(iconView, LayoutHelper.createFrame(24, 24, Gravity.CENTER));

        badgeTextPaint.setColor(Color.WHITE);
        badgeTextPaint.setTextSize(dp(10));
        badgeTextPaint.setTypeface(AndroidUtilities.bold());
        badgeTextPaint.setTextAlign(Paint.Align.CENTER);

        GlassMotion.attachPressFeedback(this, glassDrawable, 1.07f);
        updateColors();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int defaultSize = dp(44);
        int w = resolveSize(defaultSize, widthMeasureSpec);
        int h = resolveSize(defaultSize, heightMeasureSpec);
        super.onMeasure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY)
        );
    }

    public GlassActionButton setIcon(@DrawableRes int resId) {
        iconView.setImageResource(resId);
        return this;
    }

    public GlassActionButton setIconDrawable(@Nullable Drawable drawable) {
        iconView.setImageDrawable(drawable);
        return this;
    }

    public GlassActionButton setIconSizeDp(int sizeDp) {
        LayoutParams lp = (LayoutParams) iconView.getLayoutParams();
        lp.width = dp(sizeDp);
        lp.height = dp(sizeDp);
        iconView.setLayoutParams(lp);
        return this;
    }

    public GlassActionButton setIconColor(@ColorInt int color) {
        this.hasCustomIconColor = true;
        this.customIconColor = color;
        iconView.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
        return this;
    }

    public GlassActionButton setVariant(@NonNull GlassMaterial.Variant variant) {
        this.variant = variant;
        updateColors();
        return this;
    }

    public GlassActionButton setBlurredBacking(@Nullable BlurredBackgroundDrawable backing) {
        glassDrawable.setBackingDrawable(backing);
        return this;
    }

    public GlassActionButton setBadgeCount(int count) {
        if (this.badgeCount != count) {
            this.badgeCount = Math.max(0, count);
            invalidate();
        }
        return this;
    }

    public GlassSurfaceDrawable getGlassDrawable() {
        return glassDrawable;
    }

    public void updateColors() {
        GlassMaterial.Spec spec = GlassMaterial.resolve(variant, resourcesProvider);
        glassDrawable.setSpec(spec);
        int iconColor = hasCustomIconColor ? customIconColor : spec.foregroundColor;
        iconView.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        badgePaint.setColor(Theme.getColor(Theme.key_chats_unreadCounter, resourcesProvider));
        invalidate();
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
        if (badgeCount > 0) {
            String text = badgeCount > 99 ? "99+" : String.valueOf(badgeCount);
            float textW = badgeTextPaint.measureText(text);
            float r = dp(8.5f);
            float w = Math.max(r * 2f, textW + dp(8));
            float cx = getWidth() - r - dp(2);
            float cy = r + dp(2);
            float left = cx - w * 0.5f;
            float right = cx + w * 0.5f;
            if (right > getWidth() - dp(1)) {
                float shift = right - (getWidth() - dp(1));
                left -= shift;
                right -= shift;
                cx -= shift;
            }
            canvas.drawRoundRect(left, cy - r, right, cy + r, r, r, badgePaint);
            float baseline = cy - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f;
            canvas.drawText(text, cx, baseline, badgeTextPaint);
        }
    }
}
