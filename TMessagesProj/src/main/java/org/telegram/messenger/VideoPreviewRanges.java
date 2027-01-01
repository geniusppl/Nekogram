package org.telegram.messenger;

import java.io.IOException;

/** Waits for one byte range of a running download. No Android types, so it can be unit tested. */
public final class VideoPreviewRanges {
    public interface Range {
        /** Bytes already on disk starting at position, at most size. */
        int available(long position, int size);
        /** Asks the running download to fetch the chunk at position next. */
        void request(long position);
    }

    /** Null means "only use what is already on disk". */
    public interface Fetch {
        boolean cancelled();
    }

    private static final long POLL_MS = 50;

    private VideoPreviewRanges() {}

    public static int await(Range range, Fetch fetch, long position, int size, long deadlineNanos) throws IOException {
        int available = range.available(position, size);
        if (available > 0) return available;
        if (fetch == null) throw new IOException("Preview range not downloaded");
        if (fetch.cancelled()) throw new IOException("Preview no longer wanted");
        range.request(position);
        while (System.nanoTime() - deadlineNanos < 0) {
            try {
                Thread.sleep(POLL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(e);
            }
            if (fetch.cancelled()) throw new IOException("Preview no longer wanted");
            available = range.available(position, size);
            if (available > 0) return available;
        }
        throw new IOException("Preview range timed out");
    }
}
