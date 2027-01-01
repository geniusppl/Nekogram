package org.telegram.ui.Components;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.TextPaint;
import android.view.View;

/** Icon, bar and percentage shown while dragging to change brightness or volume. */
public class VideoLevelOverlayView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Runnable hide = () -> animate().alpha(0f).setDuration(200).withEndAction(() -> setVisibility(INVISIBLE)).start();
    private Drawable icon;
    private int iconRes;
    private float level;

    public VideoLevelOverlayView(Context context) {
        super(context);
        textPaint.setTextSize(dp(13));
        textPaint.setColor(0xffffffff);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void show(int res, float value) {
        if (res != iconRes) {
            iconRes = res;
            icon = getContext().getResources().getDrawable(res).mutate();
            icon.setTint(0xffffffff);
        }
        level = Math.max(0f, Math.min(1f, value));
        removeCallbacks(hide);
        animate().cancel();
        setAlpha(1f);
        setVisibility(VISIBLE);
        invalidate();
    }

    public void hideSoon() {
        removeCallbacks(hide);
        if (getVisibility() == VISIBLE) postDelayed(hide, 500);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        final float w = getWidth(), h = getHeight(), middle = h / 2f;
        rect.set(0, 0, w, h);
        paint.setColor(0xb0000000);
        canvas.drawRoundRect(rect, middle, middle, paint);
        if (icon != null) {
            icon.setBounds(dp(14), (int) middle - dp(12), dp(38), (int) middle + dp(12));
            icon.draw(canvas);
        }
        final float left = dp(48), right = w - dp(56);
        paint.setColor(0x55ffffff);
        rect.set(left, middle - dp(2), right, middle + dp(2));
        canvas.drawRoundRect(rect, dp(2), dp(2), paint);
        paint.setColor(0xffffffff);
        rect.right = left + (right - left) * level;
        canvas.drawRoundRect(rect, dp(2), dp(2), paint);
        canvas.drawText(Math.round(level * 100) + "%", w - dp(14), middle - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint);
    }
}
