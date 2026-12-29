package tw.nekomimi.nekogram.glass;

import android.graphics.Canvas;
import android.graphics.RecordingCanvas;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

import androidx.annotation.RequiresApi;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;

/**
 * smart-45: compiles the GPU programs of the glass once, ~1.5 s after the main tabs first drew,
 * instead of on the first tab switch (each Liquid Glass UI program took the driver seconds on
 * the RenderThread). Draws each glass topology (full material and rest material, each as a
 * layer holding its effect node, at 1× and scaled) one frame into the host, clipped to one px and
 * at 1 % alpha, then invalidates the host so the next record drops them.
 */
@RequiresApi(api = Build.VERSION_CODES.TIRAMISU)
public final class LguiWarm {
    private static long firstAt;
    private static boolean done;
    private static RenderNode[] kept;

    private LguiWarm() {
    }

    public static void draw(View host, Canvas canvas) {
        if (done || !canvas.isHardwareAccelerated()) {
            return;
        }
        try {
            if (!NekoGlass.isActive() || !NekoGlass.usesAdvancedGlass()) {
                return;
            }
        } catch (Throwable e) {
            done = true;
            return;
        }
        final long now = SystemClock.uptimeMillis();
        if (firstAt == 0) {
            firstAt = now;
            host.postInvalidateDelayed(1600);
            return;
        }
        if (now - firstAt < 1500) {
            host.postInvalidateDelayed(1600 - (now - firstAt));
            return;
        }
        done = true;
        try {
            final java.util.ArrayList<RenderNode> nodes = new java.util.ArrayList<>();
            final RuntimeShader full = LguiGlass.create();
            final RuntimeShader rest = LguiRestGlass.create();
            for (int k = 0; k < 2; k++) {
                final float scale = k == 0 ? 1f : 2f;
                if (full != null) {
                    final RenderNode fill = new RenderNode("nekoWarmFull" + k);
                    final LguiGlass.Lens m = new LguiGlass.Lens();
                    final int w = LguiGlass.stableDim(AndroidUtilities.dp(60)), h = LguiGlass.stableDim(AndroidUtilities.dp(30));
                    m.canvasW = w;
                    m.canvasH = h;
                    m.cx = w / 2f;
                    m.cy = h / 2f;
                    new LguiGlass.Atlas().record(fill, w, h, 0, 3f, m, c -> c.drawColor(0xff808080));
                    LguiGlass.apply(full, m);
                    LguiGlass.setInputs(full, null, null, true);
                    fill.setRenderEffect(RenderEffect.createRuntimeShaderEffect(full, "uBack"));
                    nodes.add(layer(fill, scale));
                }
                if (rest != null) {
                    final RenderNode fill = new RenderNode("nekoWarmRest" + k);
                    final int w = LguiGlass.stableDim(AndroidUtilities.dp(60)), h = LguiGlass.stableDim(AndroidUtilities.dp(30));
                    fill.setPosition(0, 0, w, h);
                    final RecordingCanvas c = fill.beginRecording(w, h);
                    c.drawColor(0xff808080);
                    fill.endRecording();
                    final LguiRestGlass.Lens m = new LguiRestGlass.Lens();
                    m.cx = w / 2f;
                    m.cy = h / 2f;
                    m.canvasW = w;
                    m.canvasH = h;
                    LguiRestGlass.apply(rest, m);
                    LguiRestGlass.setInputs(rest, null, null, true);
                    fill.setRenderEffect(RenderEffect.createRuntimeShaderEffect(rest, "uBack"));
                    nodes.add(layer(fill, scale));
                }
            }
            kept = nodes.toArray(new RenderNode[0]);
            canvas.save();
            canvas.clipRect(0, 0, 1, 1);
            for (RenderNode n : kept) {
                canvas.drawRenderNode(n);
            }
            canvas.restore();
            LguiDebug.topo("warm", kept.length, 0);
        } catch (Throwable e) {
            FileLog.e(e);
        }
        // the next record of the host leaves them out; then they go
        host.postInvalidateOnAnimation();
        AndroidUtilities.runOnUIThread(() -> {
            final RenderNode[] k = kept;
            kept = null;
            if (k != null) {
                for (RenderNode n : k) {
                    n.discardDisplayList();
                }
            }
        }, 3000);
    }

    private static RenderNode layer(RenderNode fill, float scale) {
        final RenderNode n = new RenderNode("nekoWarmLayer");
        final int w = Math.max(1, Math.round(fill.getWidth() * scale)), h = Math.max(1, Math.round(fill.getHeight() * scale));
        n.setUseCompositingLayer(true, null);
        n.setPosition(0, 0, w, h);
        n.setAlpha(0.01f);
        final RecordingCanvas c = n.beginRecording(w, h);
        c.scale(scale, scale);
        c.drawRenderNode(fill);
        n.endRecording();
        return n;
    }
}
