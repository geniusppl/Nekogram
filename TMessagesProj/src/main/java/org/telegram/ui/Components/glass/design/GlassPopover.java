package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.PopupWindow;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.ActionBar.Theme;

/**
 * Anchored floating Liquid Glass popover container with screen-edge clamping
 * and restrained spring entrance/exit transitions.
 */
public class GlassPopover {

    private final PopupWindow popupWindow;
    private final FrameLayout rootContainer;
    private final GlassSurfaceDrawable glassDrawable;
    private boolean dismissing;

    public GlassPopover(
            @NonNull Context context,
            @NonNull View content,
            @Nullable Theme.ResourcesProvider resourcesProvider
    ) {
        glassDrawable = new GlassSurfaceDrawable(GlassMaterial.Variant.ELEVATED, resourcesProvider)
                .setRadius(dp(GlassMaterial.RADIUS_CARD_DP));

        rootContainer = new FrameLayout(context);
        int pad = dp(8);
        rootContainer.setPadding(pad, pad, pad, pad);
        rootContainer.setBackground(glassDrawable);
        rootContainer.setElevation(dp(12));
        rootContainer.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        popupWindow = new PopupWindow(
                rootContainer,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
        );
        popupWindow.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popupWindow.setOutsideTouchable(true);
        popupWindow.setClippingEnabled(true);
        popupWindow.setElevation(dp(12));
    }

    public GlassSurfaceDrawable getGlassDrawable() {
        return glassDrawable;
    }

    public void showAsDropDown(@NonNull View anchor, int xOff, int yOff) {
        dismissing = false;
        popupWindow.showAsDropDown(anchor, xOff, yOff, Gravity.START);
        GlassMotion.animatePanelEnter(rootContainer, -dp(8));
    }

    public void showAtLocation(@NonNull View parent, int gravity, int x, int y) {
        dismissing = false;
        popupWindow.showAtLocation(parent, gravity, x, y);
        GlassMotion.animatePanelEnter(rootContainer, dp(8));
    }

    public boolean isShowing() {
        return popupWindow.isShowing();
    }

    public void dismiss() {
        if (dismissing || !popupWindow.isShowing()) {
            return;
        }
        dismissing = true;
        GlassMotion.animatePanelExit(rootContainer, -dp(6), () -> {
            popupWindow.dismiss();
            dismissing = false;
        });
    }
}
