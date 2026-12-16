package org.mediaplayer.model;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/** Ordered list of tracks together with the current selection. */
public final class Playlist {
    private final List<File> tracks = new ArrayList<>();
    private int currentIndex = -1;

    /** Adds non-null tracks once and selects the first track when the playlist was empty. */
    public int addAll(Collection<File> files) {
        if (files == null) {
            return 0;
        }
        int added = 0;
        for (File file : files) {
            if (file != null && !tracks.contains(file)) {
                tracks.add(file);
                added++;
            }
        }
        if (currentIndex < 0 && !tracks.isEmpty()) {
            currentIndex = 0;
        }
        return added;
    }

    public List<File> getTracks() {
        return Collections.unmodifiableList(new ArrayList<>(tracks));
    }

    public int size() {
        return tracks.size();
    }

    public boolean isEmpty() {
        return tracks.isEmpty();
    }

    public int indexOf(File file) {
        return tracks.indexOf(file);
    }

    public int currentIndex() {
        return currentIndex;
    }

    public File current() {
        return currentIndex >= 0 ? tracks.get(currentIndex) : null;
    }

    /** Selects a track by index; invalid indexes leave the selection untouched. */
    public File select(int index) {
        if (index < 0 || index >= tracks.size()) {
            return null;
        }
        currentIndex = index;
        return current();
    }

    public File selectFile(File file) {
        int index = tracks.indexOf(file);
        return index >= 0 ? select(index) : null;
    }

    public boolean remove(int index) {
        if (index < 0 || index >= tracks.size()) {
            return false;
        }
        tracks.remove(index);
        if (tracks.isEmpty()) {
            currentIndex = -1;
        } else if (index < currentIndex) {
            currentIndex--;
        } else if (index == currentIndex) {
            currentIndex = Math.min(index, tracks.size() - 1);
        }
        return true;
    }

    /** Moves a track to another position while keeping the selected track selected. */
    public boolean move(int from, int to) {
        if (from < 0 || from >= tracks.size() || to < 0 || to >= tracks.size() || from == to) {
            return false;
        }
        File moved = tracks.remove(from);
        tracks.add(to, moved);
        if (currentIndex == from) {
            currentIndex = to;
        } else if (from < currentIndex && to >= currentIndex) {
            currentIndex--;
        } else if (from > currentIndex && to <= currentIndex) {
            currentIndex++;
        }
        return true;
    }

    public void clear() {
        tracks.clear();
        currentIndex = -1;
    }

    public File next() {
        if (tracks.isEmpty()) {
            return null;
        }
        currentIndex = (currentIndex + 1) % tracks.size();
        return current();
    }

    public File previous() {
        if (tracks.isEmpty()) {
            return null;
        }
        currentIndex = (currentIndex - 1 + tracks.size()) % tracks.size();
        return current();
    }
}
