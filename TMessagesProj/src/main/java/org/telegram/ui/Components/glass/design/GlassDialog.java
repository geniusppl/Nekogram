package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

/**
 * Unified Liquid Glass modal dialog helper wrapping Nekogram's native AlertDialog.
 * Applies elevated translucent glass material, dual-mode light/dark blur,
 * and consistent corner radii while preserving 100% of AlertDialog behavior.
 */
public final class GlassDialog {

    private GlassDialog() {
    }

    /** Creates an AlertDialog.Builder pre-configured with Liquid Glass blur styling. */
    public static AlertDialog.Builder builder(@NonNull Context context) {
        return builder(context, null);
    }

    public static AlertDialog.Builder builder(
            @NonNull Context context,
            @Nullable Theme.ResourcesProvider resourcesProvider
    ) {
        AlertDialog.Builder builder = new AlertDialog.Builder(context, resourcesProvider);
        builder.setBlurredBackground(GlassMaterial.isDynamicBlurAllowed());
        return builder;
    }

    /** Wraps an arbitrary custom content view inside an elevated Liquid Glass card container. */
    public static GlassCard wrapContentView(
            @NonNull Context context,
            @NonNull View content,
            @Nullable Theme.ResourcesProvider resourcesProvider
    ) {
        GlassCard card = new GlassCard(context, GlassMaterial.Variant.ELEVATED, resourcesProvider)
                .setRadiusDp(GlassMaterial.RADIUS_DIALOG_DP);
        int pad = dp(18);
        card.setPadding(pad, pad, pad, pad);
        card.addView(content);
        return card;
    }

    /** Convenience helper for standard confirmation dialogs with Liquid Glass styling. */
    public static AlertDialog showConfirm(
            @NonNull Context context,
            @Nullable Theme.ResourcesProvider resourcesProvider,
            @NonNull CharSequence title,
            @NonNull CharSequence message,
            @NonNull CharSequence positiveText,
            @Nullable Runnable onPositive,
            @NonNull CharSequence negativeText
    ) {
        AlertDialog.Builder builder = builder(context, resourcesProvider)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(positiveText, (DialogInterface d, int which) -> {
                    if (onPositive != null) {
                        onPositive.run();
                    }
                })
                .setNegativeButton(negativeText, null);
        return builder.show();
    }
}
