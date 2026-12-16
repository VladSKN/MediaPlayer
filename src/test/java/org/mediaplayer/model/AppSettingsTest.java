package org.mediaplayer.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Rectangle;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppSettingsTest {
    @TempDir
    Path tempDir;

    @Test
    void roundTripsAllValuesThroughAFile() throws Exception {
        Path settingsFile = tempDir.resolve("config").resolve("settings.properties");
        File first = Files.createFile(tempDir.resolve("first.mp3")).toFile();
        File second = Files.createFile(tempDir.resolve("second.mp3")).toFile();
        AppSettings settings = new AppSettings();
        settings.setVolume(42);
        settings.setRepeatMode(RepeatMode.ONE);
        settings.setShuffle(true);
        settings.setDarkTheme(true);
        settings.setSelectedIndex(1);
        settings.setPlaylist(List.of(first, second));
        settings.setLastDirectory(tempDir.toFile());
        settings.setWindowBounds(new Rectangle(10, 20, 800, 600));

        settings.save(settingsFile);
        AppSettings loaded = AppSettings.load(settingsFile);

        assertEquals(42, loaded.getVolume());
        assertEquals(RepeatMode.ONE, loaded.getRepeatMode());
        assertTrue(loaded.isShuffle());
        assertTrue(loaded.isDarkTheme());
        assertEquals(1, loaded.getSelectedIndex());
        assertEquals(List.of(first, second), loaded.getPlaylist());
        assertEquals(tempDir.toFile(), loaded.getLastDirectory());
        assertEquals(new Rectangle(10, 20, 800, 600), loaded.getWindowBounds());
    }

    @Test
    void missingFileYieldsDefaults() {
        AppSettings settings = AppSettings.load(tempDir.resolve("absent.properties"));

        assertEquals(AppSettings.DEFAULT_VOLUME, settings.getVolume());
        assertEquals(RepeatMode.OFF, settings.getRepeatMode());
        assertFalse(settings.isShuffle());
        assertFalse(settings.isDarkTheme());
        assertEquals(0, settings.getSelectedIndex());
        assertTrue(settings.getPlaylist().isEmpty());
        assertNull(settings.getLastDirectory());
        assertNull(settings.getWindowBounds());
    }

    @Test
    void invalidValuesAreReplacedWithDefaults() throws Exception {
        Path settingsFile = tempDir.resolve("broken.properties");
        Files.writeString(settingsFile,
                "volume=abc\nrepeatMode=UNKNOWN\nshuffle=maybe\ntheme=neon\nplaylist.selected=-5\n"
                        + "playlist=\n\n  \nwindow.bounds=1,2,3\nlastDirectory=/does/not/exist\n");

        AppSettings settings = AppSettings.load(settingsFile);

        assertEquals(AppSettings.DEFAULT_VOLUME, settings.getVolume());
        assertEquals(RepeatMode.OFF, settings.getRepeatMode());
        assertFalse(settings.isShuffle());
        assertFalse(settings.isDarkTheme());
        assertEquals(0, settings.getSelectedIndex());
        assertTrue(settings.getPlaylist().isEmpty());
        assertNull(settings.getWindowBounds());
        assertNull(settings.getLastDirectory());
    }

    @Test
    void volumeIsClampedToTheAllowedRange() {
        AppSettings settings = new AppSettings();

        settings.setVolume(150);
        assertEquals(100, settings.getVolume());

        settings.setVolume(-10);
        assertEquals(0, settings.getVolume());
    }

    @Test
    void tinyWindowBoundsAreRejected() {
        AppSettings settings = new AppSettings();
        settings.setWindowBounds(new Rectangle(0, 0, 100, 100));

        assertNull(settings.getWindowBounds());
    }

    @Test
    void playlistPathsWithLeadingSpacesSurviveARoundTrip() throws Exception {
        File spaced = Files.createFile(tempDir.resolve(" spaced.mp3")).toFile();
        Path settingsFile = tempDir.resolve("spaced.properties");
        AppSettings settings = new AppSettings();
        settings.setPlaylist(List.of(spaced));

        settings.save(settingsFile);

        assertEquals(List.of(spaced), AppSettings.load(settingsFile).getPlaylist());
    }
}
