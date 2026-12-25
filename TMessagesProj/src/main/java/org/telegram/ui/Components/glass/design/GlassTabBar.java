package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;
import androidx.dynamicanimation.animation.FloatPropertyCompat;
import androidx.dynamicanimation.animation.SpringAnimation;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

import java.util.ArrayList;
import java.util.List;

import tw.nekomimi.nekogram.NekoConfig;

/**
 * Floating Liquid Glass bottom navigation bar with a moving glass lens pill,
 * spring travel physics, and icon+label selection transitions.
 * Complements Telegram's MainTabsLayout for standalone glass screens and sheets.
 */
public class GlassTabBar extends LinearLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    public static final class Item {
        @DrawableRes public final int iconRes;
        public final CharSequence title;

        public Item(@DrawableRes int iconRes, @NonNull CharSequence title) {
            this.iconRes = iconRes;
            this.title = title;
        }
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private final Paint lensPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF lensRect = new RectF();
    private final List<LinearLayout> itemViews = new ArrayList<>();
    private final List<ImageView> iconViews = new ArrayList<>();
    private final List<TextView> labelViews = new ArrayList<>();

    private int selectedIndex;
    private float lensLeft;
    private float lensRight;
    private OnTabSelectedListener listener;

    private final SpringAnimation leftSpring;
    private final SpringAnimation rightSpring;

    private static final FloatPropertyCompat<GlassTabBar> LENS_LEFT_PROP = new FloatPropertyCompat<>("glassTabBarLeft") {
        @Override public float getValue(GlassTabBar view) { return view.lensLeft; }
        @Override public void setValue(GlassTabBar view, float value) { view.lensLeft = value; view.invalidate(); }
    };

    private static final FloatPropertyCompat<GlassTabBar> LENS_RIGHT_PROP = new FloatPropertyCompat<>("glassTabBarRight") {
        @Override public float getValue(GlassTabBar view) { return view.lensRight; }
        @Override public void setValue(GlassTabBar view, float value) { view.lensRight = value; view.invalidate(); }
    };

    public GlassTabBar(@NonNull Context context) {
        this(context, null);
    }

    public GlassTabBar(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(GlassMaterial.Variant.FROSTED, resourcesProvider)
                .setPill(true);

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(6), dp(6), dp(6), dp(6));
        setMinimumHeight(dp(62));
        setWillNotDraw(false);
        setBackground(glassDrawable);

        lensRimPaint.setStyle(Paint.Style.STROKE);
        lensRimPaint.setStrokeWidth(dp(1) * 0.55f);

        leftSpring = new SpringAnimation(this, LENS_LEFT_PROP, 0f);
        leftSpring.setSpring(GlassMotion.createLensSpring(0f));

        rightSpring = new SpringAnimation(this, LENS_RIGHT_PROP, 0f);
        rightSpring.setSpring(GlassMotion.createLensSpring(0f));

        updateColors();
    }

    public GlassTabBar setOnTabSelectedListener(@Nullable OnTabSelectedListener listener) {
        this.listener = listener;
        return this;
    }

    public GlassTabBar setBlurredBacking(@Nullable BlurredBackgroundDrawable backing) {
        glassDrawable.setBackingDrawable(backing);
        return this;
    }

    public GlassTabBar setItems(@NonNull Item... items) {
        removeAllViews();
        itemViews.clear();
        iconViews.clear();
        labelViews.clear();

        for (int i = 0; i < items.length; i++) {
            final int index = i;
            Item item = items[i];
            LinearLayout cell = new LinearLayout(getContext());
            cell.setOrientation(VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(8), dp(6), dp(8), dp(6));
            cell.setClickable(true);
            cell.setOnClickListener(v -> selectTab(index, true));

            ImageView icon = new ImageView(getContext());
            icon.setImageResource(item.iconRes);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            cell.addView(icon, LayoutHelper.createLinear(24, 24, Gravity.CENTER_HORIZONTAL));

            TextView label = new TextView(getContext());
            label.setText(item.title);
            label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
            label.setTypeface(AndroidUtilities.bold());
            label.setSingleLine(true);
            label.setGravity(Gravity.CENTER);
            cell.addView(label, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL, 0, 2, 0, 0));

            itemViews.add(cell);
            iconViews.add(icon);
            labelViews.add(label);
            addView(cell, new LayoutParams(0, LayoutParams.MATCH_PARENT, 1f));
        }

        selectedIndex = 0;
        applySelectionColors();
        post(() -> snapLensTo(selectedIndex));
        return this;
    }

    public void selectTab(int index, boolean animated) {
        if (index < 0 || index >= itemViews.size()) {
            return;
        }
        boolean changed = this.selectedIndex != index;
        this.selectedIndex = index;
        applySelectionColors();
        View target = itemViews.get(index);
        if (animated && !GlassMotion.isReducedMotion()) {
            leftSpring.animateToFinalPosition(target.getLeft());
            rightSpring.animateToFinalPosition(target.getRight());
            target.animate().cancel();
            target.setScaleX(0.94f);
            target.setScaleY(0.94f);
            target.animate().scaleX(1f).scaleY(1f).setDuration(180L).setInterpolator(GlassMotion.DECEL_INTERPOLATOR).start();
        } else {
            snapLensTo(index);
        }
        if (changed && listener != null) {
            listener.onTabSelected(index);
        }
    }

    public void setScrollElevationProgress(float progress01) {
        glassDrawable.setScrollElevationProgress(progress01);
    }

    private void snapLensTo(int index) {
        if (index < 0 || index >= itemViews.size()) {
            return;
        }
        View target = itemViews.get(index);
        leftSpring.cancel();
        rightSpring.cancel();
        lensLeft = target.getLeft();
        lensRight = target.getRight();
        invalidate();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (lensRight <= lensLeft && !itemViews.isEmpty()) {
            snapLensTo(selectedIndex);
        }
    }

    public void updateColors() {
        glassDrawable.setSpec(GlassMaterial.resolve(GlassMaterial.Variant.FROSTED, resourcesProvider));
        applySelectionColors();
        invalidate();
    }

    private void applySelectionColors() {
        boolean isDark = GlassMaterial.isDarkTheme(resourcesProvider);
        int selected = Theme.getColor(Theme.key_glass_tabSelected, resourcesProvider);
        int unselected = ColorUtils.setAlphaComponent(
                Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider),
                isDark ? 165 : 150
        );
        for (int i = 0; i < itemViews.size(); i++) {
            int color = i == selectedIndex ? selected : unselected;
            iconViews.get(i).setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            labelViews.get(i).setTextColor(color);
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        if (lensRight > lensLeft + 2f) {
            boolean isDark = GlassMaterial.isDarkTheme(resourcesProvider);
            lensRect.set(lensLeft, getPaddingTop(), lensRight, getHeight() - getPaddingBottom());
            float r = lensRect.height() * 0.5f;
            int selected = Theme.getColor(Theme.key_glass_tabSelected, resourcesProvider);
            lensPaint.setColor(ColorUtils.setAlphaComponent(selected, isDark ? 36 : 26));
            canvas.drawRoundRect(lensRect, r, r, lensPaint);

            if (NekoConfig.liquidGlassEnabled && NekoConfig.strokeOnViews) {
                GlassSurfaceDrawable.drawTopSheen(canvas, lensRect, r, isDark, 0.35f);
                lensRimPaint.setColor(isDark ? 0x2EFFFFFF : 0xA0FFFFFF);
                canvas.drawRoundRect(lensRect, r, r, lensRimPaint);
            }
        }
    }
}
