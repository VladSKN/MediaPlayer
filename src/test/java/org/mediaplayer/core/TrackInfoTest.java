package org.mediaplayer.core;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrackInfoTest {
    @Test
    void readsTitleArtistAndAlbumFromTags() {
        TrackInfo info = TrackInfo.fromProperties(
                Map.of("title", " Song ", "author", " Artist ", "album", " Album "), 120_000_000L);

        assertEquals("Song", info.title());
        assertEquals("Artist", info.artist());
        assertEquals("Album", info.album());
        assertEquals(120_000_000L, info.durationMicros());
        assertTrue(info.hasTitle());
        assertEquals("Artist - Song", info.displayName("fallback.mp3"));
    }

    @Test
    void fallsBackToFileNameWhenTagsAreMissing() {
        TrackInfo info = TrackInfo.fromProperties(null, 5_000_000L);

        assertFalse(info.hasTitle());
        assertEquals("track.mp3", info.displayName("track.mp3"));
    }

    @Test
    void usesArtistKeyAsWellAsAuthor() {
        TrackInfo info = TrackInfo.fromProperties(Map.of("title", "Song", "artist", "Singer"), 0);

        assertEquals("Singer", info.artist());
        assertEquals("Singer - Song", info.displayName("file.mp3"));
    }

    @Test
    void showsOnlyArtistWhenTitleIsEmpty() {
        TrackInfo info = TrackInfo.fromProperties(Map.of("author", "Singer"), 0);

        assertEquals("Singer", info.displayName("file.mp3"));
    }
}
