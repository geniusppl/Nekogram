package org.telegram.messenger;

import java.util.ArrayList;

/**
 * Reads the byte-range HLS playlist of one fragmented MP4 rendition, so a single fragment can be
 * decoded on its own: init segment followed by that fragment. No Android types.
 */
public final class VideoPreviewPlaylist {
    private static final class Segment {
        final long endMs, offset, length;

        Segment(long endMs, long offset, long length) {
            this.endMs = endMs;
            this.offset = offset;
            this.length = length;
        }
    }

    private final long initOffset, initLength;
    private final ArrayList<Segment> segments;

    private VideoPreviewPlaylist(long initOffset, long initLength, ArrayList<Segment> segments) {
        this.initOffset = initOffset;
        this.initLength = initLength;
        this.segments = segments;
    }

    /** Returns null unless this is a single-file fMP4 playlist with an init range. */
    public static VideoPreviewPlaylist parse(String text) {
        if (text == null) return null;
        long initOffset = 0, initLength = 0, nextOffset = 0, length = -1, offset = 0;
        double endSeconds = 0, duration = -1;
        final ArrayList<Segment> segments = new ArrayList<>();
        try {
            for (String raw : text.split("\n")) {
                final String line = raw.trim();
                if (line.startsWith("#EXT-X-MAP:")) {
                    final int start = line.indexOf("BYTERANGE=\"");
                    if (start < 0) return null;
                    final int end = line.indexOf('"', start + 11);
                    final String[] range = line.substring(start + 11, end).split("@");
                    initLength = Long.parseLong(range[0]);
                    initOffset = range.length > 1 ? Long.parseLong(range[1]) : 0;
                } else if (line.startsWith("#EXTINF:")) {
                    final int comma = line.indexOf(',');
                    duration = Double.parseDouble(line.substring(8, comma < 0 ? line.length() : comma));
                } else if (line.startsWith("#EXT-X-BYTERANGE:")) {
                    final String[] range = line.substring(17).split("@");
                    length = Long.parseLong(range[0]);
                    offset = range.length > 1 ? Long.parseLong(range[1]) : nextOffset;
                } else if (!line.isEmpty() && !line.startsWith("#")) {
                    if (length <= 0 || offset < 0 || duration < 0) return null;
                    endSeconds += duration;
                    segments.add(new Segment(Math.round(endSeconds * 1000), offset, length));
                    nextOffset = offset + length;
                    length = -1;
                    duration = -1;
                }
            }
        } catch (RuntimeException e) {
            return null;
        }
        if (initLength <= 0 || initOffset < 0 || segments.isEmpty()) return null;
        return new VideoPreviewPlaylist(initOffset, initLength, segments);
    }

    /** The file ranges, as {offset, length} pairs, that make a playable clip around timeMs. */
    public long[][] rangesFor(long timeMs) {
        Segment found = segments.get(segments.size() - 1);
        for (Segment segment : segments) {
            if (timeMs < segment.endMs) {
                found = segment;
                break;
            }
        }
        return new long[][]{{initOffset, initLength}, {found.offset, found.length}};
    }

    public static long size(long[][] ranges) {
        long total = 0;
        for (long[] range : ranges) total += range[1];
        return total;
    }

    /** Maps a position in the joined clip to {position in the file, bytes left in that range}. */
    public static long[] map(long[][] ranges, long position) {
        if (position < 0) return null;
        for (long[] range : ranges) {
            if (position < range[1]) return new long[]{range[0] + position, range[1] - position};
            position -= range[1];
        }
        return null;
    }
}
