package tw.nekomimi.nekogram.glass;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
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

import org.telegram.messenger.FileLog;

/**
 * The lens a tab bar's selection lifts into, glass style "Liquid Glass UI": GlassTabBar's lens
 * (glass-tab-bar.tsx, https://github.com/bilalgursen/liquid-glass, MIT) drawn with
 * res/raw/neko_lgui_glass.agsl. Its picture of the page (`back`) is the bar's backdrop with the
 * resting pill fading out as the lens clears; the labels (`front`) are a snapshot taken when the
 * lens rises, magnified and curled in at the rim by the shader (tabLens).
 * <p>
 * Numbers of glass-tab-bar.tsx: designed for a lens over an 80-unit option (unit = pill height / 80),
 * bevel 62 × SHADE, shadow 0.12, softness 34 × SHADE, offset 22 × SHADE (SHADE = 80 × 1.35 / 120),
 * strength = up, colour = surface, the canvas PAD 32 at the sides, 20 above, 44 below (px → dp).
 */
@RequiresApi(api = 33)
public final class LguiTabLens {

    private static final float SHADE = (80f * 1.35f) / 120f;
    private static final int PAD_X_DP = 32, PAD_TOP_DP = 20, PAD_BOTTOM_DP = 44;

    public interface LabelsPainter {
        /** Draws the tab labels, in the host view's coordinates, unmagnified. */
        void paint(Canvas canvas);
    }

    private RuntimeShader shader;
    private final RenderNode node = new RenderNode("nekoLguiTabLens");
    private final LguiGlass.Lens lens = new LguiGlass.Lens();
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix matrix = new Matrix();
    private Bitmap labels;
    private BitmapShader labelsShader;
    private boolean failed;

    public boolean isFailed() {
        return failed;
    }

    @Nullable
    public static LguiTabLens create() {
        return Build.VERSION.SDK_INT >= 33 && LguiGlass.isAvailable() ? new LguiTabLens() : null;
    }

    /** Takes a new picture of the labels before the next draw (the lens rose, the selection changed). */
    public void invalidateLabels() {
        labels = null;
        labelsShader = null;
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

    /**
     * @param lensRect  the lens (TabBarFrame.lens) in the view's coordinates
     * @param pillHeight the resting pill's height (px)
     * @param up        how far the glass is up (TabBarFrame.up)
     * @param size      its size with it (TabBarFrame.size)
     */
    public boolean draw(Canvas canvas, int viewW, int viewH, RectF lensRect, float pillHeight, float up, float size, boolean dark,
                        Drawable backdrop, int bl, int bt, int br, int bb, int pillColor, int surfaceColor, float alpha,
                        LabelsPainter painter) {
        if (failed || !canvas.isHardwareAccelerated() || backdrop == null || up < 0.002f) {
            return false;
        }
        try {
            if (shader == null) {
                shader = LguiGlass.create();
                if (shader == null) {
                    failed = true;
                    return false;
                }
            }
            final int l = Math.max(0, (int) Math.floor(lensRect.left) - dp(PAD_X_DP));
            final int t = Math.max(0, (int) Math.floor(lensRect.top) - dp(PAD_TOP_DP));
            final int r = Math.min(viewW, (int) Math.ceil(lensRect.right) + dp(PAD_X_DP));
            final int b = Math.min(viewH, (int) Math.ceil(lensRect.bottom) + dp(PAD_BOTTOM_DP));
            if (r - l <= 0 || b - t <= 0) {
                return false;
            }
            if (labels == null || labels.getWidth() != Math.max(1, viewW) || labels.getHeight() != Math.max(1, viewH)) {
                takeLabels(viewW, viewH, painter);
            }
            node.setPosition(l, t, r, b);
            final RecordingCanvas c = node.beginRecording(r - l, b - t);
            try {
                c.translate(-l, -t);
                backdrop.setBounds(bl, bt, br, bb);
                backdrop.draw(c);
                // the resting pill, under the lens as it clears
                if (up < 1f) {
                    pillPaint.setColor(pillColor);
                    pillPaint.setAlpha((int) (android.graphics.Color.alpha(pillColor) * (1f - up)));
                    final float pr = Math.min(lensRect.width(), lensRect.height()) / 2f;
                    c.drawRoundRect(lensRect, pr, pr, pillPaint);
                }
            } finally {
                node.endRecording();
            }
            final float unit = Math.max(1e-3f, pillHeight / 80f);
            final LguiGlass.Lens m = lens.reset();
            m.originX = 0;
            m.originY = 0;
            m.canvasW = r - l;
            m.canvasH = b - t;
            m.unitPx = unit;
            m.cx = lensRect.centerX() - l;
            m.cy = lensRect.centerY() - t;
            m.hx = lensRect.width() / 2f;
            m.hy = lensRect.height() / 2f;
            m.radius = 999f * unit;
            m.bevel = 62f * SHADE;
            m.shadow = 0.12f;
            m.shadowSoftness = 34f * SHADE;
            m.shadowOffset = 22f * SHADE;
            m.strength = Math.max(up, 1e-4f);
            m.color = surfaceColor;
            m.surface = surfaceColor;
            m.edgeClear = 0f;
            m.textured = true;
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
            m.alpha = alpha;
            LguiGlass.apply(shader, m);
            matrix.setTranslate(-l, -t);
            labelsShader.setLocalMatrix(matrix);
            LguiGlass.setInputs(shader, null, labelsShader, true);
            node.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader, "uBack"));
            canvas.drawRenderNode(node);
            return true;
        } catch (Throwable e) {
            failed = true;
            FileLog.e(e);
            return false;
        }
    }
}
