package tw.nekomimi.nekogram.settings;

import android.view.View;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.DownloadBenchmarkHistory;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class NekoDownloadHistoryActivity extends BaseNekoSettingsActivity {

    private final int clearRow = rowId++;
    private final int recordRowStart = 100;

    private static File historyFile() {
        return new File(ApplicationLoader.getFilesDirFixed(), DownloadBenchmarkHistory.FILE_NAME);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null) {
            listView.adapter.update(false);
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        List<DownloadBenchmarkHistory.Record> records;
        try {
            records = DownloadBenchmarkHistory.read(historyFile());
        } catch (IOException e) {
            FileLog.e(e);
            items.add(UItem.asShadow(LocaleController.getString(R.string.DownloadHistoryReadFailed)));
            return;
        }
        if (records.isEmpty()) {
            items.add(UItem.asShadow(LocaleController.getString(R.string.DownloadHistoryEmpty)));
            return;
        }
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT);
        for (int i = records.size() - 1; i >= 0; i--) {
            DownloadBenchmarkHistory.Record record = records.get(i);
            String detail = String.format(Locale.ROOT, "%.2f MB · %.1f 秒 · %.2f MB/s%s",
                    record.bytes / 1_000_000.0, record.elapsedMs / 1000.0, record.mbPerSecond,
                    record.premiumFloodWait ? " · 会员限流" : "");
            items.add(TextDetailSettingsCellFactory.of(recordRowStart + i, dateFormat.format(new Date(record.timestamp)), detail));
        }
        items.add(UItem.asShadow(null));
        items.add(TextSettingsCellFactory.of(clearRow, LocaleController.getString(R.string.DownloadHistoryClear)).red());
        items.add(UItem.asShadow(null));
    }

    @Override
    protected void onItemClick(UItem item, View view, int position, float x, float y) {
        if (item.id != clearRow) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(getParentActivity(), resourcesProvider);
        builder.setTitle(LocaleController.getString(R.string.DownloadHistoryClear));
        builder.setMessage(LocaleController.getString(R.string.DownloadHistoryClearConfirm));
        builder.setPositiveButton(LocaleController.getString(R.string.Delete), (dialog, which) -> {
            try {
                DownloadBenchmarkHistory.clear(historyFile());
            } catch (IOException e) {
                FileLog.e(e);
            }
            listView.adapter.update(true);
        });
        builder.setNegativeButton(LocaleController.getString(R.string.Cancel), null);
        AlertDialog dialog = builder.create();
        showDialog(dialog);
        dialog.redPositive();
    }

    @Override
    protected String getActionBarTitle() {
        return LocaleController.getString(R.string.DownloadHistory);
    }
}
