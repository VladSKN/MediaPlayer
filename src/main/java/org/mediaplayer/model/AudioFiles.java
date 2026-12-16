package org.mediaplayer.model;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Collects supported audio files from user-provided files and folders. */
public final class AudioFiles {
    private static final Set<String> EXTENSIONS = Set.of("mp3", "wav", "aif", "aiff", "au");
    private static final int MAX_DIRECTORY_DEPTH = 32;

    private AudioFiles() {
    }

    public static boolean isSupported(File file) {
        if (file == null || !file.isFile()) {
            return false;
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot >= 0 && EXTENSIONS.contains(name.substring(dot + 1));
    }

    /** Expands folders recursively, keeps supported files and removes duplicates. */
    public static List<File> collect(Collection<File> inputs) {
        LinkedHashSet<File> result = new LinkedHashSet<>();
        if (inputs == null) {
            return List.of();
        }
        Set<String> visitedDirectories = new HashSet<>();
        for (File input : inputs) {
            if (input == null) {
                continue;
            }
            if (input.isDirectory()) {
                collectDirectory(input, result, visitedDirectories, 0);
            } else if (isSupported(input)) {
                result.add(input.getAbsoluteFile());
            }
        }
        return new ArrayList<>(result);
    }

    private static void collectDirectory(File directory, Set<File> result,
                                         Set<String> visitedDirectories, int depth) {
        if (depth > MAX_DIRECTORY_DEPTH) {
            return;
        }
        String key;
        try {
            key = directory.getCanonicalPath();
        } catch (IOException exception) {
            key = directory.getAbsolutePath();
        }
        if (!visitedDirectories.add(key)) {
            return;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        Arrays.sort(children, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        for (File child : children) {
            if (child.isHidden()) {
                continue;
            }
            if (child.isDirectory()) {
                collectDirectory(child, result, visitedDirectories, depth + 1);
            } else if (isSupported(child)) {
                result.add(child.getAbsoluteFile());
            }
        }
    }

    public static String filterDescription() {
        return "Аудиофайлы (MP3, WAV, AIFF, AU)";
    }

    public static String[] filterExtensions() {
        return new String[]{"mp3", "wav", "aif", "aiff", "au"};
    }
}
