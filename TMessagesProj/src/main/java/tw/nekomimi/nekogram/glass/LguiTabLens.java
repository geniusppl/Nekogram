package tw.nekomimi.nekogram.glass;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Picture;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

/**
 * The lens a selection lifts into, glass style "Liquid Glass UI"
 * (https://github.com/bilalgursen/liquid-glass, MIT), drawn with res/raw/neko_lgui_glass.agsl:
 * <ul>
 * <li>{@link #KIND_TAB_BAR}: GlassTabBar's lens (glass-tab-bar.tsx) as the demo wears it, the
 * `frosted` lens over the `hybrid` bar: a frosted face (faceOf('frosted', lens), tabFace in the
 * shader). Its picture of the page (`back`) is the bar as drawn with the resting pill fading out as
 * the lens clears; the labels (`front`) are pictured when the lens rises, and magnified and curled
 * in at the rim by the shader. Designed for a lens over an 80-unit option (unit = pill / 80),
 * bevel 62 × SHADE, shadow 0.12, softness 34 × SHADE, offset 22 × SHADE (SHADE = 80 × 1.35 / 120),
 * strength = up, colour = surface; the canvas PAD 32 at the sides, 20 above, 44 below.</li>
 * <li>{@link #KIND_TABS}: GlassLens of Tabs (glass-lens.tsx, glass-tabs.tsx) over a track of
 * `hybrid` glass: the kit's clear glass (no face), its optics those of an 80-unit option scaled to
 * the slider's 120 (OPTICS = 80 × 1.35 / 120): bevel 80 × 0.42 → 62 × OPTICS, shadow 0.12 ×
 * (0.55 → 1), softness 34 × OPTICS × (0.6 → 1), offset 22 × OPTICS × (0.5 → 1), strength = press,
 * refraction (6 → 37) × OPTICS × (0.06 → 1), magnify 0.12, dispersion 0.12, blur 0.35 → 2.2 at the
 * rim, all × press; under it the track, the pill as far as the lens has not cleared, and the
 * labels, bent with the track. The canvas: 16 at the sides, 0.3 × tall + 6 above, 1.1 × tall + 8
 * below.</li>
 * </ul>
 * The page's picture is a mip chain ({@link LguiGlass.Atlas}) the shader reads as textureLod.
 * Lengths of the original are px, dp here.
 */
@RequiresApi(api = 33)
public final class LguiTabLens {

    public static final int KIND_TAB_BAR = 0;
    public static final int KIND_TABS = 1;

    private static final float SHADE = (80f * 1.35f) / 120f;
    private static final float OPTICS = SHADE;
    private static final int PAD_X_DP = 32, PAD_TOP_DP = 20, PAD_BOTTOM_DP = 44;

    public interface LabelsPainter {
        /** Draws the tab labels, in the host view's coordinates, unmagnified. */
        void paint(Canvas canvas);
    }

    private final int kind;
    private RuntimeShader shader;
    private final RenderNode node = new RenderNode("nekoLguiTabLens");
    private final LguiGlass.Atlas atlas = new LguiGlass.Atlas();
    private final LguiGlass.Lens lens = new LguiGlass.Lens();
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private Bitmap labels;
    private BitmapShader labelsShader;
    private boolean failed;

    /*
     * Performance (smart-30): while the lens is fully up (pressed / dragged) its picture of the
     * page is taken once per press, the whole width of the view, into a bitmap; each frame then
     * only sets the uniforms of the lens and draws it with a Paint shader. While it rises or
     * falls (the resting pill fades under it) it is drawn as before.
     */
    private RuntimeShader paintShader;
    private final RenderNode frozenNode = new RenderNode("nekoLguiTabLensFrozen");
    private final LguiGlass.Atlas frozenAtlas = new LguiGlass.Atlas();
    private Bitmap frozen;
    private BitmapShader frozenShader;
    private boolean frozenFailed;
    /** The frozen canvas in the view's px, and in the node's. */
    private int frozenL, frozenT, frozenR, frozenB, frozenW, frozenH;
    private int frozenViewW, frozenViewH;
    private float frozenLevel0W, frozenLevel0H;
    private int frozenLevels, frozenSkip;
    private final float[] frozenLevelY = new float[LguiGlass.MAX_LEVELS];
    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RenderNode lensNode = new RenderNode("nekoLguiTabLensPaint");

    {
        // a layer: the shader runs once per px of the lens' picture, not per px of the screen
        lensNode.setUseCompositingLayer(true, null);
    }
    private final Matrix frontMatrix = new Matrix();

    /** Screen px in a px of the lens' pictures: the source's DPR cap of 2. */
    private static float capScale() {
        return Math.max(1f, AndroidUtilities.density / 2f);
    }

    private void dropFrozen() {
        frozen = null;
        frozenShader = null;
    }

    private LguiTabLens(int kind) {
        this.kind = kind;
    }

    public boolean isFailed() {
        // smart-34 debug: the lens off with its bar's glass (the callers draw the flat pill)
        return failed || (kind == KIND_TABS ? LguiDebug.flatTabs() : LguiDebug.flatBar());
    }

    @Nullable
    public static LguiTabLens create() {
        return create(KIND_TAB_BAR);
    }

    @Nullable
    public static LguiTabLens create(int kind) {
        return Build.VERSION.SDK_INT >= 33 && LguiGlass.isAvailable() ? new LguiTabLens(kind) : null;
    }

    /** Takes a new picture of the labels before the next draw (the lens rose, the selection changed). */
    public void invalidateLabels() {
        labels = null;
        labelsShader = null;
        dropFrozen();
    }

    private void takeLabels(int viewW, int viewH, LabelsPainter painter) {
        final Picture picture = new Picture();
        final Canvas c = picture.beginRecording(Math.max(1, viewW), Math.max(1, viewH));
        try {
            painter.paint(c);
        } finally {
            picture.endRecording();
        }
        labels = Bitmap.createBitmap(picture);
        labelsShader = new BitmapShader(labels, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    /**
     * @param lensRect   the lens (TabBarFrame.lens / the GlassLens body) in the view's coordinates
     * @param pillHeight the resting pill's height (px): an option's height
     * @param up         how far the glass is up (TabBarFrame.up; Tabs: the press spring, clamped)
     * @param size       its size with it (TabBarFrame.size; Tabs: the press spring as it is)
     */
    public boolean draw(Canvas canvas, int viewW, int viewH, RectF lensRect, float pillHeight, float up, float size, boolean dark,
                        Drawable backdrop, int bl, int bt, int br, int bb, int pillColor, int surfaceColor, float alpha,
                        LabelsPainter painter) {
        if (isFailed() || !canvas.isHardwareAccelerated() || backdrop == null || up < 0.002f) {
            return false;
        }
        LguiDebug.shader++;
        try {
            if (shader == null) {
                shader = LguiGlass.create();
                if (shader == null) {
                    failed = true;
                    return false;
                }
            }
            final boolean tabs = kind == KIND_TABS;
            final float tall = Math.max(pillHeight, lensRect.height());
            final int padX = tabs ? dp(16) : dp(PAD_X_DP);
            final int padTop = tabs ? Math.round(tall * 0.3f + dp(6)) : dp(PAD_TOP_DP);
            final int padBottom = tabs ? Math.round(tall * 1.1f + dp(8)) : dp(PAD_BOTTOM_DP);
            final int l = (int) Math.floor(lensRect.left) - padX;
            final int t = (int) Math.floor(lensRect.top) - padTop;
            final int r = (int) Math.ceil(lensRect.right) + padX;
            final int b = (int) Math.ceil(lensRect.bottom) + padBottom;
            if (r - l <= 0 || b - t <= 0) {
                return false;
            }
            if (labels == null || labels.getWidth() != Math.max(1, viewW) || labels.getHeight() != Math.max(1, viewH)) {
                takeLabels(viewW, viewH, painter);
            }
            final float density = Math.max(0.1f, AndroidUtilities.density);
            final float pc = Math.max(0f, Math.min(1f, up));
            // the lens' pictures at no more than 2 px per dp: lengths of the lens in their px
            final float ss = capScale();
            if (up < 0.002f || viewW != frozenViewW || viewH != frozenViewH) {
                dropFrozen();
            }
            // fully up: the page pictured once (frozen), the canvas the whole width of the view
            final boolean useFrozen = up >= 0.999f && !frozenFailed;
            if (useFrozen && frozen != null && (l < frozenL || r > frozenR || t < frozenT || b > frozenB)) {
                dropFrozen();
            }
            final int cl = useFrozen ? (frozen != null ? frozenL : -padX) : l;
            final int ct = useFrozen ? (frozen != null ? frozenT : t - dp(8)) : t;
            final int cr = useFrozen ? (frozen != null ? frozenR : viewW + padX) : r;
            final int cb = useFrozen ? (frozen != null ? frozenB : b + dp(8)) : b;
            final int nodeW = Math.max(1, (int) Math.ceil((cr - cl) / ss));
            final int nodeH = Math.max(1, (int) Math.ceil((cb - ct) / ss));
            final LguiGlass.Lens m = lens.reset();
            m.originX = 0;
            m.originY = 0;
            m.canvasW = nodeW;
            m.canvasH = nodeH;
            m.dpr = density / ss;
            m.cx = (lensRect.centerX() - cl) / ss;
            m.cy = (lensRect.centerY() - ct) / ss;
            m.hx = lensRect.width() / 2f / ss;
            m.hy = lensRect.height() / 2f / ss;
            m.color = surfaceColor;
            m.surface = surfaceColor;
            m.edgeClear = 0f;
            m.textured = true;
            m.alpha = alpha;
            if (!tabs) {
                // GlassTabBar: shaded as GlassLens is when open, designed for a lens 120 units tall over an option of 80.
                m.unitPx = Math.max(1e-3f, pillHeight / 80f / ss);
                m.radius = 999f * density;
                m.bevel = 62f * SHADE;
                m.shadow = 0.12f;
                m.shadowSoftness = 34f * SHADE;
                m.shadowOffset = 22f * SHADE;
                m.strength = Math.max(up, 1e-4f);
                m.face = LguiGlass.faceOf(LguiGlass.SURFACE_FROSTED, lensRect.width() / density, lensRect.height() / density, dark, false, 0.5f);
                m.refract = 0f;
                m.magnify = 0f;
                m.dispersion = 0f;
                m.blurCenter = 0f;
                m.blurEdge = 0f;
                m.frost = 0f;
                m.tabLift = Math.max(up, 1e-4f);
                m.tabSize = size;
                m.tabZoom = 1f + JellyGlassIndicator.LGUI_MAGNIFY * size;
                m.tabDark = dark;
                m.tabPx = 1f;
                // What the lens's rim mirrors: the page around the bar.
                m.reflectionHeight = viewH / density;
                m.frontW = m.canvasW;
                m.frontH = m.canvasH;
            } else {
                // GlassLens over a track of glass (overGlass): the kit's clear glass.
                m.unitPx = Math.max(1e-3f, pillHeight / 80f / ss);
                m.radius = 999f * density;
                m.bevel = lerp(80f * 0.42f, 62f * OPTICS, pc);
                m.shadow = 0.12f * lerp(0.55f, 1f, pc);
                m.shadowSoftness = 34f * OPTICS * lerp(0.6f, 1f, pc);
                m.shadowOffset = 22f * OPTICS * lerp(0.5f, 1f, pc);
                m.strength = pc;
                m.refract = lerp(6f, 37f, pc) * OPTICS * lerp(0.06f, 1f, pc);
                m.magnify = 0.12f * pc;
                m.dispersion = 0.12f * pc;
                m.blurCenter = 0.35f * pc;
                m.blurEdge = 2.2f * pc;
                m.frost = 0f;
                m.reflectionHeight = tall / density;
                // The light of a press (LIGHT), from the lens's middle.
                LguiGlass.pressLight(m, pc);
            }
            final int pillAlpha = Color.alpha(pillColor);
            final float maxLod = tabs ? LguiGlass.maxLod(m) : 0f;
            final LguiGlass.Painter back = c -> {
                c.scale(1f / ss, 1f / ss);
                c.translate(-cl, -ct);
                backdrop.setBounds(bl, bt, br, bb);
                backdrop.draw(c);
                // the resting pill, under the lens as it clears
                if (up < 1f) {
                    pillPaint.setColor(pillColor);
                    pillPaint.setAlpha((int) (pillAlpha * (1f - Math.min(1f, up))));
                    final float pr = Math.min(lensRect.width(), lensRect.height()) / 2f;
                    c.drawRoundRect(lensRect, pr, pr, pillPaint);
                }
                if (tabs) {
                    // The clear lens bends the labels with the track.
                    painter.paint(c);
                }
            };
            // the labels (front) in the lens' px: view px - the canvas' corner, / ss
            matrix.setTranslate(-cl, -ct);
            matrix.postScale(1f / ss, 1f / ss);
            labelsShader.setLocalMatrix(matrix);
            if (useFrozen && drawFrozen(canvas, m, cl, ct, cr, cb, nodeW, nodeH, ss, l, t, r, b, maxLod, back, tabs, viewW, viewH)) {
                return true;
            }
            atlas.record(node, nodeW, nodeH, 0, maxLod, m, back);
            LguiGlass.apply(shader, m);
            LguiGlass.setInputs(shader, null, tabs ? null : labelsShader, true);
            node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "uBack"));
            canvas.save();
            canvas.clipRect(l, t, r, b);
            canvas.translate(cl, ct);
            canvas.scale(ss, ss);
            canvas.drawRenderNode(node);
            canvas.restore();
            return true;
        } catch (Throwable e) {
            failed = true;
            FileLog.e(e);
            return false;
        }
    }

    /**
     * The lens over the frozen picture: taken once (the mip chain recorded and pictured into a
     * hardware bitmap), then only the uniforms change and the lens is drawn with a Paint shader.
     * False when the picture cannot be had (the caller draws the lens as before).
     */
    private boolean drawFrozen(Canvas canvas, LguiGlass.Lens m, int cl, int ct, int cr, int cb, int nodeW, int nodeH, float ss,
                               int l, int t, int r, int b, float maxLod, LguiGlass.Painter back, boolean tabs, int viewW, int viewH) {
        if (frozen == null) {
            frozenAtlas.record(frozenNode, nodeW, nodeH, 0, maxLod, m, back);
            final Bitmap bitmap = LguiBackdrop.snapshot(frozenNode, Math.max(1, frozenNode.getWidth()), Math.max(1, frozenNode.getHeight()), 1f, 0f, 0f);
            frozenNode.discardDisplayList();
            if (bitmap == null) {
                frozenFailed = true;
                return false;
            }
            if (paintShader == null) {
                paintShader = LguiGlass.create();
                if (paintShader == null) {
                    frozenFailed = true;
                    return false;
                }
            }
            frozen = bitmap;
            frozenShader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            frozenShader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            frozenL = cl;
            frozenT = ct;
            frozenR = cr;
            frozenB = cb;
            frozenW = nodeW;
            frozenH = nodeH;
            frozenViewW = viewW;
            frozenViewH = viewH;
            frozenLevel0W = m.level0W;
            frozenLevel0H = m.level0H;
            frozenLevels = m.levels;
            frozenSkip = m.skip;
            System.arraycopy(m.levelY, 0, frozenLevelY, 0, Math.min(frozenLevelY.length, m.levelY.length));
        } else {
            m.level0W = frozenLevel0W;
            m.level0H = frozenLevel0H;
            m.levels = frozenLevels;
            m.skip = frozenSkip;
            System.arraycopy(frozenLevelY, 0, m.levelY, 0, Math.min(frozenLevelY.length, m.levelY.length));
        }
        LguiGlass.apply(paintShader, m);
        LguiGlass.setInputs(paintShader, frozenShader, tabs ? null : labelsShader, false);
        lensPaint.setShader(paintShader);
        // only the lens' own rect is shaded, in a layer of the lens' px (≤ 2 per dp), then scaled up
        final int rx0 = Math.max(0, (int) Math.floor((l - frozenL) / ss));
        final int ry0 = Math.max(0, (int) Math.floor((t - frozenT) / ss));
        final int rx1 = Math.min(frozenW, (int) Math.ceil((r - frozenL) / ss));
        final int ry1 = Math.min(frozenH, (int) Math.ceil((b - frozenT) / ss));
        if (rx1 <= rx0 || ry1 <= ry0) {
            return true;
        }
        lensNode.setPosition(0, 0, rx1 - rx0, ry1 - ry0);
        final RecordingCanvas rc = lensNode.beginRecording(rx1 - rx0, ry1 - ry0);
        try {
            rc.translate(-rx0, -ry0);
            rc.drawRect(rx0, ry0, rx1, ry1, lensPaint);
        } finally {
            lensNode.endRecording();
        }
        canvas.save();
        canvas.clipRect(l, t, r, b);
        canvas.translate(frozenL + rx0 * ss, frozenT + ry0 * ss);
        canvas.scale(ss, ss);
        canvas.drawRenderNode(lensNode);
        canvas.restore();
        return true;
    }
}
