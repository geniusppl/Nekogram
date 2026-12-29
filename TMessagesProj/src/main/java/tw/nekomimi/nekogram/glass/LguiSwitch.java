package tw.nekomimi.nekogram.glass;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;

/** Canvas-only LGUI glass for switches. The two brushes are shared and never sample the backdrop. */
public final class LguiSwitch {
    public static final float TRACK_W = 137f;
    public static final float TRACK_H = 60f;
    public static final float THUMB_H = 51f;
    public static final float THUMB_W = 81f;
    public static final float TRAVEL = 47f;
    public static final float LENS_SCALE = 1.55f;
    private static final float ASPECT = THUMB_W / THUMB_H;
    private static final class Brushes {
        static final LinearGradient EDGE = new LinearGradient(-.5f, -1, .6f, 1,
                new int[]{0xfaffffff, 0x72dbebff, 0x36aedbff, 0xb9fff5e4},
                new float[]{0, .37f, .70f, 1}, Shader.TileMode.CLAMP);
        static final LinearGradient SHADOW = new LinearGradient(0, .30f, 0, 1.12f,
                0x00000000, 0x8c000000, Shader.TileMode.CLAMP);
        static final LinearGradient HQ_EDGE = new LinearGradient(0, -1, 0, 1,
                new int[]{0xebffffff, 0x4c000000, 0xcdffffff},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
        static final LinearGradient HQ_LENS = new LinearGradient(0, -1, 0, 1,
                new int[]{0x48ffffff, 0x0affffff, 0x31ffffff},
                new float[]{0, .50f, 1}, Shader.TileMode.CLAMP);
        static final LinearGradient LENS = new LinearGradient(0, -1, 0, 1,
                new int[]{0x4affffff, 0x0cffffff, 0x0b5685ac, 0x52c9e7ff},
                new float[]{0, .32f, .65f, 1}, Shader.TileMode.CLAMP);
    }

    private LguiSwitch() {}

    public static float clamp(float x, float min, float max) {
        return Math.max(min, Math.min(max, x));
    }

    public static float alpha(float press) {
        return clamp(press, 0, 1);
    }

    public static float scale(float press) {
        return 1 + (LENS_SCALE - 1) * clamp(press, -.12f, 1.15f);
    }

    public static int fade(int color, float alpha) {
        return (color & 0xffffff) | (Math.round((color >>> 24) * alpha) << 24);
    }

    public static void track(Canvas canvas, Paint paint, float cx, float cy, float u,
                             int off, int on, float fill) {
        float hx = TRACK_W * u / 2, hy = TRACK_H * u / 2;
        if (fill < 1) {
            paint.setColor(off);
            canvas.drawRoundRect(cx - hx, cy - hy, cx + hx, cy + hy, hy, hy, paint);
        }
        if (fill > 0) {
            paint.setColor(fade(on, fill));
            canvas.drawRoundRect(cx - hx, cy - hy, cx + hx, cy + hy, hy, hy, paint);
        }
    }

    /** The compact static approximation of frost, gloss, rim and caustic. No layers or masks. */
    public static void thumb(Canvas canvas, Paint paint, float cx, float cy, float hy,
                             int frost, int frostEdge, boolean dark, float press) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(hy, hy);
        if (press > 0) {
            paint.setShader(Brushes.SHADOW);
            paint.setAlpha(Math.round((dark ? 116 : 62) * press));
            canvas.drawRoundRect(-ASPECT, -.85f, ASPECT, 1.12f, .985f, .985f, paint);
            paint.setShader(null);
        }
        if (press < 1) {
            paint.setColor(fade(frostEdge, 1 - press));
            canvas.drawRoundRect(-ASPECT, -1, ASPECT, 1, 1, 1, paint);
            paint.setColor(fade(frost, 1 - press));
            canvas.drawRoundRect(-ASPECT + .08f, -.92f, ASPECT - .08f, .92f, .92f, .92f, paint);
        }
        if (press > 0) {
            final boolean hq = NekoGlass.isGlassHq();
            paint.setShader(hq ? Brushes.HQ_LENS : Brushes.LENS);
            paint.setAlpha(Math.round(255 * press));
            canvas.drawRoundRect(-ASPECT, -1, ASPECT, 1, 1, 1, paint);
            // Inset stroke so the AA coverage stays inside the capsule silhouette.
            paint.setShader(hq ? Brushes.HQ_EDGE : Brushes.EDGE);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(hq ? Math.min(.105f, 1f / Math.max(hy, 1f)) : .105f);
            canvas.drawRoundRect(-ASPECT + .055f, -.945f, ASPECT - .055f, .945f, .945f, .945f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setAlpha(255);
        }
        canvas.restore();
    }
}
