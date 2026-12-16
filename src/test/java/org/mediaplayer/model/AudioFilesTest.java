package org.mediaplayer.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AudioFilesTest {
    @TempDir
    Path tempDir;

    private File touch(Path path) throws Exception {
        if (path.getParent() != null) {
            Files.createDirectories(path.getParent());
        }
        return Files.createFile(path).toFile();
    }

    @Test
    void collectExpandsFoldersRecursivelyAndFiltersUnsupportedFiles() throws Exception {
        Path root = tempDir.resolve("music");
        File wav = touch(root.resolve("a.wav"));
        touch(root.resolve("notes.txt"));
        File aiff = touch(root.resolve("sub").resolve("b.aiff"));
        touch(root.resolve("sub").resolve("cover.jpg"));
        File mp3 = touch(root.resolve("z.MP3"));

        List<File> result = AudioFiles.collect(List.of(root.toFile()));

        assertEquals(List.of(wav, aiff, mp3), result);
    }

    @Test
    void collectDeduplicatesAndIgnoresUnsupportedInputs() throws Exception {
        File mp3 = touch(tempDir.resolve("song.mp3"));
        File text = touch(tempDir.resolve("readme.txt"));

        List<File> result = AudioFiles.collect(Arrays.asList(mp3, mp3, text, null));

        assertEquals(List.of(mp3), result);
    }

    @Test
    void identifiesSupportedExtensions() throws Exception {
        assertTrue(AudioFiles.isSupported(touch(tempDir.resolve("track.mp3"))));
        assertTrue(AudioFiles.isSupported(touch(tempDir.resolve("track.aiff"))));
        assertFalse(AudioFiles.isSupported(touch(tempDir.resolve("track.ogg"))));
        assertFalse(AudioFiles.isSupported(tempDir.resolve("missing.mp3").toFile()));
    }

    @Test
    void collectOfNullReturnsEmptyList() {
        assertTrue(AudioFiles.collect(null).isEmpty());
    }

    @Test
    void collectSurvivesSymlinkLoops() throws Exception {
        Path root = tempDir.resolve("loop");
        Files.createDirectories(root.resolve("sub"));
        File song = touch(root.resolve("song.mp3"));
        try {
            Files.createSymbolicLink(root.resolve("sub").resolve("back"), root);
        } catch (UnsupportedOperationException | java.io.IOException exception) {
            return;
        }

        List<File> result = AudioFiles.collect(List.of(root.toFile()));

        assertEquals(List.of(song), result);
    }
}
