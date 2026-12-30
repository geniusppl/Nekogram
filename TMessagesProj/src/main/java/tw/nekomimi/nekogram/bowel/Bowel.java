package tw.nekomimi.nekogram.bowel;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LiteMode;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ActionBar.ThemeColors;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * The fourth glass style: Bowel skins (https://github.com/21stware/bowel) over the whole app.
 * With the style not chosen, {@link #on} is false and every hook returns without doing anything.
 */
public final class Bowel {

    public static volatile boolean on;
    private static volatile BowelPack pack;
    private static volatile BowelPalette[] palettes = new BowelPalette[2];
    private static BowelRenderer renderer;
    private static long[] cache = new long[0];
    private static boolean[] cached = new boolean[0];
    private static boolean cacheDark;
    private static int generation;
    private static final Map<String, Bitmap> images = new HashMap<>();
    private static Bitmap baked;
    private static String bakedKey;
    private static final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private Bowel() {
    }

    /** Re-reads the settings. Called after the preferences load and after every change. */
    public static void reload() {
        boolean active = NekoConfig.liquidGlass && NekoConfig.glassStyle == NekoConfig.GLASS_STYLE_BOWEL;
        BowelPack next = null;
        if (active) {
            next = load(NekoConfig.bowelSkin);
            if (next == null) next = load("paper");
            active = next != null;
        }
        on = false;
        pack = next;
        palettes = new BowelPalette[2];
        renderer = next == null ? null : new BowelRenderer(next, Bowel::image);
        cached = new boolean[0];
        bakedKey = null;
        generation++;
        on = active;
    }

    public static ArrayList<BowelPack> all() {
        final ArrayList<BowelPack> out = new ArrayList<>();
        try {
            final String[] ids = ApplicationLoader.applicationContext.getAssets().list("bowel_skins");
            if (ids != null) {
                for (String id : ids) {
                    final BowelPack p = load(id);
                    if (p != null) out.add(p);
                }
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
        return out;
    }

    private static BowelPack load(String id) {
        try (InputStream in = ApplicationLoader.applicationContext.getAssets().open("bowel_skins/" + id + "/skin.json")) {
            final ByteArrayOutputStream out = new ByteArrayOutputStream();
            final byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return new BowelPack(out.toString("UTF-8"));
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    static synchronized Bitmap image(String id, String name) {
        final String key = id + "/" + name;
        Bitmap b = images.get(key);
        if (b == null) {
            try (InputStream in = ApplicationLoader.applicationContext.getAssets().open("bowel_skins/" + key)) {
                b = BitmapFactory.decodeStream(in);
                images.put(key, b);
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        return b;
    }

    public static BowelPack pack() {
        return pack;
    }

    private static BowelPalette palette(boolean appDark) {
        final BowelPalette[] all = palettes;
        BowelPalette p = all[appDark ? 1 : 0];
        final BowelPack current = pack;
        if (p == null && current != null) {
            all[appDark ? 1 : 0] = p = new BowelPalette(current, appDark);
        }
        return p;
    }

    private static boolean appDark() {
        return Theme.getActiveTheme() != null && Theme.isCurrentThemeDark();
    }

    /** Hook at the end of {@link Theme#getColor}. */
    public static int themeColor(int key, int in) {
        final boolean dark = appDark();
        final BowelPalette p = palette(dark);
        if (p == null || key < 0) return in;
        if (key >= cached.length || dark != cacheDark) {
            synchronized (Bowel.class) {
                if (key >= cached.length || dark != cacheDark) {
                    cache = new long[Math.max(key + 1, Theme.colorsCount)];
                    cached = new boolean[cache.length];
                    cacheDark = dark;
                }
            }
        }
        final long[] values = cache;
        final boolean[] have = cached;
        if (key >= values.length || key >= have.length) return p.map(ThemeColors.getStringName(key), in, dark);
        final long value = values[key];
        if (have[key] && (int) (value >>> 32) == in) return (int) value;
        final int out = p.map(ThemeColors.getStringName(key), in, dark);
        values[key] = ((long) in << 32) | (out & 0xffffffffL);
        have[key] = true;
        return out;
    }

    public static boolean effects() {
        return on && NekoConfig.bowelEffects && !LiteMode.isPowerSaverApplied()
                && (android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled());
    }

    private static BowelRenderer.Scene scene(float widthPx, float heightPx) {
        final BowelRenderer.Scene s = new BowelRenderer.Scene();
        s.w = widthPx / AndroidUtilities.density;
        s.h = heightPx / AndroidUtilities.density;
        final BowelPalette p = palette(appDark());
        s.dark = p != null && p.dark;
        s.lang = "zh".equals(LocaleController.getInstance().getCurrentLocale().getLanguage()) ? "zh" : "en";
        return s;
    }

    private static void layers(Canvas canvas, BowelRenderer r, JsonArray layers, BowelRenderer.Scene s, boolean overlay) {
        for (JsonElement e : layers) {
            final JsonObject layer = e.getAsJsonObject();
            if (BowelRenderer.isOverlayLayer(layer) == overlay) r.drawLayer(canvas, s, layer);
        }
    }

    /** The skin's still window layers, baked once per size. */
    private static Bitmap baked(int width, int height) {
        final String key = generation + ":" + width + "x" + height + ":" + appDark();
        if (!key.equals(bakedKey)) {
            bakedKey = key;
            baked = null;
            final BowelRenderer r = renderer;
            final BowelPack current = pack;
            if (r == null || current == null || width <= 0 || height <= 0 || current.layers("window").size() == 0) return null;
            try {
                final Bitmap b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                final Canvas c = new Canvas(b);
                c.scale(AndroidUtilities.density, AndroidUtilities.density);
                layers(c, r, current.layers("window"), scene(width, height), false);
                baked = b;
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
        return baked;
    }

    /** Draws the skin's background decoration behind a screen's content. */
    public static void drawBackdrop(Canvas canvas, View view) {
        if (!on) return;
        final View root = view.getRootView();
        final Bitmap b = baked(root.getWidth(), root.getHeight());
        if (b != null) canvas.drawBitmap(b, 0, 0, bitmapPaint);
    }

    /** Paper plus decoration; used as the chat wallpaper and behind plain screens. */
    public static final class Backdrop extends Drawable {
        private final boolean gray;
        private final boolean wallpaper;
        private int alpha = 255;

        public Backdrop(boolean gray, boolean wallpaper) {
            this.gray = gray;
            this.wallpaper = wallpaper;
        }

        @Override
        public void draw(Canvas canvas) {
            final BowelPalette p = palette(appDark());
            if (p == null) return;
            canvas.save();
            canvas.clipRect(getBounds());
            canvas.drawColor(BowelPack.multAlpha((wallpaper || gray ? p.paper : p.card) | 0xff000000, alpha / 255f));
            final Bitmap b = baked(AndroidUtilities.displaySize.x, AndroidUtilities.displaySize.y + AndroidUtilities.statusBarHeight);
            if (b != null) {
                bitmapPaint.setAlpha(alpha);
                canvas.drawBitmap(b, getBounds().left, Math.max(0, getBounds().top), bitmapPaint);
                bitmapPaint.setAlpha(255);
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int a) {
            alpha = a;
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static Backdrop wallpaper;

    public static Drawable wallpaper() {
        if (wallpaper == null) wallpaper = new Backdrop(false, true);
        return wallpaper;
    }

    /** After a fragment built its view: give a plain page background the skin's decoration. */
    public static void decorate(View view) {
        if (!on || view == null || !(view.getBackground() instanceof android.graphics.drawable.ColorDrawable)) return;
        final int color = ((android.graphics.drawable.ColorDrawable) view.getBackground()).getColor();
        if (color == Theme.getColor(Theme.key_windowBackgroundGray)) {
            view.setBackground(new Backdrop(true, false));
        } else if (color == Theme.getColor(Theme.key_windowBackgroundWhite)) {
            view.setBackground(new Backdrop(false, false));
        }
    }

    /** Falling and twinkling layers, over everything in the main window; never takes touches. */
    public static final class Overlay extends View {
        private boolean resumed = true;
        private final long start = SystemClock.uptimeMillis();
        private final Runnable tick = this::invalidate;

        public Overlay(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }

        public void setResumed(boolean value) {
            resumed = value;
            removeCallbacks(tick);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            removeCallbacks(tick);
            final BowelRenderer r = renderer;
            final BowelPack current = pack;
            if (!on || r == null || current == null) return;
            final boolean moving = resumed && effects();
            final int top = AndroidUtilities.statusBarHeight;
            final BowelRenderer.Scene s = scene(getWidth(), getHeight() - top);
            s.motion = moving;
            final long now = SystemClock.uptimeMillis() - start;
            s.time = moving ? now / 1000f : 0;
            s.phase = moving ? (int) (now / current.twinkleMs()) : 0;
            canvas.save();
            canvas.translate(0, top);
            canvas.scale(AndroidUtilities.density, AndroidUtilities.density);
            long next = 0;
            for (JsonElement e : current.layers("window")) {
                final JsonObject layer = e.getAsJsonObject();
                if (!BowelRenderer.isOverlayLayer(layer)) continue;
                final String motion = BowelRenderer.string(layer, "motion", "static");
                // effects off: keep what hangs still (the garland), drop snow, stars and cursors
                if (!moving && !motion.equals("static")) continue;
                r.drawLayer(canvas, s, layer);
                if (motion.equals("frames")) next = 50;
                else if (motion.equals("twinkle") && next == 0) next = current.twinkleMs() - now % current.twinkleMs();
            }
            canvas.restore();
            if (moving && next > 0) postDelayed(tick, next);
        }
    }

    private static BowelRenderer.Scene control(float w, float h, float radius) {
        final BowelRenderer.Scene s = scene(w, h);
        s.radius = radius / AndroidUtilities.density;
        return s;
    }

    private static boolean drawAdorn(Canvas canvas, String target, RectF rect, float radius, boolean checked) {
        final BowelRenderer r = renderer;
        final BowelPack current = pack;
        if (!on || r == null || current == null) return false;
        final JsonArray items = current.adorn(target);
        if (items == null) return false;
        final BowelRenderer.Scene s = control(rect.width(), rect.height(), radius);
        s.on = checked;
        canvas.save();
        canvas.translate(rect.left, rect.top);
        canvas.scale(AndroidUtilities.density, AndroidUtilities.density);
        r.drawItems(canvas, s, items);
        canvas.restore();
        return true;
    }

    public static void adornTabBar(Canvas canvas, int width, int height, int inset) {
        if (!on) return;
        final RectF rect = new RectF(inset, inset, width - inset, height - inset);
        drawAdorn(canvas, "tab-bar", rect, rect.height() / 2f, false);
    }

    public static void adornButton(Canvas canvas, int width, int height, boolean primary) {
        if (!on) return;
        final RectF rect = new RectF(0, 0, width, height);
        final float radius = Math.min(width, height) / 2f;
        drawAdorn(canvas, "round-button", rect, radius, false);
        if (primary) drawAdorn(canvas, "primary-button", rect, radius, false);
    }

    private static final Paint switchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    /** The skin's own switch face; false if the skin has none, so the usual one is drawn. */
    public static boolean drawSwitch(Canvas canvas, int width, int height, float progress, boolean checked) {
        if (!on || pack == null) return false;
        final boolean square = pack.look().has("console") || "0".equals(pack.lookString("round", "1"));
        final boolean faces = pack.adorn("switch-track") != null;
        if (!faces && !square) return false;
        final float w = Math.min(width, dp(37)), h = Math.min(height, dp(20));
        final float left = (width - w) / 2f, topY = (height - h) / 2f;
        final RectF track = new RectF(left, topY, left + w, topY + h);
        final float x = left + (w - h) * progress;
        final RectF knob = new RectF(x, topY, x + h, topY + h);
        if (faces) {
            drawAdorn(canvas, "switch-track", track, h / 2f, checked);
            drawAdorn(canvas, "switch-knob", knob, h / 2f, checked);
            return true;
        }
        final BowelPalette p = palette(appDark());
        switchPaint.setStyle(Paint.Style.STROKE);
        switchPaint.setStrokeWidth(dp(1));
        switchPaint.setColor(checked ? p.accentText : p.mute);
        canvas.drawRect(track, switchPaint);
        switchPaint.setStyle(Paint.Style.FILL);
        knob.inset(dp(4), dp(4));
        canvas.drawRect(knob, switchPaint);
        return true;
    }

    /** The skin's display face for action bar titles; null keeps the app's own. */
    public static Typeface titleFace() {
        final BowelPack current = pack;
        if (!on || current == null) return null;
        final Typeface face = BowelRenderer.face(current.lookString("display", "sans"));
        return face == Typeface.DEFAULT ? null : Typeface.create(face, Typeface.BOLD);
    }

    /** A small picture of a skin for the picker: paper, card, type, accent and its decoration. */
    public static void drawPreview(Canvas canvas, BowelPack p, int width, int height, String title) {
        final boolean appDark = appDark();
        final BowelPalette c = new BowelPalette(p, appDark);
        canvas.save();
        canvas.clipRect(0, 0, width, height);
        canvas.drawColor(c.paper | 0xff000000);
        // drawn as a 360 dp wide page, scaled down to the tile
        final float scale = width / 360f;
        canvas.scale(scale, scale);
        final BowelRenderer.Scene s = new BowelRenderer.Scene();
        s.w = 360;
        s.h = height / scale;
        s.dark = c.dark;
        final BowelRenderer r = new BowelRenderer(p, Bowel::image);
        for (JsonElement e : p.layers("window")) r.drawLayer(canvas, s, e.getAsJsonObject());
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(c.card);
        canvas.drawRoundRect(24, s.h * 0.42f, 336, s.h - 20, 18, 18, paint);
        paint.setColor(c.ink);
        paint.setTextSize(34);
        paint.setTypeface(Typeface.create(BowelRenderer.face(p.lookString("display", "sans")), Typeface.BOLD));
        canvas.drawText(title, 40, s.h * 0.42f + 52, paint);
        paint.setColor(c.mute);
        canvas.drawRoundRect(40, s.h - 62, 210, s.h - 50, 6, 6, paint);
        paint.setColor(c.accent);
        canvas.drawCircle(300, s.h - 56, 18, paint);
        canvas.restore();
    }
}
