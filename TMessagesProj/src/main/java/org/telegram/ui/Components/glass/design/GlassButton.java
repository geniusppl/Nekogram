package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

/**
 * Unified Liquid Glass button ("Press" verb).
 * Supports clear, frosted, subtle, elevated, and tinted material variants with
 * spring press-swell feedback, optional icon, and optional blur3 backing drawable.
 */
public class GlassButton extends LinearLayout {

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private final ImageView iconView;
    private final TextView labelView;
    private GlassMaterial.Variant variant;

    public GlassButton(@NonNull Context context) {
        this(context, GlassMaterial.Variant.FROSTED, null);
    }

    public GlassButton(
            @NonNull Context context,
            @NonNull GlassMaterial.Variant variant,
            @Nullable Theme.ResourcesProvider resourcesProvider
    ) {
        super(context);
        this.variant = variant;
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(variant, resourcesProvider).setPill(true);

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER);
        setClickable(true);
        setFocusable(true);
        setMinimumHeight(dp(44));
        setPadding(dp(20), dp(10), dp(20), dp(10));
        setBackground(glassDrawable);

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconView.setVisibility(GONE);
        addView(iconView, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        labelView = new TextView(context);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        labelView.setTypeface(AndroidUtilities.bold());
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        labelView.setGravity(Gravity.CENTER);
        addView(labelView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        GlassMotion.attachPressFeedback(this, glassDrawable, 1.035f);
        updateColors();
    }

    public GlassButton setVariant(@NonNull GlassMaterial.Variant variant) {
        this.variant = variant;
        updateColors();
        return this;
    }

    public GlassButton setRadiusDp(float radiusDp) {
        glassDrawable.setRadius(dp(radiusDp));
        return this;
    }

    public GlassButton setPill(boolean pill) {
        glassDrawable.setPill(pill);
        return this;
    }

    public GlassButton setBlurredBacking(@Nullable BlurredBackgroundDrawable backing) {
        glassDrawable.setBackingDrawable(backing);
        return this;
    }

    public GlassButton setText(@Nullable CharSequence text) {
        labelView.setText(text);
        labelView.setVisibility(TextUtils.isEmpty(text) ? GONE : VISIBLE);
        return this;
    }

    public GlassButton setIcon(@DrawableRes int resId) {
        if (resId == 0) {
            iconView.setVisibility(GONE);
            iconView.setImageDrawable(null);
        } else {
            iconView.setImageResource(resId);
            iconView.setVisibility(VISIBLE);
        }
        updateIconFilter();
        return this;
    }

    public GlassButton setIconDrawable(@Nullable Drawable drawable) {
        iconView.setImageDrawable(drawable);
        iconView.setVisibility(drawable == null ? GONE : VISIBLE);
        updateIconFilter();
        return this;
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        setAlpha(enabled ? 1f : 0.52f);
    }

    public GlassSurfaceDrawable getGlassDrawable() {
        return glassDrawable;
    }

    public void updateColors() {
        GlassMaterial.Spec spec = GlassMaterial.resolve(variant, resourcesProvider);
        glassDrawable.setSpec(spec);
        labelView.setTextColor(spec.foregroundColor);
        updateIconFilter(spec.foregroundColor);
    }

    private void updateIconFilter() {
        GlassMaterial.Spec spec = GlassMaterial.resolve(variant, resourcesProvider);
        updateIconFilter(spec.foregroundColor);
    }

    private void updateIconFilter(int color) {
        iconView.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
    }
}
