package org.mediaplayer.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaylistTest {
    @TempDir
    Path tempDir;

    private File file(String name) throws Exception {
        return Files.createFile(tempDir.resolve(name)).toFile();
    }

    @Test
    void addingTracksSelectsFirstAndDoesNotAddDuplicates() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        Playlist playlist = new Playlist();

        int added = playlist.addAll(Arrays.asList(first, second, first, null));

        assertEquals(2, added);
        assertEquals(first, playlist.current());
        assertEquals(Arrays.asList(first, second), playlist.getTracks());
    }

    @Test
    void nextAndPreviousWrapAroundThePlaylist() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        Playlist playlist = new Playlist();
        playlist.addAll(Arrays.asList(first, second));

        assertEquals(second, playlist.next());
        assertEquals(first, playlist.next());
        assertEquals(second, playlist.previous());
    }

    @Test
    void navigationOnAnEmptyPlaylistReturnsNull() {
        Playlist playlist = new Playlist();

        assertNull(playlist.current());
        assertNull(playlist.next());
        assertNull(playlist.previous());
    }

    @Test
    void removingTheSelectedTrackSelectsTheNeighbour() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        File third = file("third.mp3");
        Playlist playlist = new Playlist();
        playlist.addAll(Arrays.asList(first, second, third));
        playlist.select(1);

        assertTrue(playlist.remove(1));

        assertEquals(third, playlist.current());
        assertEquals(Arrays.asList(first, third), playlist.getTracks());
    }

    @Test
    void removingATrackBeforeSelectionKeepsTheSameTrackSelected() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        Playlist playlist = new Playlist();
        playlist.addAll(Arrays.asList(first, second));
        playlist.select(1);

        playlist.remove(0);

        assertEquals(second, playlist.current());
        assertEquals(0, playlist.currentIndex());
    }

    @Test
    void removingTheLastTrackClearsSelection() throws Exception {
        File only = file("only.mp3");
        Playlist playlist = new Playlist();
        playlist.addAll(Arrays.asList(only));

        playlist.remove(0);

        assertTrue(playlist.isEmpty());
        assertNull(playlist.current());
        assertEquals(-1, playlist.currentIndex());
    }

    @Test
    void movingTracksKeepsTheSelectedTrackSelected() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        File third = file("third.mp3");
        Playlist playlist = new Playlist();
        playlist.addAll(Arrays.asList(first, second, third));
        playlist.select(2);

        assertTrue(playlist.move(2, 0));

        assertEquals(Arrays.asList(third, first, second), playlist.getTracks());
        assertEquals(third, playlist.current());
        assertEquals(0, playlist.currentIndex());
    }

    @Test
    void invalidOperationsAreIgnored() throws Exception {
        File first = file("first.mp3");
        Playlist playlist = new Playlist();
        playlist.addAll(Arrays.asList(first));

        assertFalse(playlist.remove(5));
        assertFalse(playlist.move(0, 3));
        assertNull(playlist.select(2));
        assertEquals(first, playlist.current());

        playlist.clear();
        assertTrue(playlist.isEmpty());
        assertEquals(-1, playlist.currentIndex());
    }
}
