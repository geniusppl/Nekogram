package org.telegram.messenger;

import android.util.AtomicFile;

import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;

/**
 * Flushes download data and resume points off the download queue, so that
 * fsync never delays the next chunk request or the completion callback.
 */
final class DownloadBatchSync {

    interface ErrorHandler {
        void onError(IOException e);
    }

    private static final DispatchQueue queue = new DispatchQueue("downloadSync");

    private final Object lock = new Object();
    private int generation;

    /**
     * Saves a resume point. {@code ranges} holds start/end pairs of the missing bytes, copied by the
     * caller after the data outside them was written.
     */
    void checkpoint(File data, AtomicFile target, long[] ranges, ErrorHandler errorHandler) {
        final int expected;
        synchronized (lock) {
            expected = generation;
        }
        queue.postRunnable(() -> {
            try (RandomAccessFile in = new RandomAccessFile(data, "r")) {
                // Data must be durable before the resume point that refers to it.
                in.getFD().sync();
                synchronized (lock) {
                    if (expected != generation) {
                        return;
                    }
                    write(target, ranges);
                }
            } catch (IOException e) {
                synchronized (lock) {
                    if (expected != generation) {
                        return;
                    }
                }
                errorHandler.onError(e);
            }
        });
    }

    /** After this returns, no resume point queued earlier can be written. */
    void invalidate() {
        synchronized (lock) {
            generation++;
        }
    }

    /**
     * Flushes a finished file without making the caller wait. The file is opened here, so a rename
     * that follows does not matter.
     */
    static void flushFinished(File data) {
        try {
            RandomAccessFile in = new RandomAccessFile(data, "r");
            queue.postRunnable(() -> {
                try (RandomAccessFile file = in) {
                    file.getFD().sync();
                } catch (IOException e) {
                    FileLog.e(e, false);
                }
            });
        } catch (IOException e) {
            FileLog.e(e, false);
        }
    }

    private static void write(AtomicFile target, long[] ranges) throws IOException {
        FileOutputStream file = target.startWrite();
        try {
            DataOutputStream out = new DataOutputStream(file);
            out.writeInt(ranges.length / 2);
            for (long value : ranges) {
                out.writeLong(value);
            }
            out.flush();
            file.getFD().sync();
            target.finishWrite(file);
        } catch (IOException e) {
            target.failWrite(file);
            throw e;
        }
    }
}
