package org.telegram.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class VideoPlaybackGesturesTest {
    @Test
    public void separatesSidesFromCenter() {
        assertEquals(-1, VideoPlaybackGestures.zone(0, 1000));
        assertEquals(-1, VideoPlaybackGestures.zone(399, 1000));
        assertEquals(0, VideoPlaybackGestures.zone(400, 1000));
        assertEquals(0, VideoPlaybackGestures.zone(500, 1000));
        assertEquals(0, VideoPlaybackGestures.zone(600, 1000));
        assertEquals(1, VideoPlaybackGestures.zone(601, 1000));
        assertEquals(1, VideoPlaybackGestures.zone(999, 1000));
        assertEquals(0, VideoPlaybackGestures.zone(0, 0));
    }

    @Test
    public void movesTenSecondsInEitherDirection() {
        assertEquals(40_000, VideoPlaybackGestures.seekTarget(50_000, 100_000, -1));
        assertEquals(60_000, VideoPlaybackGestures.seekTarget(50_000, 100_000, 1));
        assertEquals(50_000, VideoPlaybackGestures.seekTarget(50_000, 100_000, 0));
    }

    @Test
    public void clampsNearEndsAndOnShortClips() {
        assertEquals(0, VideoPlaybackGestures.seekTarget(3_000, 100_000, -1));
        assertEquals(100_000, VideoPlaybackGestures.seekTarget(98_000, 100_000, 1));
        assertEquals(0, VideoPlaybackGestures.seekTarget(3_000, 4_000, -1));
        assertEquals(4_000, VideoPlaybackGestures.seekTarget(3_000, 4_000, 1));
    }

    @Test
    public void leavesUnknownPlaybackPositionOrDurationAlone() {
        assertEquals(3_000, VideoPlaybackGestures.seekTarget(3_000, -1, 1));
        assertEquals(-1, VideoPlaybackGestures.seekTarget(-1, 100_000, 1));
    }
}
