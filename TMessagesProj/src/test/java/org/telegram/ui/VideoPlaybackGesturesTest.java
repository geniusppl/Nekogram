package org.telegram.ui;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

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

    @Test
    public void levelDragNeedsAClearlyVerticalMove() {
        assertTrue(VideoPlaybackGestures.isLevelDrag(0, -40, 32));
        assertTrue(VideoPlaybackGestures.isLevelDrag(10, 40, 32));
        assertFalse(VideoPlaybackGestures.isLevelDrag(0, 31, 32));
        assertFalse(VideoPlaybackGestures.isLevelDrag(30, 40, 32));
        assertFalse(VideoPlaybackGestures.isLevelDrag(80, 5, 32));
    }

    @Test
    public void levelDragKeepsAwayFromScreenEdges() {
        assertFalse(VideoPlaybackGestures.inLevelArea(50, 2000, 100, 200));
        assertTrue(VideoPlaybackGestures.inLevelArea(101, 2000, 100, 200));
        assertTrue(VideoPlaybackGestures.inLevelArea(1799, 2000, 100, 200));
        assertFalse(VideoPlaybackGestures.inLevelArea(1800, 2000, 100, 200));
        assertFalse(VideoPlaybackGestures.inLevelArea(150, 250, 100, 200));
    }

    @Test
    public void upRaisesTheLevelAndEndsClamp() {
        assertEquals(0.75f, VideoPlaybackGestures.level(0.5f, 100, 400), 0.0001f);
        assertEquals(0.25f, VideoPlaybackGestures.level(0.5f, -100, 400), 0.0001f);
        assertEquals(1f, VideoPlaybackGestures.level(0.5f, 1000, 400), 0f);
        assertEquals(0f, VideoPlaybackGestures.level(0.5f, -1000, 400), 0f);
        assertEquals(0.5f, VideoPlaybackGestures.level(0.5f, 10, 0), 0f);
    }

    @Test
    public void mapsLevelsToVolumeSteps() {
        assertEquals(0, VideoPlaybackGestures.volumeStep(0f, 0, 15));
        assertEquals(15, VideoPlaybackGestures.volumeStep(1f, 0, 15));
        assertEquals(8, VideoPlaybackGestures.volumeStep(0.5f, 1, 15));
        assertEquals(1, VideoPlaybackGestures.volumeStep(-1f, 1, 15));
    }
}
