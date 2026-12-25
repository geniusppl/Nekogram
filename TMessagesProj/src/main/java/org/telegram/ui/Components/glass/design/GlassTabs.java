package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import java.util.List;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Segmented Liquid Glass tab control ("Travel" verb).
 * The active tab indicator glides between segments as a refracting glass lens pill
 * driven by spring physics.
 */
public class GlassTabs extends LinearLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(int index, CharSequence label);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable backgroundDrawable;
    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF lensRect = new RectF();
    private final List<TextView> tabViews = new ArrayList<>();

    private int selectedIndex;
    private float lensLeft;
    private float lensRight;
    private OnTabSelectedListener listener;

    private final SpringAnimation leftSpring;
    private final SpringAnimation rightSpring;

    private static final FloatPropertyCompat<GlassTabs> LENS_LEFT_PROP = new FloatPropertyCompat<>("glassTabsLeft") {
        @Override public float getValue(GlassTabs view) { return view.lensLeft; }
        @Override public void setValue(GlassTabs view, float value) { view.lensLeft = value; view.invalidate(); }
    };

    private static final FloatPropertyCompat<GlassTabs> LENS_RIGHT_PROP = new FloatPropertyCompat<>("glassTabsRight") {
        @Override public float getValue(GlassTabs view) { return view.lensRight; }
        @Override public void setValue(GlassTabs view, float value) { view.lensRight = value; view.invalidate(); }
    };

    public GlassTabs(@NonNull Context context) {
        this(context, null);
    }

    public GlassTabs(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.backgroundDrawable = new GlassSurfaceDrawable(GlassMaterial.Variant.SUBTLE, resourcesProvider)
                .setPill(true)
                .setDrawShadow(false);

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(4), dp(4), dp(4), dp(4));
        setWillNotDraw(false);
        setBackground(backgroundDrawable);

        lensStrokePaint.setStyle(Paint.Style.STROKE);
        lensStrokePaint.setStrokeWidth(dp(1) * 0.6f);

        leftSpring = new SpringAnimation(this, LENS_LEFT_PROP, 0f);
        leftSpring.setSpring(GlassMotion.createLensSpring(0f));

        rightSpring = new SpringAnimation(this, LENS_RIGHT_PROP, 0f);
        rightSpring.setSpring(GlassMotion.createLensSpring(0f));

        updateColors();
    }

    public GlassTabs setOnTabSelectedListener(@Nullable OnTabSelectedListener listener) {
        this.listener = listener;
        return this;
    }

    public GlassTabs setTabs(@NonNull CharSequence... labels) {
        removeAllViews();
        tabViews.clear();
        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView tv = new TextView(getContext());
            tv.setText(labels[i]);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            tv.setTypeface(AndroidUtilities.bold());
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setPadding(dp(12), dp(8), dp(12), dp(8));
            tv.setOnClickListener(v -> selectTab(index, true));
            tabViews.add(tv);
            addView(tv, new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        }
        selectedIndex = 0;
        updateTabTextColors();
        post(() -> snapLensTo(selectedIndex));
        return this;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public void selectTab(int index, boolean animated) {
        if (index < 0 || index >= tabViews.size()) {
            return;
        }
        boolean changed = this.selectedIndex != index;
        this.selectedIndex = index;
        updateTabTextColors();
        if (animated && !GlassMotion.isReducedMotion()) {
            View target = tabViews.get(index);
            leftSpring.animateToFinalPosition(target.getLeft());
            rightSpring.animateToFinalPosition(target.getRight());
        } else {
            snapLensTo(index);
        }
        if (changed && listener != null) {
            listener.onTabSelected(index, tabViews.get(index).getText());
        }
    }

    private void snapLensTo(int index) {
        if (index < 0 || index >= tabViews.size()) {
            return;
        }
        View target = tabViews.get(index);
        leftSpring.cancel();
        rightSpring.cancel();
        lensLeft = target.getLeft();
        lensRight = target.getRight();
        invalidate();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (lensRight <= lensLeft && !tabViews.isEmpty()) {
            snapLensTo(selectedIndex);
        }
    }

    public void updateColors() {
        GlassMaterial.Spec spec = GlassMaterial.resolve(GlassMaterial.Variant.SUBTLE, resourcesProvider);
        backgroundDrawable.setSpec(spec);
        updateTabTextColors();
        invalidate();
    }

    private void updateTabTextColors() {
        boolean isDark = GlassMaterial.isDarkTheme(resourcesProvider);
        int selectedColor = Theme.getColor(Theme.key_glass_tabSelectedText, resourcesProvider);
        int unselectedColor = ColorUtils.setAlphaComponent(
                Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider),
                isDark ? 175 : 155
        );
        for (int i = 0; i < tabViews.size(); i++) {
            tabViews.get(i).setTextColor(i == selectedIndex ? selectedColor : unselectedColor);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (lensRight > lensLeft + 2f) {
            boolean isDark = GlassMaterial.isDarkTheme(resourcesProvider);
            lensRect.set(lensLeft, getPaddingTop(), lensRight, getHeight() - getPaddingBottom());
            float r = lensRect.height() * 0.5f;
            int fill = isDark ? 0x2EFFFFFF : 0xD8FFFFFF;
            lensPaint.setColor(fill);
            canvas.drawRoundRect(lensRect, r, r, lensPaint);

            if (NekoConfig.liquidGlassEnabled && NekoConfig.strokeOnViews) {
                GlassSurfaceDrawable.drawTopSheen(canvas, lensRect, r, isDark, 0.5f);
                lensStrokePaint.setColor(isDark ? 0x38FFFFFF : 0xFFFFFFFF);
                canvas.drawRoundRect(lensRect, r, r, lensStrokePaint);
            }
        }
    }
}
