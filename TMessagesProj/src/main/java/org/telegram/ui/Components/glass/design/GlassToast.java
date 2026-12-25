package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;

/**
 * Floating Liquid Glass toast notification pill with optional icon, action label,
 * and automatic spring entrance/dismissal.
 */
public class GlassToast extends LinearLayout {

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private final ImageView iconView;
    private final TextView messageView;
    private final TextView actionView;
    private final Runnable dismissRunnable = this::dismiss;

    public GlassToast(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(GlassMaterial.Variant.ELEVATED, resourcesProvider)
                .setPill(true);

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(16), dp(10), dp(16), dp(10));
        setBackground(glassDrawable);
        setElevation(dp(8));

        iconView = new ImageView(context);
        iconView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        iconView.setVisibility(GONE);
        addView(iconView, LayoutHelper.createLinear(20, 20, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        messageView = new TextView(context);
        messageView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        messageView.setMaxLines(2);
        messageView.setEllipsize(TextUtils.TruncateAt.END);
        addView(messageView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        actionView = new TextView(context);
        actionView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        actionView.setTypeface(AndroidUtilities.bold());
        actionView.setVisibility(GONE);
        actionView.setPadding(dp(12), dp(2), dp(2), dp(2));
        addView(actionView, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        updateColors();
    }

    public GlassToast setMessage(@NonNull CharSequence text) {
        messageView.setText(text);
        return this;
    }

    public GlassToast setIcon(@DrawableRes int resId) {
        if (resId == 0) {
            iconView.setVisibility(GONE);
        } else {
            iconView.setImageResource(resId);
            iconView.setVisibility(VISIBLE);
        }
        return this;
    }

    public GlassToast setAction(@Nullable CharSequence label, @Nullable Runnable onAction) {
        if (TextUtils.isEmpty(label)) {
            actionView.setVisibility(GONE);
            actionView.setOnClickListener(null);
        } else {
            actionView.setText(label);
            actionView.setVisibility(VISIBLE);
            actionView.setOnClickListener(v -> {
                if (onAction != null) {
                    onAction.run();
                }
                dismiss();
            });
        }
        return this;
    }

    public void updateColors() {
        GlassMaterial.Spec spec = GlassMaterial.resolve(GlassMaterial.Variant.ELEVATED, resourcesProvider);
        glassDrawable.setSpec(spec);
        messageView.setTextColor(spec.foregroundColor);
        iconView.setColorFilter(new PorterDuffColorFilter(spec.foregroundColor, PorterDuff.Mode.SRC_IN));
        actionView.setTextColor(Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider));
    }

    public void showIn(@NonNull ViewGroup container, long durationMs) {
        removeCallbacks(dismissRunnable);
        if (getParent() != container) {
            if (getParent() instanceof ViewGroup) {
                ((ViewGroup) getParent()).removeView(this);
            }
            FrameLayout.LayoutParams lp = LayoutHelper.createFrame(
                    LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 20, 0, 20, 88
            );
            container.addView(this, lp);
        }
        GlassMotion.animatePanelEnter(this, dp(16));
        if (durationMs > 0) {
            postDelayed(dismissRunnable, durationMs);
        }
    }

    public void dismiss() {
        removeCallbacks(dismissRunnable);
        GlassMotion.animatePanelExit(this, dp(12), () -> {
            if (getParent() instanceof ViewGroup) {
                ((ViewGroup) getParent()).removeView(this);
            }
        });
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(dismissRunnable);
    }
}
