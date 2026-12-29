package org.telegram.messenger;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Download benchmark results, one line per record, oldest first. */
public final class DownloadBenchmarkHistory {

    public static final String FILE_NAME = "download_benchmark_history.csv";
    public static final int MAX_RECORDS = 100;

    public static final class Record {
        public final long timestamp;
        public final long bytes;
        public final long elapsedMs;
        public final double mbPerSecond;
        public final boolean premiumFloodWait;

        public Record(long timestamp, long bytes, long elapsedMs, double mbPerSecond, boolean premiumFloodWait) {
            this.timestamp = timestamp;
            this.bytes = bytes;
            this.elapsedMs = elapsedMs;
            this.mbPerSecond = mbPerSecond;
            this.premiumFloodWait = premiumFloodWait;
        }
    }

    private DownloadBenchmarkHistory() {
    }

    /** Returns the records oldest first. A missing file is an empty history; damaged lines are skipped. */
    public static synchronized List<Record> read(File file) throws IOException {
        ArrayList<Record> records = new ArrayList<>();
        if (!file.exists()) {
            return records;
        }
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] fields = line.split(",", -1);
                if (fields.length != 5) {
                    continue;
                }
                try {
                    records.add(new Record(Long.parseLong(fields[0]), Long.parseLong(fields[1]), Long.parseLong(fields[2]),
                            Double.parseDouble(fields[3]), "1".equals(fields[4])));
                } catch (NumberFormatException ignore) {
                }
            }
        }
        return records;
    }

    public static synchronized void append(File file, Record record) throws IOException {
        List<Record> records = read(file);
        records.add(record);
        StringBuilder text = new StringBuilder();
        for (Record r : records.subList(Math.max(0, records.size() - MAX_RECORDS), records.size())) {
            text.append(String.format(Locale.ROOT, "%d,%d,%d,%.4f,%d\n",
                    r.timestamp, r.bytes, r.elapsedMs, r.mbPerSecond, r.premiumFloodWait ? 1 : 0));
        }
        // Write a sibling file and rename, so an interrupted write keeps the old history.
        File temp = new File(file.getPath() + ".tmp");
        try (FileOutputStream output = new FileOutputStream(temp)) {
            output.write(text.toString().getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        }
        if (!temp.renameTo(file)) {
            throw new IOException("Cannot replace download benchmark history");
        }
    }

    public static synchronized void clear(File file) throws IOException {
        if (file.exists() && !file.delete()) {
            throw new IOException("Cannot delete download benchmark history");
        }
    }
}
