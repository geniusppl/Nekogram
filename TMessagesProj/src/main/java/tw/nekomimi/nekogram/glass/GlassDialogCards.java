package tw.nekomimi.nekogram.glass;

import static org.telegram.messenger.AndroidUtilities.dp;
import static org.telegram.messenger.AndroidUtilities.dpf2;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.DialogCell;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.liquidglass.PanelGlass;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Liquid Glass chat list: every {@link DialogCell} becomes an independent rounded glass card
 * (FlClash dashboard style: 12dp side margin, 3dp gap, user radius (default 24dp), translucent fill, light rim,
 * soft shadow) floating over a soft theme-tinted backdrop. Only installed when {@link NekoGlass#isActive()}.
 */
public final class GlassDialogCards {

    public static final int SIDE_DP = 12;
    /** Total gap between two cards (1.5dp above + 1.5dp below each card). */
    public static final float GAP_DP = 3f;
    public static final int RADIUS_MIN_DP = 0;
    public static final int RADIUS_MAX_DP = 32;
    public static final int RADIUS_DEFAULT_DP = 24;

    private GlassDialogCards() {
    }

    /** Card corner radius in dp, from Neko settings → Appearance (0–32, default 24). */
    public static int radiusDp() {
        return Math.max(RADIUS_MIN_DP, Math.min(RADIUS_MAX_DP, NekoConfig.glassCardRadius));
    }

    public static float radius() {
        return dpf2(radiusDp());
    }

    public static int radiusPx() {
        return Math.round(radius());
    }

    private static final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path cardPath = new Path();
    private static final RectF tmp = new RectF();

    /** Soft shadow (outside only) + translucent fill + optional tint + sheen + specular rim. */
    public static void drawCard(Canvas canvas, RectF rect, float radius, float alpha, int tint) {
        if (alpha <= 0.01f || rect.width() <= 1 || rect.height() <= 1) {
            return;
        }
        final int base = Theme.getColor(Theme.key_windowBackgroundWhite);
        final boolean dark = NekoGlass.isDark(base | 0xFF000000);
        final float a = Math.min(1f, alpha);
        if (NekoGlass.usesAdvancedGlass()) {
            drawLguiCard(canvas, rect, radius, a, tint, dark);
            return;
        }

        // shadow, clipped out of the card so it never darkens the translucent fill
        cardPath.rewind();
        cardPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        canvas.save();
        if (Build.VERSION.SDK_INT >= 26) {
            canvas.clipOutPath(cardPath);
        } else {
            canvas.clipPath(cardPath, Region.Op.DIFFERENCE);
        }
        shadowPaint.setColor(dark ? 0xFF000000 : 0xFFFFFFFF);
        shadowPaint.setShadowLayer(dp(7), 0, dp(2), Color.argb((int) ((dark ? 0x70 : 0x24) * a), 0, 0, 0));
        canvas.drawRoundRect(rect, radius, radius, shadowPaint);
        canvas.restore();

        fillPaint.setShader(null);
        fillPaint.setColor(Theme.multAlpha(base | 0xFF000000, NekoGlass.fillAlpha(dark ? 0.56f : 0.64f) * a));
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        if (tint != 0) {
            fillPaint.setColor(Theme.multAlpha(tint, a));
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
        }
        NekoGlass.drawSheen(canvas, rect, radius, dark, a);
        NekoGlass.drawRim(canvas, rect, radius, dark, a * (dark ? 0.85f : 1f));
    }

    // GlassCard of Liquid Glass UI (glass-card.tsx, https://github.com/bilalgursen/liquid-glass, MIT):
    // TINT 0.85 of white; DARK: tint 0.62 of #282828, a white line at 45% just inside the rim,
    // 0.95 px wide, and a 0.1 px black outline at 17% on its very edge; light glass draws no line.
    // SHADOW: '0 16.5px 36px rgba(0, 0, 0, 0.08), 0 26.4px 55.9px rgba(0, 0, 0, 0.08)' (px → dp).
    private static final float LGUI_TINT = 0.85f;
    private static final int LGUI_DARK_COLOR = 0xFF282828;
    private static final float LGUI_DARK_TINT = 0.62f;
    private static final float LGUI_DARK_BORDER_ALPHA = 0.45f, LGUI_DARK_BORDER_WIDTH = 0.95f;
    private static final float LGUI_DARK_OUTLINE_ALPHA = 0.17f, LGUI_DARK_OUTLINE_WIDTH = 0.1f;
    private static final float[][] LGUI_SHADOW = {{16.5f, 36f, 0.08f}, {26.4f, 55.9f, 0.08f}};
    private static final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    static {
        linePaint.setStyle(Paint.Style.STROKE);
    }

    /** CSS blur (px) → Android shadow radius: sigma = blur / 2, Skia's sigma = 0.57735 r + 0.5. */
    private static float cssShadowRadius(float blurDp) {
        return Math.max(0.5f, (dpf2(blurDp) / 2f - 0.5f) / 0.57735f);
    }

    /*
     * Performance (smart-32): the card's CSS shadow is two blurs of ~36 / 56 px (radius ≈ 3 × that
     * on a 3x screen) reaching ~110dp round every card, cut out of the card by a path clip. Drawn
     * live, every card paid both blurs + the path clip on every frame the chat list redraws (typing,
     * online, animated avatars: all the time), which is what made the main screens lag under this
     * style (FlClash's 7dp shadow does not). The same shadow is now rendered once per card size into
     * a bitmap (half resolution: the shadow is a blur, nothing sharp is lost; the cut-out baked in)
     * and drawn with drawBitmap. Same geometry, same colours.
     */
    private static final float SHADOW_SCALE = 0.5f;
    private static final int SHADOW_CACHE = 3;
    private static final Bitmap[] shadowBitmaps = new Bitmap[SHADOW_CACHE];
    private static final int[] shadowW = new int[SHADOW_CACHE], shadowH = new int[SHADOW_CACHE], shadowR = new int[SHADOW_CACHE];
    private static final long[] shadowUsed = new long[SHADOW_CACHE];
    private static long shadowClock, shadowLastBuiltAt;
    private static float shadowDensity;
    private static final Paint shadowBitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private static final Paint shadowClearPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF shadowDst = new RectF();

    static {
        shadowClearPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
    }

    /** How far past the card the shadow reaches (px): 3 sigma of the wider blur + its offset. */
    private static float shadowMargin() {
        float m = 0;
        for (float[] layer : LGUI_SHADOW) {
            m = Math.max(m, dpf2(layer[1]) / 2f * 3f + dpf2(layer[0]));
        }
        return (float) Math.ceil(m + dpf2(2));
    }

    /** The two shadow layers at alpha 1, cut out of the card, half resolution. Null on failure. */
    private static Bitmap buildShadow(int w, int h, float radius) {
        LguiDebug.cardBake++;
        final float s = SHADOW_SCALE;
        final float m = shadowMargin();
        final int bw = Math.max(1, (int) Math.ceil((w + 2 * m) * s));
        final int bh = Math.max(1, (int) Math.ceil((h + 2 * m) * s));
        try {
            final Bitmap bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bitmap);
            final RectF card = new RectF(m * s, m * s, (m + w) * s, (m + h) * s);
            final float r = radius * s;
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFF000000);
            for (float[] layer : LGUI_SHADOW) {
                // (no canvas transform: blur and offset given in this bitmap's own px)
                p.setShadowLayer(Math.max(0.5f, (dpf2(layer[1]) / 2f * s - 0.5f) / 0.57735f), 0, dpf2(layer[0]) * s, Color.argb(Math.round(255 * layer[2]), 0, 0, 0));
                c.drawRoundRect(card, r, r, p);
            }
            // the card itself never darkens its translucent fill (was clipOutPath)
            c.drawRoundRect(card, r, r, shadowClearPaint);
            bitmap.prepareToDraw();
            return bitmap;
        } catch (Throwable e) {
            org.telegram.messenger.FileLog.e(e);
            return null;
        }
    }

    /** True when the cached shadow was drawn; false: draw it live. */
    private static boolean drawCachedShadow(Canvas canvas, RectF rect, float radius, float a) {
        final int w = Math.round(rect.width()), h = Math.round(rect.height()), rr = Math.round(radius * 4);
        if (w <= 0 || h <= 0) {
            return false;
        }
        if (shadowDensity != org.telegram.messenger.AndroidUtilities.density) {
            shadowDensity = org.telegram.messenger.AndroidUtilities.density;
            java.util.Arrays.fill(shadowBitmaps, null);
        }
        int slot = -1;
        for (int i = 0; i < SHADOW_CACHE; i++) {
            if (shadowBitmaps[i] != null && shadowW[i] == w && shadowH[i] == h && shadowR[i] == rr) {
                slot = i;
                break;
            }
        }
        if (slot < 0) {
            // a card changing size frame after frame (the archive pulling out): draw that one live
            final long now = android.os.SystemClock.uptimeMillis();
            if (now - shadowLastBuiltAt < 120) {
                return false;
            }
            shadowLastBuiltAt = now;
            int lru = 0;
            for (int i = 0; i < SHADOW_CACHE; i++) {
                if (shadowBitmaps[i] == null) {
                    lru = i;
                    break;
                }
                if (shadowUsed[i] < shadowUsed[lru]) {
                    lru = i;
                }
            }
            final Bitmap bitmap = buildShadow(w, h, radius);
            if (bitmap == null) {
                return false;
            }
            shadowBitmaps[lru] = bitmap;
            shadowW[lru] = w;
            shadowH[lru] = h;
            shadowR[lru] = rr;
            slot = lru;
        }
        shadowUsed[slot] = ++shadowClock;
        final Bitmap bitmap = shadowBitmaps[slot];
        final float m = shadowMargin();
        final float cx = rect.centerX(), cy = rect.centerY();
        final float dw = bitmap.getWidth() / SHADOW_SCALE, dh = bitmap.getHeight() / SHADOW_SCALE;
        // the card's top left sits m px into the bitmap
        final float left = cx - w / 2f - m, top = cy - h / 2f - m;
        shadowDst.set(left, top, left + dw, top + dh);
        shadowBitmapPaint.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, a))));
        canvas.drawBitmap(bitmap, null, shadowDst, shadowBitmapPaint);
        return true;
    }

    private static void drawLguiCard(Canvas canvas, RectF rect, float radius, float a, int tint, boolean dark) {
        if (!LguiDebug.noCardShadow() && !drawCachedShadow(canvas, rect, radius, a)) {
            LguiDebug.cardLive++;
            cardPath.rewind();
            cardPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
            canvas.save();
            if (Build.VERSION.SDK_INT >= 26) {
                canvas.clipOutPath(cardPath);
            } else {
                canvas.clipPath(cardPath, Region.Op.DIFFERENCE);
            }
            for (float[] layer : LGUI_SHADOW) {
                shadowPaint.setColor(0xFF000000);
                shadowPaint.setShadowLayer(cssShadowRadius(layer[1]), 0, dpf2(layer[0]), Color.argb(Math.round(255 * layer[2] * a), 0, 0, 0));
                canvas.drawRoundRect(rect, radius, radius, shadowPaint);
            }
            canvas.restore();
        }

        // M3: a clearer fill over the list backdrop + the baked rim / spectrum face; nothing is sampled
        final boolean m3 = PanelGlass.on(LguiDebug.KEY_M3_CARDS);
        fillPaint.setShader(null);
        fillPaint.setColor(Theme.multAlpha(dark ? LGUI_DARK_COLOR : 0xFFFFFFFF, NekoGlass.fillAlpha(m3 ? (dark ? 0.46f : 0.66f) : dark ? LGUI_DARK_TINT : LGUI_TINT) * a));
        canvas.drawRoundRect(rect, radius, radius, fillPaint);
        if (tint != 0) {
            fillPaint.setColor(Theme.multAlpha(tint, a));
            canvas.drawRoundRect(rect, radius, radius, fillPaint);
        }
        if (m3) {
            PanelGlass.drawCardFace(canvas, rect, radius, dark, a);
        } else if (dark) {
            // the outline on the very edge, the white line just inside it
            final float ow = Math.max(0.5f, dpf2(LGUI_DARK_OUTLINE_WIDTH));
            linePaint.setStrokeWidth(ow);
            linePaint.setColor(Color.argb(Math.round(255 * LGUI_DARK_OUTLINE_ALPHA * a), 0, 0, 0));
            tmp.set(rect.left + ow / 2f, rect.top + ow / 2f, rect.right - ow / 2f, rect.bottom - ow / 2f);
            canvas.drawRoundRect(tmp, Math.max(0, radius - ow / 2f), Math.max(0, radius - ow / 2f), linePaint);
            final float bw = dpf2(LGUI_DARK_BORDER_WIDTH);
            linePaint.setStrokeWidth(bw);
            linePaint.setColor(Color.argb(Math.round(255 * LGUI_DARK_BORDER_ALPHA * a), 255, 255, 255));
            final float in = ow + bw / 2f;
            tmp.set(rect.left + in, rect.top + in, rect.right - in, rect.bottom - in);
            canvas.drawRoundRect(tmp, Math.max(0, radius - in), Math.max(0, radius - in), linePaint);
        }
    }

    /** Spacing + card painting under every DialogCell of a dialogs list. */
    public static final class Decoration extends RecyclerView.ItemDecoration {

        @Override
        public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
            if (view instanceof DialogCell) {
                ((DialogCell) view).glassCard = true;
                final int gap = Math.max(2, Math.round(dpf2(GAP_DP)));
                final int top = gap / 2;
                outRect.set(dp(SIDE_DP), top, dp(SIDE_DP), gap - top);
            } else {
                outRect.setEmpty();
            }
        }

        private int selectorRadius = -1;

        @Override
        public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
            final float r = radius();
            if (parent instanceof RecyclerListView && selectorRadius != radiusPx()) {
                // keep the press highlight's corners in step with the card radius setting
                selectorRadius = radiusPx();
                final RecyclerListView list = (RecyclerListView) parent;
                list.setSelectorRadius(selectorRadius);
                list.setSelectorDrawableColor(Theme.getColor(Theme.key_listSelector));
            }
            final int accent = Theme.getColor(Theme.key_chats_actionBackground);
            for (int i = 0, n = parent.getChildCount(); i < n; i++) {
                final View child = parent.getChildAt(i);
                if (!(child instanceof DialogCell) || child.getVisibility() != View.VISIBLE) {
                    continue;
                }
                final DialogCell cell = (DialogCell) child;
                if (!cell.glassCard) {
                    continue;
                }
                final float top = cell.getGlassClipTop();
                if (top >= child.getHeight() - 1) {
                    continue;
                }
                final float x = child.getX() + cell.getTranslationX();
                final float y = child.getY();
                tmp.set(x, y + top, x + child.getWidth(), y + child.getHeight());
                if (cell.isPressed() && PanelGlass.on(LguiDebug.KEY_M3_CARDS)) {
                    // press = lift: the card grows a little over its own gap and casts a second shadow
                    tmp.inset(-dpf2(3f), -dpf2(1.5f));
                    drawCachedShadow(c, tmp, r, child.getAlpha());
                }
                drawCard(c, tmp, r, child.getAlpha(), cell.isGlassChecked() ? Theme.multAlpha(accent, 0.14f) : 0);
            }
        }
    }

    /** The soft backdrop the glass cards float on: theme background with accent tinted glows. */
    public static final class Backdrop extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int lastBg, lastAccent, lastW, lastH;
        private Shader linear, radial1, radial2;

        @Override
        public void draw(@NonNull Canvas canvas) {
            final Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) {
                return;
            }
            final int bg = Theme.getColor(Theme.key_windowBackgroundGray) | 0xFF000000;
            final int accent = Theme.getColor(Theme.key_chats_actionBackground) | 0xFF000000;
            if (linear == null || bg != lastBg || accent != lastAccent || b.width() != lastW || b.height() != lastH) {
                lastBg = bg;
                lastAccent = accent;
                lastW = b.width();
                lastH = b.height();
                final boolean dark = NekoGlass.isDark(bg);
                final int top = ColorUtils.blendARGB(bg, accent, dark ? 0.16f : 0.13f);
                final int bottom = ColorUtils.blendARGB(bg, accent, dark ? 0.10f : 0.08f);
                linear = new LinearGradient(0, b.top, 0, b.bottom, new int[]{top, bg, bottom}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
                final int g1 = Theme.multAlpha(accent, dark ? 0.22f : 0.16f);
                final int g2 = Theme.multAlpha(ColorUtils.blendARGB(accent, 0xFFFF7AB8, 0.5f), dark ? 0.16f : 0.12f);
                final float w = b.width();
                radial1 = new RadialGradient(b.left + w * 0.9f, b.top + b.height() * 0.22f, w * 0.75f, g1, g1 & 0x00FFFFFF, Shader.TileMode.CLAMP);
                radial2 = new RadialGradient(b.left + w * 0.08f, b.top + b.height() * 0.72f, w * 0.8f, g2, g2 & 0x00FFFFFF, Shader.TileMode.CLAMP);
            }
            paint.setShader(linear);
            canvas.drawRect(b, paint);
            glow.setShader(radial1);
            canvas.drawRect(b, glow);
            glow.setShader(radial2);
            canvas.drawRect(b, glow);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.OPAQUE;
        }
    }
}
