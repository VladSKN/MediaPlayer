package org.mediaplayer.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlaybackOrderTest {
    @TempDir
    Path tempDir;

    private File file(String name) throws Exception {
        return Files.createFile(tempDir.resolve(name)).toFile();
    }

    private Playlist playlist(File... files) {
        Playlist playlist = new Playlist();
        playlist.addAll(List.of(files));
        return playlist;
    }

    @Test
    void sequentialOrderStopsAtTheEndWhenRepeatIsOff() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        PlaybackOrder order = new PlaybackOrder(playlist(first, second));

        assertEquals(second, order.nextAfterEnd());
        assertNull(order.nextAfterEnd());
    }

    @Test
    void repeatAllWrapsBackToTheFirstTrack() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        PlaybackOrder order = new PlaybackOrder(playlist(first, second));
        order.setRepeatMode(RepeatMode.ALL);
        order.nextAfterEnd();

        assertEquals(first, order.nextAfterEnd());
    }

    @Test
    void repeatOneKeepsTheCurrentTrack() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        PlaybackOrder order = new PlaybackOrder(playlist(first, second));
        order.setRepeatMode(RepeatMode.ONE);

        assertEquals(first, order.nextAfterEnd());
        assertEquals(first, order.nextAfterEnd());
    }

    @Test
    void repeatModeCyclesThroughAllValues() {
        RepeatMode mode = RepeatMode.OFF;
        mode = mode.next();
        assertEquals(RepeatMode.ALL, mode);
        mode = mode.next();
        assertEquals(RepeatMode.ONE, mode);
        assertEquals(RepeatMode.OFF, mode.next());
    }

    @Test
    void manualNextWrapsEvenWhenRepeatIsOff() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        Playlist playlist = playlist(first, second);
        PlaybackOrder order = new PlaybackOrder(playlist);
        playlist.select(1);

        assertEquals(first, order.next());
        assertEquals(second, order.previous());
    }

    @Test
    void shuffleWithoutRepeatPlaysEveryTrackOnceAndStops() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        File third = file("third.mp3");
        PlaybackOrder order = new PlaybackOrder(playlist(first, second, third), new Random(42));
        order.setShuffle(true);

        List<File> played = new ArrayList<>();
        played.add(first);
        File next = order.nextAfterEnd();
        while (next != null) {
            played.add(next);
            next = order.nextAfterEnd();
        }

        assertEquals(3, played.size());
        assertEquals(3, new HashSet<>(played).size());
        assertTrue(played.containsAll(List.of(first, second, third)));
    }

    @Test
    void shuffleWithRepeatAllNeverRepeatsTheCurrentTrack() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        File third = file("third.mp3");
        Playlist playlist = playlist(first, second, third);
        PlaybackOrder order = new PlaybackOrder(playlist, new Random(7));
        order.setShuffle(true);
        order.setRepeatMode(RepeatMode.ALL);

        File current = playlist.current();
        for (int i = 0; i < 20; i++) {
            File next = order.nextAfterEnd();
            assertTrue(next != null && !next.equals(current));
            current = next;
            assertEquals(next, playlist.current());
        }
    }

    @Test
    void shuffleWithoutRepeatOnSingleTrackStops() throws Exception {
        File only = file("only.mp3");
        PlaybackOrder order = new PlaybackOrder(playlist(only));
        order.setShuffle(true);

        assertNull(order.nextAfterEnd());
    }

    @Test
    void shuffleRepeatAllOnSingleTrackKeepsPlayingIt() throws Exception {
        File only = file("only.mp3");
        PlaybackOrder order = new PlaybackOrder(playlist(only));
        order.setShuffle(true);
        order.setRepeatMode(RepeatMode.ALL);

        assertEquals(only, order.nextAfterEnd());
    }

    @Test
    void shufflePreviousReturnsToTheTrackPlayedBefore() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        File third = file("third.mp3");
        Playlist playlist = playlist(first, second, third);
        PlaybackOrder order = new PlaybackOrder(playlist, new Random(11));
        order.setShuffle(true);

        File played = order.next();
        assertTrue(played != null && !played.equals(first));
        assertEquals(first, order.previous());
        assertEquals(first, playlist.current());
    }

    @Test
    void cyclingRepeatKeepsShuffleProgress() throws Exception {
        File first = file("first.mp3");
        File second = file("second.mp3");
        File third = file("third.mp3");
        Playlist playlist = playlist(first, second, third);
        PlaybackOrder order = new PlaybackOrder(playlist, new Random(5));
        order.setShuffle(true);

        File next = order.nextAfterEnd();
        File remaining = List.of(first, second, third).stream()
                .filter(candidate -> !candidate.equals(first) && !candidate.equals(next))
                .findFirst().orElseThrow();
        order.setRepeatMode(RepeatMode.ALL);
        order.setRepeatMode(RepeatMode.OFF);

        assertEquals(remaining, order.nextAfterEnd());
        assertNull(order.nextAfterEnd());
    }

    @Test
    void emptyPlaylistNeverAdvances() {
        PlaybackOrder order = new PlaybackOrder(new Playlist());

        assertNull(order.nextAfterEnd());
        assertNull(order.next());
        assertNull(order.previous());
    }
}
