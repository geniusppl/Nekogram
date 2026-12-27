package org.telegram.ui.Components.liquidglass;

import android.annotation.TargetApi;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;

import androidx.recyclerview.widget.RecyclerView;

import org.telegram.ui.Components.SeekBarView;
import org.telegram.ui.Components.SlideChooseView;

/**
 * Press lens for list rows: a rounded pane over the whole row that magnifies the row's own content on the
 * PressLift spring. 1.06x, not the bar lens's 1.16x: a wider scale pushes text and switches out of a
 * full-width row, and a smaller capsule under the finger cuts words in half. Only the touched row is
 * drawn twice; nothing is sampled.
 */
public final class RowLens {
    private static final int[] SPECTRUM = {0xff3040, 0xff9020, 0xffe040, 0x40e070, 0x30d0ff, 0x4060ff, 0xa040ff};

    private final View list;
    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final RectF ring = new RectF();
    private final Path path = new Path();
    private PressLift spring;
    private View target;
    private float lift;

    public RowLens(View list) {
        this.list = list;
        line.setStyle(Paint.Style.STROKE);
    }

    public void setPressed(View child, boolean pressed) {
        if (pressed) {
            if (holdsControl(child, 2)) return; // sliders and sideways lists: a lens would fight the drag
            if (child != target) {
                target = child;
                lift = 0;
                spring = new PressLift(list);
            }
            spring.setPressed(true);
        } else if (child == target) {
            spring.setPressed(false);
        }
    }

    private static boolean holdsControl(View view, int depth) {
        if (view instanceof RecyclerView || view instanceof HorizontalScrollView
                || view instanceof SeekBarView || view instanceof SlideChooseView) {
            return true;
        }
        if (depth > 0 && view instanceof ViewGroup) {
            final ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (holdsControl(group.getChildAt(i), depth - 1)) return true;
            }
        }
        return false;
    }

    /** Advances the spring; call once per draw of a row. 0 for every row but a lifted one. */
    public float step(View child) {
        return child == target ? (lift = spring.step()) : 0;
    }

    /** The lift from the last {@link #step}, without advancing the spring. */
    public float lift(View child) {
        return child == target ? lift : 0;
    }

    private float shape(View child, float lift) {
        final float d = list.getResources().getDisplayMetrics().density;
        final float out = 2 * d * (1 - Math.min(1, lift)); // the pane settles outward as it lifts
        rect.set(child.getX() + 4 * d + out, child.getY() + 2 * d + out,
                child.getX() + child.getWidth() - 4 * d - out, child.getY() + child.getHeight() - 2 * d - out);
        final float radius = Math.min(16 * d, rect.height() / 2);
        path.rewind();
        path.addRoundRect(rect, radius, radius, Path.Direction.CW);
        return radius;
    }

    /** Before the first pass: the row as it is, everywhere but under the lens. */
    @TargetApi(26)
    public void clipAround(Canvas canvas, View child, float lift) {
        shape(child, lift);
        canvas.clipOutPath(path);
    }

    /** Before the second pass: the lens body, then clip and magnify. */
    public void beginLens(Canvas canvas, View child, float lift) {
        final float radius = shape(child, lift);
        final float d = list.getResources().getDisplayMetrics().density;
        final float a = Math.min(1, lift);
        spring.drawCapsule(canvas, lift, rect, radius);
        line.setStrokeWidth(.45f * d);
        for (int i = 0; i < SPECTRUM.length; i++) {
            final float in = (2f + .4f * i) * d;
            line.setColor(SPECTRUM[i] | 0xff000000);
            line.setAlpha(Math.round(40 * a));
            ring.set(rect);
            ring.inset(in, in);
            canvas.drawRoundRect(ring, radius - in, radius - in, line);
        }
        canvas.clipPath(path);
        canvas.scale(1 + .06f * lift, 1 + .06f * lift, rect.centerX(), rect.centerY());
    }
}
