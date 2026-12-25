package org.telegram.ui.Components.glass.design;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.blur3.drawable.BlurredBackgroundDrawable;

/**
 * Unified Liquid Glass search bar with leading search icon, animated clear button,
 * optional trailing accessory slot, and focus-reactive specular rim highlight.
 */
public class GlassSearch extends LinearLayout {

    public interface OnQueryChangeListener {
        void onQueryChanged(String query);
    }

    private final Theme.ResourcesProvider resourcesProvider;
    private final GlassSurfaceDrawable glassDrawable;
    private final ImageView searchIcon;
    private final EditText editText;
    private final ImageView clearButton;
    private final FrameLayout accessorySlot;
    private OnQueryChangeListener queryListener;

    public GlassSearch(@NonNull Context context) {
        this(context, null);
    }

    public GlassSearch(@NonNull Context context, @Nullable Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        this.glassDrawable = new GlassSurfaceDrawable(GlassMaterial.Variant.FROSTED, resourcesProvider)
                .setPill(true);

        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setMinimumHeight(dp(44));
        setPadding(dp(14), dp(4), dp(10), dp(4));
        setBackground(glassDrawable);

        searchIcon = new ImageView(context);
        searchIcon.setImageResource(R.drawable.outline_search_1_24);
        searchIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        addView(searchIcon, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        editText = new EditText(context);
        editText.setBackground(null);
        editText.setSingleLine(true);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_FILTER);
        editText.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        editText.setPadding(0, 0, 0, 0);
        editText.setOnFocusChangeListener((v, hasFocus) -> glassDrawable.setFocusProgress(hasFocus ? 1f : 0f));
        editText.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                boolean hasText = s != null && s.length() > 0;
                clearButton.setVisibility(hasText ? VISIBLE : GONE);
                if (queryListener != null) {
                    queryListener.onQueryChanged(s == null ? "" : s.toString());
                }
            }
        });
        addView(editText, LayoutHelper.createLinear(0, LayoutHelper.MATCH_PARENT, 1f, Gravity.CENTER_VERTICAL));

        clearButton = new ImageView(context);
        clearButton.setImageResource(R.drawable.miniplayer_close);
        clearButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        clearButton.setVisibility(GONE);
        clearButton.setPadding(dp(4), dp(4), dp(4), dp(4));
        clearButton.setOnClickListener(v -> editText.setText(""));
        addView(clearButton, LayoutHelper.createLinear(28, 28, Gravity.CENTER_VERTICAL, 4, 0, 0, 0));

        accessorySlot = new FrameLayout(context);
        accessorySlot.setVisibility(GONE);
        addView(accessorySlot, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 0, 0));

        updateColors();
    }

    public GlassSearch setHint(@Nullable CharSequence hint) {
        editText.setHint(hint);
        return this;
    }

    public GlassSearch setOnQueryChangeListener(@Nullable OnQueryChangeListener listener) {
        this.queryListener = listener;
        return this;
    }

    public GlassSearch setBlurredBacking(@Nullable BlurredBackgroundDrawable backing) {
        glassDrawable.setBackingDrawable(backing);
        return this;
    }

    public EditText getEditText() {
        return editText;
    }

    public FrameLayout getAccessorySlot() {
        accessorySlot.setVisibility(VISIBLE);
        return accessorySlot;
    }

    public GlassSurfaceDrawable getGlassDrawable() {
        return glassDrawable;
    }

    public void updateColors() {
        GlassMaterial.Spec spec = GlassMaterial.resolve(GlassMaterial.Variant.FROSTED, resourcesProvider);
        glassDrawable.setSpec(spec);
        editText.setTextColor(spec.foregroundColor);
        editText.setHintTextColor(ColorUtils.setAlphaComponent(spec.foregroundColor, 130));
        int iconColor = ColorUtils.setAlphaComponent(spec.foregroundColor, 170);
        searchIcon.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
        clearButton.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
    }
}
