package org.mediaplayer.model;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Reads and writes M3U playlists. */
public final class M3uPlaylist {
    private M3uPlaylist() {
    }

    /** Parses an M3U file; relative entries are resolved against the playlist directory. */
    public static List<File> read(Path playlistFile) throws IOException {
        List<String> lines = Files.readAllLines(playlistFile, StandardCharsets.UTF_8);
        Path baseDirectory = playlistFile.toAbsolutePath().getParent();
        List<File> tracks = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (index == 0 && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
                line = line.substring(1);
            }
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            File entry = new File(line);
            if (!entry.isAbsolute()) {
                if (baseDirectory == null) {
                    continue;
                }
                entry = baseDirectory.resolve(line).normalize().toFile();
            }
            tracks.add(entry.getAbsoluteFile());
        }
        return tracks;
    }

    public static void write(Path playlistFile, List<File> tracks) throws IOException {
        StringBuilder builder = new StringBuilder("#EXTM3U\n");
        if (tracks != null) {
            for (File track : tracks) {
                if (track != null) {
                    builder.append(track.getAbsolutePath()).append('\n');
                }
            }
        }
        Files.writeString(playlistFile, builder.toString(), StandardCharsets.UTF_8);
    }

    public static boolean isPlaylistFile(File file) {
        if (file == null) {
            return false;
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        return name.endsWith(".m3u") || name.endsWith(".m3u8");
    }
}
