package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Color;
import android.os.Build;

import androidx.annotation.ColorInt;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.core.math.MathUtils;

import org.telegram.messenger.LiteMode;
import org.telegram.messenger.SharedConfig;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Stories.DarkThemeResourceProvider;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Central design tokens, quality tiers, and luminance-adaptive material presets
 * for the Nekogram Liquid Glass Design System.
 *
 * Designed to integrate natively with Telegram/Nekogram's blur3 + AGSL pipeline
 * while gracefully falling back across API 23..37 and respecting user battery settings.
 */
public final class GlassMaterial {

    private GlassMaterial() {
    }

    /** Hardware capability / user preference rendering tier. */
    public static final int TIER_TRANSLUCENT_FALLBACK = 0; // API 23..30 or blur disabled
    public static final int TIER_BLUR_EFFECT = 1;          // API 31..32 or reduced effects
    public static final int TIER_FULL_AGSL = 2;            // API 33+ with RuntimeShader refraction

    /** Material density variants aligned with Liquid Glass UI. */
    public enum Variant {
        /** Lightest, crispest surface for floating action controls and badges. */
        CLEAR,
        /** Balanced frosted glass for navigation bars, headers, and floating inputs. */
        FROSTED,
        /** Higher-contrast tinted surface for dialogs, menus, and popovers. */
        ELEVATED,
        /** Soft low-emphasis glass for cards, chips, and segmented tracks. */
        SUBTLE,
        /** Accent-tinted glass for primary CTAs, active tabs, and toggles. */
        TINTED
    }

    /** Unified corner radius tokens (dp). */
    public static final float RADIUS_SMALL_DP = 10f;
    public static final float RADIUS_MEDIUM_DP = 14f;
    public static final float RADIUS_CARD_DP = 18f;
    public static final float RADIUS_PANEL_DP = 22f;
    public static final float RADIUS_DIALOG_DP = 26f;
    public static final float RADIUS_PILL_DP = 999f;

    /** Unified elevation / shadow tokens (dp). */
    public static final float SHADOW_RADIUS_SUBTLE_DP = 2.0f;
    public static final float SHADOW_RADIUS_STANDARD_DP = 3.2f;
    public static final float SHADOW_RADIUS_ELEVATED_DP = 6.0f;

    /** Unified specular rim thickness tokens (dp). */
    public static final float STROKE_WIDTH_LIGHT_DP = 0.5f;
    public static final float STROKE_WIDTH_DARK_DP = 0.55f;

    /** Resolved colors and optical metrics for a single glass surface. */
    public static final class Spec {
        @ColorInt public final int backgroundColor;
        @ColorInt public final int strokeColorTop;
        @ColorInt public final int strokeColorBottom;
        @ColorInt public final int shadowColor;
        @ColorInt public final int pressOverlayColor;
        @ColorInt public final int foregroundColor;
        public final float strokeWidthTop;
        public final float strokeWidthBottom;
        public final float shadowRadius;
        public final float shadowDx;
        public final float shadowDy;
        public final float sheenStrength;
        public final boolean isDark;

        public Spec(
                int backgroundColor,
                int strokeColorTop,
                int strokeColorBottom,
                int shadowColor,
                int pressOverlayColor,
                int foregroundColor,
                float strokeWidthTop,
                float strokeWidthBottom,
                float shadowRadius,
                float shadowDx,
                float shadowDy,
                float sheenStrength,
                boolean isDark
        ) {
            this.backgroundColor = backgroundColor;
            this.strokeColorTop = strokeColorTop;
            this.strokeColorBottom = strokeColorBottom;
            this.shadowColor = shadowColor;
            this.pressOverlayColor = pressOverlayColor;
            this.foregroundColor = foregroundColor;
            this.strokeWidthTop = strokeWidthTop;
            this.strokeWidthBottom = strokeWidthBottom;
            this.shadowRadius = shadowRadius;
            this.shadowDx = shadowDx;
            this.shadowDy = shadowDy;
            this.sheenStrength = sheenStrength;
            this.isDark = isDark;
        }
    }

    public static boolean isLiquidGlassActive() {
        return NekoConfig.liquidGlassEnabled && !NekoConfig.liquidGlassReducedEffects;
    }

    public static boolean isDynamicBlurAllowed() {
        return NekoConfig.liquidGlassEnabled
                && NekoConfig.liquidGlassDynamicBlur
                && !NekoConfig.liquidGlassReducedEffects
                && SharedConfig.chatBlurEnabled();
    }

    public static boolean isDarkTheme() {
        return Theme.isCurrentThemeDark();
    }

    public static boolean isDarkTheme(@Nullable Theme.ResourcesProvider resourcesProvider) {
        if (resourcesProvider instanceof DarkThemeResourceProvider) {
            return true;
        }
        return resourcesProvider != null ? resourcesProvider.isDark() : Theme.isCurrentThemeDark();
    }

    public static int getQualityTier() {
        if (!NekoConfig.liquidGlassEnabled || NekoConfig.liquidGlassReducedEffects || !NekoConfig.liquidGlassDynamicBlur) {
            return TIER_TRANSLUCENT_FALLBACK;
        }
        if (!SharedConfig.chatBlurEnabled() || !LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR)) {
            return TIER_TRANSLUCENT_FALLBACK;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS)) {
            return TIER_FULL_AGSL;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return TIER_BLUR_EFFECT;
        }
        return TIER_TRANSLUCENT_FALLBACK;
    }

    /** Normalized refraction multiplier driven by user slider (0..1). */
    public static float getRefractionScale() {
        if (!isLiquidGlassActive()) {
            return 0f;
        }
        return MathUtils.clamp(0.35f + NekoConfig.liquidGlassIntensity * 0.9f, 0f, 1.25f);
    }

    /** Subtle chromatic dispersion along the outer bevel (disabled in reduced-effects mode). */
    public static float getDispersionStrength() {
        if (!isLiquidGlassActive() || getQualityTier() < TIER_FULL_AGSL) {
            return 0f;
        }
        return MathUtils.clamp(NekoConfig.liquidGlassIntensity * 0.09f, 0f, 0.12f);
    }

    /** Specular rim strength tuned for light vs dark theme contrast. */
    public static float getSpecularStrength(boolean isDark) {
        if (!NekoConfig.liquidGlassEnabled || !NekoConfig.strokeOnViews) {
            return 0f;
        }
        float base = isDark ? 0.58f : 0.78f;
        if (NekoConfig.liquidGlassReducedEffects) {
            base *= 0.45f;
        }
        return MathUtils.clamp(base * (0.55f + 0.45f * NekoConfig.liquidGlassIntensity), 0f, 1f);
    }

    /**
     * Adjusts glass background alpha based on surface luminance and blur availability
     * so foreground text remains clearly legible without turning opaque or muddy.
     */
    public static float resolveAlpha(Variant variant, boolean isDark, boolean blurActive) {
        float alpha;
        switch (variant) {
            case CLEAR:
                alpha = blurActive ? (isDark ? 0.42f : 0.56f) : (isDark ? 0.80f : 0.88f);
                break;
            case SUBTLE:
                alpha = blurActive ? (isDark ? 0.34f : 0.48f) : (isDark ? 0.72f : 0.82f);
                break;
            case ELEVATED:
                alpha = blurActive ? (isDark ? 0.78f : 0.84f) : (isDark ? 0.94f : 0.96f);
                break;
            case TINTED:
                alpha = blurActive ? (isDark ? 0.68f : 0.78f) : (isDark ? 0.88f : 0.92f);
                break;
            case FROSTED:
            default:
                alpha = blurActive ? (isDark ? 0.64f : 0.76f) : (isDark ? 0.90f : 0.94f);
                break;
        }
        if (NekoConfig.liquidGlassReducedEffects) {
            return MathUtils.clamp(alpha + 0.14f, 0f, 0.98f);
        }
        // Subtle adjustment from user intensity: higher intensity lets slightly more background transmit.
        float transmitShift = (NekoConfig.liquidGlassIntensity - 0.7f) * 0.12f;
        return MathUtils.clamp(alpha - (blurActive ? transmitShift : 0f), 0.28f, 0.98f);
    }

    /**
     * Computes a luminance-adaptive surface tint color. Bright surfaces receive slightly
     * crisper white speculars and darker subtle edge separation; dark surfaces receive
     * restrained luminous borders to preserve depth without glare.
     */
    @ColorInt
    public static int adaptTintForLuminance(@ColorInt int baseColor, boolean isDark) {
        double lum = ColorUtils.calculateLuminance(baseColor);
        if (isDark && lum < 0.03) {
            // Lift pure black slightly so dark glass layers remain distinguishable.
            return ColorUtils.blendARGB(baseColor, Color.WHITE, 0.06f);
        }
        if (!isDark && lum > 0.94) {
            return ColorUtils.blendARGB(baseColor, 0xFFF4F7FB, 0.35f);
        }
        return baseColor;
    }

    /** Resolves a complete material Spec for any component using the current theme. */
    public static Spec resolve(Variant variant, @Nullable Theme.ResourcesProvider resourcesProvider) {
        final boolean isDark = isDarkTheme(resourcesProvider);
        final boolean blurActive = isDynamicBlurAllowed();
        final int baseColorKey;
        switch (variant) {
            case ELEVATED:
                baseColorKey = Theme.key_dialogBackground;
                break;
            case TINTED:
                baseColorKey = Theme.key_featuredStickers_addButton;
                break;
            case SUBTLE:
                baseColorKey = Theme.key_windowBackgroundGray;
                break;
            case CLEAR:
            case FROSTED:
            default:
                baseColorKey = Theme.key_windowBackgroundWhite;
                break;
        }
        int baseColor = Theme.getColor(baseColorKey, resourcesProvider);
        if (variant != Variant.TINTED) {
            baseColor = adaptTintForLuminance(baseColor, isDark);
        }
        return resolveWithBaseColor(variant, baseColor, isDark, blurActive, resourcesProvider);
    }

    /** Resolves a complete material Spec anchored to an explicit base color (e.g., accent or custom tint). */
    public static Spec resolveWithBaseColor(
            Variant variant,
            @ColorInt int baseColor,
            boolean isDark,
            boolean blurActive,
            @Nullable Theme.ResourcesProvider resourcesProvider
    ) {
        final float alpha = resolveAlpha(variant, isDark, blurActive);
        final int bgColor = ColorUtils.setAlphaComponent(baseColor, Math.round(alpha * 255f));

        final boolean drawStroke = NekoConfig.strokeOnViews && NekoConfig.liquidGlassEnabled;
        final int strokeTop;
        final int strokeBottom;
        if (!drawStroke) {
            strokeTop = 0;
            strokeBottom = 0;
        } else if (variant == Variant.TINTED) {
            strokeTop = isDark ? 0x3DFFFFFF : 0x66FFFFFF;
            strokeBottom = isDark ? 0x1AFFFFFF : 0x28FFFFFF;
        } else if (isDark) {
            strokeTop = variant == Variant.ELEVATED ? 0x2EFFFFFF : 0x22FFFFFF;
            strokeBottom = variant == Variant.ELEVATED ? 0x14FFFFFF : 0x10FFFFFF;
        } else {
            strokeTop = variant == Variant.ELEVATED ? 0xC8FFFFFF : 0xB8FFFFFF;
            strokeBottom = variant == Variant.ELEVATED ? 0x22000000 : 0x18000000;
        }

        final int shadowColor;
        final float shadowRadius;
        final float shadowDy;
        if (variant == Variant.SUBTLE) {
            shadowColor = isDark ? 0x12000000 : 0x10000000;
            shadowRadius = dpf2(SHADOW_RADIUS_SUBTLE_DP);
            shadowDy = dpf2(0.5f);
        } else if (variant == Variant.ELEVATED) {
            shadowColor = isDark ? 0x48000000 : 0x26000000;
            shadowRadius = dpf2(SHADOW_RADIUS_ELEVATED_DP);
            shadowDy = dpf2(1.5f);
        } else {
            shadowColor = isDark ? 0x28000000 : 0x1C000000;
            shadowRadius = dpf2(SHADOW_RADIUS_STANDARD_DP);
            shadowDy = dpf2(0.85f);
        }

        final int pressOverlay = isDark ? 0x18FFFFFF : 0x12000000;
        final int fgColor;
        if (variant == Variant.TINTED) {
            fgColor = ColorUtils.calculateLuminance(baseColor) > 0.55 ? 0xFF0E1621 : Color.WHITE;
        } else {
            fgColor = Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider);
        }

        final float strokeW = dpf2(isDark ? STROKE_WIDTH_DARK_DP : STROKE_WIDTH_LIGHT_DP);
        final float sheen = (!NekoConfig.liquidGlassEnabled || NekoConfig.liquidGlassReducedEffects)
                ? 0f
                : (isDark ? 0.35f : 0.72f);

        return new Spec(
                bgColor,
                strokeTop,
                strokeBottom,
                shadowColor,
                pressOverlay,
                fgColor,
                strokeW,
                strokeW,
                shadowRadius,
                0f,
                shadowDy,
                sheen,
                isDark
        );
    }

    /** Convenience helper for converting a dp radius token to pixels, clamping to pill if requested. */
    public static int radiusPx(float radiusDp) {
        return dp(radiusDp);
    }

    /**
     * Smoothly interpolates glass surface alpha as a scrollable container moves away from rest.
     * Prevents flat washes while ensuring scrolled text never muddies the top/bottom bar.
     */
    public static float scrollLinkedAlpha(float baseAlpha, float scrollProgress01, boolean isDark) {
        float t = MathUtils.clamp(scrollProgress01, 0f, 1f);
        float target = MathUtils.clamp(baseAlpha + (isDark ? 0.14f : 0.12f), 0f, 0.96f);
        return baseAlpha + (target - baseAlpha) * t;
    }
}
