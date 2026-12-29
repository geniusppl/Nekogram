package tw.nekomimi.nekogram.glass;

// The opening and closing motion of Liquid Glass UI's GlassSelect (glass-select.tsx →
// glass-popup.tsx, the `stretch` opening, engine.ts GOOEY / QUICK / stepSpring), ported 1:1 to
// Telegram's popup menus: the list swells out of the whole anchor, a neck gathers between them,
// thins and snaps, the options come in one after another, and closing plays the same frames
// backwards. Tempo "quick" (the docs demo).
//
//   Liquid Glass UI — https://liquidglass.onemorethink.dev, https://github.com/bilalgursen/liquid-glass
//   MIT License, Copyright (c) 2026 Bilal Abdullah Gürşen
//
//   Permission is hereby granted, free of charge, to any person obtaining a copy of this software
//   and associated documentation files (the "Software"), to deal in the Software without
//   restriction, including without limitation the rights to use, copy, modify, merge, publish,
//   distribute, sublicense, and/or sell copies of the Software, and to permit persons to whom the
//   Software is furnished to do so, subject to the following conditions:
//
//   The above copyright notice and this permission notice shall be included in all copies or
//   substantial portions of the Software.
//
//   THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING
//   BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
//   NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
//   DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
//   OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
//
// Performance: the metaball glass is drawn only while the motion runs (a few hundred ms), into a
// compositing RenderNode of at most 1 px per dp, over the backdrop blurred once at show. Once the
// glass has settled the popup's own rest glass (GlassPopup.Background) takes over, the overlay is
// removed and no frame is scheduled any more.

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.Choreographer;
import android.view.View;
import android.view.WindowManager;
import android.widget.PopupWindow;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.Components.liquidglass.PanelGlass;

import java.util.ArrayList;
import java.util.WeakHashMap;

public final class GlassPopupGooey {

    // ---- engine.ts GOOEY ("These values are the look: do not tune them casually.") ----
    static final float WEIGHT = 6f;
    static final float OPEN_SPEED = 11f, OPEN_DAMPING = 1f;
    static final float CLOSE_SPEED = 26f;
    static final float DETACH_AT = 0.1f;
    static final float SNAP_SPEED = 5.6f;
    static final float NECK_SOFTNESS = 50f, NECK_PULL = 11f;
    static final float KICK = 6f, RECOIL_SPEED = 4f, RECOIL_DAMPING = 1f;
    static final float TRIGGER_JOLT = 0f, PANEL_JOLT = 0f, TRIGGER_SAG = 6f;
    static final float ITEMS_AT = 0.85f, ITEMS_GAP = 0.06f, ITEMS_FADE = 0.22f;
    static final float SMALL_NECK_SOFTNESS = 14f, SMALL_EDGE_FADE = 1f, SMALL_EDGE_REACH = 0.5f, SMALL_NECK = 0.6f, SMALL_NECK_WIDE = 1.2f;
    // ---- glass-popup.tsx ----
    static final float ATTACH_OMEGA = 28f, ATTACH_ZETA = 1f;
    static final float LET_GO_OMEGA = 16f, LET_GO_ZETA = 1f;
    static final float NEAR_EDGE = 0.3f;
    static final int LAST_STAGGERED_PLACE = 7;
    static final float LIST_OUT = 0.07f;
    static final float PAD = 28f, PAD_BOTTOM = 56f;
    /** CSS: options rise into place by 6px. */
    static final float ITEM_RISE = 6f;
    // ---- engine.ts QUICK.stretch: 2.12 × as fast opening (in place by 250 ms), 1.12 × closing (gone by 200 ms) ----
    static final float QUICK_OPEN = 2.12f, QUICK_CLOSE = 1.12f;

    private static final WeakHashMap<PopupWindow, GlassPopupGooey> running = new WeakHashMap<>();

    // ------------------------------------------------------------------ springs (engine.ts stepSpring)

    static final class Spring {
        float x, v;
    }

    static boolean stepSpring(Spring s, float target, float omega, float zeta, float dt) {
        final double d = s.x - target;
        if (zeta > 0.9995f) {
            final double b = s.v + omega * d;
            final double e = Math.exp(-omega * dt);
            s.x = (float) (target + (d + b * dt) * e);
            s.v = (float) ((s.v - omega * b * dt) * e);
        } else {
            final double wd = omega * Math.sqrt(1 - zeta * zeta);
            final double b = (s.v + zeta * omega * d) / wd;
            final double e = Math.exp(-zeta * omega * dt);
            final double cos = Math.cos(wd * dt);
            final double sin = Math.sin(wd * dt);
            final double x = (d * cos + b * sin) * e;
            s.x = (float) (target + x);
            s.v = (float) (e * wd * (b * cos - d * sin) - zeta * omega * x);
        }
        final float scale = Math.max(1f, Math.abs(target));
        final boolean settled = Math.abs(s.x - target) < 5e-4f * scale && Math.abs(s.v) < 0.005f * scale;
        if (settled) {
            s.x = target;
            s.v = 0;
        }
        return !settled;
    }

    static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static float clamp(float v) {
        return clamp(v, 0f, 1f);
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }

    static float smooth(float a, float b, float v) {
        final float t = clamp((v - a) / (b - a));
        return t * t * (3f - 2f * t);
    }

    static float itemRevealEnd(int place) {
        return Math.min(place, LAST_STAGGERED_PLACE) * ITEMS_GAP + Math.max(ITEMS_FADE, 0.01f);
    }

    // ------------------------------------------------------------------ shader (rest glass + the gooey blob)

    private static String source;
    private static boolean broken;

    @Nullable
    private static RuntimeShader createShader() {
        if (broken || Build.VERSION.SDK_INT < 33) {
            return null;
        }
        try {
            if (source == null) {
                String s = AndroidUtilities.readRes(org.telegram.messenger.R.raw.neko_lgui_rest_glass);
                final String shapeOld = "float shape(float2 p) {\n  return bodyRect(p - float2(uBodyX, 0.0), uCorners);\n}";
                if (!s.contains(shapeOld) || !s.contains("uniform float uAlpha;")) {
                    throw new IllegalStateException("rest glass source changed");
                }
                // The popup's own glass (the body) melted into its control (engine.ts blobRect,
                // blobSoft, melt, selfShape: the bridge, its neck and the small-control fade).
                s = s.replace("uniform float uAlpha;", "uniform float uAlpha;\n"
                        + "// The control the surface swells out of: centre (from the surface's), half size;\n"
                        + "// its radius, the bridge softness (0 = none), its glass's cover; neck width, fade amount, fade reach.\n"
                        + "uniform float4 uTrig;\n"
                        + "uniform float3 uTrigLook;\n"
                        + "uniform float3 uTrigNeck;\n");
                s = s.replace(shapeOld,
                        "float trigRect(float2 p) {\n"
                        + "  return roundRect(p - uTrig.xy, uTrig.zw, uTrigLook.x);\n"
                        + "}\n"
                        + "float trigSoft(float2 p) {\n"
                        + "  float k = uTrigLook.y;\n"
                        + "  if (uTrigNeck.x > 0.0) {\n"
                        + "    float n = (p.x - uTrig.x) / uTrigNeck.x;\n"
                        + "    // A peaked falloff: as the softness drops, the bridge thins into a thread before it breaks.\n"
                        + "    k *= exp(0.2 - sqrt(n * n + 0.04));\n"
                        + "  }\n"
                        + "  if (uTrigNeck.y > 0.0) {\n"
                        + "    float back = smoothstep(-uTrig.w, -uTrig.w + 2.0 * uTrig.w * max(uTrigNeck.z, 0.01), (p.y - uTrig.y) * sign(-uTrig.y));\n"
                        + "    k *= mix(1.0, back, uTrigNeck.y);\n"
                        + "  }\n"
                        + "  return max(k, 1e-3);\n"
                        + "}\n"
                        + "float melt(float a, float b, float k) {\n"
                        + "  float h = clamp(0.5 + 0.5 * (a - b) / k, 0.0, 1.0);\n"
                        + "  return mix(a, b, h) - k * h * (1.0 - h);\n"
                        + "}\n"
                        + "float shape(float2 p) {\n"
                        + "  float s = bodyRect(p - float2(uBodyX, 0.0), uCorners);\n"
                        + "  if (uTrigLook.y <= 0.0) return s;\n"
                        + "  return melt(trigRect(p), s, trigSoft(p));\n"
                        + "}\n"
                        + "// The control's own share of a pixel takes its glass's cover.\n"
                        + "float trigCover(float2 p) {\n"
                        + "  if (uTrigLook.y <= 0.0) return 1.0;\n"
                        + "  float w = clamp(0.5 + 0.5 * (bodyRect(p - float2(uBodyX, 0.0), uCorners) - trigRect(p)) / max(uTrigLook.y, 1.0), 0.0, 1.0);\n"
                        + "  return mix(1.0, uTrigLook.z, w);\n"
                        + "}");
                s = s.replace("return half4(outsideCol * uAlpha);", "return half4(outsideCol * (uAlpha * trigCover(local)));");
                s = s.replace("return half4((fg + col * (1.0 - fg.a)) * uAlpha);", "return half4((fg + col * (1.0 - fg.a)) * (uAlpha * trigCover(local)));");
                if (s.split("trigCover\\(local\\)", -1).length != 3) {
                    throw new IllegalStateException("rest glass returns changed");
                }
                source = s;
            }
            return new RuntimeShader(source);
        } catch (Throwable e) {
            broken = true;
            FileLog.e(e);
            return null;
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

    // ------------------------------------------------------------------ public hooks

    /** True while this window's opening or closing is played by the gooey motion. */
    public static boolean isRunning(@Nullable PopupWindow window) {
        try {
            return window != null && running.containsKey(window);
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * ActionBarPopupWindow.dismiss(animated): plays the opening backwards and then runs
     * {@code dismissNow}. False when there is nothing to play (the caller dismisses as before).
     */
    public static boolean close(@Nullable PopupWindow window, @NonNull Runnable dismissNow) {
        try {
            final GlassPopupGooey g = window == null ? null : running.get(window);
            if (g == null) {
                return false;
            }
            return g.beginClose(dismissNow);
        } catch (Throwable e) {
            broken = true;
            FileLog.e(e);
            try {
                final GlassPopupGooey failed = running.remove(window);
                if (failed != null) failed.finish(true);
            } catch (Throwable ignore) {
            }
            return false;
        }
    }

    /** The window goes without a motion: drop everything. */
    public static void cancel(@Nullable PopupWindow window) {
        try {
            final GlassPopupGooey g = window == null ? null : running.remove(window);
            if (g != null) {
                g.finish(false);
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    /**
     * Starts the opening. Called from GlassPopup.onShow with the popup backgrounds and the
     * backdrop blurred once at show. False = not applicable (the caller keeps its own pop-in).
     */
    static boolean start(PopupWindow window, View anchor, ArrayList<GlassPopup.Background> backgrounds,
                         Bitmap blur, float blurScale) {
        if (Build.VERSION.SDK_INT < 33 || window == null || anchor == null || blur == null || backgrounds.isEmpty()) {
            return false;
        }
        // the motion follows its own switch only; which glass it wears follows the M3 menu switch (drawGlass)
        if (!NekoGlass.usesAdvancedGlass() || !LguiDebug.menuFlowOn() || broken) {
            return false;
        }
        final View root = anchor.getRootView();
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0 || !anchor.isAttachedToWindow()) {
            return false;
        }
        final int aw = anchor.getWidth(), ah = anchor.getHeight();
        if (aw < 2 || ah < 2 || (float) aw * ah > 0.4f * root.getWidth() * root.getHeight() || ah > 0.5f * root.getHeight()) {
            // no anchor of its own (shown at a location of a whole screen): the old pop-in
            return false;
        }
        // The popup surface: the largest glass background in the window.
        GlassPopup.Background panel = null;
        ActionBarPopupWindow.ActionBarPopupWindowLayout layout = null;
        float best = -1;
        for (GlassPopup.Background bg : backgrounds) {
            final View host = bg.host;
            if (!(host instanceof ActionBarPopupWindow.ActionBarPopupWindowLayout)) {
                continue;
            }
            final float area = (float) Math.max(1, host.getMeasuredWidth()) * Math.max(1, host.getMeasuredHeight());
            if (area > best) {
                best = area;
                panel = bg;
                layout = (ActionBarPopupWindow.ActionBarPopupWindowLayout) host;
            }
        }
        if (panel == null) {
            return false;
        }
        final GlassPopupGooey old = running.remove(window);
        if (old != null) {
            old.finish(false);
        }
        GlassPopupGooey g = null;
        try {
            g = new GlassPopupGooey(window, anchor, root, panel, layout, blur, blurScale);
            running.put(window, g);
            g.begin();
            return true;
        } catch (Throwable e) {
            // anything wrong: the old pop-in, and no gooey motion for the rest of this run
            broken = true;
            FileLog.e(e);
            running.remove(window);
            if (g != null) {
                try {
                    g.finish(true);
                } catch (Throwable ignore) {
                }
            }
            panel.gooeyHidden = false;
            return false;
        }
    }

    // ------------------------------------------------------------------ one popup

    private final PopupWindow window;
    private final View anchor;
    private final View root;
    private final GlassPopup.Background panel;
    private final ActionBarPopupWindow.ActionBarPopupWindowLayout layout;
    private final BitmapShader blurShader;
    private final float blurScale;
    private final float density = Math.max(0.1f, AndroidUtilities.density);

    private final Spring open = new Spring(), bridge = new Spring(), recoil = new Spring();
    private boolean pushed, snapped, wasJoined, joined;
    private float reveal, out;
    private int lastPlace = -1;
    /** Recorded frames of the opening: t, open, bridge, recoil, reveal, snapped. */
    private float[] rec = new float[6 * 256];
    private int recCount;
    private float recT;
    private float rewind = Float.NaN;
    private boolean closing;
    private Runnable dismissNow;
    private boolean glassOn;
    private boolean scheduled;
    private long lastFrame;
    private boolean finished;

    private final Overlay overlay = new Overlay();
    private RuntimeShader shader;
    private final Paint paint = new Paint();
    private final Matrix matrix = new Matrix();
    private final LguiRestGlass.Lens lens = new LguiRestGlass.Lens();
    private RenderNode node;
    private final PanelGlass.GooeyPainter m3Glass = new PanelGlass.GooeyPainter();
    private final int[] loc = new int[2];
    private final int[] rootLoc = new int[2];
    private final RectF a = new RectF(), c = new RectF(), area = new RectF();

    // the shape of this frame (root px)
    private float bodyCx, bodyCy, bodyHx, bodyHy;
    private float blobCx, blobCy, blobHx, blobHy, blobR, blobK, neckW, fadeAmount;
    private boolean hasBlob;
    private final GlassMenuMotion grow;
    private final View growIcon;
    private final float growIconAlpha;
    private final GlassMenuMotion.SoftFocus growIconFocus;
    private final RectF growRect = new RectF(), growClip = new RectF();
    private float layoutX, layoutY;
    private boolean growStarted;

    private GlassPopupGooey(PopupWindow window, View anchor, View root, GlassPopup.Background panel,
                            ActionBarPopupWindow.ActionBarPopupWindowLayout layout, Bitmap blur, float blurScale) {
        this.window = window;
        this.anchor = anchor;
        this.root = root;
        this.panel = panel;
        this.layout = layout;
        this.blurShader = new BitmapShader(blur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        this.blurScale = blurScale;
        final ActionBarPopupWindow popup = window instanceof ActionBarPopupWindow ? (ActionBarPopupWindow) window : null;
        grow = popup != null && popup.nekoGlassMenu ? new GlassMenuMotion() : null;
        growIcon = grow != null ? popup.nekoGlassMenuIcon : null;
        growIconAlpha = growIcon != null ? growIcon.getAlpha() : 1f;
        growIconFocus = growIcon != null ? new GlassMenuMotion.SoftFocus() : null;
    }

    private final View.OnAttachStateChangeListener growDetach = new View.OnAttachStateChangeListener() {
        @Override public void onViewAttachedToWindow(View v) {}
        @Override public void onViewDetachedFromWindow(View v) {
            if (running.get(window) == GlassPopupGooey.this) running.remove(window);
            finish(true);
        }
    };

    private final Choreographer.FrameCallback frame = nanos -> {
        try {
            doFrame(nanos);
        } catch (Throwable e) {
            fail(e);
        }
    };

    /** Something broke mid-motion: the plain popup (and its pending dismiss), no gooey for the rest of this run. */
    private void fail(Throwable e) {
        broken = true;
        try {
            FileLog.e(e);
        } catch (Throwable ignore) {
        }
        try {
            running.remove(window);
        } catch (Throwable ignore) {
        }
        try {
            finish(true);
        } catch (Throwable ignore) {
        }
        final Runnable r = dismissNow;
        dismissNow = null;
        if (closing && r != null) {
            try {
                r.run();
            } catch (Throwable ignore) {
            }
        }
    }

    private void begin() {
        panel.gooeyHidden = true;
        layout.invalidate();
        if (grow == null) applyItems(0f, 1f);
        else {
            layout.setNekoMenuFrame(null, 0f, 0f, 1f, 0f, 0f);
            layout.addOnAttachStateChangeListener(growDetach);
        }
        showOverlay(true);
        schedule();
    }

    private void schedule() {
        if (!scheduled && !finished) {
            scheduled = true;
            Choreographer.getInstance().postFrameCallback(frame);
        }
    }

    private void showOverlay(boolean on) {
        if (on == glassOn) {
            return;
        }
        glassOn = on;
        try {
            if (on) {
                overlay.setBounds(0, 0, root.getWidth(), root.getHeight());
                root.getOverlay().add(overlay);
            } else {
                root.getOverlay().remove(overlay);
                node = null;
            }
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    private boolean dimmed() {
        try {
            final View container = window.getContentView() == null ? null : window.getContentView().getRootView();
            if (container != null && container.getLayoutParams() instanceof WindowManager.LayoutParams) {
                return (((WindowManager.LayoutParams) container.getLayoutParams()).flags & WindowManager.LayoutParams.FLAG_DIM_BEHIND) != 0;
            }
        } catch (Throwable ignore) {
        }
        return false;
    }

    private void doFrame(long nanos) {
        scheduled = false;
        if (finished) {
            return;
        }
        float dt = lastFrame == 0 ? 1f / 60f : Math.min((nanos - lastFrame) / 1e9f, 1f / 30f);
        lastFrame = nanos;
        if (!window.isShowing() || !anchor.isAttachedToWindow() || !measure()) {
            if (closing) {
                finishClose();
            } else {
                running.remove(window);
                finish(true);
            }
            return;
        }
        if (!closing && (grow != null ? !growStarted : recCount == 0) && dimmed()) {
            // a dimmed popup (dimBehind) would dim the glass under it: keep the old pop-in
            running.remove(window);
            finish(true);
            GlassPopup.jellyIn(layout);
            return;
        }
        boolean more;
        if (grow != null) {
            more = advanceGrow(dt);
        } else if (closing) {
            more = advanceClose(dt * QUICK_CLOSE);
        } else {
            more = advanceOpen(dt * QUICK_OPEN);
        }
        if (finished) {
            return;
        }
        if (glassOn) {
            overlay.invalidateSelf();
        }
        if (more) {
            schedule();
        }
        // else settled: the popup's own rest glass carries on and nothing more is scheduled; the
        // recorded opening is kept for the close.
    }

    /** The control and the surface, in root px. False when the popup has no size yet. */
    private boolean measure() {
        root.getLocationOnScreen(rootLoc);
        anchor.getLocationOnScreen(loc);
        a.set(loc[0] - rootLoc[0], loc[1] - rootLoc[1], loc[0] - rootLoc[0] + anchor.getWidth(), loc[1] - rootLoc[1] + anchor.getHeight());
        if (layout.getWidth() <= 0 || layout.getHeight() <= 0) {
            return recCount == 0 && !closing; // not laid out yet: wait
        }
        layout.getLocationOnScreen(loc);
        final android.graphics.Rect b = panel.getBounds();
        final android.graphics.Rect p = panel.padding;
        if (grow == null && b.width() > p.left + p.right + 1 && b.height() > p.top + p.bottom + 1) {
            c.set(b.left + p.left, b.top + p.top, b.right - p.right, b.bottom - p.bottom);
        } else {
            c.set(p.left, p.top, layout.getWidth() - p.right, layout.getHeight() - p.bottom);
        }
        layoutX = loc[0] - rootLoc[0];
        layoutY = loc[1] - rootLoc[1];
        c.offset(layoutX, layoutY);
        return true;
    }

    private boolean live() {
        return c.width() > 1 && c.height() > 1;
    }

    private boolean advanceGrow(float dt) {
        if (!live()) return true;
        growStarted = true;
        final float scale = android.animation.ValueAnimator.getDurationScale();
        final boolean moving = scale > 0f && grow.step(!closing, Math.min(dt / scale, 1f / 30f));
        if (!moving) {
            if (closing) {
                finishClose();
            } else {
                grow.reset(true);
                clearGrowContent(false);
                if (growIcon != null) {
                    growIcon.setAlpha(0f);
                    growIconFocus.set(growIcon, 0f);
                }
                panel.gooeyHidden = false;
                layout.invalidate();
                showOverlay(false);
            }
            return false;
        }
        applyGrowFrame();
        return true;
    }

    private void applyGrowFrame() {
        final float panelRadius = AndroidUtilities.dp(GlassPopup.RADIUS_DP);
        grow.shape(a, c, panelRadius, growRect);
        blobCx = growRect.centerX();
        blobCy = growRect.centerY();
        blobHx = growRect.width() / 2f;
        blobHy = growRect.height() / 2f;
        blobR = grow.radius;
        hasBlob = true;
        growClip.set(growRect);
        growClip.offset(-layoutX, -layoutY);
        layout.setNekoMenuFrame(growClip, blobR, grow.listAlpha, grow.listZoom(),
                (grow.alongY ? c.centerX() : grow.forward ? c.left : c.right) - layoutX,
                (grow.alongY ? grow.forward ? c.top : c.bottom : c.centerY()) - layoutY,
                grow.contentBlurDp());
        if (growIcon != null) {
            final float alpha = grow.iconAlpha();
            growIcon.setAlpha(growIconAlpha * alpha);
            growIconFocus.set(growIcon, alpha > 0f ? 3f * (1f - alpha) : 0f);
        }
    }

    private void clearGrowContent(boolean restoreIcon) {
        layout.setNekoMenuFrame(null, 0f, 1f, 1f, 0f, 0f);
        if (restoreIcon && growIcon != null) {
            growIcon.setAlpha(growIconAlpha);
            growIconFocus.set(growIcon, 0f);
        }
    }

    // ---- glass-popup.tsx `advance` (the stretch branch) ----
    private boolean advanceOpen(float dt) {
        if (!live()) {
            return true;
        }
        final float goal = 1f;
        final float weight = Math.max(WEIGHT, 0.1f);
        final float kick = KICK / weight;
        final boolean m1 = stepSpring(open, goal, OPEN_SPEED, OPEN_DAMPING, dt);
        final boolean attached = open.x < DETACH_AT;
        final boolean m2 = attached
                ? stepSpring(bridge, 1f, ATTACH_OMEGA, ATTACH_ZETA, dt)
                : snapped ? stepSpring(bridge, 0f, LET_GO_OMEGA, LET_GO_ZETA, dt) : stepSpring(bridge, 0f, SNAP_SPEED, 1f, dt);
        // Jolts: the panel pushing out, the neck snapping.
        if (!pushed && open.x > 0.02f) {
            pushed = true;
            recoil.v += kick * 0.5f;
        }
        if (wasJoined && !joined && !snapped) {
            snapped = true;
            recoil.v += kick;
        }
        wasJoined = joined;
        boolean m3 = stepSpring(recoil, 0f, RECOIL_SPEED / (float) Math.sqrt(weight), Math.min(RECOIL_DAMPING, 0.999f), dt);
        if (m3 && Math.abs(recoil.x) < 0.006f && Math.abs(recoil.v) < 0.02f) {
            recoil.x = recoil.v = 0;
            m3 = false;
        }
        // stepItems(goal = 1): the list is out, options come in once the panel is ITEMS_AT open
        out = 1f;
        if (open.x > ITEMS_AT) {
            reveal = Math.min(reveal + dt, 99f);
        }
        final int count = placeCount();
        final float revealEnd = itemRevealEnd(count);
        applyItems(Math.min(reveal, revealEnd), out);
        final boolean m4 = reveal < revealEnd;
        shapeNow();
        recT += dt;
        record();
        // The glass is at rest (glass-popup.tsx `rested`): the popup's own glass takes over.
        final boolean glassRested = open.x >= 0.995f && bridge.x <= 0.02f;
        if (glassRested && glassOn) {
            panel.gooeyHidden = false;
            layout.invalidate();
            showOverlay(false);
        }
        // (The slow recoil only moves the control, which has gone by now: it does not keep frames coming.)
        return (m1 || m2 || m4) || !glassRested;
    }

    private void record() {
        if (recCount >= 1500) {
            return;
        }
        if ((recCount + 1) * 6 > rec.length) {
            final float[] n = new float[rec.length * 2];
            System.arraycopy(rec, 0, n, 0, rec.length);
            rec = n;
        }
        final int i = recCount * 6;
        rec[i] = recT;
        rec[i + 1] = open.x;
        rec[i + 2] = bridge.x;
        rec[i + 3] = recoil.x;
        rec[i + 4] = reveal;
        rec[i + 5] = snapped ? 1f : 0f;
        recCount++;
    }

    private boolean beginClose(Runnable dismissNow) {
        if (closing) {
            return true;
        }
        if (grow != null) {
            if (!growStarted || !measure() || !live()) {
                running.remove(window);
                finish(true);
                return false;
            }
            this.dismissNow = dismissNow;
            closing = true;
            panel.gooeyHidden = true;
            lastFrame = 0;
            applyGrowFrame();
            showOverlay(true);
            schedule();
            return true;
        }
        if (recCount < 2 || open.x <= 0.004f) {
            running.remove(window);
            finish(false);
            return false;
        }
        this.dismissNow = dismissNow;
        closing = true;
        // Skip the settled tail, where nothing visible is left to undo.
        final float shown = itemRevealEnd(Math.max(lastPlace, placeCount()));
        int i = recCount - 1;
        while (i > 0 && rec[i * 6 + 1] >= 0.995f && rec[i * 6 + 2] <= 0.02f && rec[i * 6 + 4] >= shown) {
            i--;
        }
        rewind = rec[Math.min(i + 1, recCount - 1) * 6];
        panel.gooeyHidden = true;
        layout.invalidate();
        lastFrame = 0;
        measure();
        shapeNow();
        showOverlay(true);
        schedule();
        return true;
    }

    private boolean advanceClose(float dt) {
        rewind -= dt * (CLOSE_SPEED / Math.max(OPEN_SPEED, 0.1f));
        if (rewind <= 0 || recCount < 2) {
            finishClose();
            return false;
        }
        int j = recCount - 2;
        while (j > 0 && rec[j * 6] > rewind) {
            j--;
        }
        final int f0 = j * 6, f1 = (j + 1) * 6;
        final float u = clamp((rewind - rec[f0]) / Math.max(rec[f1] - rec[f0], 1e-4f));
        open.x = lerp(rec[f0 + 1], rec[f1 + 1], u);
        bridge.x = lerp(rec[f0 + 2], rec[f1 + 2], u);
        recoil.x = lerp(rec[f0 + 3], rec[f1 + 3], u);
        open.v = bridge.v = recoil.v = 0;
        snapped = rec[f0 + 5] > 0.5f;
        // Rewinding: the list is wherever it was at that moment of the opening, and fades ahead of the glass.
        reveal = lerp(rec[f0 + 4], rec[f1 + 4], u);
        out = Math.max(0f, out - dt / LIST_OUT);
        applyItems(Math.min(reveal, itemRevealEnd(placeCount())), out);
        if (live()) {
            shapeNow();
        }
        wasJoined = joined;
        return true;
    }

    private void finishClose() {
        running.remove(window);
        final Runnable r = dismissNow;
        dismissNow = null;
        finish(false);
        if (r != null) {
            try {
                r.run();
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    /** Ends this motion: the overlay goes, the popup's own glass and options are as at rest. */
    private void finish(boolean restore) {
        if (finished) {
            return;
        }
        finished = true;
        if (scheduled) {
            Choreographer.getInstance().removeFrameCallback(frame);
            scheduled = false;
        }
        showOverlay(false);
        if (grow != null) {
            layout.removeOnAttachStateChangeListener(growDetach);
            clearGrowContent(true);
            panel.gooeyHidden = false;
        }
        if (restore) {
            panel.gooeyHidden = false;
            if (grow == null) applyItems(99f, 1f);
            layout.invalidate();
        }
    }

    // ---- the options (CSS of glass-popup.tsx: --glass-items / --glass-i / --glass-out) ----

    private int placeCount() {
        int n = 0;
        for (int i = 0, count = layout.getItemsCount(); i < count; i++) {
            final View child = layout.getItemAt(i);
            if (child != null && child.getVisibility() == View.VISIBLE && !(child instanceof ActionBarPopupWindow.GapView)) {
                n++;
            }
        }
        lastPlace = Math.max(lastPlace, n);
        return n;
    }

    private void applyItems(float items, float listOut) {
        int place = 0;
        final float fade = Math.max(ITEMS_FADE, 0.01f);
        final float rise = ITEM_RISE * density;
        for (int i = 0, count = layout.getItemsCount(); i < count; i++) {
            final View child = layout.getItemAt(i);
            if (child == null) {
                continue;
            }
            final float base = child.isEnabled() ? 1f : 0.5f;
            if (child instanceof ActionBarPopupWindow.GapView) {
                child.setAlpha(listOut);
                continue;
            }
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            final float in = clamp((items - Math.min(place, LAST_STAGGERED_PLACE) * ITEMS_GAP) / fade);
            child.setAlpha(base * in * listOut);
            child.setTranslationY((1f - in) * rise);
            place++;
        }
    }

    // ---- glass-popup.tsx `shape()` (the stretch: no morph, no grow) ----
    private void shapeNow() {
        final float px = density; // CSS px → device px
        final float b = clamp(bridge.x, 0f, 1.1f);
        final float thrown = Math.round(recoil.x * 128f) / 128f;
        final float rc = thrown;
        final int dir = c.top < a.top ? -1 : 1;
        final float hold = b * smooth(0f, 0.6f, clamp(open.x));
        bodyCx = a.centerX();
        bodyCy = a.centerY() + dir * (TRIGGER_SAG * hold - TRIGGER_JOLT * rc) * px;
        bodyHx = a.width() / 2f + (-1.5f * hold + 3.2f * rc) * px;
        bodyHy = a.height() / 2f + (hold - 2f * rc) * px;
        final float y = clamp(open.x, -0.04f, 1.08f);
        final float t = clamp(y);
        final float edge = dir < 0 ? a.top : a.bottom;
        final float panelNear = dir < 0 ? c.bottom : c.top;
        final float panelFar = dir < 0 ? c.top : c.bottom;
        final float jolt = dir * PANEL_JOLT * rc * smooth(0f, 0.35f, t) * px;
        final float near = lerp(edge - dir * 6f * px, panelNear - dir * NECK_PULL * b * px, smooth(0f, NEAR_EDGE, t)) + jolt;
        final float far = lerp(edge - dir * px, panelFar, y) + jolt * 0.5f;
        final float hx = lerp(a.width() * 0.3f, c.width() / 2f, y) * (1f - 0.012f * rc);
        final float hy = Math.max(Math.abs(far - near) / 2f, 0.5f);
        final float small = 1f - smooth(2f, 2.4f, a.width() / a.height());
        final float k = Math.max(lerp(NECK_SOFTNESS, SMALL_NECK_SOFTNESS, small) * b * smooth(0f, 90f, dir * (far - edge) / px), 0.05f) * px;
        // Two facing edges stay bridged while the softness is over twice the gap between them.
        joined = k > 2f * Math.max(dir * (near - (bodyCy + dir * bodyHy)), 0f);
        blobCx = lerp(bodyCx, c.centerX(), t);
        blobCy = (near + far) / 2f;
        blobHx = hx;
        blobHy = hy;
        final float panelRadius = Math.min(AndroidUtilities.dp(GlassPopup.RADIUS_DP), Math.min(c.width(), c.height()) / 2f);
        blobR = Math.min(Math.min(lerp(panelRadius, panelRadius * 1.8f, b), hx), hy);
        blobK = k;
        neckW = Math.max(a.width() * lerp(0.2f, 0.6f, clamp(b)), small * a.height() * lerp(SMALL_NECK, SMALL_NECK_WIDE, clamp(b)));
        fadeAmount = clamp(SMALL_EDGE_FADE) * small;
        hasBlob = true;
    }

    // ---- drawing (only while the motion runs) ----

    private void drawGlass(Canvas canvas) {
        if (!hasBlob || finished) {
            return;
        }
        if (!canvas.isHardwareAccelerated()) {
            fail();
            return;
        }
        try {
            final float pad = PAD * density;
            area.set(Math.min(Math.min(a.left, c.left), blobCx - blobHx) - pad,
                    Math.min(Math.min(a.top, c.top), blobCy - blobHy) - pad,
                    Math.max(Math.max(a.right, c.right), blobCx + blobHx) + pad,
                    Math.max(Math.max(a.bottom, c.bottom), blobCy + blobHy) + PAD_BOTTOM * density);
            area.left = (float) Math.floor(Math.max(area.left, 0));
            area.top = (float) Math.floor(Math.max(area.top, 0));
            area.right = (float) Math.ceil(Math.min(area.right, root.getWidth()));
            area.bottom = (float) Math.ceil(Math.min(area.bottom, root.getHeight()));
            if (area.width() < 2 || area.height() < 2) {
                return;
            }
            // M3 menus flow in the same material they rest in, so nothing changes when the popup takes over
            if (panel.snapshot != null && PanelGlass.on(LguiDebug.KEY_M3_MENU) && drawM3(canvas)) {
                return;
            }
            if (shader == null) {
                shader = grow != null ? LguiRestGlass.create() : createShader();
                if (shader == null) {
                    fail();
                    return;
                }
            }
            // at most 1 px per dp
            final float s = Math.min(1f, 1f / density);
            final int w = Math.max(1, (int) Math.ceil(area.width() * s));
            final int h = Math.max(1, (int) Math.ceil(area.height() * s));
            final int base = panel.color | 0xFF000000;
            final boolean dark = NekoGlass.isDark(base);
            final LguiRestGlass.Lens m = lens.reset();
            m.restGlass(c.height() * s, Math.min(AndroidUtilities.dp(GlassPopup.RADIUS_DP), Math.min(c.width(), c.height()) / 2f) * s,
                    NekoGlass.fillAlpha(dark ? 0.62f : 0.66f));
            m.density = density * s;
            m.originX = 0;
            m.originY = 0;
            m.canvasW = w;
            m.canvasH = h;
            m.cx = (blobCx - area.left) * s;
            m.cy = (blobCy - area.top) * s;
            m.hx = Math.max(blobHx * s, 0.5f);
            m.hy = Math.max(blobHy * s, 0.5f);
            m.radius = blobR * s;
            m.color = base;
            m.surface = base;
            m.alpha = 1f;
            LguiRestGlass.apply(shader, m);
            matrix.setScale(blurScale * s, blurScale * s);
            matrix.postTranslate(-area.left * s, -area.top * s);
            blurShader.setLocalMatrix(matrix);
            LguiRestGlass.setInputs(shader, blurShader, null, false);
            final float unit = Math.max(1e-3f, m.unitPx);
            final float cover = clamp(bridge.x);
            if (grow == null && cover > 0.002f) {
                f(shader, "uTrig", (bodyCx - blobCx) * s / unit, (bodyCy - blobCy) * s / unit, Math.max(bodyHx, 0.5f) * s / unit, Math.max(bodyHy, 0.5f) * s / unit);
                f(shader, "uTrigLook", Math.min(bodyHx, bodyHy) * s / unit, blobK * s / unit, cover);
                f(shader, "uTrigNeck", neckW * s / unit, fadeAmount, SMALL_EDGE_REACH);
            } else if (grow == null) {
                // the control's glass has gone: the surface alone
                f(shader, "uTrig", 0f, 0f, 1f, 1f);
                f(shader, "uTrigLook", 0f, 0f, 0f);
                f(shader, "uTrigNeck", 0f, 0f, 0f);
            }
            paint.setShader(shader);
            if (node == null) {
                node = new RenderNode("nekoGooeyPopup");
                node.setUseCompositingLayer(true, null);
            }
            node.setPosition(0, 0, w, h);
            final android.graphics.RecordingCanvas rc = node.beginRecording(w, h);
            try {
                rc.drawRect(0, 0, w, h, paint);
            } finally {
                node.endRecording();
            }
            canvas.save();
            canvas.translate(area.left, area.top);
            canvas.scale(1f / s, 1f / s);
            canvas.drawRenderNode(node);
            canvas.restore();
        } catch (Throwable e) {
            FileLog.e(e);
            fail();
        }
    }

    /** The same blob in the M3 material, at full resolution over the picture the popup rests on. */
    private boolean drawM3(Canvas canvas) {
        final float cover = clamp(bridge.x);
        if (grow != null) {
            final float d = AndroidUtilities.density;
            final float melt = grow.meltDp(a.height() / d) * d;
            final float bridge = melt > .05f ? 1f : 0f;
            return m3Glass.draw(canvas, area, blobCx, blobCy, blobHx, blobHy, blobR,
                    a.centerX(), a.centerY(), a.width() / 2f, a.height() / 2f,
                    melt, bridge * grow.iconAlpha(), 0f, 0f, 0f,
                    panel.snapshot, rootLoc[0], rootLoc[1], panel.color | 0xFF000000, grow.frost());
        }
        return m3Glass.draw(canvas, area, blobCx, blobCy, Math.max(blobHx, 0.5f), Math.max(blobHy, 0.5f), blobR,
                bodyCx, bodyCy, Math.max(bodyHx, 0.5f), Math.max(bodyHy, 0.5f),
                cover > 0.002f ? blobK : 0f, cover, neckW, fadeAmount, SMALL_EDGE_REACH,
                panel.snapshot, rootLoc[0], rootLoc[1], panel.color | 0xFF000000);
    }

    private void fail() {
        broken = true;
        AndroidUtilities.runOnUIThread(() -> {
            if (closing) {
                finishClose();
            } else {
                running.remove(window);
                finish(true);
            }
        });
    }

    private final class Overlay extends Drawable {
        @Override
        public void draw(@NonNull Canvas canvas) {
            try {
                drawGlass(canvas);
            } catch (Throwable e) {
                AndroidUtilities.runOnUIThread(() -> fail(e));
            }
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
