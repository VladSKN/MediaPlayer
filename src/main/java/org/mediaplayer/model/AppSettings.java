package org.mediaplayer.model;

import java.awt.Rectangle;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Small properties-backed settings store (volume, playlist, window bounds). */
public final class AppSettings {
    public static final int DEFAULT_VOLUME = 70;
    private static final int MIN_WINDOW_WIDTH = 480;
    private static final int MIN_WINDOW_HEIGHT = 360;

    private final Properties properties = new Properties();

    public static AppSettings load(Path path) {
        AppSettings settings = new AppSettings();
        if (path == null || !Files.isRegularFile(path)) {
            return settings;
        }
        try (InputStream input = Files.newInputStream(path)) {
            settings.properties.load(input);
        } catch (IOException exception) {
            // Corrupted or unreadable settings should never prevent the player from starting.
        }
        return settings;
    }

    public void save(Path path) throws IOException {
        Path parent = path.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temp = path.resolveSibling(path.getFileName() + ".tmp");
        try (OutputStream output = Files.newOutputStream(temp)) {
            properties.store(output, "MediaPlayer settings");
        }
        try {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException exception) {
            Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    public static Path defaultPath() {
        String configHome = System.getenv("XDG_CONFIG_HOME");
        Path base = configHome != null && !configHome.isBlank()
                ? Paths.get(configHome)
                : Paths.get(System.getProperty("user.home"), ".config");
        return base.resolve("mediaplayer").resolve("settings.properties");
    }

    public int getVolume() {
        return clamp(parseInt(properties.getProperty("volume"), DEFAULT_VOLUME), 0, 100);
    }

    public void setVolume(int volume) {
        properties.setProperty("volume", String.valueOf(clamp(volume, 0, 100)));
    }

    public RepeatMode getRepeatMode() {
        String value = properties.getProperty("repeatMode", RepeatMode.OFF.name());
        try {
            return RepeatMode.valueOf(value.trim());
        } catch (IllegalArgumentException exception) {
            return RepeatMode.OFF;
        }
    }

    public void setRepeatMode(RepeatMode mode) {
        properties.setProperty("repeatMode", mode.name());
    }

    public boolean isShuffle() {
        return Boolean.parseBoolean(properties.getProperty("shuffle", "false"));
    }

    public void setShuffle(boolean shuffle) {
        properties.setProperty("shuffle", String.valueOf(shuffle));
    }

    public boolean isDarkTheme() {
        return "dark".equalsIgnoreCase(properties.getProperty("theme", "light"));
    }

    public void setDarkTheme(boolean darkTheme) {
        properties.setProperty("theme", darkTheme ? "dark" : "light");
    }

    public int getSelectedIndex() {
        return Math.max(0, parseInt(properties.getProperty("playlist.selected"), 0));
    }

    public void setSelectedIndex(int index) {
        properties.setProperty("playlist.selected", String.valueOf(Math.max(0, index)));
    }

    public List<File> getPlaylist() {
        String value = properties.getProperty("playlist", "");
        List<File> files = new ArrayList<>();
        for (String line : value.split("\n")) {
            if (!line.isEmpty()) {
                files.add(new File(line));
            }
        }
        return files;
    }

    public void setPlaylist(List<File> files) {
        StringBuilder builder = new StringBuilder();
        if (files != null) {
            for (File file : files) {
                if (file == null) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append('\n');
                }
                builder.append(file.getAbsolutePath());
            }
        }
        properties.setProperty("playlist", builder.toString());
    }

    public File getLastDirectory() {
        String value = properties.getProperty("lastDirectory", "").trim();
        if (value.isEmpty()) {
            return null;
        }
        File directory = new File(value);
        return directory.isDirectory() ? directory : null;
    }

    public void setLastDirectory(File directory) {
        properties.setProperty("lastDirectory", directory == null ? "" : directory.getAbsolutePath());
    }

    public Rectangle getWindowBounds() {
        String value = properties.getProperty("window.bounds", "").trim();
        String[] parts = value.split(",");
        if (parts.length != 4) {
            return null;
        }
        try {
            int x = Integer.parseInt(parts[0].trim());
            int y = Integer.parseInt(parts[1].trim());
            int width = Integer.parseInt(parts[2].trim());
            int height = Integer.parseInt(parts[3].trim());
            return width >= MIN_WINDOW_WIDTH && height >= MIN_WINDOW_HEIGHT
                    ? new Rectangle(x, y, width, height) : null;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    public void setWindowBounds(Rectangle bounds) {
        if (bounds == null) {
            properties.remove("window.bounds");
            return;
        }
        properties.setProperty("window.bounds", bounds.x + "," + bounds.y + ","
                + bounds.width + "," + bounds.height);
    }

    private static int parseInt(String value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
