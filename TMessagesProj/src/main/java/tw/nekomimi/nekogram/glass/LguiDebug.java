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
    /** smart-44: the folder-tab track reads the raw strip capture (off = the old pre-blurred source). */
    public static final String KEY_TAB_CHEAP = "nekoDbgLguiTabCheap";
    /** smart-46: the bottom bar reads only the strip under it (raw, small) and keeps it during a tab switch. */
    public static final String KEY_BAR_CHEAP = "nekoDbgLguiBarCheap";
    /** smart-48 diag: the bottom bar's press lens (off = flat pill, bar glass untouched). */
    public static final String KEY_BAR_LENS = "nekoDbgLguiBarLens";
    /** smart-48 diag: the folder tabs' press lens (off = flat pill, track glass untouched). */
    public static final String KEY_TABS_LENS = "nekoDbgLguiTabsLens";

    public static boolean bar = true, tabs = true, cardShadow = true, other = true, hud = true, menuFlow = true, tabCheap = true, barCheap = true, barLens = true, tabsLens = true;
    public static final String KEY_M2_LEGACY_MOTION = "nekoDbgM2LegacyMotion";
    public static final String KEY_M2_TABS_LEGACY_MOTION = "nekoDbgM2TabsLegacyMotion";
    private static boolean m2LegacyMotion, m2TabsLegacyMotion;
    public static final String KEY_M3_MENU = "nekoDbgM3Menu";
    public static final String KEY_M3_DIALOG = "nekoDbgM3Dialog";
    public static final String KEY_M3_SHEET = "nekoDbgM3Sheet";
    public static final String KEY_M3_TOP = "nekoDbgM3TopBar";
    public static final String KEY_M3_INPUT = "nekoDbgM3Input";
    public static final String KEY_M3_CARDS = "nekoDbgM3Cards";
    public static final String KEY_M3_CLEAR = "nekoDbgM3Clear";
    public static final String KEY_M3_SETTINGS = "nekoDbgM3Settings";
    public static final String KEY_M3_CONTACTS = "nekoDbgM3Contacts";
    public static final String KEY_M3_SWITCH = "nekoDbgM3Switch";
    private static boolean m3Switch = true;
    public static final String KEY_M3_SEARCH = "nekoDbgM3Search";
    private static boolean m3Search = true;
    private static boolean m3Settings = true, m3Contacts = true;
    private static boolean m3Menu = true, m3Dialog = true, m3Sheet = true, m3Top = true, m3Input = true, m3Cards = true, m3Clear;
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
            tabCheap = p.getBoolean(KEY_TAB_CHEAP, true);
            barCheap = p.getBoolean(KEY_BAR_CHEAP, true);
            barLens = p.getBoolean(KEY_BAR_LENS, true);
            tabsLens = p.getBoolean(KEY_TABS_LENS, true);
            m2LegacyMotion = p.getBoolean(KEY_M2_LEGACY_MOTION, false);
            m2TabsLegacyMotion = p.getBoolean(KEY_M2_TABS_LEGACY_MOTION, false);
            m3Menu = p.getBoolean(KEY_M3_MENU, true);
            m3Dialog = p.getBoolean(KEY_M3_DIALOG, true);
            m3Sheet = p.getBoolean(KEY_M3_SHEET, true);
            m3Top = p.getBoolean(KEY_M3_TOP, true);
            m3Input = p.getBoolean(KEY_M3_INPUT, true);
            m3Cards = p.getBoolean(KEY_M3_CARDS, true);
            m3Clear = p.getBoolean(KEY_M3_CLEAR, false);
            m3Settings = p.getBoolean(KEY_M3_SETTINGS, true);
            m3Contacts = p.getBoolean(KEY_M3_CONTACTS, true);
            m3Switch = p.getBoolean(KEY_M3_SWITCH, true);
            m3Search = p.getBoolean(KEY_M3_SEARCH, true);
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

    // ---- cold-start numbers: frames that start in the first 3 s after the first onResume ----
    private static boolean bootMeasured;
    private static int shAll, fxAll; // totals the HUD's per-second reset has already taken
    private static volatile String bootLine = "";

    public static void bootMeasure(Window window) {
        if (bootMeasured || window == null || Build.VERSION.SDK_INT < 24) {
            return;
        }
        bootMeasured = true;
        try {
            final HandlerThread thread = new HandlerThread("nekoBoot");
            thread.start();
            final Handler handler = new Handler(thread.getLooper());
            final long start = SystemClock.uptimeMillis();
            // frames, max total ns, max issue ns, max sync ns, when the longest one started (ms)
            final long[] v = new long[5];
            final int[] counts = new int[2];
            final Window.OnFrameMetricsAvailableListener listener = (w, fm, dropped) -> {
                final long total = fm.getMetric(FrameMetrics.TOTAL_DURATION);
                final long at = Math.max(0, SystemClock.uptimeMillis() - start - total / 1_000_000);
                if (at >= 3000) {
                    return;
                }
                v[0]++;
                if (total > v[1]) {
                    v[1] = total;
                    v[4] = at;
                }
                v[2] = Math.max(v[2], fm.getMetric(FrameMetrics.COMMAND_ISSUE_DURATION));
                v[3] = Math.max(v[3], fm.getMetric(FrameMetrics.SYNC_DURATION));
            };
            window.addOnFrameMetricsAvailableListener(listener, handler);
            AndroidUtilities.runOnUIThread(() -> {
                counts[0] = shAll + shNew;
                counts[1] = fxAll + fxNew;
            }, 3000);
            // later than the window it measures: a frame stuck in it still has to be delivered
            AndroidUtilities.runOnUIThread(() -> handler.post(() -> {
                bootLine = "BOOT3s frame max " + v[1] / 1_000_000 + " @+" + v[4] + "ms issue max " + v[2] / 1_000_000
                        + " sync max " + v[3] / 1_000_000 + " frames " + v[0] + " shNew " + counts[0] + " fx " + counts[1];
                android.util.Log.i("NekoBoot", bootLine);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        window.removeOnFrameMetricsAvailableListener(listener);
                    } catch (Throwable ignore) {
                    }
                    thread.quitSafely();
                });
            }), 8000);
        } catch (Throwable ignore) {
        }
    }

    public static boolean barCheapOn() {
        load();
        return barCheap;
    }

    public static boolean tabCheapOn() {
        load();
        return tabCheap;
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
            case KEY_TAB_CHEAP: return tabCheap;
            case KEY_BAR_CHEAP: return barCheap;
            case KEY_BAR_LENS: return barLens;
            case KEY_TABS_LENS: return tabsLens;
            case KEY_M2_LEGACY_MOTION: return m2LegacyMotion;
            case KEY_M2_TABS_LEGACY_MOTION: return m2TabsLegacyMotion;
            case KEY_M3_MENU: return m3Menu;
            case KEY_M3_DIALOG: return m3Dialog;
            case KEY_M3_SHEET: return m3Sheet;
            case KEY_M3_TOP: return m3Top;
            case KEY_M3_INPUT: return m3Input;
            case KEY_M3_CARDS: return m3Cards;
            case KEY_M3_CLEAR: return m3Clear;
            case KEY_M3_SETTINGS: return m3Settings;
            case KEY_M3_CONTACTS: return m3Contacts;
            case KEY_M3_SWITCH: return m3Switch;
            case KEY_M3_SEARCH: return m3Search;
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
            case KEY_TAB_CHEAP: tabCheap = v; break;
            case KEY_BAR_CHEAP: barCheap = v; break;
            case KEY_BAR_LENS: barLens = v; break;
            case KEY_TABS_LENS: tabsLens = v; break;
            case KEY_M2_LEGACY_MOTION: m2LegacyMotion = v; break;
            case KEY_M2_TABS_LEGACY_MOTION: m2TabsLegacyMotion = v; break;
            case KEY_M3_MENU: m3Menu = v; break;
            case KEY_M3_DIALOG: m3Dialog = v; break;
            case KEY_M3_SHEET: m3Sheet = v; break;
            case KEY_M3_TOP: m3Top = v; break;
            case KEY_M3_INPUT: m3Input = v; break;
            case KEY_M3_CARDS: m3Cards = v; break;
            case KEY_M3_CLEAR: m3Clear = v; break;
            case KEY_M3_SETTINGS: m3Settings = v; break;
            case KEY_M3_CONTACTS: m3Contacts = v; break;
            case KEY_M3_SWITCH: m3Switch = v; break;
            case KEY_M3_SEARCH: m3Search = v; break;
            default: hud = v; break;
        }
        try {
            prefs().edit().putBoolean(key, v).apply();
        } catch (Throwable ignore) {
        }
        return v;
    }

    private static boolean lgui() {
        return NekoGlass.usesAdvancedGlass();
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

    /** smart-48 diag: bottom bar lens switched off. */
    public static boolean noBarLens() {
        load();
        return !barLens && lgui();
    }

    /** smart-48 diag: folder tabs lens switched off. */
    public static boolean noTabsLens() {
        load();
        return !tabsLens && lgui();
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
    // smart-45: distinct glass effect topologies seen (kind | inputs | layer size fit), HUD "topo N"
    private static final java.util.HashSet<String> topoSeen = new java.util.HashSet<>();
    public static volatile String topoLast = "";
    public static int topoCount() {
        synchronized (topoSeen) {
            return topoSeen.size();
        }
    }
    /** Records one glass effect set up: what it is, what it reads, and how its layer's size fits a texture bucket. */
    public static void topo(String kind, int w, int h) {
        final String key = kind + "|" + fit(w) + fit(h);
        synchronized (topoSeen) {
            if (topoSeen.size() < 512 && topoSeen.add(key)) {
                topoLast = key;
            }
        }
    }
    private static char fit(int v) {
        // Skia buckets approx textures by powers of two (min 16): an exact fit samples another way
        return v <= 16 ? 's' : (v & (v - 1)) == 0 ? 'x' : 'a';
    }
    public static int barCheapRec, barFrozen; // smart-46: bar records over the raw strip / draws kept during a switch
    /** smart-48 diag: a software backdrop snapshot threw (that glass fell back to live); logged once. */
    public static volatile boolean softFailBar, softFailTabs, softFailLogged;
    public static int barCache, tabCache; // smart-47: cached glass re-renders (software backdrop snapshot + one shader pass)
    /** smart-47: uptime of the first LGUI bar/tab record; live glass renders wait 2 s after it. */
    public static long firstGlassAt;
    public static int tabCheapRec; // smart-44: tab track records over the raw strip capture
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
        T_BAR_REC = 4, T_BAR_SHOT = 5, T_BAR_DRAW = 6, T_TABS_VIEW = 7, T_LENS_BAR = 8, T_COUNT = 9;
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
        drawMask |= 1 << slot;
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


    // ---- smart-43: stall sampler (main-thread watchdog), only while the HUD is shown ----
    /** Bits of T_* slots that ran since the last main-thread heartbeat. */
    public static volatile int drawMask;
    private static final String[] SLOT_NAMES = {"tabRec", "tabLive", "tabDraw", "lens", "barRec", "barLive", "barDraw", "tabsView", "lensBar"};
    private static final Object stallLock = new Object();
    private static final java.util.ArrayList<String[]> stalls = new java.util.ArrayList<>(); // {sig, text}
    private static volatile String worstFrame = "";
    private static volatile long worstFrameNs, worstFrameAt;

    static String masks(int m) {
        if (m == 0) {
            return "none";
        }
        final StringBuilder b = new StringBuilder();
        for (int i = 0; i < SLOT_NAMES.length; i++) {
            if ((m & (1 << i)) != 0) {
                if (b.length() > 0) b.append(',');
                b.append(SLOT_NAMES[i]);
            }
        }
        return b.toString();
    }

    private static boolean sysFrame(String c) {
        return c.startsWith("android.") || c.startsWith("com.android.") || c.startsWith("java.")
            || c.startsWith("dalvik.") || c.startsWith("libcore.") || c.startsWith("androidx.") || c.startsWith("kotlin");
    }

    /** Compact top of a stack: first 3 frames always, then app frames only, ≤12 in total. */
    static String compact(StackTraceElement[] st) {
        final StringBuilder b = new StringBuilder();
        int n = 0;
        for (int i = 0; i < st.length && n < 12; i++) {
            final String c = st[i].getClassName();
            if (i >= 3 && sysFrame(c)) {
                continue;
            }
            final int dot = c.lastIndexOf('.');
            if (n > 0) b.append(" < ");
            b.append(dot >= 0 ? c.substring(dot + 1) : c).append('.').append(st[i].getMethodName()).append(':').append(st[i].getLineNumber());
            n++;
        }
        return b.toString();
    }

    private static boolean renderBlocked(StackTraceElement[] st) {
        for (int i = 0; i < Math.min(4, st.length); i++) {
            final String m = st[i].getClassName() + "." + st[i].getMethodName();
            if (m.contains("nSyncAndDrawFrame") || m.contains("syncAndDraw") || m.contains("nDrawFrame")
                || m.contains("HardwareRenderer.n") || m.contains("ThreadedRenderer.n") || m.contains("nFence") || m.contains("nDestroy")) {
                return true;
            }
        }
        return false;
    }

    static void addStall(String sig, String text) {
        synchronized (stallLock) {
            for (int i = 0; i < stalls.size(); i++) {
                if (stalls.get(i)[0].equals(sig)) {
                    stalls.remove(i);
                    break;
                }
            }
            stalls.add(0, new String[]{sig, text});
            while (stalls.size() > 2) {
                stalls.remove(stalls.size() - 1);
            }
        }
        try {
            final Context c = ApplicationLoader.applicationContext;
            if (c != null) {
                final StringBuilder b = new StringBuilder();
                synchronized (stallLock) {
                    for (String[] e : stalls) b.append(e[1]).append("\n\n");
                }
                b.append(worstFrame).append('\n');
                java.io.FileOutputStream out = new java.io.FileOutputStream(new java.io.File(c.getFilesDir(), "neko_stall.txt"));
                try {
                    out.write(b.toString().getBytes("UTF-8"));
                } finally {
                    out.close();
                }
            }
        } catch (Throwable ignore) {
        }
    }

    static String[] stallTexts() {
        synchronized (stallLock) {
            final String[] r = new String[stalls.size()];
            for (int i = 0; i < r.length; i++) r[i] = stalls.get(i)[1];
            return r;
        }
    }

    /** Heartbeat watchdog: a beat is posted to the main looper every 100 ms; no answer for >300 ms = stall. */
    static final class StallDog implements Runnable {
        private final Handler main = new Handler(android.os.Looper.getMainLooper());
        private HandlerThread thread;
        private Handler dog;
        private volatile long beatPostedAt, beatAnswered;
        private volatile boolean running;
        private StackTraceElement[] first, deep;
        private int maskAt;
        private final Runnable beat = () -> {
            beatAnswered = beatPostedAt;
            drawMask = 0;
        };

        void start() {
            if (running) return;
            running = true;
            thread = new HandlerThread("nekoStallDog");
            thread.start();
            dog = new Handler(thread.getLooper());
            dog.post(this);
        }

        void stop() {
            running = false;
            if (thread != null) {
                thread.quitSafely();
                thread = null;
            }
            dog = null;
        }

        @Override
        public void run() {
            if (!running) return;
            try {
                final long now = SystemClock.uptimeMillis();
                if (beatAnswered == beatPostedAt) {
                    if (first != null) {
                        finish(now);
                    }
                    beatPostedAt = now;
                    main.post(beat);
                } else {
                    final long waited = now - beatPostedAt;
                    if (waited > 300 && first == null) {
                        first = android.os.Looper.getMainLooper().getThread().getStackTrace();
                        maskAt = drawMask;
                    } else if (waited > 1500 && deep == null) {
                        deep = android.os.Looper.getMainLooper().getThread().getStackTrace();
                    }
                }
            } catch (Throwable ignore) {
            }
            final Handler d = dog;
            if (running && d != null) d.postDelayed(this, 100);
        }

        private void finish(long now) {
            final long ms = now - beatPostedAt;
            final StackTraceElement[] st = deep != null ? deep : first;
            first = null;
            deep = null;
            final String top = compact(st);
            final boolean rt = renderBlocked(st);
            final String text = "STALL " + ms + "ms" + (rt ? " [RenderThread sync]" : "") + " glass:" + masks(maskAt | drawMask) + " | " + top;
            addStall(top, text);
        }
    }

    /** FrameMetrics breakdown of a slow frame (ms), kept for 5 s as the worst one. */
    @androidx.annotation.RequiresApi(api = 24)
    static void onFrame(FrameMetrics fm, long total) {
        if (total < 300_000_000L) return;
        final long now = SystemClock.uptimeMillis();
        if (total < worstFrameNs && now - worstFrameAt < 5000) return;
        worstFrameNs = total;
        worstFrameAt = now;
        final StringBuilder b = new StringBuilder("WORST ").append(total / 1_000_000).append("ms unk ")
            .append(ms(fm, FrameMetrics.UNKNOWN_DELAY_DURATION)).append(" in ").append(ms(fm, FrameMetrics.INPUT_HANDLING_DURATION))
            .append(" anim ").append(ms(fm, FrameMetrics.ANIMATION_DURATION)).append(" lay ").append(ms(fm, FrameMetrics.LAYOUT_MEASURE_DURATION))
            .append(" draw ").append(ms(fm, FrameMetrics.DRAW_DURATION)).append(" sync ").append(ms(fm, FrameMetrics.SYNC_DURATION))
            .append(" issue ").append(ms(fm, FrameMetrics.COMMAND_ISSUE_DURATION)).append(" swap ").append(ms(fm, FrameMetrics.SWAP_BUFFERS_DURATION));
        if (Build.VERSION.SDK_INT >= 31) {
            b.append(" gpu ").append(ms(fm, FrameMetrics.GPU_DURATION));
        }
        b.append(" glass:").append(masks(drawMask));
        worstFrame = b.toString();
    }

    @androidx.annotation.RequiresApi(api = 24)
    private static long ms(FrameMetrics fm, int id) {
        try {
            final long v = fm.getMetric(id);
            return v < 0 ? -1 : v / 1_000_000;
        } catch (Throwable e) {
            return -1;
        }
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
        private final StallDog dogRunner = new StallDog();
        private final java.util.ArrayList<String> extra = new java.util.ArrayList<>();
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
            lines[4] = "frame max " + Math.round(fmTotalMax / 1e6) + " gpu " + (gc == 0 ? "-" : Math.round(fmGpuSum / 1e6 / gc) + "/" + Math.round(fmGpuMax / 1e6)) + " tabKeep " + tabKeep + " cheap " + tabCheapRec + (tabCheap ? "" : "(off)") + " bar " + barCheapRec + "/" + barFrozen + (barCheap ? "" : "(off)") + " barCache " + barCache + " tabCache " + tabCache + (softFailBar || softFailTabs ? " softFail " + (softFailBar ? "bar" : "") + (softFailBar && softFailTabs ? "/" : "") + (softFailTabs ? "tabs" : "") : "");
            lines[5] = "tabRec " + tm(T_TAB_REC) + " tabLive " + tm(T_TAB_SHOT) + " tabDraw " + tm(T_TAB_DRAW);
            lines[6] = "barRec " + tm(T_BAR_REC) + " barLive " + tm(T_BAR_SHOT) + " barDraw " + tm(T_BAR_DRAW);
            lines[7] = "topo " + topoCount() + " " + topoLast + " | lens " + tm(T_LENS) + " lensBar " + tm(T_LENS_BAR) + " tabsView " + tm(T_TABS_VIEW) + " | bar" + (bar ? 1 : 0) + " tabs" + (tabs ? 1 : 0) + " shadow" + (cardShadow ? 1 : 0) + " other" + (other ? 1 : 0) + " lensB" + (barLens ? 1 : 0) + " lensT" + (tabsLens ? 1 : 0) + (NekoGlass.usesAdvancedGlass() ? (m2LegacyMotion ? " M2:M1" : " M2:demo") + (m2TabsLegacyMotion ? " tabs:M1" : " tabs:demo") : "");
            shAll += shNew;
            fxAll += fxNew;
            shNew = fxNew = capBar = shader = rest = cardBake = cardLive = fragCap = engInv = engInvDraw = barRecord = trigReal = trigSoft = tabKeep = tabCheapRec = barCheapRec = barFrozen = barCache = tabCache = 0;
            resetTimes();
            final int before = extra.size();
            extra.clear();
            if (SystemClock.uptimeMillis() - worstFrameAt > 5000) {
                worstFrame = worstFrameNs == 0 ? "" : worstFrame;
                worstFrameNs = 0;
            }
            if (bootLine.length() > 0) wrap(bootLine);
            if (worstFrame.length() > 0) wrap(worstFrame);
            for (String t : stallTexts()) wrap(t);
            if (extra.size() != before) requestLayout();
            invalidate();
        }

        private void wrap(String t) {
            final float w = AndroidUtilities.dp(266);
            int i = 0;
            while (i < t.length() && extra.size() < 24) {
                int n = text.breakText(t, i, t.length(), true, w, null);
                if (n <= 0) n = 1;
                extra.add(t.substring(i, i + n));
                i += n;
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            final Paint.FontMetrics fm = text.getFontMetrics();
            final float lh = fm.descent - fm.ascent;
            setMeasuredDimension(AndroidUtilities.dp(270), (int) Math.ceil(lh * (lines.length + extra.size()) + AndroidUtilities.dp(4)));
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
            text.setColor(0xFFFFCC33);
            for (String l : extra) {
                canvas.drawText(l, AndroidUtilities.dp(3), y, text);
                y += lh;
            }
            text.setColor(0xFF00FF66);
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
                            onFrame(frameMetrics, total);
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
            try {
                dogRunner.start();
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
                dogRunner.stop();
            } catch (Throwable ignore) {
            }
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
