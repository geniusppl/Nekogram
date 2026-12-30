package tw.nekomimi.nekogram.bowel;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.LocaleController;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;

import java.util.ArrayList;
import org.telegram.messenger.Utilities;

/** The skin gallery: two columns of small previews. */
public final class BowelPicker {

    private BowelPicker() {
    }

    public static String name(BowelPack p) {
        // show-titled packs get descriptive names
        final boolean zh = "zh".equals(LocaleController.getInstance().getCurrentLocale().getLanguage());
        switch (p.id) {
            case "mrrobot":
                return zh ? "终端红" : "Red terminal";
            case "machine":
                return zh ? "取景框" : "Viewfinder";
            case "samaritan":
                return zh ? "监视器" : "Monitor";
            default:
                return p.name(zh ? "zh" : "en");
        }
    }

    public static void show(Context context, String current, Utilities.Callback<String> picked) {
        final ArrayList<BowelPack> packs = Bowel.all();
        final LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        final AlertDialog[] dialog = new AlertDialog[1];
        LinearLayout row = null;
        for (int i = 0; i < packs.size(); i++) {
            if (i % 2 == 0) {
                row = new LinearLayout(context);
                column.addView(row, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
            }
            final BowelPack pack = packs.get(i);
            final LinearLayout tile = new LinearLayout(context);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(6), dp(6), dp(6), dp(6));
            final View preview = new View(context) {
                @Override
                protected void onDraw(Canvas canvas) {
                    Bowel.drawPreview(canvas, pack, getWidth(), getHeight(), "Aa");
                    if (pack.id.equals(current)) {
                        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                        p.setStyle(Paint.Style.STROKE);
                        p.setStrokeWidth(dp(3));
                        p.setColor(Theme.getColor(Theme.key_dialogTextBlack));
                        canvas.drawRect(dp(1.5f), dp(1.5f), getWidth() - dp(1.5f), getHeight() - dp(1.5f), p);
                    }
                }
            };
            tile.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(96)));
            final TextView label = new TextView(context);
            label.setText(name(pack));
            label.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
            label.setTextSize(13);
            label.setPadding(0, dp(4), 0, 0);
            tile.addView(label);
            tile.setOnClickListener(v -> {
                if (dialog[0] != null) dialog[0].dismiss();
                picked.run(pack.id);
            });
            row.addView(tile, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        if (row != null && packs.size() % 2 == 1) {
            row.addView(new View(context), new LinearLayout.LayoutParams(0, 1, 1f));
        }
        final ScrollView scroll = new ScrollView(context);
        scroll.addView(column);
        final AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle("Bowel");
        builder.setView(scroll);
        builder.setNegativeButton(LocaleController.getString(org.telegram.messenger.R.string.Cancel), null);
        dialog[0] = builder.show();
    }
}
