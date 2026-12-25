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
        LguiDebug.capBar++;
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

    /**
     * smart-32: the picture of the glass taken off the UI thread. {@link #snapshot} renders through
     * Bitmap.createBitmap(Picture, HARDWARE), which makes a whole new renderer + surface and waits
     * for the frame on every call: a stall of the UI thread each time the page moved. This keeps one
     * HardwareRenderer drawing into an ImageReader and hands the frame back as a hardware bitmap
     * (Bitmap.wrapHardwareBuffer) when the GPU is done; the bar keeps drawing its last picture
     * until then. Each image stays open while its bitmap may still be drawn (it is closed a moment
     * after the next one arrives), so its buffer is never drawn into under it.
     */
    @RequiresApi(api = 29)
    public static final class AsyncShot {

        public interface Callback {
            void onShot(Bitmap bitmap, int token);
        }

        private static final int MAX_IMAGES = 5;
        private static final long RETIRE_MS = 250;

        /*
         * smart-39: smart-38 on device: barShot (request -> image) 1469 ms and frame max 1494 ms with
         * GPU 2 ms per frame: the UI thread was waiting, not drawing. The images were acquired and
         * closed on the MAIN looper, so a UI thread waiting on the RenderThread (next sync) left the
         * reader's buffers held; the second renderer's dequeueBuffer then blocked the shared
         * RenderThread until they came back (~1 s) and every main frame waited behind it. Also the
         * reader was closed and made again each time the picture switched between 1 and 2 px/dp
         * (an abandoned surface under a frame in flight). Now: images live on a thread of their own
         * (acquired, wrapped, retired there; the bitmap is posted to the main thread), one reader
         * per size (callers keep one AsyncShot per resolution) and one request in flight at a time.
         */
        private static android.os.HandlerThread imageThread;
        private static android.os.Handler imageHandler;

        private static synchronized android.os.Handler imageHandler() {
            if (imageHandler == null) {
                imageThread = new android.os.HandlerThread("nekoLguiShot");
                imageThread.start();
                imageHandler = new android.os.Handler(imageThread.getLooper());
            }
            return imageHandler;
        }

        private android.graphics.HardwareRenderer renderer;
        private volatile android.media.ImageReader reader;
        private final RenderNode root = new RenderNode("nekoLguiShot");
        private int w, h;
        private volatile boolean failed;
        private volatile int token;
        private volatile Callback callback;
        // (image thread only)
        private android.media.Image current;
        private final ArrayList<android.media.Image> retiring = new ArrayList<>();
        private final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        private final android.os.Handler images = imageHandler();

        public boolean isFailed() {
            return failed;
        }

        private void ensure(int w, int h) {
            if (renderer == null) {
                renderer = new android.graphics.HardwareRenderer();
                renderer.setOpaque(false);
                renderer.setContentRoot(root);
            }
            if (reader == null || this.w != w || this.h != h) {
                final android.media.ImageReader old = reader;
                reader = android.media.ImageReader.newInstance(w, h, android.graphics.PixelFormat.RGBA_8888, MAX_IMAGES,
                    android.hardware.HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE | android.hardware.HardwareBuffer.USAGE_GPU_COLOR_OUTPUT);
                final android.media.ImageReader r = reader;
                reader.setOnImageAvailableListener(ir -> onImage(r), images);
                renderer.setSurface(reader.getSurface());
                this.w = w;
                this.h = h;
                if (old != null) {
                    // (closing the reader frees its buffers: the bitmaps keep their own reference)
                    images.postDelayed(() -> {
                        try {
                            old.close();
                        } catch (Throwable ignore) {
                        }
                    }, RETIRE_MS);
                }
            }
        }

        /**
         * Asks for a picture of `node` as {@link #snapshot} takes it; `callback` hears it later on
         * the main thread with `token`. False when it cannot be asked (take it the old way).
         */
        public boolean request(RenderNode node, int w, int h, float scale, float tx, float ty, int token, Callback callback) {
            if (failed || w <= 0 || h <= 0) {
                return false;
            }
            LguiDebug.capBar++;
            try {
                ensure(w, h);
                root.setPosition(0, 0, w, h);
                final android.graphics.RecordingCanvas c = root.beginRecording(w, h);
                try {
                    c.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR);
                    c.save();
                    c.scale(1f / scale, 1f / scale);
                    c.translate(-tx, -ty);
                    c.drawRenderNode(node);
                    c.restore();
                } finally {
                    root.endRecording();
                }
                this.token = token;
                this.callback = callback;
                final int result = renderer.createRenderRequest().setWaitForPresent(false).syncAndDraw();
                if ((result & (android.graphics.HardwareRenderer.SYNC_LOST_SURFACE_REWARD_IF_FOUND
                    | android.graphics.HardwareRenderer.SYNC_CONTEXT_IS_STOPPED
                    | android.graphics.HardwareRenderer.SYNC_FRAME_DROPPED)) != 0) {
                    return false;
                }
                return true;
            } catch (Throwable e) {
                FileLog.e(e);
                failed = true;
                release();
                return false;
            }
        }

        private void onImage(android.media.ImageReader r) {
            if (r != reader) {
                return;
            }
            android.media.Image image = null;
            try {
                if (retiring.size() >= MAX_IMAGES - 2) {
                    // (never let the held images starve the renderer's next dequeue)
                    closeRetiring();
                }
                try {
                    image = r.acquireLatestImage();
                } catch (IllegalStateException tooMany) {
                    closeRetiring();
                    image = r.acquireLatestImage();
                }
                if (image == null) {
                    return;
                }
                final android.hardware.HardwareBuffer buffer = image.getHardwareBuffer();
                if (buffer == null) {
                    image.close();
                    return;
                }
                final Bitmap bitmap = Bitmap.wrapHardwareBuffer(buffer, android.graphics.ColorSpace.get(android.graphics.ColorSpace.Named.SRGB));
                buffer.close();
                if (bitmap == null) {
                    image.close();
                    return;
                }
                if (current != null) {
                    final android.media.Image old = current;
                    retiring.add(old);
                    images.postDelayed(() -> {
                        if (retiring.remove(old)) {
                            old.close();
                        }
                    }, RETIRE_MS);
                }
                current = image;
                final int t = token;
                handler.post(() -> {
                    final Callback cb = callback;
                    if (cb != null) {
                        cb.onShot(bitmap, t);
                    }
                });
            } catch (Throwable e) {
                FileLog.e(e);
                if (image != null && image != current) {
                    image.close();
                }
            }
        }

        private void closeRetiring() {
            for (int i = 0; i < retiring.size(); i++) {
                try {
                    retiring.get(i).close();
                } catch (Throwable ignore) {
                }
            }
            retiring.clear();
        }

        private void closeImages() {
            closeRetiring();
            if (current != null) {
                try {
                    current.close();
                } catch (Throwable ignore) {
                }
                current = null;
            }
        }

        /** Lets go of the renderer and its images (the bitmaps already handed out stay valid). */
        public void release() {
            callback = null;
            handler.removeCallbacksAndMessages(null);
            final android.media.ImageReader r = reader;
            try {
                if (renderer != null) {
                    renderer.destroy();
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
            images.post(() -> {
                try {
                    closeImages();
                    if (r != null) {
                        r.close();
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            });
            reader = null;
            renderer = null;
            w = h = 0;
        }

    }
}
