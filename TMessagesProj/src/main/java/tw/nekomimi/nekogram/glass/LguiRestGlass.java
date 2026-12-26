package tw.nekomimi.nekogram.glass;

import android.graphics.Color;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

/**
 * smart-30: the smart-27 material, kept for every glass but the tab bar and the folder tabs (the
 * full Liquid Glass UI material of LguiGlass is too heavy to run on every glass surface).
 * <p>
 * Glass style "Liquid Glass UI": res/raw/neko_lgui_rest_glass.agsl, a port of the glass shader of
 * Liquid Glass UI (https://github.com/bilalgursen/liquid-glass, MIT,
 * Copyright (c) 2026 Bilal Abdullah Gürşen), and the uniforms its engine.ts writes for a
 * GlassLens (setUniforms in createEngine), with the kit's numbers as they stand.
 * <p>
 * Lengths of a {@link Lens} are device px unless named otherwise; design units are px / unitPx,
 * and a CSS px of the original is a dp here.
 */
@RequiresApi(api = 33)
public final class LguiRestGlass {

    private LguiRestGlass() {
    }

    private static String source;
    private static boolean broken;

    /** False once the shader failed to compile: callers keep their simple path. */
    public static boolean isAvailable() {
        return !broken;
    }

    /** A new shader, or null when AGSL refuses it (then {@link #isAvailable()} turns false). */
    @Nullable
    public static RuntimeShader create() {
        if (broken) {
            return null;
        }
        try {
            if (source == null) {
                source = AndroidUtilities.readRes(R.raw.neko_lgui_rest_glass);
            }
            LguiDebug.shNew++;
            return new RuntimeShader(source);
        } catch (Throwable e) {
            broken = true;
            FileLog.e(e);
            return null;
        }
    }

    // engine.ts MIRROR.bounce / MIRROR.tint
    private static final float MIRROR_BOUNCE = 0.6f;
    private static final float MIRROR_TINT = 1f;

    // engine.ts LIGHT
    public static final float LIGHT_STRENGTH = 0.3f;
    public static final float LIGHT_STRENGTH_DARK = 0.16f;
    public static final float LIGHT_SIZE = 0.9f;
    public static final float LIGHT_SIZE_MIN = 36f;
    public static final float LIGHT_SIZE_MAX = 180f;

    /** engine.ts GlassLens, as far as one glass without neighbours uses it. */
    public static final class Lens {
        /** The canvas: its top left in the coordinates of the draw, its size. */
        public float originX, originY, canvasW, canvasH;
        /** Device px per design unit (the original's unit × dpr). */
        public float unitPx = 1f;
        /** The body: centre (from the canvas' top left), half size, corner radius, all px. */
        public float cx, cy, hx, hy, radius;
        /** Design units. */
        public float bevel = 50.4f;
        /** Design units, 0 = none. */
        public float band;
        public float shadow, shadowSoftness, shadowOffset;
        public boolean shadowFlush;
        public float strength = 1f;
        public int color = Color.WHITE;
        public int surface = Color.WHITE;
        public float edgeClear;
        /** Border line: colour, opacity, width in dp; borderWidth 0 = none. */
        public int border = Color.WHITE;
        public float borderAlpha = 1f, borderWidth;
        /** Outline on the very edge: colour, opacity, width in dp. */
        public int outline = Color.BLACK;
        public float outlineAlpha, outlineWidth;
        /** Textured lens: paints what lies beneath and bends it. */
        public boolean textured;
        public float refract, magnify, dispersion, blurCenter, blurEdge, frost, blurDp, blurMix = 1f;
        /** Radial bend, a share of the screen width / height (0 = none). */
        public float radial;
        /** The tab lens (refraction.tab): lift 0 = none. */
        public float tabLift, tabSize, tabZoom = 1f, tabPx = 1f;
        public boolean tabDark;
        /** tune */
        public float tuneRim = 1f, tuneRimWidth = 1f, tuneFresnel = 1f, tuneInner = 1f, tuneReflection = 1f, tuneCaustic = 1f;
        public float bendCurve = 1.6f, bendDepth = 1f, saturation = 1f, frostEdge = 1f;
        /** Pointer light (uLight): centre from the body's centre and radius in px, how white (0 = none). */
        public float lightX, lightY, lightR, lightAmount;
        /** View alpha. */
        public float alpha = 1f;
        /** Device px per CSS px of the canvas drawn into (0 = the screen's density). */
        public float density;

        public Lens reset() {
            final Lens d = new Lens();
            originX = d.originX; originY = d.originY; canvasW = d.canvasW; canvasH = d.canvasH;
            unitPx = d.unitPx; cx = d.cx; cy = d.cy; hx = d.hx; hy = d.hy; radius = d.radius;
            bevel = d.bevel; band = d.band; shadow = d.shadow; shadowSoftness = d.shadowSoftness; shadowOffset = d.shadowOffset;
            shadowFlush = d.shadowFlush; strength = d.strength; color = d.color; surface = d.surface; edgeClear = d.edgeClear;
            border = d.border; borderAlpha = d.borderAlpha; borderWidth = d.borderWidth;
            outline = d.outline; outlineAlpha = d.outlineAlpha; outlineWidth = d.outlineWidth;
            textured = d.textured; refract = d.refract; magnify = d.magnify; dispersion = d.dispersion;
            blurCenter = d.blurCenter; blurEdge = d.blurEdge; frost = d.frost; blurDp = d.blurDp; blurMix = d.blurMix; radial = d.radial;
            tabLift = d.tabLift; tabSize = d.tabSize; tabZoom = d.tabZoom; tabPx = d.tabPx; tabDark = d.tabDark;
            tuneRim = d.tuneRim; tuneRimWidth = d.tuneRimWidth; tuneFresnel = d.tuneFresnel; tuneInner = d.tuneInner;
            tuneReflection = d.tuneReflection; tuneCaustic = d.tuneCaustic;
            bendCurve = d.bendCurve; bendDepth = d.bendDepth; saturation = d.saturation; frostEdge = d.frostEdge;
            lightX = d.lightX; lightY = d.lightY; lightR = d.lightR; lightAmount = d.lightAmount; alpha = d.alpha; density = d.density;
            return this;
        }

        /**
         * glass-layer.tsx at rest (press 0): a glass `heightPx` tall is 120 units (DESIGN_HEIGHT),
         * bevel 120 × 0.42, shadow 0.12 × 0.55, softness 34 × 0.6, offset 22 × 0.5, refraction 44,
         * dispersion 0.12, clear blur 0.35 → 2.2 at the rim, tint `frost` of `color`, edgeClear 0.2.
         */
        public Lens restGlass(float heightPx, float radiusPx, float frostCover) {
            unitPx = Math.max(1e-3f, heightPx / 120f);
            final float bevelUnits = 120f * 0.42f;
            final boolean pill = radiusPx >= heightPx / 2f - 0.5f;
            bevel = pill ? bevelUnits : Math.min(bevelUnits, radiusPx / unitPx * 1.2f);
            band = pill ? 0f : bevelUnits * 0.35f;
            shadow = 0.12f * 0.55f;
            shadowSoftness = 34f * 0.6f;
            shadowOffset = 22f * 0.5f;
            strength = 1f;
            edgeClear = 0.2f;
            textured = true;
            refract = 44f;
            magnify = 0f;
            dispersion = 0.12f;
            blurCenter = 0.35f;
            blurEdge = 2.2f;
            frost = frostCover;
            return this;
        }
    }

    private static void f(RuntimeShader s, String name, float a) {
        try {
            s.setFloatUniform(name, a);
        } catch (IllegalArgumentException ignore) {
            // optimized out of this build of the shader
        }
    }

    private static void f(RuntimeShader s, String name, float a, float b) {
        try {
            s.setFloatUniform(name, a, b);
        } catch (IllegalArgumentException ignore) {
        }
    }

    private static void f(RuntimeShader s, String name, float a, float b, float c) {
        try {
            s.setFloatUniform(name, a, b, c);
        } catch (IllegalArgumentException ignore) {
        }
    }

    private static void f(RuntimeShader s, String name, float a, float b, float c, float d) {
        try {
            s.setFloatUniform(name, a, b, c, d);
        } catch (IllegalArgumentException ignore) {
        }
    }

    private static void rgb(RuntimeShader s, String name, int color) {
        f(s, name, Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f);
    }

    private static Shader empty;

    /** The backdrop (`back`, may be null for tinted glass) and the front layer (null = none). */
    public static void setInputs(RuntimeShader s, @Nullable Shader back, @Nullable Shader front, boolean backIsNode) {
        if (empty == null) {
            empty = new android.graphics.LinearGradient(0, 0, 1, 0, 0, 0, Shader.TileMode.CLAMP);
        }
        if (!backIsNode) {
            try {
                s.setInputShader("uBack", back != null ? back : empty);
            } catch (IllegalArgumentException ignore) {
            }
        }
        try {
            s.setInputShader("uFront", front != null ? front : empty);
        } catch (IllegalArgumentException ignore) {
        }
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** setUniforms of engine.ts for one glass. */
    public static void apply(RuntimeShader s, Lens m) {
        LguiDebug.rest++;
        final float unit = Math.max(1e-3f, m.unitPx);
        final float density = Math.max(0.1f, m.density > 0f ? m.density : AndroidUtilities.density);
        // (unit of the original: CSS px per design unit)
        final float unitCss = unit / density;
        f(s, "uSize", Math.max(1f, m.canvasW), Math.max(1f, m.canvasH));
        f(s, "uOrigin", m.originX, m.originY);
        f(s, "uRoom", 0f, 0f);
        f(s, "uUnit", unit);
        f(s, "uDevicePx", 1f / unit);
        f(s, "uCssPx", 1f / unitCss);
        f(s, "uCenter", m.cx / unit, m.cy / unit);
        f(s, "uHalf", Math.max(m.hx / unit, 0.5f), Math.max(m.hy / unit, 0.5f));
        final float radius = Math.max(0f, Math.min(m.radius, Math.min(m.hx - 0.5f, m.hy - 0.5f)) / unit);
        final float band = m.textured ? m.band : 0f;
        final float fieldMax = Math.max(0f, (Math.min(m.hx, m.hy) - 0.5f) / unit);
        final float field = Math.min(Math.max(radius, band), fieldMax);
        f(s, "uCorners", radius, radius, radius, radius);
        f(s, "uFieldCorners", field, field, field, field);
        f(s, "uBand", band);
        f(s, "uBodyX", 0f);
        f(s, "uBevel", Math.max(m.bevel, 2f));

        f(s, "uTextured", m.textured ? 1f : 0f);
        f(s, "uRefract", m.textured ? m.refract : 0f);
        f(s, "uMag", m.textured ? m.magnify : 0f);
        f(s, "uDisp", m.textured ? m.dispersion : 0f);
        f(s, "uBlurCenter", m.textured ? m.blurCenter : 0f);
        f(s, "uBlurEdge", m.textured ? m.blurEdge : 0f);
        // Blur level follows screen density (reference: 2.27 device px per design unit).
        f(s, "uBlurShift", (float) (Math.log(Math.max(unit / 2.27f, 1e-3f)) / Math.log(2)));
        f(s, "uFrost", m.textured ? m.frost : 0f);
        f(s, "uFrostBlur", Math.max(0f, m.textured ? m.blurDp : 0f) / unitCss);
        f(s, "uFrostMix", clamp01(m.blurMix));
        final float radial = Math.max(0f, m.textured ? m.radial : 0f);
        f(s, "uRadial", radial * AndroidUtilities.displaySize.x / density / unitCss, radial * AndroidUtilities.displaySize.y / density / unitCss);
        f(s, "uTab", m.tabLift, m.tabSize, m.tabZoom, m.tabDark ? 1f : 0f);
        f(s, "uFaceCast", 0f, 1f, 0f, m.tabPx);

        f(s, "uRim", 0.55f * m.strength * m.tuneRim);
        f(s, "uCaustic", 0.08f * m.strength * m.tuneCaustic);
        f(s, "uInner", 0.1f * m.strength * m.tuneInner);
        f(s, "uTopRefl", 0.3f * m.strength * m.tuneReflection);
        f(s, "uTopBase", 0.02f * m.strength * m.tuneReflection);
        f(s, "uRimWidth", Math.max(0.05f, m.tuneRimWidth));
        f(s, "uFresnel", 0.02f * m.tuneFresnel);
        final float clear = m.textured ? clamp01((1f - m.frost) / 0.4f) : 0f;
        // The far side of the rim light takes the surroundings' colour on clear glass only.
        f(s, "uBounce", MIRROR_BOUNCE, MIRROR_TINT * clear);
        f(s, "uBendCurve", Math.max(0.05f, m.bendCurve));
        f(s, "uEdgeBand", 0.35f * Math.max(0.05f, m.bendDepth));
        f(s, "uSaturation", Math.max(0f, m.saturation));
        f(s, "uFrostEdge", Math.max(0.05f, m.frostEdge));
        f(s, "uShadow", m.shadow * m.strength);
        f(s, "uShadowSoft", m.shadowSoftness);
        f(s, "uShadowOffset", m.shadowOffset);
        f(s, "uShadowFlush", m.shadowFlush ? 1f : 0f);
        rgb(s, "uSurface", m.surface);
        rgb(s, "uColor", m.color);
        f(s, "uEdgeClear", m.edgeClear);
        rgb(s, "uBorder", m.borderWidth > 0 ? m.border : m.color);
        final float outlined = m.outlineAlpha > 0 ? Math.max(0f, m.outlineWidth) : 0f;
        f(s, "uBorderWidth", m.borderWidth > 0 ? (Math.max(0f, m.borderWidth) + outlined) / unitCss : 0f);
        f(s, "uOutline", Color.red(m.outline) / 255f, Color.green(m.outline) / 255f, Color.blue(m.outline) / 255f, outlined > 0 ? clamp01(m.outlineAlpha) : 0f);
        f(s, "uOutlineWidth", outlined / unitCss);
        f(s, "uBorderAlpha", clamp01(m.borderAlpha));
        // A touch screen has no cursor: the light comes from above (aim -π/2, mix 0).
        f(s, "uLightDir", 0f, -1f);
        f(s, "uLightMix", 0f);
        f(s, "uGlow", 0f, 0f, 0f, 0f);
        f(s, "uLight", m.lightX / unit, m.lightY / unit, Math.max(m.lightR, 1e-3f) / unit, Math.max(0f, m.lightAmount));
        f(s, "uAlpha", clamp01(m.alpha));
    }

    /** shineOf in engine.ts: the light of a full press on glass of half size hx × hy (px). */
    public static void pressLight(Lens m, float amount) {
        final float density = Math.max(0.1f, AndroidUtilities.density);
        final float pageL = 0.2126f * Color.red(m.surface) / 255f + 0.7152f * Color.green(m.surface) / 255f + 0.0722f * Color.blue(m.surface) / 255f;
        final float side = Math.max(m.hx, m.hy) / density;
        final float span = Math.max(LIGHT_SIZE_MIN, Math.min(LIGHT_SIZE_MAX, LIGHT_SIZE * 2f * side)) * density;
        final float t = smooth(0.25f, 0.6f, pageL);
        m.lightX = 0f;
        m.lightY = 0f;
        m.lightR = span;
        m.lightAmount = clamp01(amount) * clamp01(LIGHT_STRENGTH_DARK + (LIGHT_STRENGTH - LIGHT_STRENGTH_DARK) * t);
    }

    private static float smooth(float a, float b, float v) {
        final float t = clamp01((v - a) / (b - a));
        return t * t * (3f - 2f * t);
    }
}
