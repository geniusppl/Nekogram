package org.telegram.ui.Components.liquidglass;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.SimpleTextView;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCell;

/**
 * Hairlines between the rows of a glass card, as in iOS grouped lists: they start where the row's text
 * starts and run to the card's inner edge. 1px, like Theme.dividerPaint, but translucent so the glass
 * shows through in both themes.
 */
public final class RowDividers {
    private final Paint paint = new Paint();
    private final Theme.ResourcesProvider resourcesProvider;

    RowDividers(Theme.ResourcesProvider resourcesProvider) {
        this.resourcesProvider = resourcesProvider;
    }

    /** The line along the top of {@code row}; the caller has checked that a row of the same card is above it. */
    public void draw(Canvas canvas, View row, float alpha) {
        if (alpha <= .01f) return;
        final boolean dark = PanelGlass.luminance(
                Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider)) < .5f;
        paint.setColor(Theme.multAlpha(dark ? 0x24ffffff : 0x1f000000, Math.min(1, alpha)));
        final float edge = AndroidUtilities.dp(1); // stay inside the card's bright rim
        final boolean rtl = LocaleController.isRTL;
        float text = textEdge(row, rtl);
        if (Float.isNaN(text)) {
            text = rtl ? row.getWidth() - AndroidUtilities.dp(20) : AndroidUtilities.dp(20);
        }
        final float left = row.getX() + (rtl ? edge : text);
        final float right = row.getX() + (rtl ? text : row.getWidth() - edge);
        canvas.drawRect(left, row.getY(), right, row.getY() + 1, paint);
    }

    /** Where the row's text starts (LTR: leftmost x, RTL: rightmost x), in row coordinates; NaN if none. */
    private static float textEdge(View view, boolean rtl) {
        if (view instanceof TextCell) {
            // its empty value views span the row, only the title says where the text is
            final View title = ((TextCell) view).textView;
            return title.getX() + (rtl ? title.getWidth() : 0);
        }
        float edge = Float.NaN;
        if (!(view instanceof ViewGroup)) return edge;
        final ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            final View child = group.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE || child.getWidth() <= 0) continue;
            final float x;
            if (child instanceof SimpleTextView || child instanceof TextView) {
                final CharSequence text = child instanceof SimpleTextView
                        ? ((SimpleTextView) child).getText() : ((TextView) child).getText();
                if (text == null || text.length() == 0) continue;
                x = child.getX() + (rtl ? child.getWidth() : 0);
            } else {
                final float inner = textEdge(child, rtl);
                if (Float.isNaN(inner)) continue;
                x = child.getX() + inner;
            }
            if (Float.isNaN(edge) || (rtl ? x > edge : x < edge)) edge = x;
        }
        return edge;
    }
}
