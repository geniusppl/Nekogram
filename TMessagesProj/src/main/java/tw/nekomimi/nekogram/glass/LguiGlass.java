package tw.nekomimi.nekogram.glass;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.RecordingCanvas;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.R;

/**
 * Glass style "Liquid Glass UI": res/raw/neko_lgui_glass.agsl, a port of the glass shader of
 * Liquid Glass UI (https://github.com/bilalgursen/liquid-glass @38ed8b9b, MIT,
 * Copyright (c) 2026 Bilal Abdullah Gürşen), and the uniforms its engine.ts writes for a
 * GlassLens (setUniforms in createEngine), with the kit's numbers as they stand.
 * <p>
 * Lengths of a {@link Lens} are px of the canvas the shader draws (device px, or px of a
 * downsampled node) unless named otherwise. {@link Lens#dpr} says how many of them make one CSS px
 * of the original (a dp here); design units are px / {@link Lens#unitPx}.
 */
@RequiresApi(api = 33)
public final class LguiGlass {

    private LguiGlass() {
    }

    private static String source;
    private static boolean broken;
    private static boolean probed;
    private static String error;

    /** False once the shader failed to compile: callers keep their simple path. */
    public static boolean isAvailable() {
        return !broken;
    }

    /** Compiles the shader once (if nothing has yet) and says whether it works. For the settings. */
    public static boolean probe() {
        if (!probed && !broken) {
            create();
        }
        return !broken;
    }

    /** Why it does not compile (null while it does). */
    @Nullable
    public static String getError() {
        return error;
    }

    private static RuntimeShader shared;

    /**
     * The shader, compiled once and shared (smart-42), or null when AGSL refuses it (then
     * {@link #isAvailable()} turns false). Sharing is safe: every user sets all its uniforms and
     * inputs and creates its RenderEffect (which copies them) at once, on the main thread.
     */
    @Nullable
    public static RuntimeShader create() {
        if (broken) {
            return null;
        }
        if (shared != null) {
            return shared;
        }
        try {
            if (source == null) {
                source = AndroidUtilities.readRes(R.raw.neko_lgui_glass);
            }
            final RuntimeShader s = new RuntimeShader(source);
            LguiDebug.shNew++;
            probed = true;
            shared = s;
            return s;
        } catch (Throwable e) {
            broken = true;
            probed = true;
            error = String.valueOf(e.getMessage());
            FileLog.e("Liquid Glass UI: neko_lgui_glass.agsl failed to compile, falling back: " + error);
            FileLog.e(e);
            return null;
        }
    }

    // engine.ts MIRROR
    private static final float MIRROR_LINE = 1f, MIRROR_BAND = 0.7f, MIRROR_DEPTH = 0.58f, MIRROR_FALL = 1f, MIRROR_SOFT = 1f;
    private static final float MIRROR_GAIN = 1.8f, MIRROR_DIM = 0.65f, MIRROR_UNDER = 0.08f, MIRROR_UNDER_FULL = 0.24f;
    private static final float MIRROR_REACH = 0.55f, MIRROR_REACH_MIN = 24f, MIRROR_REACH_MAX = 96f;
    private static final float MIRROR_NEAR = 0.25f, MIRROR_MID = 0.35f, MIRROR_FAR = 0.4f;
    private static final float MIRROR_BOUNCE = 0.6f;
    private static final float MIRROR_TINT = 1f;
    /** engine.ts FACE_REACH: a frosted face catches colour from this far round it (CSS px). */
    private static final float FACE_REACH = 84f;

    // engine.ts LIGHT
    public static final float LIGHT_STRENGTH = 0.3f;
    public static final float LIGHT_STRENGTH_DARK = 0.16f;
    public static final float LIGHT_SIZE = 0.9f;
    public static final float LIGHT_SIZE_MIN = 36f;
    public static final float LIGHT_SIZE_MAX = 180f;

    /** engine.ts BACK_SKIP.most */
    private static final int BACK_SKIP_MOST = 2;
    /** The mip chain is built to this many levels past level 0 at the most (the shader reads 8). */
    public static final int MAX_LEVELS = 8;

    // ---------------------------------------------------------------------------------------
    // glass-surface.tsx: FROSTED, CLEAR, HYBRID and faceOf, the numbers as they stand.
    // ---------------------------------------------------------------------------------------

    public static final int SURFACE_FROSTED = 1, SURFACE_HYBRID = 2, SURFACE_CLEAR = 3;

    /** engine.ts GlassFace. Lengths in CSS px (dp). */
    public static final class Face {
        public boolean dark;
        public float gamma, lift, gain, curve, saturation;
        public float bezel, pull;
        public float shine, sheen, hairline, hairlineCap;
        /** NaN = undefined */
        public float follow = Float.NaN;
        /** NaN = undefined (the face's own light), else the kit's light (hybrid on a dark page). */
        public float kitLight = Float.NaN;
        public float share = Float.NaN, spread = Float.NaN, frost = Float.NaN, split = Float.NaN, dim = Float.NaN;
        public int tintColor;
        public float tintAlpha;
        public boolean squircle;
        public float shadowY, shadowSigma, shadowAlpha;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float clamp01(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    /** faceOf(surface, width, height, dark, floating, amount) of glass-surface.tsx (CSS px). */
    public static Face faceOf(int surface, float width, float height, boolean dark, boolean floating, float amount) {
        // FROSTED.light / .dark: gamma, lift, gain, curve, saturation, shine, sheen, hairline, hairlineCap
        final float[] tone = dark
            ? new float[]{0.8f, 30f / 255f, 0.83f, 0.405f, 1.3f, 0.275f, 0.0825f, 0.46f, 0f}
            : new float[]{1.4f, 128f / 255f, 0.55f, 0.06f, 1.2f, 0.198f, 0.099f, 0.38f, 0.3f};
        final float frostedFrost = 10f;
        final float shorter = Math.max(1f, Math.min(width, height));
        final float panel = clamp01((shorter - 64f) / 96f);
        final boolean hybrid = surface == SURFACE_HYBRID;
        final boolean bare = surface == SURFACE_CLEAR;
        final float more = surface == SURFACE_FROSTED ? clamp01(amount) - 0.5f : 0f;
        final float range = 1f - (dark ? 0.3f : 0.5f) * more;
        final Face f = new Face();
        f.gamma = tone[0];
        f.lift = tone[1];
        f.gain = tone[2];
        f.curve = tone[3];
        f.saturation = tone[4];
        f.shine = tone[5];
        f.sheen = tone[6];
        f.hairline = tone[7];
        f.hairlineCap = tone[8];
        if (more != 0f) {
            f.lift = dark ? tone[1] : clamp01(tone[1] * (1f + 0.5f * more));
            f.gain = tone[2] * range;
            f.curve = tone[3] * range;
            f.saturation = tone[4] * (1f - 0.4f * more);
            f.frost = frostedFrost * (1f + 0.8f * more);
        }
        if (bare) {
            f.frost = 0f;
            f.lift = 0f;
            f.gain = 1f;
            f.curve = 0f;
            f.saturation = 1f;
            f.split = 0.22f; // CLEAR.split
        }
        if (hybrid && dark) {
            // HYBRID.dark
            f.gain = 0.62f;
            f.curve = 0.34f;
        }
        f.shine = tone[5] * (hybrid ? 1.5f : 1f); // HYBRID.shine
        if (bare) {
            // CLEAR.light / CLEAR.dark
            f.shine = dark ? 0.22f : 0.165f;
            f.sheen = dark ? 0.0825f : 0.099f;
            f.hairline = 0.34f;
            f.hairlineCap = dark ? 0f : 0.3f;
        }
        f.dark = dark;
        f.follow = hybrid && !dark ? 1f : Float.NaN; // HYBRID.follow
        if (hybrid && dark) {
            // On a dark page the light is the kit's own, and the face draws no line around itself.
            f.kitLight = 0.6f;
            f.hairline = 0f;
        }
        f.bezel = Math.min(20f, shorter * (bare ? 0.36f : 0.25f));
        f.pull = Math.min(bare ? 1.3f : 1f, 120f / shorter);
        if (floating) {
            f.shadowY = 8f;
            f.shadowSigma = 24f;
            f.shadowAlpha = dark ? 0.18f : 0.12f;
        } else {
            // control { y 7, sigma 2.2, alpha .012 } → panel { y 8, sigma 12, alpha .06 }
            f.shadowY = lerp(7f, 8f, panel);
            f.shadowSigma = lerp(2.2f, 12f, panel);
            f.shadowAlpha = lerp(0.012f, 0.06f, panel);
        }
        return f;
    }

    /** engine.ts GlassLens, as far as glass without neighbours uses it. */
    public static final class Lens {
        /** The canvas: its top left in the coordinates of the draw, its size. */
        public float originX, originY, canvasW, canvasH;
        /** Px of the canvas per CSS px (the original's devicePixelRatio). 0 = the screen's density. */
        public float dpr;
        /** Px of the canvas per design unit (the original's unit × dpr). */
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
        /** Textured lens (refraction): paints what lies beneath and bends it. */
        public boolean textured;
        public float refract, magnify, dispersion, blurCenter, blurEdge, frost, blurDp, blurMix = 1f;
        /** Radial bend, a share of the screen width / height (0 = none). */
        public float radial;
        /** Bezel bend (refraction.bezel): depth and bend in dp (0 = none), zoom, split, shine. */
        public float bezelDepth, bezelBend, bezelZoom = 1f, bezelSplit, bezelShine;
        /** The tab lens (refraction.tab): lift 0 = none. */
        public float tabLift, tabSize, tabZoom = 1f, tabPx = 1f;
        public boolean tabDark;
        /** A frosted face (GlassLens.face), null = the kit's own glass. */
        @Nullable
        public Face face;
        /** GlassLens.reflection: its height in dp (0 = none). The picture is the backdrop's chain. */
        public float reflectionHeight;
        /** tune */
        public float tuneRim = 1f, tuneRimWidth = 1f, tuneFresnel = 1f, tuneInner = 1f, tuneReflection = 1f, tuneCaustic = 1f, tuneMirror = 1f;
        public float bendCurve = 1.6f, bendDepth = 1f, saturation = 1f, frostEdge = 1f;
        /** Pointer light (uLight): centre from the body's centre and radius in px, how white (0 = none). */
        public float lightX, lightY, lightR, lightAmount;
        /** Glow (GLOW / FLASH): centre from the body's centre and radius in px, how much (0 = none). */
        public float glowX, glowY, glowR, glowAmount;
        /** The mip chain of the backdrop: level 0's size (px of the chain), levels past it, BACK_SKIP. */
        public float level0W, level0H;
        public int levels;
        public int skip;
        public final float[] levelY = new float[MAX_LEVELS];
        /** The front layer's size in px (0 = the canvas'). */
        public float frontW, frontH;
        /** View alpha. */
        public float alpha = 1f;

        public Lens reset() {
            final Lens d = new Lens();
            originX = d.originX; originY = d.originY; canvasW = d.canvasW; canvasH = d.canvasH; dpr = d.dpr;
            unitPx = d.unitPx; cx = d.cx; cy = d.cy; hx = d.hx; hy = d.hy; radius = d.radius;
            bevel = d.bevel; band = d.band; shadow = d.shadow; shadowSoftness = d.shadowSoftness; shadowOffset = d.shadowOffset;
            shadowFlush = d.shadowFlush; strength = d.strength; color = d.color; surface = d.surface; edgeClear = d.edgeClear;
            border = d.border; borderAlpha = d.borderAlpha; borderWidth = d.borderWidth;
            outline = d.outline; outlineAlpha = d.outlineAlpha; outlineWidth = d.outlineWidth;
            textured = d.textured; refract = d.refract; magnify = d.magnify; dispersion = d.dispersion;
            blurCenter = d.blurCenter; blurEdge = d.blurEdge; frost = d.frost; blurDp = d.blurDp; blurMix = d.blurMix; radial = d.radial;
            bezelDepth = d.bezelDepth; bezelBend = d.bezelBend; bezelZoom = d.bezelZoom; bezelSplit = d.bezelSplit; bezelShine = d.bezelShine;
            tabLift = d.tabLift; tabSize = d.tabSize; tabZoom = d.tabZoom; tabPx = d.tabPx; tabDark = d.tabDark;
            face = null; reflectionHeight = 0f;
            tuneRim = d.tuneRim; tuneRimWidth = d.tuneRimWidth; tuneFresnel = d.tuneFresnel; tuneInner = d.tuneInner;
            tuneReflection = d.tuneReflection; tuneCaustic = d.tuneCaustic; tuneMirror = d.tuneMirror;
            bendCurve = d.bendCurve; bendDepth = d.bendDepth; saturation = d.saturation; frostEdge = d.frostEdge;
            lightX = d.lightX; lightY = d.lightY; lightR = d.lightR; lightAmount = d.lightAmount;
            glowX = d.glowX; glowY = d.glowY; glowR = d.glowR; glowAmount = d.glowAmount;
            level0W = 0; level0H = 0; levels = 0; skip = 0;
            java.util.Arrays.fill(levelY, 0f);
            frontW = 0; frontH = 0;
            alpha = d.alpha;
            return this;
        }

        public float dprOrDensity() {
            return dpr > 0 ? dpr : Math.max(0.1f, AndroidUtilities.density);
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

        /**
         * A GlassLayer at rest (glass-layer.tsx, press 0) of the surface `surface` (SURFACE_*; 0 =
         * `liquid`), `floating` as a tab bar: its face (faceOf), its frost (the face's, FROSTED.frost
         * 10px), no tint of its own, its rim mirroring the page around it. `wPx`, `hPx`: the body.
         */
        public Lens layerGlass(int surfaceKind, float wPx, float hPx, float radiusPx, boolean dark, boolean floating, float tint) {
            restGlass(hPx, radiusPx, tint);
            final float d = dprOrDensity();
            reflectionHeight = hPx / d;
            if (surfaceKind != 0) {
                face = faceOf(surfaceKind, wPx / d, hPx / d, dark, floating, 0.5f);
                // (A face has none; under the kit's light its rim mirrors as much as glass so covered would.)
                if (!Float.isNaN(face.kitLight)) {
                    face.kitLight = clamp01(tint);
                }
                frost = 0f;
                blurDp = !Float.isNaN(face.frost) ? face.frost : 10f;
            }
            return this;
        }

        /** backSkipOf in engine.ts: how many halvings smaller the page's picture may be. */
        public int backSkip() {
            if (!textured || clamp01(blurMix) < 1f) {
                return 0;
            }
            final float soft = Math.max(0f, blurDp) * Math.min(1f, Math.max(0.05f, frostEdge)) * dprOrDensity();
            if (soft <= 0f) {
                return 0;
            }
            return (int) Math.max(0, Math.min(BACK_SKIP_MOST, Math.floor(Math.log(soft * 0.8f) / Math.log(2) - 0.5f)));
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

    private static android.graphics.BitmapShader emptyBitmap;

    /**
     * smart-45: the "nothing" child of every glass shader is a 1×1 clear bitmap with the same
     * tiling and filtering as the labels' bitmap, so a glass with labels and one without are one
     * GPU program (a gradient child made the driver compile a second, seconds-long, program).
     */
    /**
     * smart-45: a layer size that never fits a texture bucket exactly (above 16 px, not a power of
     * two), so every glass layer is sampled the same way and the GPU keeps one program per shader.
     */
    public static int stableDim(int v) {
        v = Math.max(17, v);
        return (v & (v - 1)) == 0 ? v + 1 : v;
    }

    public static Shader emptyBitmapShader() {
        if (emptyBitmap == null) {
            final android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(1, 1, android.graphics.Bitmap.Config.ARGB_8888);
            b.eraseColor(0);
            emptyBitmap = labelShader(b);
        }
        return emptyBitmap;
    }

    /** A bitmap child of the glass shaders: clamped (one GPU program for all). */
    public static android.graphics.BitmapShader labelShader(android.graphics.Bitmap b) {
        // the labels' own filtering as before (default): only the type of the child matters here
        return new android.graphics.BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    private static Shader empty() {
        if (empty == null) {
            empty = LguiGlass.emptyBitmapShader();
        }
        return empty;
    }

    /** The backdrop (`back`: level 0 of the chain, may be null for tinted glass) and the front layer (null = none). */
    public static void setInputs(RuntimeShader s, @Nullable Shader back, @Nullable Shader front, boolean backIsNode) {
        if (!backIsNode) {
            try {
                s.setInputShader("uBack", back != null ? back : empty());
            } catch (IllegalArgumentException ignore) {
            }
        }
        try {
            s.setInputShader("uFront", front != null ? front : empty());
        } catch (IllegalArgumentException ignore) {
        }
        try {
            s.setInputShader("uFrostPic", empty());
        } catch (IllegalArgumentException ignore) {
        }
    }

    private static float log2(float v) {
        return (float) (Math.log(v) / Math.log(2));
    }

    /** setUniforms of engine.ts for one glass. */
    public static void apply(RuntimeShader s, Lens m) {
        LguiDebug.shader++;
        final float unitPx = Math.max(1e-3f, m.unitPx);
        final float dpr = m.dprOrDensity();
        // the unit of the original: CSS px per design unit; lengths of the original are px / dpr
        final float unit = unitPx / dpr;
        final float hxCss = m.hx / dpr, hyCss = m.hy / dpr;
        final boolean r = m.textured;
        f(s, "uSize", Math.max(1f, m.canvasW), Math.max(1f, m.canvasH));
        f(s, "uOrigin", m.originX, m.originY);
        // the mip chain
        final float l0w = m.level0W > 0 ? m.level0W : Math.max(1f, m.canvasW);
        final float l0h = m.level0H > 0 ? m.level0H : Math.max(1f, m.canvasH);
        f(s, "uLevel0", l0w, l0h);
        f(s, "uLevels", Math.max(0, Math.min(MAX_LEVELS, m.levels)));
        f(s, "uLevelY0", m.levelY[0], m.levelY[1], m.levelY[2], m.levelY[3]);
        f(s, "uLevelY1", m.levelY[4], m.levelY[5], m.levelY[6], m.levelY[7]);
        f(s, "uFrontSize", m.frontW > 0 ? m.frontW : Math.max(1f, m.canvasW), m.frontH > 0 ? m.frontH : Math.max(1f, m.canvasH));
        f(s, "uBackSkip", m.skip);

        // The surroundings (reflection): only clear glass mirrors (see engine.ts).
        final Face face = m.face;
        final float clear = r ? clamp01((1f - (face != null && !Float.isNaN(face.kitLight) ? face.kitLight : m.frost)) / 0.4f) : 0f;
        final float mirror = m.strength * Math.max(0f, m.tuneMirror) * clear;
        final boolean faceLit = face != null && Float.isNaN(face.kitLight);
        final boolean reflects = m.reflectionHeight > 0 && (faceLit || mirror > 1e-3f);
        if (reflects) {
            final float reach = Math.max(faceLit ? FACE_REACH : MIRROR_REACH_MIN, Math.min(Math.max(MIRROR_REACH_MIN, Math.max(MIRROR_REACH_MAX, faceLit ? FACE_REACH : 0f)), m.reflectionHeight * MIRROR_REACH));
            // the picture is the backdrop's own chain, over the canvas (design units)
            f(s, "uAroundBox", 0f, 0f, Math.max(1f, m.canvasW) / unitPx, Math.max(1f, m.canvasH) / unitPx);
            f(s, "uAroundScale", unitPx * l0w / Math.max(1f, m.canvasW));
            f(s, "uReach", reach / unit);
        } else {
            f(s, "uAroundBox", 0f, 0f, 1f, 1f);
            f(s, "uAroundScale", 1f);
            f(s, "uReach", 0f);
        }
        f(s, "uTextured", r ? 1f : 0f);
        f(s, "uRefract", r ? m.refract : 0f);
        f(s, "uMag", r ? m.magnify : 0f);
        f(s, "uDisp", r ? m.dispersion : 0f);
        f(s, "uBlurCenter", r ? m.blurCenter : 0f);
        f(s, "uBlurEdge", r ? m.blurEdge : 0f);
        // Blur level follows screen density (reference: 2.27 device px per design unit).
        f(s, "uBlurShift", log2(Math.max(unitPx / 2.27f, 1e-3f)));
        f(s, "uFrost", r ? m.frost : 0f);
        f(s, "uFrostBlur", Math.max(0f, r ? m.blurDp : 0f) / unit);
        f(s, "uFrostMix", clamp01(m.blurMix));
        f(s, "uFrostPass", 0f, 1f, 0f, 0f);
        // Radial bend: a share of the viewport per axis, as the SVG card's map was.
        final float radial = Math.max(0f, r ? m.radial : 0f);
        f(s, "uRadial", radial * AndroidUtilities.displaySize.x / Math.max(0.1f, AndroidUtilities.density) / unit,
            radial * AndroidUtilities.displaySize.y / Math.max(0.1f, AndroidUtilities.density) / unit);
        // Bezel bend: the bevel's width and the pull at the edge, in design units.
        final boolean bezel = r && m.bezelDepth > 0;
        f(s, "uBezel", bezel ? m.bezelDepth / unit : 0f, bezel ? m.bezelBend / unit : 0f, bezel ? Math.max(0.25f, Math.min(8f, m.bezelZoom)) : 1f, bezel ? Math.max(0f, m.bezelSplit) : 0f);
        f(s, "uBezelShine", bezel ? clamp01(m.bezelShine) : 0f);
        // The face, the tab lens, the frame.
        f(s, "uFrame", 0f, 0f, 0f, 0f);
        f(s, "uFrameOn", 0f, 0f);
        f(s, "uTab", r ? m.tabLift : 0f, r ? m.tabSize : 0f, r ? m.tabZoom : 1f, r && m.tabDark ? 1f : 0f);
        if (face != null) {
            f(s, "uFace", face.lift, face.gain, face.curve, face.saturation);
            f(s, "uFaceBend", face.bezel, face.pull, clamp01(Float.isNaN(face.dim) ? 0f : face.dim), face.gamma);
            f(s, "uFaceLight", face.shine, face.sheen, face.hairline, face.hairlineCap);
            final float faceFrost = !Float.isNaN(face.frost) ? face.frost : (r ? m.blurDp : 0f);
            f(s, "uFaceMore", clamp01(Float.isNaN(face.share) ? 1f : face.share), Math.max(0f, faceFrost) / unit, Math.max(1f, Float.isNaN(face.spread) ? 3f : face.spread) / unit);
            f(s, "uFaceTint", Color.red(face.tintColor) / 255f, Color.green(face.tintColor) / 255f, Color.blue(face.tintColor) / 255f, clamp01(face.tintAlpha));
            f(s, "uFaceMade", Float.isNaN(face.split) ? 0f : face.split, face.squircle ? 1f : 0f);
            // (A touch screen has no cursor: the pointer's mix is 0.)
            f(s, "uFaceAim", !Float.isNaN(face.kitLight) ? -1f : 0f);
            f(s, "uFaceCast", face.shadowY, face.shadowSigma, face.shadowAlpha, r ? m.tabPx : 1f);
        } else {
            f(s, "uFace", 0f, 0f, 0f, 0f);
            f(s, "uFaceBend", 0f, 0f, 0f, 1f);
            f(s, "uFaceLight", 0f, 0f, 0f, 0f);
            f(s, "uFaceMore", 1f, Math.max(0f, r ? m.blurDp : 0f) / unit, 3f / unit);
            f(s, "uFaceTint", 0f, 0f, 0f, 0f);
            f(s, "uFaceMade", 0f, 0f);
            f(s, "uFaceAim", 0f);
            f(s, "uFaceCast", 0f, 1f, 0f, r ? m.tabPx : 1f);
        }
        f(s, "uCssPx", 1f / unit);
        f(s, "uRoom", 0f, 0f);
        f(s, "uUnit", unitPx);
        f(s, "uDevicePx", 1f / unitPx);
        f(s, "uCenter", m.cx / unitPx, m.cy / unitPx);
        f(s, "uHalf", Math.max(hxCss / unit, 0.5f), Math.max(hyCss / unit, 0.5f));
        final float radius = Math.max(0f, Math.min(m.radius / dpr, Math.min(hxCss - 0.5f, hyCss - 0.5f)) / unit);
        f(s, "uRadius", radius);
        // (A bezel turns its way in round corners at least as round as it is wide.)
        final float band = r ? (bezel ? m.bezelDepth / unit : m.band) : 0f;
        f(s, "uBand", band);
        final float fieldMax = Math.max(0f, (Math.min(hxCss, hyCss) - 0.5f) / unit);
        final float field = Math.min(Math.max(radius, band), fieldMax);
        f(s, "uFieldRadius", field);
        f(s, "uCorners", radius, radius, radius, radius);
        f(s, "uFieldCorners", field, field, field, field);
        f(s, "uBodyX", 0f);
        f(s, "uDrop", 0f, 0f, 0f);
        f(s, "uDropCount", 0f);
        f(s, "uBlob", 0f, 0f, 0f, 0f);
        f(s, "uBlobShape", 0f, 0f);
        f(s, "uBlobNeck", 0f, 0f);
        f(s, "uBlobFade", 0f, 0.5f);
        f(s, "uBlobMat", 0f, 0f, 1.6f, 0.35f);
        f(s, "uBlobLine", 0f, 0f, 0f, 1f);
        f(s, "uBlobLook", Color.red(m.color) / 255f, Color.green(m.color) / 255f, Color.blue(m.color) / 255f, Math.max(0f, m.saturation));
        f(s, "uBevel", Math.max(m.bevel, 2f));
        f(s, "uRim", 0.55f * m.strength * m.tuneRim);
        f(s, "uCaustic", 0.08f * m.strength * m.tuneCaustic);
        f(s, "uInner", 0.1f * m.strength * m.tuneInner);
        f(s, "uTopRefl", 0.3f * m.strength * m.tuneReflection);
        f(s, "uTopBase", 0.02f * m.strength * m.tuneReflection);
        f(s, "uRimWidth", Math.max(0.05f, m.tuneRimWidth));
        f(s, "uFresnel", 0.02f * m.tuneFresnel);
        // The band is as deep as a share of the glass's shorter half, and of its reach on glass taller than that.
        final float reached = m.reflectionHeight > 0 ? Math.max(MIRROR_REACH_MIN, Math.min(Math.max(MIRROR_REACH_MIN, MIRROR_REACH_MAX), m.reflectionHeight * MIRROR_REACH)) : 0f;
        final float deep = (Math.max(0.01f, MIRROR_DEPTH) * Math.max(1f, Math.min(Math.min(hxCss, hyCss), reached > 0 ? reached : Float.MAX_VALUE))) / unit;
        final float mirrorOn = mirror;
        f(s, "uMirror", clamp01(MIRROR_LINE) * mirrorOn, MIRROR_BAND * mirrorOn, deep, clamp01(MIRROR_DIM));
        f(s, "uSoft", (Math.max(0f, MIRROR_SOFT) * reached) / unit);
        final float shares = Math.max(MIRROR_NEAR + MIRROR_MID + MIRROR_FAR, 1e-3f);
        f(s, "uSeen", MIRROR_NEAR / shares, MIRROR_MID / shares, MIRROR_FAR / shares, Math.max(0f, MIRROR_GAIN));
        // The far side of the rim light takes the surroundings' colour on clear glass only.
        f(s, "uBounce", Math.max(0f, MIRROR_BOUNCE), clamp01(MIRROR_TINT) * clear);
        f(s, "uFall", Math.max(0.05f, MIRROR_FALL));
        f(s, "uUnder", Math.max(0f, MIRROR_UNDER), Math.max(MIRROR_UNDER + 1e-3f, MIRROR_UNDER_FULL));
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
        f(s, "uBorderWidth", m.borderWidth > 0 ? (Math.max(0f, m.borderWidth) + outlined) / unit : 0f);
        f(s, "uOutline", Color.red(m.outline) / 255f, Color.green(m.outline) / 255f, Color.blue(m.outline) / 255f, outlined > 0 ? clamp01(m.outlineAlpha) : 0f);
        f(s, "uOutlineWidth", outlined / unit);
        f(s, "uBorderAlpha", clamp01(m.borderAlpha));
        // A touch screen has no cursor: the light comes from above (aim -π/2, mix 0).
        f(s, "uLightDir", 0f, -1f);
        f(s, "uLightMix", 0f);
        f(s, "uGlow", m.glowX / unitPx, m.glowY / unitPx, m.glowR / unitPx, Math.max(0f, m.glowAmount));
        f(s, "uGlowHalo", 0f, 0f);
        f(s, "uGlowBlob", 1f);
        f(s, "uLight", m.lightX / unitPx, m.lightY / unitPx, Math.max(m.lightR, 1e-3f) / unitPx, Math.max(0f, m.lightAmount));
        f(s, "uAlpha", clamp01(m.alpha));
    }

    /** shineOf in engine.ts: the light of a press of `amount` on glass of half size hx × hy (px). */
    public static void pressLight(Lens m, float amount) {
        final float density = m.dprOrDensity();
        final float pageL = 0.2126f * Color.red(m.surface) / 255f + 0.7152f * Color.green(m.surface) / 255f + 0.0722f * Color.blue(m.surface) / 255f;
        final float side = Math.max(m.hx, m.hy) / density;
        final float span = Math.max(LIGHT_SIZE_MIN, Math.min(LIGHT_SIZE_MAX, LIGHT_SIZE * 2f * side)) * density;
        final float t = smooth(0.25f, 0.6f, pageL);
        m.lightR = span;
        m.lightAmount = clamp01(amount) * clamp01(LIGHT_STRENGTH_DARK + (LIGHT_STRENGTH - LIGHT_STRENGTH_DARK) * t);
    }

    private static float smooth(float a, float b, float v) {
        final float t = clamp01((v - a) / (b - a));
        return t * t * (3f - 2f * t);
    }

    // ---------------------------------------------------------------------------------------
    // The mip chain of the page's picture (textureLod of the original): built on the GPU, each
    // level a layer that draws the one before at half its size (bilinear on halves: a 2×2 box,
    // as generateMipmap), laid out as the shader reads it: level 0 at the top left, levels 1..
    // in a column right of it.
    // ---------------------------------------------------------------------------------------

    public interface Painter {
        /** Draws the backdrop over the canvas, in the canvas' px (0, 0 at its top left). */
        void paint(Canvas canvas);
    }

    public static final class Atlas {
        private final RenderNode[] chain = new RenderNode[BACK_SKIP_MOST + MAX_LEVELS + 1];
        private final int[] cw = new int[chain.length];
        private final int[] ch = new int[chain.length];
        private int built;

        /**
         * Records the chain for a canvas w × h, the picture `skip` halvings smaller, with as many levels
         * as `maxLod` needs (up to {@link #MAX_LEVELS}), into `out` (which is resized to hold it and
         * to cover the canvas). Fills the lens' level fields.
         */
        public void record(RenderNode out, int w, int h, int skip, float maxLod, Lens m, Painter painter) {
            w = Math.max(1, w);
            h = Math.max(1, h);
            skip = Math.max(0, Math.min(BACK_SKIP_MOST, skip));
            int levels = Math.max(0, Math.min(MAX_LEVELS, (int) Math.ceil(maxLod)));
            final int total = skip + levels;
            for (int k = 0; k <= total; k++) {
                if (chain[k] == null) {
                    chain[k] = new RenderNode("nekoLguiMip" + k);
                    chain[k].setUseCompositingLayer(true, null);
                }
                cw[k] = k == 0 ? w : Math.max(1, (cw[k - 1] + 1) / 2);
                ch[k] = k == 0 ? h : Math.max(1, (ch[k - 1] + 1) / 2);
            }
            // a level of one px holds all there is
            while (levels > 0 && cw[skip + levels - 1] <= 1 && ch[skip + levels - 1] <= 1) {
                levels--;
            }
            final RenderNode src = chain[0];
            src.setPosition(0, 0, cw[0], ch[0]);
            RecordingCanvas c = src.beginRecording(cw[0], ch[0]);
            try {
                painter.paint(c);
            } finally {
                src.endRecording();
            }
            for (int k = 1; k <= skip + levels; k++) {
                final RenderNode n = chain[k];
                n.setPosition(0, 0, cw[k], ch[k]);
                c = n.beginRecording(cw[k], ch[k]);
                try {
                    c.scale(cw[k] / (float) cw[k - 1], ch[k] / (float) ch[k - 1]);
                    c.drawRenderNode(chain[k - 1]);
                } finally {
                    n.endRecording();
                }
            }
            built = skip + levels;
            final int w0 = cw[skip], h0 = ch[skip];
            m.level0W = w0;
            m.level0H = h0;
            m.levels = levels;
            m.skip = skip;
            java.util.Arrays.fill(m.levelY, 0f);
            float y = 0f;
            for (int k = 1; k <= levels; k++) {
                m.levelY[k - 1] = y;
                y += ch[skip + k];
            }
            final int atlasW = levels > 0 ? w0 + cw[skip + 1] : w0;
            final int atlasH = Math.max(h0, (int) Math.ceil(y));
            final int nodeW = stableDim(Math.max(w, atlasW)), nodeH = stableDim(Math.max(h, atlasH));
            out.setPosition(0, 0, nodeW, nodeH);
            c = out.beginRecording(nodeW, nodeH);
            try {
                c.drawRenderNode(chain[skip]);
                for (int k = 1; k <= levels; k++) {
                    c.save();
                    c.translate(w0, m.levelY[k - 1]);
                    c.drawRenderNode(chain[skip + k]);
                    c.restore();
                }
            } finally {
                out.endRecording();
            }
        }

        public void discard() {
            for (int k = 0; k < chain.length; k++) {
                if (chain[k] != null) {
                    chain[k].discardDisplayList();
                }
            }
            built = 0;
        }
    }

    /**
     * How deep a glass reads the page's chain (the largest mip level of any reading, in device px
     * levels): its frost (frosted / faceFrost), its bend's blur, and the soft patches its rim and
     * face gather from the surroundings.
     */
    public static float maxLod(Lens m) {
        final float unitPx = Math.max(1e-3f, m.unitPx);
        final float dpr = m.dprOrDensity();
        float lod = 0f;
        if (m.textured) {
            final float shift = log2(Math.max(unitPx / 2.27f, 1e-3f));
            lod = Math.max(lod, Math.max(m.blurCenter, m.blurEdge) + shift);
            final float blur = Math.max(0f, m.face != null && !Float.isNaN(m.face.frost) ? m.face.frost : m.blurDp) * dpr;
            if (blur > 0) {
                lod = Math.max(lod, log2(blur * 0.8f) - 0.5f);
                // the face's colour from round it (soft = frost × 1.6)
                lod = Math.max(lod, log2(Math.max(1f, blur * 1.6f)));
            }
        }
        if (m.reflectionHeight > 0) {
            final float reached = Math.max(MIRROR_REACH_MIN, Math.min(MIRROR_REACH_MAX, m.reflectionHeight * MIRROR_REACH));
            lod = Math.max(lod, log2(Math.max(1f, reached * dpr)));
        }
        return Math.max(0f, lod - m.backSkip()) + 1f;
    }
}
