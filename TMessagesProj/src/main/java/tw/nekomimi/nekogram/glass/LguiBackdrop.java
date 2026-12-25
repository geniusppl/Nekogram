package tw.nekomimi.nekogram.glass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Picture;
import android.graphics.RenderNode;
import android.os.Build;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Glass style "Liquid Glass UI", performance (smart-30): the full material is far too heavy to run
 * again on every frame the page behind the bar moves. The bar's glass is rendered once into a
 * bitmap (its rest glass) and that bitmap is drawn; it is rendered again only when the page behind
 * it actually changed ({@link #backdropChanged()}, from the glass engine's scroll / content
 * invalidations), and then no more often than every {@link #RECAPTURE_MS}, with a last one when
 * the page comes to rest.
 */
public final class LguiBackdrop {

    private LguiBackdrop() {
    }

    /**
     * At most one new picture of the bar's glass in this many ms while the page moves (smart-32:
     * 100, was 48), taken at 1 px per dp then; one at the full 2 px per dp once it rests.
     */
    public static final long RECAPTURE_MS = 100;
    /** The page counts as moving this long after its last change. */
    public static final long MOTION_MS = 150;

    private static long lastChangeAt;

    /** When the page behind the glass last changed (uptime ms). */
    public static long lastChangeAt() {
        return lastChangeAt;
    }

    public static boolean isMoving() {
        return android.os.SystemClock.uptimeMillis() - lastChangeAt < MOTION_MS;
    }

    public interface Watcher {
        /**
         * @param motion true for a real trigger (a scroll, a tab switch, theme/settings): the
         *               picture is taken again at once (1 px per dp while it moves, full at rest);
         *               false for a bare content change (list item animations, a redraw of the
         *               page): one picture once the page has been quiet {@link #CONTENT_QUIET_MS},
         *               at most once per {@link #CONTENT_MIN_GAP_MS} (smart-33).
         */
        void onBackdropChanged(boolean motion);
    }

    /** smart-33: a content change (no motion) is pictured once it has been quiet this long... */
    public static final long CONTENT_QUIET_MS = 400;
    /** ...and no more often than this. */
    public static final long CONTENT_MIN_GAP_MS = 2500;
    /** ...or, while it never gets quiet (an endless animation), this long after the first change. */
    public static final long CONTENT_MAX_WAIT_MS = 5000;

    private static boolean pendingMotion;

    private static final Set<Watcher> watchers = Collections.newSetFromMap(new WeakHashMap<>());
    private static int generation = 1;
    private static boolean posted;

    private static final Runnable notifyWatchers = () -> {
        posted = false;
        final boolean motion = pendingMotion;
        pendingMotion = false;
        if (watchers.isEmpty()) {
            return;
        }
        final ArrayList<Watcher> list = new ArrayList<>(watchers);
        for (int i = 0; i < list.size(); i++) {
            final Watcher w = list.get(i);
            if (w != null) {
                w.onBackdropChanged(motion);
            }
        }
    };

    public static int generation() {
        return generation;
    }

    /** The glass is drawn from a picture taken of the page: it hears when the page changes. */
    public static void watch(Watcher watcher) {
        watchers.add(watcher);
    }

    public static void unwatch(Watcher watcher) {
        watchers.remove(watcher);
    }

    /** What lies behind the glass changed (a scroll, an animation, new content). Cheap: call freely. */
    public static void backdropChanged() {
        generation++;
        lastChangeAt = android.os.SystemClock.uptimeMillis();
        pendingMotion = true;
        resume();
        if (!posted && !watchers.isEmpty()) {
            posted = true;
            AndroidUtilities.runOnUIThread(notifyWatchers);
        }
    }

    /**
     * smart-33: the page's content changed without moving (an item animation, a redraw). Not a
     * reason to picture the glass at once: the watchers take one picture once it is quiet.
     */
    public static void contentChanged() {
        generation++;
        if (!posted && !watchers.isEmpty()) {
            posted = true;
            AndroidUtilities.runOnUIThread(notifyWatchers);
        }
    }

    /*
     * smart-33 failsafe: more than 3 heavy pictures of the glass within a second while the page
     * is not moving means something keeps asking for them at rest (the idle lag of smart-30..32).
     * Logged once, and no more pictures are taken (the last one is drawn) until a real trigger
     * (a scroll, a tab switch, theme/settings, a size change) calls resume().
     */
    private static final long[] heavyAt = new long[4];
    private static int heavyN;
    private static boolean suspended;
    private static boolean suspendLogged;

    /** A heavy picture is about to be taken of a glass that already has one: may it? */
    public static boolean admitCapture() {
        if (suspended) {
            return false;
        }
        if (isMoving()) {
            return true;
        }
        final long now = android.os.SystemClock.uptimeMillis();
        heavyAt[heavyN & 3] = now;
        heavyN++;
        if (heavyN >= 4 && now - heavyAt[heavyN & 3] < 1000) {
            suspended = true;
            if (!suspendLogged) {
                suspendLogged = true;
                FileLog.d("LguiBackdrop: >3 glass recaptures/s at rest, refresh suspended until the next real trigger");
            }
            return false;
        }
        return true;
    }

    public static boolean isSuspended() {
        return suspended;
    }

    /** A real trigger: pictures may be taken again. */
    public static void resume() {
        suspended = false;
        heavyN = 0;
    }

    /** Draws a node with its transform taken off: its own px, (0, 0) at its top left. */
    @RequiresApi(api = 29)
    private static final class NodePicture extends Picture {
        RenderNode node;
        float scale = 1f, tx, ty;

        @Override
        public void draw(Canvas canvas) {
            if (node == null) {
                return;
            }
            canvas.save();
            canvas.scale(1f / scale, 1f / scale);
            canvas.translate(-tx, -ty);
            canvas.drawRenderNode(node);
            canvas.restore();
        }
    }

    /*
     * smart-40: snapshot() (Bitmap.createBitmap(Picture, HARDWARE)) and AsyncShot (a second
     * HardwareRenderer into an ImageReader) are gone: both rendered on the app's single RenderThread
     * and stalled the UI's own frames for seconds on device (smart-39 HUD frame max 4149 ms with
     * GPU 7 ms). Bars and the tab lens draw their glass live on the app's renderer instead.
     */

}
