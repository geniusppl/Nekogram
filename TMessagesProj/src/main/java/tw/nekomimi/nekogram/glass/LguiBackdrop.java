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

    /** At most one new picture of the bar's glass in this many ms while the page moves (≈ every 3 frames). */
    public static final long RECAPTURE_MS = 48;

    public interface Watcher {
        void onBackdropChanged();
    }

    private static final Set<Watcher> watchers = Collections.newSetFromMap(new WeakHashMap<>());
    private static int generation = 1;
    private static boolean posted;

    private static final Runnable notifyWatchers = () -> {
        posted = false;
        if (watchers.isEmpty()) {
            return;
        }
        final ArrayList<Watcher> list = new ArrayList<>(watchers);
        for (int i = 0; i < list.size(); i++) {
            final Watcher w = list.get(i);
            if (w != null) {
                w.onBackdropChanged();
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
        if (!posted && !watchers.isEmpty()) {
            posted = true;
            AndroidUtilities.runOnUIThread(notifyWatchers);
        }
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

    /**
     * A hardware bitmap of what `node` draws (its RenderEffect applied), w × h of its own px, the
     * node placed by translation (tx, ty) and scale `scale` (pivot 0, 0). Null when it fails.
     */
    @Nullable
    @RequiresApi(api = 29)
    public static Bitmap snapshot(RenderNode node, int w, int h, float scale, float tx, float ty) {
        if (Build.VERSION.SDK_INT < 29 || w <= 0 || h <= 0) {
            return null;
        }
        try {
            final NodePicture picture = new NodePicture();
            // (createBitmap scales by the picture's own size: give it one)
            picture.beginRecording(w, h);
            picture.endRecording();
            picture.node = node;
            picture.scale = scale;
            picture.tx = tx;
            picture.ty = ty;
            return Bitmap.createBitmap(picture, w, h, Bitmap.Config.HARDWARE);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }
}
