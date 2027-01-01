package org.telegram.messenger;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class VideoPreviewPlaylistTest {
    private static final String PLAYLIST = "#EXTM3U\r\n#EXT-X-VERSION:7\r\n"
            + "#EXT-X-MAP:URI=\"mtproto:1\",BYTERANGE=\"800@0\"\r\n"
            + "#EXTINF:6.0,\r\n#EXT-X-BYTERANGE:1000@800\r\nmtproto:1\r\n"
            + "#EXTINF:6.0,\r\n#EXT-X-BYTERANGE:2000\r\nmtproto:1\r\n"
            + "#EXTINF:2.5,\r\n#EXT-X-BYTERANGE:500@3800\r\nmtproto:1\r\n#EXT-X-ENDLIST\r\n";

    @Test
    public void picksInitAndTheFragmentAtATime() {
        VideoPreviewPlaylist playlist = VideoPreviewPlaylist.parse(PLAYLIST);
        assertNotNull(playlist);
        assertArrayEquals(new long[]{800, 1000}, playlist.rangesFor(0)[1]);
        assertArrayEquals(new long[]{1800, 2000}, playlist.rangesFor(6000)[1]);
        assertArrayEquals(new long[]{3800, 500}, playlist.rangesFor(12000)[1]);
        assertArrayEquals(new long[]{3800, 500}, playlist.rangesFor(999999)[1]);
        assertArrayEquals(new long[]{0, 800}, playlist.rangesFor(6000)[0]);
    }

    @Test
    public void mapsPositionsAcrossTheJoinedRanges() {
        long[][] ranges = {{0, 800}, {1800, 2000}};
        assertEquals(2800, VideoPreviewPlaylist.size(ranges));
        assertArrayEquals(new long[]{799, 1}, VideoPreviewPlaylist.map(ranges, 799));
        assertArrayEquals(new long[]{1800, 2000}, VideoPreviewPlaylist.map(ranges, 800));
        assertArrayEquals(new long[]{3799, 1}, VideoPreviewPlaylist.map(ranges, 2799));
        assertNull(VideoPreviewPlaylist.map(ranges, 2800));
        assertNull(VideoPreviewPlaylist.map(ranges, -1));
    }

    @Test
    public void rejectsPlaylistsItCannotCutSafely() {
        assertNull(VideoPreviewPlaylist.parse(null));
        assertNull(VideoPreviewPlaylist.parse("not a playlist"));
        assertNull(VideoPreviewPlaylist.parse("#EXTM3U\n#EXTINF:6,\n#EXT-X-BYTERANGE:10@0\na\n"));
        assertNull(VideoPreviewPlaylist.parse("#EXT-X-MAP:URI=\"a\",BYTERANGE=\"x@0\"\n"));
        assertNull(VideoPreviewPlaylist.parse("#EXT-X-MAP:URI=\"a\",BYTERANGE=\"8@0\"\n#EXTINF:6,\nsegment.m4s\n"));
    }
}
