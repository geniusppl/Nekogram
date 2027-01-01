package org.telegram.ui;

/** Coordinates are relative to the full-screen player's content area. */
final class VideoPlaybackGestures {
    private static final long SEEK_MS = 10_000;

    private VideoPlaybackGestures() {}

    static int zone(float x, int width) {
        if (width <= 0) return 0;
        if (x < width * 0.4f) return -1;
        if (x > width * 0.6f) return 1;
        return 0;
    }

    static long seekTarget(long position, long duration, int zone) {
        if (position < 0 || duration <= 0 || zone == 0) return position;
        if (zone < 0) return Math.max(0, Math.min(position, duration) - SEEK_MS);
        return position >= duration - SEEK_MS ? duration : position + SEEK_MS;
    }
}
