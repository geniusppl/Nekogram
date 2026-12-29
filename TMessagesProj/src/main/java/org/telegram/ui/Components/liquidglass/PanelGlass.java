package org.telegram.ui.Components.liquidglass;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.utils.pip.PipCoordinator;

import java.util.List;
import java.util.function.Supplier;

import tw.nekomimi.nekogram.glass.LguiDebug;
import tw.nekomimi.nekogram.glass.NekoGlass;

/**
 * M3 surfaces. One material (PanelShaders) fed by what the app already has: a snapshot taken once when a
 * menu / dialog / sheet opens, or the live glass node the toolbars and input bar already own.
 */
public final class PanelGlass {
    private static final boolean[] broken = new boolean[2];

    private static int material() { return NekoGlass.isGlassHq() ? 1 : 0; }

    public static boolean on(String key) {
        return !broken[material()] && Build.VERSION.SDK_INT >= 33 && NekoGlass.usesAdvancedGlass() && LguiDebug.get(key);
    }

    private static boolean clear() {
        return LguiDebug.get(LguiDebug.KEY_M3_CLEAR);
    }

    static float luminance(int color) {
        return (.2126f * Color.red(color) + .7152f * Color.green(color) + .0722f * Color.blue(color)) / 255f;
    }

    // ---------------------------------------------------------------- snapshot

    /** A sharp third-size picture and a frosted copy of it. Never retaken while its surface is up. */
    public static final class Snapshot {
        private static final int DS = 3;
        private final BitmapShader sharp, frost;
        private final float sharpSx, sharpSy, frostSx, frostSy;
        private final int left, top;
        private final Matrix matrix = new Matrix();

        private Snapshot(Bitmap image, int width, int height, int left, int top) {
            final Bitmap small = Bitmap.createScaledBitmap(image, Math.max(1, image.getWidth() / 2),
                    Math.max(1, image.getHeight() / 2), true);
            final Bitmap blurred = small.copy(Bitmap.Config.ARGB_8888, true);
            Utilities.stackBlurBitmap(blurred, 4);
            sharp = new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            frost = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            sharpSx = width / (float) image.getWidth();
            sharpSy = height / (float) image.getHeight();
            frostSx = width / (float) blurred.getWidth();
            frostSy = height / (float) blurred.getHeight();
            this.left = left;
            this.top = top;
        }

        /** Screen position of the canvas the panel is drawn on. */
        void origin(float x, float y) {
            matrix.setScale(sharpSx, sharpSy);
            matrix.postTranslate(left - x, top - y);
            sharp.setLocalMatrix(matrix);
            matrix.setScale(frostSx, frostSy);
            matrix.postTranslate(left - x, top - y);
            frost.setLocalMatrix(matrix);
        }
    }

    /** One view tree (the window a popup is anchored in). Null when it cannot be drawn in software. */
    public static Snapshot capture(View root) {
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return null;
        try {
            final int w = root.getWidth(), h = root.getHeight();
            final Bitmap image = Bitmap.createBitmap(w / Snapshot.DS, h / Snapshot.DS, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(image);
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            canvas.scale(image.getWidth() / (float) w, image.getHeight() / (float) h);
            root.draw(canvas);
            final int[] at = new int[2];
            root.getLocationOnScreen(at);
            return new Snapshot(image, w, h, at[0], at[1]);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    /** Every window on screen; call before the new dialog's window is added. */
    public static Snapshot captureScreen() {
        try {
            final List<View> views = AndroidUtilities.allGlobalViews();
            if (views == null) return null;
            final int w = AndroidUtilities.displaySize.x;
            final int h = AndroidUtilities.displaySize.y + AndroidUtilities.statusBarHeight + AndroidUtilities.navigationBarHeight;
            final Bitmap image = Bitmap.createBitmap(w / Snapshot.DS, h / Snapshot.DS, Bitmap.Config.ARGB_8888);
            final Canvas canvas = new Canvas(image);
            canvas.scale(image.getWidth() / (float) w, image.getHeight() / (float) h);
            canvas.drawColor(Theme.getColor(Theme.key_windowBackgroundWhite));
            final int[] at = new int[2];
            for (View view : views) {
                if (PipCoordinator.isFloatingWindow(view) || !view.isShown()) continue;
                final ViewGroup.LayoutParams lp = view.getLayoutParams();
                if (lp instanceof WindowManager.LayoutParams
                        && (((WindowManager.LayoutParams) lp).flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0) {
                    canvas.drawColor(Color.argb(Math.round(255 * ((WindowManager.LayoutParams) lp).dimAmount), 0, 0, 0));
                }
                canvas.save();
                view.getLocationOnScreen(at);
                canvas.translate(at[0], at[1]);
                view.draw(canvas);
                canvas.restore();
            }
            return new Snapshot(image, w, h, 0, 0);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    // ---------------------------------------------------------------- snapshot painter

    public static final class Painter {
        private Object shader;
        private int shaderMaterial = -1;
        private final Paint paint = new Paint();

        /** radii: tl, tr, br, bl. Returns false when the caller has to draw its old material. */
        public boolean draw(Canvas canvas, RectF rect, float tl, float tr, float br, float bl,
                            Snapshot snapshot, float originX, float originY, int color, float dim, float alpha) {
            if (snapshot == null) return false;
            snapshot.origin(originX, originY);
            return draw(canvas, rect, tl, tr, br, bl, snapshot.sharp, snapshot.frost, color, dim, alpha);
        }

        /** Same over shaders already placed in canvas coordinates. */
        public boolean draw(Canvas canvas, RectF rect, float tl, float tr, float br, float bl,
                            Shader sharp, Shader frost, int color, float dim, float alpha) {
            return draw(canvas, rect, tl, tr, br, bl, sharp, frost, color, dim, alpha, false);
        }

        public boolean draw(Canvas canvas, RectF rect, float tl, float tr, float br, float bl,
                            Shader sharp, Shader frost, int color, float dim, float alpha, boolean search) {
            if (broken[material()] || Build.VERSION.SDK_INT < 33 || !canvas.isHardwareAccelerated() || rect.isEmpty()) return false;
            try {
                drawImpl(canvas, rect, tl, tr, br, bl, sharp, frost, color, dim, alpha, search);
                return true;
            } catch (RuntimeException e) {
                broken[material()] = true;
                FileLog.e(e);
                return false;
            }
        }

        @TargetApi(33)
        private void drawImpl(Canvas canvas, RectF rect, float tl, float tr, float br, float bl,
                              Shader sharp, Shader frost, int color, float dim, float alpha, boolean search) {
            final int selected = material();
            if (shader == null || shaderMaterial != selected) {
                shader = new RuntimeShader(selected == 1 ? PanelShaders.HQ_SNAPSHOT : PanelShaders.SNAPSHOT);
                shaderMaterial = selected;
                LguiDebug.shNew++;
                paint.setShader((RuntimeShader) shader);
            }
            final RuntimeShader s = (RuntimeShader) shader;
            final boolean dark = luminance(color) < .5f;
            s.setInputShader("image", sharp);
            s.setInputShader("mip", frost);
            // glass-popup.tsx / glass-dialog.tsx: 60% tint (dark: 70%), frost mix 0.89
            final boolean clear = clear();
            final float cover = clear ? 0 : selected == 1 ? (search ? .30f : .14f) : search ? .74f : dark ? .70f : .60f;
            uniforms(s, AndroidUtilities.density, rect.centerX(), rect.centerY(), rect.width() / 2, rect.height() / 2,
                    tl, tr, br, bl, dark, clear ? (selected == 1 ? .15f : 0) : .89f, color, cover,
                    selected == 1 && clear ? 2 : 0, dim, alpha, 0);
            canvas.drawRect(rect, paint);
        }
    }

    // ---------------------------------------------------------------- menu flow (GlassPopupGooey)

    /**
     * The snapshot material on a menu that is still flowing out of its control: the panel melted into the
     * control's rect, with the soft shadow the resting popup has. A failure here only drops this painter.
     */
    public static final class GooeyPainter {
        private static final boolean[] gooeyBroken = new boolean[2];
        private Object shader;
        private int shaderMaterial = -1;
        private final Paint paint = new Paint();

        /** All geometry in canvas px. softness 0 = the control is gone, the panel alone. */
        public boolean draw(Canvas canvas, RectF area, float cx, float cy, float hx, float hy, float radius,
                            float trigCx, float trigCy, float trigHx, float trigHy,
                            float softness, float trigCover, float neck, float fade, float reach,
                            Snapshot snapshot, float originX, float originY, int color) {
            return draw(canvas, area, cx, cy, hx, hy, radius, trigCx, trigCy, trigHx, trigHy,
                    softness, trigCover, neck, fade, reach, snapshot, originX, originY, color, 1f);
        }

        public boolean draw(Canvas canvas, RectF area, float cx, float cy, float hx, float hy, float radius,
                            float trigCx, float trigCy, float trigHx, float trigHy,
                            float softness, float trigCover, float neck, float fade, float reach,
                            Snapshot snapshot, float originX, float originY, int color, float frostProgress) {
            if (broken[material()] || gooeyBroken[material()] || Build.VERSION.SDK_INT < 33 || snapshot == null || !canvas.isHardwareAccelerated()) {
                return false;
            }
            try {
                snapshot.origin(originX, originY);
                drawImpl(canvas, area, cx, cy, hx, hy, radius, trigCx, trigCy, trigHx, trigHy,
                        softness, trigCover, neck, fade, reach, snapshot, color, frostProgress);
                return true;
            } catch (RuntimeException e) {
                gooeyBroken[material()] = true;
                FileLog.e(e);
                return false;
            }
        }

        @TargetApi(33)
        private void drawImpl(Canvas canvas, RectF area, float cx, float cy, float hx, float hy, float radius,
                              float trigCx, float trigCy, float trigHx, float trigHy,
                              float softness, float trigCover, float neck, float fade, float reach,
                              Snapshot snapshot, int color, float frostProgress) {
            final int selected = material();
            if (shader == null || shaderMaterial != selected) {
                shader = new RuntimeShader(selected == 1 ? PanelShaders.HQ_GOOEY : PanelShaders.GOOEY);
                shaderMaterial = selected;
                paint.setShader((RuntimeShader) shader);
            }
            final RuntimeShader s = (RuntimeShader) shader;
            final float d = AndroidUtilities.density;
            final boolean dark = luminance(color) < .5f;
            s.setInputShader("image", snapshot.sharp);
            s.setInputShader("mip", snapshot.frost);
            // the same numbers Painter rests with
            final boolean clear = clear();
            final float cover = clear ? 0 : selected == 1 ? .14f : dark ? .70f : .60f;
            final float frost = (clear ? (selected == 1 ? .15f : 0) : .89f) * frostProgress;
            uniforms(s, d, cx, cy, hx, hy, radius, radius, radius, radius, dark, frost, color, cover,
                    selected == 1 && clear ? 2 : 0, 0, 1, 0);
            s.setFloatUniform("trig", (trigCx - cx) / d, (trigCy - cy) / d, trigHx / d, trigHy / d);
            s.setFloatUniform("trigLook", Math.min(trigHx, trigHy) / d, softness / d, trigCover);
            s.setFloatUniform("trigNeck", neck / d, fade, reach);
            s.setFloatUniform("shadow", (dark ? 0x90 : 0x38) / 255f);
            canvas.drawRect(area, paint);
        }
    }

    @TargetApi(33)
    private static void uniforms(RuntimeShader s, float density, float cx, float cy, float hx, float hy,
                                 float tl, float tr, float br, float bl, boolean dark, float frost,
                                 int color, float cover, float tone, float dim, float opacity, float outside) {
        s.setFloatUniform("density", density);
        s.setFloatUniform("center", cx, cy);
        s.setFloatUniform("half0", hx, hy);
        s.setFloatUniform("radii", tl, tr, br, bl);
        s.setFloatUniform("dark", dark ? 1 : 0);
        s.setFloatUniform("frost", frost);
        s.setFloatUniform("tint", Color.red(color) / 255f, Color.green(color) / 255f, Color.blue(color) / 255f, cover);
        s.setFloatUniform("tone", tone);
        s.setFloatUniform("dim", dim);
        s.setFloatUniform("opacity", opacity);
        s.setFloatUniform("outside", outside);
    }

    /** Effect for a live glass node (toolbar pills, input bar). Sizes in node px. */
    @TargetApi(33)
    public static RuntimeShader liveShader() {
        try {
            LguiDebug.shNew++;
            return new RuntimeShader(NekoGlass.isGlassHq() ? PanelShaders.HQ_LIVE : PanelShaders.LIVE);
        } catch (RuntimeException e) {
            broken[material()] = true;
            FileLog.e(e);
            return null;
        }
    }

    /** The effect keeps the uniforms it was made with, so one compiled shader serves every geometry change. */
    @TargetApi(33)
    public static RenderEffect liveEffect(RuntimeShader s, float density, float cx, float cy, float hx, float hy,
                                          float tl, float tr, float br, float bl, int color, boolean search) {
        if (s == null) return null;
        try {
            final boolean dark = luminance(color) < .5f;
            // zero frost; the accepted bar face's tone curve keeps titles and typed text readable
            final boolean clear = clear();
            // GlassSearch default tint; use the factory's existing backdrop without another blur pass.
            final boolean hq = NekoGlass.isGlassHq();
            uniforms(s, density, cx, cy, hx, hy, tl, tr, br, bl, dark, 0, color,
                    !clear && search ? (hq ? .30f : .74f) : 0,
                    hq ? (clear ? 2 : 0) : !clear && !search ? 1 : 0, 0, 1, 1);
            return RenderEffect.createRuntimeShaderEffect(s, "image");
        } catch (RuntimeException e) {
            broken[material()] = true;
            FileLog.e(e);
            return null;
        }
    }

    // ---------------------------------------------------------------- dialogs and sheets

    /** The system 9-patch keeps its shadow and paddings; its body becomes glass over the snapshot. */
    public static final class Panel extends DrawableWrapper {
        private final String key;
        private final Supplier<View> host;
        private final Supplier<Snapshot> snapshot;
        private final boolean sheet;
        private final float radiusDp;
        private final Painter painter = new Painter();
        private final Rect pad = new Rect();
        private final RectF body = new RectF();
        private final Path path = new Path();
        private final int[] at = new int[2];
        private ColorFilter filter;
        private int color;
        private boolean colorStale = true;

        public Panel(Drawable original, String key, boolean sheet, float radiusDp,
                     Supplier<View> host, Supplier<Snapshot> snapshot) {
            super(original);
            this.key = key;
            this.sheet = sheet;
            this.radiusDp = radiusDp;
            this.host = host;
            this.snapshot = snapshot;
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            filter = colorFilter;
            colorStale = true;
            super.setColorFilter(colorFilter);
        }

        @Override
        public ColorFilter getColorFilter() {
            return filter;
        }

        /** The colour the 9-patch is filtered to, whatever theme or sheet set it. */
        private int bodyColor() {
            if (colorStale) {
                colorStale = false;
                final Bitmap probe = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
                final Rect keep = new Rect(getBounds());
                super.setBounds(0, 0, 96, 96);
                super.draw(new Canvas(probe));
                super.setBounds(keep.left, keep.top, keep.right, keep.bottom);
                color = probe.getPixel(48, 48);
                probe.recycle();
            }
            return color;
        }

        @Override
        public void draw(Canvas canvas) {
            final View view = host.get();
            final Snapshot snap = snapshot.get();
            final Rect b = getBounds();
            if (view == null || snap == null || !on(key) || !canvas.isHardwareAccelerated()
                    || Color.alpha(bodyColor()) == 0) {
                super.draw(canvas);
                return;
            }
            getPadding(pad);
            body.set(b.left + pad.left, b.top + pad.top, b.right - pad.right, sheet ? b.bottom : b.bottom - pad.bottom);
            final float r = radiusDp * AndroidUtilities.density, bottom = sheet ? 0 : r;
            view.getLocationOnScreen(at);
            // where the view comes to rest, without its open animation's scale and slide
            final float x = at[0] - view.getTranslationX() - view.getPivotX() * (1 - view.getScaleX());
            final float y = at[1] - view.getTranslationY() - view.getPivotY() * (1 - view.getScaleY());
            path.rewind();
            path.addRoundRect(body, new float[]{r, r, r, r, bottom, bottom, bottom, bottom}, Path.Direction.CW);
            canvas.save();
            canvas.clipOutPath(path);
            super.draw(canvas);
            canvas.restore();
            if (!painter.draw(canvas, body, r, r, bottom, bottom, snap, x, y, bodyColor() | 0xff000000, sheet ? .2f : .5f, 1)) {
                super.draw(canvas);
            }
        }
    }

    // ---------------------------------------------------------------- chat list cards

    private static final Bitmap[] faces = new Bitmap[3];
    private static final long[] faceKeys = new long[3];
    private static int faceNext;
    private static long faceWindowAt;
    private static int faceBuilds;
    private static final Paint facePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private static final RectF faceDst = new RectF();

    /** The rows' optics, baked once per card size: the list pays one drawBitmap per row and samples nothing. */
    public static void drawCardFace(Canvas canvas, RectF rect, float radius, boolean dark, float alpha) {
        final int w = Math.round(rect.width()), h = Math.round(rect.height());
        if (w <= 0 || h <= 0 || h > 1024) return;
        final long key = ((long) w << 32) | ((long) h << 12) | ((long) Math.round(radius) << 1) | (dark ? 1 : 0) | (NekoGlass.isGlassHq() ? 1L << 63 : 0L);
        Bitmap face = null;
        for (int i = 0; i < faces.length; i++) {
            if (faces[i] != null && faceKeys[i] == key) face = faces[i];
        }
        if (face == null) {
            final long now = android.os.SystemClock.uptimeMillis();
            if (now - faceWindowAt >= 120) {
                faceWindowAt = now;
                faceBuilds = 0;
            }
            if (++faceBuilds > faces.length) return; // a row changing height every frame
            face = bakeCardFace(w, h, radius, dark, AndroidUtilities.density);
            faces[faceNext] = face;
            faceKeys[faceNext] = key;
            faceNext = (faceNext + 1) % faces.length;
        }
        facePaint.setAlpha(Math.round(255 * Math.min(1, alpha)));
        faceDst.set(rect.left, rect.top, rect.left + w, rect.top + h);
        canvas.drawBitmap(face, null, faceDst, facePaint);
    }

    static Bitmap bakeCardFace(int w, int h, float radius, boolean dark, float d) {
        final Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        final Canvas c = new Canvas(bitmap);
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF();
        if (NekoGlass.isGlassHq()) {
            // Regular glass has no spectral fringe. Bake two directional highlights and the soft
            // inner lip; keep rows independent of backdrop captures, as with the original card.
            r.set(.65f * d, .65f * d, w - .65f * d, h - .65f * d);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1, d));
            p.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{dark ? 0x64ffffff : 0x85ffffff, 0x36000000,
                            dark ? 0x64ffffff : 0x85ffffff}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, Math.max(0, radius - .65f * d), Math.max(0, radius - .65f * d), p);
            p.setShader(null);
            p.setColor(dark ? 0x22000000 : 0x12000000);
            p.setStrokeWidth(Math.max(1, .75f * d));
            r.inset(1.25f * d, 1.25f * d);
            c.drawRoundRect(r, Math.max(0, radius - 1.9f * d), Math.max(0, radius - 1.9f * d), p);
            bitmap.prepareToDraw();
            return bitmap;
        }
        // narrow top sheen
        p.setShader(new LinearGradient(0, 0, 0, 6 * d, dark ? 0x15ffffff : 0x26ffffff, 0x00ffffff, Shader.TileMode.CLAMP));
        r.set(0, 0, w, h);
        c.drawRoundRect(r, radius, radius, p);
        p.setStyle(Paint.Style.STROKE);
        p.setShader(null);
        // seven-point spectrum, a fine fringe just inside the edge
        final int[] spectrum = {0xff3040, 0xff9020, 0xffe040, 0x40e070, 0x30d0ff, 0x4060ff, 0xa040ff};
        p.setStrokeWidth(.45f * d);
        for (int i = 0; i < spectrum.length; i++) {
            final float in = (1.2f + .4f * i) * d;
            p.setColor(spectrum[i] | ((dark ? 0x22 : 0x1c) << 24));
            r.set(in, in, w - in, h - in);
            c.drawRoundRect(r, Math.max(0, radius - in), Math.max(0, radius - in), p);
        }
        // inner dark edge
        p.setStrokeWidth(d);
        p.setColor(dark ? 0x2e000000 : 0x14000000);
        r.set(1.3f * d, 1.3f * d, w - 1.3f * d, h - 1.3f * d);
        c.drawRoundRect(r, Math.max(0, radius - 1.3f * d), Math.max(0, radius - 1.3f * d), p);
        // thin bright rim, strongest at the top
        p.setStrokeWidth(1.15f * d);
        p.setShader(new LinearGradient(0, 0, 0, h, new int[]{dark ? 0x99ffffff : 0xffffffff, dark ? 0x26ffffff : 0x66ffffff,
                dark ? 0x40ffffff : 0x99ffffff}, new float[]{0, .5f, 1}, Shader.TileMode.CLAMP));
        r.set(.6f * d, .6f * d, w - .6f * d, h - .6f * d);
        c.drawRoundRect(r, Math.max(0, radius - .6f * d), Math.max(0, radius - .6f * d), p);
        bitmap.prepareToDraw();
        return bitmap;
    }
}
