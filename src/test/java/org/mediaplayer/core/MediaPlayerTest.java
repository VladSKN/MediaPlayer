package org.mediaplayer.core;

import javazoom.jlgui.basicplayer.BasicPlayerException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaPlayerTest {
    @TempDir
    Path tempDir;

    @Test
    void volumeIsClampedBeforeAnAudioFileIsOpened() {
        MediaPlayer player = new MediaPlayer();

        player.setVolumePercent(140);
        assertEquals(100, player.getVolumePercent());

        player.setVolumePercent(-1);
        assertEquals(0, player.getVolumePercent());
    }

    @Test
    void rejectsMissingTracksWithoutOpeningThem() {
        MediaPlayer player = new MediaPlayer();

        assertThrows(IllegalArgumentException.class,
                () -> player.play(new File("this-file-does-not-exist.mp3")));
        assertNull(player.getCurrentTrack());
    }

    @Test
    void rejectsNullTrack() {
        MediaPlayer player = new MediaPlayer();

        assertThrows(NullPointerException.class, () -> player.play(null));
    }

    @Test
    void stopAndResetForgetsTheCurrentTrack() throws Exception {
        MediaPlayer player = new MediaPlayer();

        player.stopAndReset();

        assertNull(player.getCurrentTrack());
        assertEquals(0, player.getDurationMicros());
        assertEquals(0, player.getPositionMicros());
    }

    @Test
    void failedOpenClearsTheCurrentTrack() throws Exception {
        File broken = Files.createFile(tempDir.resolve("broken.mp3")).toFile();
        MediaPlayer player = new MediaPlayer();

        assertThrows(BasicPlayerException.class, () -> player.play(broken));
        assertNull(player.getCurrentTrack());
        assertEquals(0, player.getDurationMicros());
        assertEquals(MediaPlayer.UNKNOWN, player.getStatus());
    }

    @Test
    void durationIsReadFromPropertiesWithFrameFallback() {
        List<TrackInfo> opened = new ArrayList<>();
        MediaPlayer player = new MediaPlayer();
        player.addPlaybackListener(new PlaybackListener() {
            @Override
            public void trackOpened(TrackInfo info) {
                opened.add(info);
            }
        });

        player.opened(null, Map.of("duration", 95_000_000L, "title", "Song", "author", "Artist"));

        assertEquals(1, opened.size());
        assertEquals(95_000_000L, opened.get(0).durationMicros());
        assertEquals(95_000_000L, player.getDurationMicros());
        assertEquals("Artist - Song", player.getTrackInfo().displayName("fallback"));
    }

    @Test
    void progressIsReportedAndClampedToTheDuration() {
        List<Long> positions = new ArrayList<>();
        MediaPlayer player = new MediaPlayer();
        player.addPlaybackListener(new PlaybackListener() {
            @Override
            public void progress(long positionMicros, long durationMicros) {
                positions.add(positionMicros);
            }
        });
        player.opened(null, Map.of("duration", 100_000_000L));

        player.progress(0, 30_000_000L, null, Map.of());
        assertEquals(30_000_000L, player.getPositionMicros());

        player.progress(0, 100_000_000L, null, Map.of());
        assertEquals(100_000_000L, player.getPositionMicros());
        assertEquals(100_000_000L, positions.get(1));
        assertTrue(positions.get(1) <= 100_000_000L);
    }
}
