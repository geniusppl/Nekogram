package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

/**
 * Elevated Liquid Glass card container ("Hold" verb).
 * Intended for grouped settings sections, profile summary panels, media preview frames,
 * and floating information blocks without heavy nested glass stacking.
 */
public class GlassCard extends FrameLayout {

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private GlassMaterial.Variant variant;

    public GlassCard(@NonNull Context context) {
        this(context, GlassMaterial.Variant.FROSTED, null);
    }

    public GlassCard(
            @NonNull Context context,
            @NonNull GlassMaterial.Variant variant,
            @Nullable Theme.ResourcesProvider resourcesProvider
    ) {
        super(context);
        this.variant = variant;
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(variant, resourcesProvider)
                .setRadius(dp(GlassMaterial.RADIUS_CARD_DP));
        setBackground(glassDrawable);
        setClipToOutline(true);
    }

    public GlassCard setVariant(@NonNull GlassMaterial.Variant variant) {
        this.variant = variant;
        updateColors();
        return this;
    }

    public GlassCard setRadiusDp(float radiusDp) {
        glassDrawable.setRadius(dp(radiusDp));
        return this;
    }

    public GlassCard setDrawShadow(boolean drawShadow) {
        glassDrawable.setDrawShadow(drawShadow);
        return this;
    }

    public GlassCard setBlurredBacking(@Nullable BlurredBackgroundDrawable backing) {
        glassDrawable.setBackingDrawable(backing);
        return this;
    }

    public GlassSurfaceDrawable getGlassDrawable() {
        return glassDrawable;
    }

    public void updateColors() {
        glassDrawable.setSpec(GlassMaterial.resolve(variant, resourcesProvider));
    }
}
