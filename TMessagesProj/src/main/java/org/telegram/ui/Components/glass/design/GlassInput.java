package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

/**
 * Floating Liquid Glass input container supporting multi-line text entry,
 * leading/trailing accessory slots, and focus-reactive specular rim illumination.
 */
public class GlassInput extends LinearLayout {

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private final FrameLayout leadingSlot;
    private final FrameLayout trailingSlot;
    private final EditText editText;

    public GlassInput(@NonNull Context context) {
        this(context, null);
    }

    public GlassInput(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(GlassMaterial.Variant.FROSTED, resourcesProvider)
                .setRadius(dp(GlassMaterial.RADIUS_PANEL_DP));

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(48));
        setPadding(dp(12), dp(6), dp(12), dp(6));
        setBackground(glassDrawable);

        leadingSlot = new FrameLayout(context);
        leadingSlot.setVisibility(GONE);
        addView(leadingSlot, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        editText = new EditText(context);
        editText.setBackground(null);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setMaxLines(6);
        editText.setPadding(dp(4), dp(4), dp(4), dp(4));
        editText.setOnFocusChangeListener((v, hasFocus) -> glassDrawable.setFocusProgress(hasFocus ? 1f : 0f));
        addView(editText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        trailingSlot = new FrameLayout(context);
        trailingSlot.setVisibility(GONE);
        addView(trailingSlot, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_VERTICAL, 6, 0, 0, 0));

        updateColors();
    }

    public GlassInput setLeadingView(@Nullable View view) {
        leadingSlot.removeAllViews();
        if (view != null) {
            leadingSlot.addView(view);
            leadingSlot.setVisibility(VISIBLE);
        } else {
            leadingSlot.setVisibility(GONE);
        }
        return this;
    }

    public GlassInput setTrailingView(@Nullable View view) {
        trailingSlot.removeAllViews();
        if (view != null) {
            trailingSlot.addView(view);
            trailingSlot.setVisibility(VISIBLE);
        } else {
            trailingSlot.setVisibility(GONE);
        }
        return this;
    }

    public GlassInput setHint(@Nullable CharSequence hint) {
        editText.setHint(hint);
        return this;
    }

    public GlassInput setBlurredBacking(@Nullable BlurredBackgroundDrawable backing) {
        glassDrawable.setBackingDrawable(backing);
        return this;
    }

    public EditText getEditText() {
        return editText;
    }

    public GlassSurfaceDrawable getGlassDrawable() {
        return glassDrawable;
    }

    public void updateColors() {
        GlassMaterial.Spec spec = GlassMaterial.resolve(GlassMaterial.Variant.FROSTED, resourcesProvider);
        glassDrawable.setSpec(spec);
        editText.setTextColor(spec.foregroundColor);
        editText.setHintTextColor(ColorUtils.setAlphaComponent(spec.foregroundColor, 130));
    }
}
