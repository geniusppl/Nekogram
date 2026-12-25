package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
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

import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

/**
 * Unified Liquid Glass popup/context menu surface with icons, subtle separators,
 * destructive item tinting, and spring press feedback.
 */
public class GlassMenu extends LinearLayout {

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private final int dividerColor;

    public GlassMenu(@NonNull Context context) {
        this(context, null);
    }

    public GlassMenu(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(GlassMaterial.Variant.ELEVATED, resourcesProvider)
                .setRadius(dp(GlassMaterial.RADIUS_CARD_DP));
        this.dividerColor = GlassMaterial.isDarkTheme(resourcesProvider) ? 0x1AFFFFFF : 0x12000000;

        setOrientation(VERTICAL);
        setPadding(dp(6), dp(6), dp(6), dp(6));
        setMinimumWidth(dp(196));
        setBackground(glassDrawable);
        setElevation(dp(10));
    }

    public GlassMenu setBlurredBacking(@Nullable BlurredBackgroundDrawable backing) {
        glassDrawable.setBackingDrawable(backing);
        return this;
    }

    public GlassMenu addItem(
            @DrawableRes int iconRes,
            @NonNull CharSequence title,
            @Nullable Runnable onClick
    ) {
        return addItem(iconRes, title, false, onClick);
    }

    public GlassMenu addItem(
            @DrawableRes int iconRes,
            @NonNull CharSequence title,
            boolean destructive,
            @Nullable Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(getContext());
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(44));
        row.setPadding(dp(12), dp(8), dp(14), dp(8));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(Theme.createRadSelectorDrawable(
                GlassMaterial.isDarkTheme(resourcesProvider) ? 0x18FFFFFF : 0x10000000,
                dp(10), dp(10)
        ));

        int color = destructive
                ? Theme.getColor(Theme.key_text_RedBold, resourcesProvider)
                : Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider);

        if (iconRes != 0) {
            ImageView icon = new ImageView(getContext());
            icon.setImageResource(iconRes);
            icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            icon.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN));
            row.addView(icon, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));
        }

        TextView label = new TextView(getContext());
        label.setText(title);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        label.setTextColor(color);
        label.setSingleLine(true);
        row.addView(label, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        GlassMotion.attachPressFeedback(row, null, 0.97f);
        row.setOnClickListener(v -> {
            if (onClick != null) {
                onClick.run();
            }
        });
        addView(row, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return this;
    }

    public GlassMenu addSeparator() {
        View divider = new View(getContext());
        divider.setBackgroundColor(dividerColor);
        addView(divider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 10, 4, 10, 4));
        return this;
    }

    public void updateColors() {
        glassDrawable.setSpec(GlassMaterial.resolve(GlassMaterial.Variant.ELEVATED, resourcesProvider));
    }

    public int getMutedTextColor() {
        return ColorUtils.setAlphaComponent(
                Theme.getColor(Theme.key_actionBarDefaultSubmenuItem, resourcesProvider), 160);
    }
}
