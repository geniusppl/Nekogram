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

    /** A clearly vertical drag. Horizontal drags stay with paging between media. */
    static boolean isLevelDrag(float dx, float dy, float slop) {
        return Math.abs(dy) >= slop && Math.abs(dy) > Math.abs(dx) * 1.5f;
    }

    /** Keeps level drags away from the status bar, the controls and system edge gestures. */
    static boolean inLevelArea(float y, int height, int topInset, int bottomInset) {
        return height > topInset + bottomInset && y > topInset && y < height - bottomInset;
    }

    /** New level in 0..1. distanceUp is positive when the finger moved up. */
    static float level(float start, float distanceUp, float fullRange) {
        if (fullRange <= 0) return start;
        return Math.max(0f, Math.min(1f, start + distanceUp / fullRange));
    }

    static int volumeStep(float level, int min, int max) {
        return Math.round(min + Math.max(0f, Math.min(1f, level)) * (max - min));
    }
}
