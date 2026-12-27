package org.telegram.ui.Components.liquidglass;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;

import org.telegram.ui.ActionBar.Theme;

/** Canvas-only transient glass buds. No capture, bitmap, or shader compilation on a motion frame. */
public final class SearchDropFace {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path single = new Path(), shape = new Path();

    public void begin(float left, float top, float right, float bottom) {
        shape.rewind();
        float r = (bottom - top) / 2;
        shape.addRoundRect(left, top, right, bottom, r, r, Path.Direction.CW);
    }

    public void add(float x, float y, float r, float priorX, float priorR, float flow) {
        if (r <= 0) return;
        single.rewind();
        single.addCircle(x, y, r, Path.Direction.CW);
        shape.op(single, Path.Op.UNION);
        float width = Math.abs(x - priorX);
        // Bridge only while edges are close. It pinches off rather than stretching through a gap.
        if (width < 1 || width > priorR + r + flow || flow <= 0) return;
        final float waist = Math.min(Math.min(priorR, r) * .65f, flow)
                * Math.max(0, 1 - (width - priorR - r) / flow);
        final float middle = (x + priorX) / 2;
        final float endA = Math.min(priorR * .7f, waist * 1.8f);
        final float endB = Math.min(r * .7f, waist * 1.8f);
        single.rewind();
        single.moveTo(priorX, y - endA);
        single.cubicTo(middle, y - endA, middle, y - endB, x, y - endB);
        single.lineTo(x, y + endB);
        single.cubicTo(middle, y + endB, middle, y + endA, priorX, y + endA);
        single.close();
        shape.op(single, Path.Op.UNION);
    }

    public void clip(Canvas canvas) { canvas.clipPath(shape); }

    public void draw(Canvas canvas, float d, int base, boolean dark, boolean hasBackground) {
        if (shape.isEmpty()) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Theme.multAlpha(base, hasBackground ? .18f : .74f));
        paint.setShadowLayer(4.17f * d, 0, 1.82f * d, dark ? 0x36000000 : 0x24000000);
        canvas.drawPath(shape, paint);
        paint.clearShadowLayer();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.85f * d);
        paint.setColor(0x21000000);
        canvas.drawPath(shape, paint);
        canvas.save();
        canvas.clipPath(shape);
        canvas.translate(0, d);
        paint.setColor(dark ? 0x55ffffff : 0xa0ffffff);
        canvas.drawPath(shape, paint);
        canvas.restore();
    }
}
