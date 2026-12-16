package org.mediaplayer.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class M3uPlaylistTest {
    @TempDir
    Path tempDir;

    @Test
    void readsCommentsRelativeAndAbsoluteEntriesAndStripsBom() throws Exception {
        Path dir = tempDir.resolve("lists");
        Files.createDirectories(dir);
        Path m3u = dir.resolve("mix.m3u");
        Path absolute = tempDir.resolve("abs.wav").toAbsolutePath();
        Files.writeString(m3u,
                "\uFEFF#EXTM3U\r\n#EXTINF:180,Artist - Title\r\nsong.mp3\r\nsub/other.wav\r\n"
                        + absolute + "\r\n# comment\r\n\r\n",
                StandardCharsets.UTF_8);

        List<File> tracks = M3uPlaylist.read(m3u);

        assertEquals(List.of(
                dir.resolve("song.mp3").toFile().getAbsoluteFile(),
                dir.resolve("sub/other.wav").toFile().getAbsoluteFile(),
                absolute.toFile().getAbsoluteFile()), tracks);
    }

    @Test
    void writeThenReadRoundTripsTracks() throws Exception {
        File first = Files.createFile(tempDir.resolve("first.mp3")).toFile();
        File second = Files.createFile(tempDir.resolve("second.wav")).toFile();
        Path m3u = tempDir.resolve("out.m3u");

        M3uPlaylist.write(m3u, List.of(first, second));

        String text = Files.readString(m3u, StandardCharsets.UTF_8);
        assertTrue(text.startsWith("#EXTM3U\n"));
        assertEquals(List.of(first, second), M3uPlaylist.read(m3u));
    }

    @Test
    void recognizesPlaylistExtensionsCaseInsensitively() {
        assertTrue(M3uPlaylist.isPlaylistFile(new File("list.m3u")));
        assertTrue(M3uPlaylist.isPlaylistFile(new File("LIST.M3U8")));
        assertFalse(M3uPlaylist.isPlaylistFile(new File("song.mp3")));
        assertFalse(M3uPlaylist.isPlaylistFile(null));
    }

    @Test
    void emptyPlaylistWritesHeaderOnlyAndReadsBackEmpty() throws Exception {
        Path m3u = tempDir.resolve("empty.m3u");

        M3uPlaylist.write(m3u, List.of());

        assertEquals("#EXTM3U\n", Files.readString(m3u, StandardCharsets.UTF_8));
        assertTrue(M3uPlaylist.read(m3u).isEmpty());
    }
}
