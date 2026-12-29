package org.telegram.ui.Components.liquidglass;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.RecyclerListView;

import tw.nekomimi.nekogram.glass.GlassDialogCards;
import tw.nekomimi.nekogram.glass.NekoGlass;

/**
 * M4: a sectioned list (settings, contacts) as glass cards over the M3 backdrop, with a press lens on
 * the touched row. The card face is baked once per width and nine-sliced to any section height, so
 * scrolling costs one round rect and three bitmap draws per section and samples nothing.
 */
public final class ListGlass {

    /** Call after {@code list.setSections()}. Does nothing when the surface's switch is off. */
    public static void apply(RecyclerListView list, String key, Theme.ResourcesProvider resourcesProvider) {
        if (!PanelGlass.on(key) || !list.hasSections()) return;
        // the flat colour the decoration would paint between the cards would hide the backdrop
        list.setSectionsDrawBackground(false);
        list.setBackground(new GlassDialogCards.Backdrop());
        final Face face = new Face();
        final float radius = AndroidUtilities.dp(16); // the radius setSections() clips rows and selector to
        list.setSectionsBackgroundDrawer((canvas, rect, topRadius, bottomRadius, alpha) -> {
            final int base = Theme.getColor(Theme.key_windowBackgroundWhite, resourcesProvider);
            face.draw(canvas, rect, radius, topRadius, bottomRadius,
                    PanelGlass.luminance(base) < .5f, alpha);
        });
        list.setNekoRowLens(new RowLens(list));
        list.setNekoRowDividers(new RowDividers(resourcesProvider));
    }

    private static final class Face {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF body = new RectF();
        private final RectF dst = new RectF();
        private final Rect src = new Rect();
        private Bitmap bitmap;
        private int width, margin, cap;
        private boolean bakedDark, bakedHq;

        void draw(Canvas canvas, RectF rect, float radius, float topRadius, float bottomRadius,
                  boolean dark, float alpha) {
            final int w = Math.round(rect.width());
            if (w <= 0 || rect.height() <= 0 || alpha <= .01f) return;
            if (bitmap == null || w != width || dark != bakedDark || bakedHq != NekoGlass.isGlassHq()) bake(w, radius, dark);
            final float a = Math.min(1, alpha);
            body.set(rect);
            canvas.save();
            // a square end (the card goes on past this rect): extend it and cut the corners off
            if (topRadius < radius * .99f) {
                body.top -= cap;
                canvas.clipRect(rect.left - margin, rect.top, rect.right + margin, rect.bottom + margin);
            }
            if (bottomRadius < radius * .99f) {
                body.bottom += cap;
                canvas.clipRect(rect.left - margin, rect.top - margin, rect.right + margin, rect.bottom);
            }
            fill.setColor(Theme.multAlpha(dark ? 0xff282828 : 0xffffffff,
                    NekoGlass.fillAlpha(dark ? .46f : .66f) * a));
            canvas.drawRoundRect(body, radius, radius, fill);

            bitmapPaint.setAlpha(Math.round(255 * a));
            final float end = Math.min(cap, body.height() / 2);
            final int h = bitmap.getHeight(), bw = bitmap.getWidth();
            final float left = body.left - margin, right = left + bw;
            src.set(0, 0, bw, margin + Math.round(end));
            dst.set(left, body.top - margin, right, body.top + end);
            canvas.drawBitmap(bitmap, src, dst, bitmapPaint);
            src.set(0, h - margin - Math.round(end), bw, h);
            dst.set(left, body.bottom - end, right, body.bottom + margin);
            canvas.drawBitmap(bitmap, src, dst, bitmapPaint);
            if (body.height() > 2 * cap) {
                src.set(0, margin + cap, bw, margin + cap + 2);
                dst.set(left, body.top + cap, right, body.bottom - cap);
                canvas.drawBitmap(bitmap, src, dst, bitmapPaint);
            }
            canvas.restore();
        }

        private void bake(int w, float radius, boolean dark) {
            final float d = AndroidUtilities.density;
            width = w;
            bakedDark = dark;
            bakedHq = NekoGlass.isGlassHq();
            margin = (int) Math.ceil(10 * d);
            cap = (int) Math.ceil(radius + 5 * d);
            final int h = 2 * cap + 2;
            bitmap = Bitmap.createBitmap(w + 2 * margin, h + 2 * margin, Bitmap.Config.ARGB_8888);
            final Canvas c = new Canvas(bitmap);
            final RectF card = new RectF(margin, margin, margin + w, margin + h);
            // soft shadow, outside the card only so it never dirties the translucent fill
            final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xff000000);
            p.setShadowLayer(6 * d, 0, 2 * d, dark ? 0x50000000 : 0x18000000);
            c.drawRoundRect(card, radius, radius, p);
            p.clearShadowLayer();
            p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
            final Path cut = new Path();
            cut.addRoundRect(card, radius, radius, Path.Direction.CW);
            c.drawPath(cut, p);
            // the M3 card face: top sheen, seven-colour fringe, inner dark edge, bright rim
            c.drawBitmap(PanelGlass.bakeCardFace(w, h, radius, dark, d), margin, margin, null);
            bitmap.prepareToDraw();
        }
    }

    private ListGlass() {}
}
