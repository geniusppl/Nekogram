package org.telegram.messenger;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

public class VideoPreviewRangesTest {
    private static final class FakeRange implements VideoPreviewRanges.Range {
        final List<Long> requests = new ArrayList<>();
        int polls, readyAfter = Integer.MAX_VALUE;

        @Override
        public int available(long position, int size) {
            return ++polls >= readyAfter ? size : 0;
        }

        @Override
        public void request(long position) {
            requests.add(position);
        }
    }

    private static long in(long ms) {
        return System.nanoTime() + ms * 1_000_000;
    }

    @Test
    public void readsDownloadedBytesWithoutAsking() throws IOException {
        FakeRange range = new FakeRange();
        range.readyAfter = 1;
        assertEquals(64, VideoPreviewRanges.await(range, null, 10, 64, in(1000)));
        assertEquals(0, range.requests.size());
    }

    @Test
    public void localOnlyReadsNeverAsk() {
        FakeRange range = new FakeRange();
        assertThrows(IOException.class, () -> VideoPreviewRanges.await(range, null, 10, 64, in(1000)));
        assertEquals(0, range.requests.size());
    }

    @Test
    public void asksOnceThenWaitsForTheChunk() throws IOException {
        FakeRange range = new FakeRange();
        range.readyAfter = 4;
        assertEquals(64, VideoPreviewRanges.await(range, () -> false, 4096, 64, in(2000)));
        assertEquals(1, range.requests.size());
        assertEquals(Long.valueOf(4096), range.requests.get(0));
    }

    @Test
    public void stopsWhenNoLongerWantedOrTimedOut() {
        FakeRange range = new FakeRange();
        assertThrows(IOException.class, () -> VideoPreviewRanges.await(range, () -> true, 0, 1, in(1000)));
        assertEquals(0, range.requests.size());
        assertThrows(IOException.class, () -> VideoPreviewRanges.await(range, () -> range.polls > 2, 0, 1, in(5000)));
        assertThrows(IOException.class, () -> VideoPreviewRanges.await(range, () -> false, 0, 1, in(120)));
    }
}
