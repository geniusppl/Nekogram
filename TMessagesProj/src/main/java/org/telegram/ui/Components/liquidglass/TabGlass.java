package org.telegram.ui.Components.liquidglass;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.os.Trace;
import android.view.Choreographer;
import android.view.View;
import android.view.ViewTreeObserver;

import org.telegram.messenger.LiteMode;
import org.telegram.ui.Components.blur3.capture.IBlur3Capture;

import tw.nekomimi.nekogram.glass.LguiDebug;
import tw.nekomimi.nekogram.glass.NekoGlass;

/** Per-view glass renderer. Owns the snapshot; never draws the window or reads GPU pixels. */
public final class TabGlass {
    public interface Source { View get(); }
    public interface Tone { int get(); }
    public static final String PREFS = "m1_tab_glass";
    private static final long QUIET_MS = 400;
    private static final long BAR_OFFSET_MS = 34;
    private final View owner;
    private final Source source;
    private final Tone tone;
    private final Runnable onModeChanged;
    private final boolean bottom;
    private final boolean enabled, freeze, dispersion, animate, showHud;
    private final RectF captureRect = new RectF();
    private final int[] surfacePos = new int[2], sourcePos = new int[2];
    private final Paint flatPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hud = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final PillMotion motion = new PillMotion();
    private final BarMotion barMotion;
    private final FolderMotion folderMotion;
    private final BarMotion.Preset folderPreset;
    private final RectF folderPill = new RectF();
    private float folderLift;
    private final BarMotion.Preset barPreset;
    private final RectF barBox = new RectF(), barLensBox = new RectF();
    private boolean frontStale, frontReady, frontTried;
    private int frontW, frontH;
    private float flashX, flashY;
    private final ViewTreeObserver.OnScrollChangedListener onScroll = this::dirty;
    private final Runnable warmup = this::refresh;
    // The lens programs are not needed until a press: compile them after the launch frames, one at a time.
    private static final long BAR_LENS_WARM_MS = 900, FOLDER_LENS_WARM_MS = 1600, WARM_RETRY_MS = 500;
    private final Runnable lensWarm = this::warmLens;
    private final Runnable capture = this::capture;
    private final Choreographer.FrameCallback tick = this::frame;
    private ViewTreeObserver observer;
    private Renderer renderer;
    private View capturedSource;
    private long dirtyAt, lastFrame, spanStart, maxFrame, peakFrame, captureNs, trackNs, lensNs;
    private boolean active, failed, scheduled, busy, animating, attached, hudRunning, needsWarmLens, capturing;
    private int frames, fallbackTone, captures;
    private String sections = "cap / tr / p";
    private String metrics = "glass / waiting";

    public TabGlass(View owner, boolean bottom, Source source, Tone tone, Runnable onModeChanged) {
        this.owner = owner;
        this.bottom = bottom;
        barPreset = bottom && !LguiDebug.get(LguiDebug.KEY_M2_LEGACY_MOTION) ? BarMotion.Preset.DEMO : BarMotion.Preset.M1;
        barMotion = bottom ? new BarMotion() : null;
        folderMotion = bottom ? null : new FolderMotion();
        folderPreset = !bottom && !LguiDebug.get(LguiDebug.KEY_M2_TABS_LEGACY_MOTION)
                ? BarMotion.Preset.DEMO : BarMotion.Preset.M1;
        this.source = source;
        this.tone = tone;
        this.onModeChanged = onModeChanged;
        density = owner.getResources().getDisplayMetrics().density;
        final android.content.SharedPreferences prefs = owner.getContext().getSharedPreferences(PREFS, 0);
        enabled = prefs.getBoolean(bottom ? "bar" : "folders", true);
        freeze = prefs.getBoolean("freeze", false);
        dispersion = prefs.getBoolean("dispersion", true);
        animate = prefs.getBoolean("motion", true);
        showHud = prefs.getBoolean("hud", false);
        if (owner.isAttachedToWindow()) attach();
    }

    public void attach() {
        if (attached) return;
        attached = true;
        owner.post(warmup);
    }

    public void detach() {
        attached = false;
        owner.removeCallbacks(warmup);
        stop();
        if (active) {
            active = false;
            onModeChanged.run();
        }
    }

    private void stop() {
        owner.removeCallbacks(capture);
        owner.removeCallbacks(lensWarm);
        needsWarmLens = false;
        scheduled = false;
        busy = animating = false;
        if (observer != null && observer.isAlive()) observer.removeOnScrollChangedListener(onScroll);
        observer = null;
        if (hudRunning) Choreographer.getInstance().removeFrameCallback(tick);
        hudRunning = false;
        motion.reset();
        if (barMotion != null) barMotion.reset();
        if (folderMotion != null) folderMotion.reset();
        folderLift = 0;
        frontReady = frontTried = false;
        capturedSource = null;
        renderer = null;
    }

    public boolean active() { return active; }

    public void refresh() {
        boolean next = attached && enabled && !failed && Build.VERSION.SDK_INT >= 33
                && owner.isHardwareAccelerated() && LiteMode.isEnabled(LiteMode.FLAG_LIQUID_GLASS)
                && LiteMode.isEnabled(LiteMode.FLAG_CHAT_BLUR);
        if (next && renderer != null && renderer.hq != NekoGlass.isGlassHq()) {
            stop();
            active = false;
        }
        if (next && renderer == null) {
            try {
                renderer = new Renderer(density, bottom);
                fallbackTone = tone.get();
                renderer.fallback(fallbackTone);
            } catch (RuntimeException ex) {
                android.util.Log.w("M1TabGlass", "RuntimeShader unavailable", ex);
                renderer = null;
                failed = true;
                next = false;
            }
        }
        if (active == next) return;
        active = next;
        if (active) {
            observer = owner.getViewTreeObserver();
            observer.addOnScrollChangedListener(onScroll);
            updateHud();
            dirty();
            owner.postDelayed(lensWarm, bottom ? BAR_LENS_WARM_MS : FOLDER_LENS_WARM_MS);
        } else {
            stop();
        }
        onModeChanged.run();
        owner.invalidate();
    }

    private void warmLens() {
        if (!active) return;
        if (busy || animating) {
            owner.postDelayed(lensWarm, WARM_RETRY_MS);
            return;
        }
        needsWarmLens = true;
        owner.invalidate();
    }

    public void contentChanged() {
        if (!active) return;
        final int color = tone.get();
        if ((capturedSource != null && capturedSource != source.get()) || fallbackTone != color) {
            fallbackTone = color;
            capturedSource = null;
            renderer.fallback(color);
            owner.invalidate();
        }
        dirty();
    }

    public void setBusy(boolean busy) {
        if (!active || this.busy == busy) return;
        this.busy = busy;
        dirty();
    }

    public void dirty() {
        if (!active || capturing || (freeze && capturedSource != null)) return;
        dirtyAt = SystemClock.uptimeMillis();
        if (!scheduled) {
            scheduled = true;
            owner.postDelayed(capture, quiet());
        }
    }

    private long quiet() { return QUIET_MS + (bottom ? BAR_OFFSET_MS : 0); }

    private void capture() {
        final long delay = dirtyAt + quiet() - SystemClock.uptimeMillis();
        if (delay > 0) {
            owner.postDelayed(capture, delay);
            return;
        }
        scheduled = false;
        if (!active || busy || animating || !owner.isShown() || owner.getWidth() <= 0 || owner.getHeight() <= 0) return;
        final View from = source.get();
        if (!(from instanceof IBlur3Capture) || !from.isShown() || from.getWidth() <= 0 || from.getHeight() <= 0
                || from.getWindowToken() != owner.getWindowToken()) return;
        final long start = System.nanoTime();
        captures++;
        owner.getLocationInWindow(surfacePos);
        from.getLocationInWindow(sourcePos);
        // Record only a padded strip. Keep max dimension bounded on tablets.
        final int pad = Math.round(12 * density);
        final int w = owner.getWidth() + pad * 2, h = owner.getHeight() + pad * 2;
        final float scale = Math.min(.5f, 512f / Math.max(w, h));
        final int bw = extent(w * scale), bh = extent(h * scale);
        final int sx = surfacePos[0] - sourcePos[0] - pad;
        final int sy = surfacePos[1] - sourcePos[1] - pad;
        captureRect.set(sx, sy, sx + w, sy + h);
        capturing = true;
        try {
            Bitmap image = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            image.eraseColor(0xff000000 | tone.get());
            if (captureRect.intersect(0, 0, from.getWidth(), from.getHeight())) {
                Canvas software = new Canvas(image);
                software.scale(scale, scale);
                software.translate(-sx, -sy);
                software.clipRect(captureRect);
                // Reuse the list's regional capture, not View.draw(), which can clip away items under chrome.
                ((IBlur3Capture) from).capture(software, captureRect);
            }
            // Downsample once per snapshot. The published bitmaps are never written again.
            Bitmap half = Bitmap.createScaledBitmap(image, extent(bw / 2f), extent(bh / 2f), true);
            Bitmap mip = Bitmap.createScaledBitmap(half, extent(bw / 4f), extent(bh / 4f), true);
            renderer.bind(image, mip, 1 / scale, -pad, -pad);
            capturedSource = from;
            owner.invalidate();
        } catch (RuntimeException ex) {
            // Some list children are hardware-only (e.g. a hardware Bitmap). No retry loop.
            renderer.fallback(tone.get());
            capturedSource = null;
            owner.invalidate();
            if (showHud) android.util.Log.w("M1TabGlass", "Software source unavailable", ex);
        } finally {
            capturing = false;
            captureNs = System.nanoTime() - start;
        }
    }

    private static int extent(float n) {
        int k = Math.max(1, (int) Math.ceil(n));
        return k % 64 == 0 ? k - 1 : k;
    }

    public void resetMotion() {
        motion.reset();
        if (barMotion != null) barMotion.reset();
        if (folderMotion != null) folderMotion.reset();
        folderLift = 0;
        if (animating) {
            animating = false;
            dirty();
        }
    }


    public interface Foreground { void draw(Canvas canvas); }

    public boolean demoBarMotion() { return barPreset == BarMotion.Preset.DEMO; }

    public void invalidateBarForeground() { frontStale = true; }

    public void invalidateFolderForeground() { frontStale = true; }

    public void stepBar(float selected, float selectedWidth, float center, float width,
                        float l, float t, float r, float b, float restHeight, boolean follow, boolean down,
                        boolean press, float fromX, float fromY, float touchX, float touchY) {
        barBox.set(l, t, r, b);
        final long now = System.nanoTime();
        boolean enabled = animate && android.animation.ValueAnimator.areAnimatorsEnabled();
        final boolean moving;
        if (demoBarMotion()) {
            moving = barMotion.update(now, (selected-l)/density, selectedWidth/density, restHeight/density,
                    (center-l)/density, width/density, follow, down, press, enabled,
                    barBox.width()/density, barBox.height()/density,
                    (fromX-l)/density, (fromY-t)/density, (touchX-l)/density, (touchY-t)/density);
            final float x = l + barMotion.center * density, y = barBox.centerY();
            final float hx = barMotion.halfWidth * density, hy = barMotion.halfHeight * density;
            barLensBox.set(x-hx, y-hy, x+hx, y+hy);
        } else {
            moving = motion.update(now, center, width/2, restHeight/2, follow, down, enabled, true, density);
            final float y = barBox.centerY() - motion.elevation * 2 * density;
            barLensBox.set(motion.center-motion.radiusX, y-motion.radiusY,
                    motion.center+motion.radiusX, y+motion.radiusY);
        }
        if (press) { flashX = fromX; flashY = fromY; invalidateBarForeground(); }
        if (moving) owner.postInvalidateOnAnimation();
        else if (animating) dirty();
        animating = moving;
    }

    public void transformBar(Canvas canvas) {
        if (!demoBarMotion()) return;
        canvas.translate(barMotion.dx*density, barMotion.dy*density);
        canvas.scale(barMotion.sx, barMotion.sy, barBox.centerX(), barBox.centerY());
    }

    private float barUp() { return demoBarMotion() ? barMotion.up : motion.elevation; }

    /** One immutable foreground texture per gesture, or when its layout or ink changes. */
    public boolean prepareBarForeground(Canvas canvas, Foreground painter) {
        if (!active || renderer == null || !canvas.isHardwareAccelerated() || barUp() < .002f) return false;
        return prepareForeground(renderer.lens, painter);
    }

    public boolean prepareFolderForeground(Canvas canvas, Foreground painter) {
        return active && renderer != null && canvas.isHardwareAccelerated() && folderLift >= .002f
                && prepareForeground(renderer.lens, painter);
    }

    private boolean prepareForeground(RuntimeShader lens, Foreground painter) {
        int w = owner.getWidth(), h = owner.getHeight();
        if (w <= 0 || h <= 0) return false;
        if (frontStale || !frontTried || w != frontW || h != frontH) {
            frontReady = false;
            frontTried = true;
            frontStale = false;
            frontW = w;
            frontH = h;
            final float scale = Math.min(1, Math.min(2/density, 1024f/Math.max(w,h)));
            Trace.beginSection(bottom ? "neko.glass.front" : "neko.glass.front.tabs");
            try {
                Bitmap image = Bitmap.createBitmap(extent(w*scale)+2, extent(h*scale)+2, Bitmap.Config.ARGB_8888);
                Canvas dst = new Canvas(image);
                dst.translate(1,1);
                dst.scale(scale,scale);
                painter.draw(dst);
                lens.setInputShader("front", Renderer.shader(image, 1/scale, 1/scale, -1/scale, -1/scale));
                frontReady = true;
            } catch (RuntimeException ex) {
                android.util.Log.w("M2TabGlass", "Foreground unavailable; using flat pill for this gesture", ex);
            } finally {
                Trace.endSection();
            }
        }
        return frontReady;
    }

    public boolean barCoversForeground(boolean front) { return front && barUp() >= .25f; }

    private static float barDark(int color) {
        return .2126f*((color>>>16)&255) + .7152f*((color>>>8)&255) + .0722f*(color&255) < .5f*255 ? 1 : 0;
    }

    public void drawBarBase(Canvas canvas, int color, boolean hasPill, boolean front) {
        final long start = System.nanoTime();
        Trace.beginSection("neko.glass.record");
        final float dark = barDark(color);
        if (renderer != null && canvas.isHardwareAccelerated()) {
            setBarUniforms(renderer.track, dark);
            canvas.drawRect(barBox.left-24*density, barBox.top-24*density,
                    barBox.right+24*density, barBox.bottom+32*density, renderer.trackPaint);
        } else {
            drawFlat(canvas, barBox, Math.min(barBox.width(),barBox.height())/2, color, .96f);
        }
        if (hasPill) {
            final float radius = Math.min(barLensBox.width(),barLensBox.height())/2;
            drawFlat(canvas, barLensBox, radius, 0xff000000, (dark > 0 ? .34f : .075f)*(1-(front ? barUp() : 0)));
        }
        Trace.endSection();
        LguiDebug.time(LguiDebug.T_BAR_DRAW, System.nanoTime() - start);
    }

    public void drawBarLens(Canvas canvas, int color, boolean front) {
        if (!active || renderer == null || !canvas.isHardwareAccelerated() || !front && !needsWarmLens) return;
        final long start = System.nanoTime();
        Trace.beginSection("neko.lens.bar");
        final float dark = barDark(color), up = front ? barUp() : .002f;
        final RuntimeShader shader = renderer.lens;
        setBarUniforms(shader, dark);
        shader.setFloatUniform("lensBox", barLensBox.centerX(), barLensBox.centerY(), barLensBox.width()/2, barLensBox.height()/2);
        shader.setFloatUniform("optical", up, front ? (demoBarMotion() ? barMotion.size : motion.elevation) : 0,
                dispersion ? 1 : 0, front ? Math.min(1, up/.25f) : .002f);
        shader.setFloatUniform("restInk", 0, 0, 0, (dark > 0 ? .34f : .075f)*(1-up));
        canvas.drawRect(barLensBox.left-2*density, barLensBox.top-3*density,
                barLensBox.right+2*density, barLensBox.bottom+20*density, renderer.lensPaint);
        needsWarmLens = false;
        Trace.endSection();
        LguiDebug.time(LguiDebug.T_LENS_BAR, System.nanoTime() - start);
    }

    private void setBarUniforms(RuntimeShader s, float dark) {
        float sx = barMotion.sx, sy = barMotion.sy;
        s.setFloatUniform("trackBox", barBox.centerX(), barBox.centerY(), barBox.width()/2, barBox.height()/2);
        s.setFloatUniform("world", sx, sy, barBox.centerX()*(1-sx)+barMotion.dx*density,
                barBox.centerY()*(1-sy)+barMotion.dy*density);
        s.setFloatUniform("glow", flashX, flashY, barBox.height()*barMotion.reach, barMotion.flash);
        s.setFloatUniform("dark", dark);
    }


    public void drawFolderTrack(Canvas canvas, RectF track, float corner, int color) {
        if (!active || track.isEmpty()) return;
        final long now = System.nanoTime();
        Trace.beginSection("neko.glass.record");
        try {
            if (renderer != null && canvas.isHardwareAccelerated()) {
                setFolderUniforms(renderer.track, track, corner, barDark(color));
                canvas.drawRect(track.left - 2 * density, track.top - 2 * density,
                        track.right + 2 * density, track.bottom + 2 * density, renderer.trackPaint);
            } else {
                drawFlat(canvas, track, corner, color, .95f);
            }
        } finally {
            Trace.endSection();
            if (showHud) trackNs = System.nanoTime() - now;
            LguiDebug.time(LguiDebug.T_TAB_DRAW, System.nanoTime() - now);
        }
    }

    public void stepFolder(RectF selected, RectF target, boolean follow, boolean down, boolean start) {
        final long now = System.nanoTime();
        final boolean enabled = animate && android.animation.ValueAnimator.areAnimatorsEnabled();
        final boolean moving;
        if (folderPreset == BarMotion.Preset.DEMO) {
            moving = folderMotion.update(now, selected.centerX() / density, selected.width() / density,
                    target.centerX() / density, target.width() / density, target.height() / density,
                    follow, down, start, enabled);
            folderLift = folderMotion.lift;
            final float x = folderMotion.center * density, y = target.centerY() - 2 * density * folderLift;
            final float hx = folderMotion.halfWidth * density, hy = folderMotion.halfHeight * density;
            folderPill.set(x - hx, y - hy, x + hx, y + hy);
        } else {
            moving = motion.update(now, target.centerX(), target.width() / 2, target.height() / 2,
                    follow || down, down, enabled, false, density);
            folderLift = motion.elevation;
            final float x = motion.center, y = target.centerY() - 2 * density * folderLift;
            folderPill.set(x - motion.radiusX, y - motion.radiusY, x + motion.radiusX, y + motion.radiusY);
        }
        if (moving) owner.postInvalidateOnAnimation();
        else if (animating) dirty();
        animating = moving;
    }

    private static float folderInk(float dark) { return dark > 0 ? .34f : .075f; }

    public void drawFolderPill(Canvas canvas, int color, float alpha, boolean front) {
        final float rad = Math.min(folderPill.width(), folderPill.height()) / 2;
        drawFlat(canvas, folderPill, rad, 0xff000000, alpha * folderInk(barDark(color)) * (1 - (front ? folderLift : 0)));
    }

    public void drawFolderLens(Canvas canvas, RectF track, float corner, int color, float alpha, boolean front) {
        if (!active || renderer == null || !canvas.isHardwareAccelerated() || (!front && !needsWarmLens)) return;
        final long now = System.nanoTime();
        Trace.beginSection("neko.lens.tabs");
        try {
            final RuntimeShader lens = renderer.lens;
            final float dark = barDark(color), up = front ? folderLift : .002f;
            setFolderUniforms(lens, track, corner, dark);
            lens.setFloatUniform("lensBox", folderPill.centerX(), folderPill.centerY(),
                    folderPill.width() / 2, folderPill.height() / 2);
            lens.setFloatUniform("optical", up, front ? up : 0, dispersion ? 1 : 0,
                    alpha * (front ? Math.min(1, up / .25f) : .002f));
            lens.setFloatUniform("restInk", 0, 0, 0, folderInk(dark) * (1 - up));
            canvas.drawRect(folderPill.left - 3 * density, folderPill.top - 3 * density,
                    folderPill.right + 3 * density, folderPill.bottom + 20 * density, renderer.lensPaint);
            needsWarmLens = false;
        } finally {
            Trace.endSection();
            if (showHud) lensNs = System.nanoTime() - now;
            LguiDebug.time(LguiDebug.T_LENS, System.nanoTime() - now);
        }
    }

    private void setFolderUniforms(RuntimeShader shader, RectF track, float corner, float dark) {
        shader.setFloatUniform("trackBox", track.centerX(), track.centerY(), track.width() / 2, track.height() / 2);
        shader.setFloatUniform("trackCorner", corner / density);
        shader.setFloatUniform("world", 1, 1, 0, 0);
        shader.setFloatUniform("glow", 0, 0, 1, 0);
        shader.setFloatUniform("dark", dark);
    }

    private void drawFlat(Canvas c, RectF r, float radius, int color, float alpha) {
        flatPaint.setColor(color);
        flatPaint.setAlpha(Math.round(255 * alpha));
        c.drawRoundRect(r, radius, radius, flatPaint);
    }

    public void visibilityChanged() { if (active) { updateHud(); dirty(); } }

    private void updateHud() {
        if (showHud && owner.isShown() && !hudRunning) {
            frames = 0;
            lastFrame = spanStart = maxFrame = peakFrame = 0;
            hudRunning = true;
            Choreographer.getInstance().postFrameCallback(tick);
        }
    }

    private void frame(long now) {
        if (!active || !owner.isShown()) { hudRunning = false; return; }
        if (spanStart == 0) spanStart = now;
        if (lastFrame != 0) {
            frames++;
            maxFrame = Math.max(maxFrame, now - lastFrame);
            peakFrame = Math.max(peakFrame, maxFrame);
        }
        lastFrame = now;
        if (now - spanStart >= 500_000_000L) {
            metrics = String.format(java.util.Locale.US, "%s %.0f fps / max %.1f / peak %.1f ms", bottom ? "BAR" : "TABS",
                    frames * 1e9 / (now - spanStart), maxFrame / 1e6, peakFrame / 1e6);
            sections = String.format(java.util.Locale.US, "cap #%d %.1f / tr %.2f / p %.2f ms%s", captures, captureNs / 1e6,
                    trackNs / 1e6, lensNs / 1e6, capturedSource == null ? " / flat" : "");
            spanStart = now;
            frames = 0;
            maxFrame = 0;
            owner.invalidate();
        }
        Choreographer.getInstance().postFrameCallback(tick);
    }

    public void hud(Canvas canvas) {
        if (!active || !showHud) return;
        hud.setTextSize(9 * density);
        hud.setColor(0xe6000000);
        canvas.drawRect(2 * density, 2 * density, Math.max(hud.measureText(metrics), hud.measureText(sections)) + 10 * density, 28 * density, hud);
        hud.setColor(0xffffffff);
        canvas.drawText(metrics, 6 * density, 13 * density, hud);
        canvas.drawText(sections, 6 * density, 24 * density, hud);
    }

    @TargetApi(33)
    private static final class Renderer {
        final RuntimeShader track, lens;
        final boolean hq;
        final Paint trackPaint = new Paint(), lensPaint = new Paint();

        Renderer(float density, boolean bottom) {
            hq = NekoGlass.isGlassHq();
            track = new RuntimeShader(bottom ? (hq ? BarShaders.HQ_TRACK : BarShaders.TRACK)
                    : (hq ? BarShaders.HQ_FOLDER_TRACK : BarShaders.FOLDER_TRACK));
            lens = new RuntimeShader(bottom ? (hq ? BarShaders.HQ_LENS : BarShaders.LENS)
                    : (hq ? BarShaders.HQ_FOLDER_LENS : BarShaders.FOLDER_LENS));
            LguiDebug.shNew += 2;
            track.setFloatUniform("density", density);
            lens.setFloatUniform("density", density);
            trackPaint.setShader(track);
            lensPaint.setShader(lens);
            lens.setInputShader("front", shader(Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888), 1, 1, 0, 0));
        }

        void fallback(int color) {
            Bitmap flat = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            flat.eraseColor(0xff000000 | color);
            bind(flat, flat, 1, 0, 0);
        }

        void bind(Bitmap bitmap, Bitmap coarse, float scale, float dx, float dy) {
            BitmapShader image = shader(bitmap, scale, scale, dx, dy);
            BitmapShader mip = shader(coarse, scale * bitmap.getWidth() / coarse.getWidth(),
                    scale * bitmap.getHeight() / coarse.getHeight(), dx, dy);
            track.setInputShader("image", image);
            track.setInputShader("mip", mip);
            lens.setInputShader("image", image);
            lens.setInputShader("mip", mip);
        }

        private static BitmapShader shader(Bitmap bitmap, float sx, float sy, float dx, float dy) {
            BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
            Matrix matrix = new Matrix();
            matrix.setScale(sx, sy);
            matrix.postTranslate(dx, dy);
            shader.setLocalMatrix(matrix);
            return shader;
        }
    }
}
