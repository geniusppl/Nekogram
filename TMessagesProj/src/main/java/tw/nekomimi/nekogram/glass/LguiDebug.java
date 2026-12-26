package tw.nekomimi.nekogram.glass;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.view.FrameMetrics;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

/**
 * smart-34 diagnostic build: switches that replace one Liquid Glass UI element with a flat fill,
 * cheap per-second counters of the heavy glass work, and a tiny HUD over the main tabs.
 * Everything here only matters while the glass style is Liquid Glass UI.
 */
public final class LguiDebug {

    private LguiDebug() {
    }

    // ---- switches (default ON = normal behaviour) ----
    public static final String KEY_BAR = "nekoDbgLguiBar";
    public static final String KEY_TABS = "nekoDbgLguiTabs";
    public static final String KEY_CARD_SHADOW = "nekoDbgLguiCardShadow";
    public static final String KEY_OTHER = "nekoDbgLguiOther";
    public static final String KEY_HUD = "nekoDbgLguiHud";
    /** smart-35: GlassSelect's open/close motion (gooey stretch) on popup menus. */
    public static final String KEY_MENU_FLOW = "nekoDbgLguiMenuFlow";

    public static boolean bar = true, tabs = true, cardShadow = true, other = true, hud = true, menuFlow = true;
    private static boolean loaded;

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences("nekoconfig", Activity.MODE_PRIVATE);
    }

    public static void load() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            final SharedPreferences p = prefs();
            bar = p.getBoolean(KEY_BAR, true);
            tabs = p.getBoolean(KEY_TABS, true);
            cardShadow = p.getBoolean(KEY_CARD_SHADOW, true);
            other = p.getBoolean(KEY_OTHER, true);
            hud = p.getBoolean(KEY_HUD, true);
            menuFlow = p.getBoolean(KEY_MENU_FLOW, true);
        } catch (Throwable ignore) {
        }
    }

    // ---- startup crash guard (smart-36) ----
    private static final String BOOT_FLAG = "neko_glass_boot.flag";
    private static final String KEY_BOOT_CRASHES = "nekoDbgBootCrashes";
    private static boolean bootCleared;

    private static java.io.File bootFile(Context c) {
        return new java.io.File(c.getFilesDir(), BOOT_FLAG);
    }

    /**
     * Application start: if the previous launch never reached 5 s after its first frame with the
     * glass on, the debug HUD and the gooey menus are switched off; after a second such launch in a
     * row the glass master switch is turned off too. Then the flag for this launch is written.
     */
    public static void bootStart(Context c) {
        try {
            if (c == null) {
                return;
            }
            final SharedPreferences p = c.getSharedPreferences("nekoconfig", Activity.MODE_PRIVATE);
            final java.io.File f = bootFile(c);
            if (f.exists() && p.getBoolean("nekoLiquidGlass", false)) {
                final int crashes = p.getInt(KEY_BOOT_CRASHES, 0) + 1;
                final SharedPreferences.Editor e = p.edit()
                        .putInt(KEY_BOOT_CRASHES, crashes)
                        .putBoolean(KEY_HUD, false)
                        .putBoolean(KEY_MENU_FLOW, false);
                if (crashes >= 2) {
                    e.putBoolean("nekoLiquidGlass", false);
                }
                e.commit();
                hud = false;
                menuFlow = false;
            }
            if (!f.exists()) {
                f.createNewFile();
            }
        } catch (Throwable ignore) {
        }
    }

    /** First frame of the launch activity drawn: clear the launch flag 5 s later. */
    public static void bootFirstFrame(View decor) {
        if (bootCleared || decor == null) {
            return;
        }
        bootCleared = true;
        try {
            decor.post(() -> AndroidUtilities.runOnUIThread(() -> {
                try {
                    final Context c = ApplicationLoader.applicationContext;
                    bootFile(c).delete();
                    final SharedPreferences p = c.getSharedPreferences("nekoconfig", Activity.MODE_PRIVATE);
                    if (p.getInt(KEY_BOOT_CRASHES, 0) != 0) {
                        p.edit().putInt(KEY_BOOT_CRASHES, 0).apply();
                    }
                } catch (Throwable ignore) {
                }
            }, 5000));
        } catch (Throwable ignore) {
        }
    }

    public static boolean menuFlowOn() {
        load();
        return menuFlow;
    }

    public static boolean get(String key) {
        load();
        switch (key) {
            case KEY_BAR: return bar;
            case KEY_TABS: return tabs;
            case KEY_CARD_SHADOW: return cardShadow;
            case KEY_OTHER: return other;
            case KEY_MENU_FLOW: return menuFlow;
            default: return hud;
        }
    }

    public static boolean toggle(String key) {
        load();
        final boolean v = !get(key);
        switch (key) {
            case KEY_BAR: bar = v; break;
            case KEY_TABS: tabs = v; break;
            case KEY_CARD_SHADOW: cardShadow = v; break;
            case KEY_OTHER: other = v; break;
            case KEY_MENU_FLOW: menuFlow = v; break;
            default: hud = v; break;
        }
        try {
            prefs().edit().putBoolean(key, v).apply();
        } catch (Throwable ignore) {
        }
        return v;
    }

    private static boolean lgui() {
        return NekoGlass.isLguiStyle();
    }

    /** The bottom tab bar's glass is replaced by a flat fill. */
    public static boolean flatBar() {
        load();
        return !bar && lgui();
    }

    /** The folder tabs' glass is replaced by a flat fill. */
    public static boolean flatTabs() {
        load();
        return !tabs && lgui();
    }

    /** No chat card shadow at all (baked or live). */
    public static boolean noCardShadow() {
        load();
        return !cardShadow && lgui();
    }

    /** Title bar / search / input glass (LguiRestGlass on BlurredBackgroundDrawable) replaced by a flat fill. */
    public static boolean flatOther() {
        load();
        return !other && lgui();
    }

    public static boolean hudOn() {
        load();
        return hud && lgui();
    }

    /** A flat semi-transparent version of a glass tint. */
    public static int flatColor(int tint) {
        final int a = Math.max(0xB0, Color.alpha(tint));
        return (tint & 0x00FFFFFF) | (a << 24);
    }

    // ---- counters (UI thread; a lost increment does not matter) ----
    public static int capBar;      // LguiBackdrop heavy captures (async request + sync snapshot)
    public static int shNew;       // smart-42: RuntimeShader compiles + label bitmaps allocated
    public static int fxNew;       // smart-42: LGUI RenderEffects created
    public static int shader;      // LguiGlass.apply + LguiTabLens.draw (full LGUI shader set up / drawn)
    public static int rest;        // LguiRestGlass.apply
    public static int cardBake;    // GlassDialogCards shadow bitmap rebuilds
    public static int cardLive;    // GlassDialogCards live shadow fallbacks
    public static int fragCap;     // BaseFragmentSimpleGlass captures
    public static int engInv;      // GlassEngine.invalidate()
    public static int engInvDraw;  // GlassEngine.invalidateOnDraw()
    public static int trigReal;    // smart-37: GlassEngine real LGUI triggers (scroll/theme/bar moved)
    public static int trigSoft;    // smart-37: GlassEngine soft LGUI triggers (content / other glass moved)
    public static int barRecord;   // BlurredBackgroundDrawable (LGUI bar) records

    // ---- smart-38: per-component timings (ms avg/max over the last second) ----
    public static final int T_TAB_REC = 0, T_TAB_SHOT = 1, T_TAB_DRAW = 2, T_LENS = 3,
        T_BAR_REC = 4, T_BAR_SHOT = 5, T_BAR_DRAW = 6, T_TABS_VIEW = 7, T_COUNT = 8;
    private static final long[] tSum = new long[T_COUNT], tMax = new long[T_COUNT];
    private static final int[] tCnt = new int[T_COUNT];
    /** Frame metrics of the last second (ms): total max, gpu avg/max (API 31+). */
    private static volatile long fmTotalMax, fmGpuSum, fmGpuMax;
    private static volatile int fmGpuCnt;
    public static int tabKeep;     // smart-38: tabs track pictures kept (not retaken) while the page moves

    /** Adds one timing (System.nanoTime() delta) to a slot. */
    public static void time(int slot, long ns) {
        if (slot < 0 || slot >= T_COUNT || ns < 0) {
            return;
        }
        tSum[slot] += ns;
        tCnt[slot]++;
        if (ns > tMax[slot]) {
            tMax[slot] = ns;
        }
    }

    private static String tm(int slot) {
        final int c = tCnt[slot];
        if (c == 0) {
            return "-";
        }
        return Math.round(tSum[slot] / 1e6 / c) + "/" + Math.round(tMax[slot] / 1e6);
    }

    private static void resetTimes() {
        for (int i = 0; i < T_COUNT; i++) {
            tSum[i] = 0;
            tMax[i] = 0;
            tCnt[i] = 0;
        }
        fmTotalMax = 0;
        fmGpuSum = 0;
        fmGpuMax = 0;
        fmGpuCnt = 0;
    }

    @SuppressLint("ViewConstructor")
    public static final class Hud extends View {
        private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bg = new Paint();
        private final String[] lines = new String[8];
        private volatile int frames, slow;
        private int drawsSinceTick;
        private long lastDrawAt;
        private int slowDraw;
        private HandlerThread metricsThread;
        private Window.OnFrameMetricsAvailableListener metricsListener;
        private Window window;
        private boolean metrics;
        private final ViewTreeObserver.OnDrawListener drawListener = () -> {
            drawsSinceTick++;
            final long now = SystemClock.uptimeMillis();
            if (lastDrawAt != 0 && now - lastDrawAt > 32 && now - lastDrawAt < 1000) {
                slowDraw++;
            }
            lastDrawAt = now;
        };
        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                try {
                    update();
                } catch (Throwable ignore) {
                }
                postDelayed(this, 1000);
            }
        };

        public Hud(Context context) {
            super(context);
            text.setColor(0xFF00FF66);
            text.setTypeface(Typeface.MONOSPACE);
            text.setTextSize(AndroidUtilities.dp(8));
            bg.setColor(0x99000000);
            lines[0] = "LGUI debug";
            for (int i = 1; i < lines.length; i++) {
                lines[i] = "";
            }
            setClickable(false);
            setFocusable(false);
        }

        private void update() {
            final int f, s;
            if (metrics) {
                f = frames;
                s = slow;
                frames = 0;
                slow = 0;
            } else {
                f = drawsSinceTick;
                s = slowDraw;
            }
            drawsSinceTick = 0;
            slowDraw = 0;
            lines[0] = "fps " + f + " slow>32 " + s + (metrics ? "" : " (draw)");
            lines[1] = "barCap " + capBar + " barRec " + barRecord + " shader " + shader;
            lines[2] = "rest " + rest + " cardBake " + cardBake + " cardLive " + cardLive;
            lines[3] = "fragCap " + fragCap + " inv " + engInv + " invDraw " + engInvDraw + " trig " + trigReal + "/" + trigSoft + " shNew " + shNew + " fx " + fxNew;
            final int gc = fmGpuCnt;
            lines[4] = "frame max " + Math.round(fmTotalMax / 1e6) + " gpu " + (gc == 0 ? "-" : Math.round(fmGpuSum / 1e6 / gc) + "/" + Math.round(fmGpuMax / 1e6)) + " tabKeep " + tabKeep;
            lines[5] = "tabRec " + tm(T_TAB_REC) + " tabLive " + tm(T_TAB_SHOT) + " tabDraw " + tm(T_TAB_DRAW);
            lines[6] = "barRec " + tm(T_BAR_REC) + " barLive " + tm(T_BAR_SHOT) + " barDraw " + tm(T_BAR_DRAW);
            lines[7] = "lens " + tm(T_LENS) + " tabsView " + tm(T_TABS_VIEW) + " | bar" + (bar ? 1 : 0) + " tabs" + (tabs ? 1 : 0) + " shadow" + (cardShadow ? 1 : 0) + " other" + (other ? 1 : 0);
            shNew = fxNew = capBar = shader = rest = cardBake = cardLive = fragCap = engInv = engInvDraw = barRecord = trigReal = trigSoft = tabKeep = 0;
            resetTimes();
            invalidate();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final Paint.FontMetrics fm = text.getFontMetrics();
            final float lh = fm.descent - fm.ascent;
            setMeasuredDimension(AndroidUtilities.dp(270), (int) Math.ceil(lh * lines.length + AndroidUtilities.dp(4)));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            try {
                drawHud(canvas);
            } catch (Throwable ignore) {
            }
        }

        private void drawHud(Canvas canvas) {
            canvas.drawRect(0, 0, getWidth(), getHeight(), bg);
            final Paint.FontMetrics fm = text.getFontMetrics();
            final float lh = fm.descent - fm.ascent;
            float y = AndroidUtilities.dp(2) - fm.ascent;
            for (String l : lines) {
                canvas.drawText(l, AndroidUtilities.dp(3), y, text);
                y += lh;
            }
        }

        private boolean attached, hooked;
        private final Runnable hook = this::hookMetrics;

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            attached = true;
            metrics = false;
            // registered after the window is attached and drawn once, never from inside a traversal/draw
            removeCallbacks(hook);
            postDelayed(hook, 500);
        }

        private void hookMetrics() {
            if (!attached || hooked) {
                return;
            }
            hooked = true;
            try {
                final Context ctx = getContext();
                final Activity activity = ctx instanceof Activity ? (Activity) ctx : AndroidUtilities.findActivity(ctx);
                if (activity != null && Build.VERSION.SDK_INT >= 26 && isHardwareAccelerated()
                        && activity.getWindow() != null && activity.getWindow().peekDecorView() != null
                        && activity.getWindow().peekDecorView().isAttachedToWindow()) {
                    window = activity.getWindow();
                    metricsThread = new HandlerThread("LguiHud");
                    metricsThread.start();
                    metricsListener = (w, frameMetrics, dropCount) -> {
                        try {
                            frames++;
                            final long total = frameMetrics.getMetric(FrameMetrics.TOTAL_DURATION);
                            if (total > 32_000_000L) {
                                slow++;
                            }
                            if (total > fmTotalMax) {
                                fmTotalMax = total;
                            }
                            if (Build.VERSION.SDK_INT >= 31) {
                                final long gpu = frameMetrics.getMetric(FrameMetrics.GPU_DURATION);
                                if (gpu >= 0) {
                                    fmGpuSum += gpu;
                                    fmGpuCnt++;
                                    if (gpu > fmGpuMax) {
                                        fmGpuMax = gpu;
                                    }
                                }
                            }
                        } catch (Throwable ignore) {
                        }
                    };
                    window.addOnFrameMetricsAvailableListener(metricsListener, new Handler(metricsThread.getLooper()));
                    metrics = true;
                }
            } catch (Throwable e) {
                metrics = false;
                metricsListener = null;
                if (metricsThread != null) {
                    metricsThread.quitSafely();
                    metricsThread = null;
                }
            }
            try {
                getViewTreeObserver().addOnDrawListener(drawListener);
            } catch (Throwable ignore) {
            }
            removeCallbacks(tick);
            postDelayed(tick, 1000);
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            attached = false;
            hooked = false;
            removeCallbacks(hook);
            removeCallbacks(tick);
            try {
                getViewTreeObserver().removeOnDrawListener(drawListener);
            } catch (Throwable ignore) {
            }
            try {
                if (window != null && metricsListener != null && Build.VERSION.SDK_INT >= 24) {
                    window.removeOnFrameMetricsAvailableListener(metricsListener);
                }
            } catch (Throwable ignore) {
            }
            if (metricsThread != null) {
                metricsThread.quitSafely();
                metricsThread = null;
            }
            window = null;
            metricsListener = null;
        }
    }
}
