package org.telegram.ui.Components.liquidglass;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/** Press = lift + soft shadow + the content magnified under a glass rim (1.16x, as under the bar lens). */
public final class PressLift {
    private final View view;
    private final PanelMotion.Press press = new PanelMotion.Press();
    private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private float shadowRadius;

    public PressLift(View view) {
        this.view = view;
        rim.setStyle(Paint.Style.STROKE);
    }

    public void setPressed(boolean pressed) {
        press.set(pressed);
        view.invalidate();
    }

    /** Advances the spring; call once at the start of a draw. Returns the lift, 0 at rest. */
    public float step() {
        if (press.step(System.nanoTime())) view.postInvalidateOnAnimation();
        return Math.max(0, press.value);
    }

    /** A round button: shadow and capsule under the content, the content then scaled about the centre. */
    public void drawCircle(Canvas canvas, float lift, float cx, float cy, float radius) {
        if (lift < .005f) return;
        final float d = view.getResources().getDisplayMetrics().density;
        if (shadowRadius != radius) {
            shadowRadius = radius;
            shadow.setShader(new RadialGradient(0, 0, radius + 6 * d,
                    new int[]{0x40000000, 0x28000000, 0}, new float[]{0, .7f, 1}, Shader.TileMode.CLAMP));
        }
        shadow.setAlpha(Math.round(255 * Math.min(1, lift)));
        canvas.save();
        canvas.translate(cx, cy + 3 * d);
        canvas.drawCircle(0, 0, radius + 6 * d, shadow);
        canvas.restore();
        rect.set(cx - radius, cy - radius, cx + radius, cy + radius);
        drawCapsule(canvas, lift, rect, radius);
        canvas.scale(1 + .16f * lift, 1 + .16f * lift, cx, cy);
    }

    public void drawCapsule(Canvas canvas, float lift, RectF r, float radius) {
        if (lift < .005f) return;
        final float d = view.getResources().getDisplayMetrics().density;
        final float a = Math.min(1, lift);
        fill.setColor(0xffffffff);
        fill.setAlpha(Math.round(36 * a));
        canvas.drawRoundRect(r, radius, radius, fill);
        rim.setStrokeWidth(1.15f * d);
        rim.setColor(0xffffffff);
        rim.setAlpha(Math.round(150 * a));
        canvas.drawRoundRect(r, radius, radius, rim);
        rim.setColor(0xff000000);
        rim.setAlpha(Math.round(30 * a));
        rim.setStrokeWidth(d);
        final float in = 1.2f * d;
        canvas.drawRoundRect(r.left + in, r.top + in, r.right - in, r.bottom - in, radius - in, radius - in, rim);
    }
}
