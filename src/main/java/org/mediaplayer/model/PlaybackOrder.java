package org.mediaplayer.model;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.Set;

/**
 * Decides which track plays next. Keeps repeat and shuffle rules out of the Swing view
 * so they can be tested directly.
 */
public final class PlaybackOrder {
    private final Playlist playlist;
    private final Random random;
    private final Set<File> playedInShuffle = new HashSet<>();
    private final Deque<File> shuffleHistory = new ArrayDeque<>();
    private RepeatMode repeatMode = RepeatMode.OFF;
    private boolean shuffle;

    public PlaybackOrder(Playlist playlist) {
        this(playlist, new Random());
    }

    public PlaybackOrder(Playlist playlist, Random random) {
        this.playlist = Objects.requireNonNull(playlist, "playlist");
        this.random = Objects.requireNonNull(random, "random");
    }

    public RepeatMode getRepeatMode() {
        return repeatMode;
    }

    /** Changing the repeat mode keeps the shuffle history of the current session. */
    public void setRepeatMode(RepeatMode repeatMode) {
        this.repeatMode = Objects.requireNonNull(repeatMode, "repeatMode");
    }

    public RepeatMode cycleRepeatMode() {
        setRepeatMode(repeatMode.next());
        return repeatMode;
    }

    public boolean isShuffle() {
        return shuffle;
    }

    public void setShuffle(boolean shuffle) {
        this.shuffle = shuffle;
        resetShuffleHistory();
    }

    /** Forgets shuffle history, e.g. after the playlist was edited. */
    public void resetShuffleHistory() {
        playedInShuffle.clear();
        shuffleHistory.clear();
    }

    /**
     * Track to play after the current one finished naturally.
     *
     * @return the next track or {@code null} when playback should stop
     */
    public File nextAfterEnd() {
        List<File> tracks = playlist.getTracks();
        if (tracks.isEmpty()) {
            return null;
        }
        File current = playlist.current();
        if (repeatMode == RepeatMode.ONE && current != null) {
            return current;
        }
        if (shuffle) {
            return nextShuffleAfterEnd(tracks, current);
        }
        int index = playlist.currentIndex();
        if (index < 0) {
            return playlist.select(0);
        }
        if (index >= tracks.size() - 1) {
            return repeatMode == RepeatMode.ALL ? playlist.select(0) : null;
        }
        return playlist.select(index + 1);
    }

    private File nextShuffleAfterEnd(List<File> tracks, File current) {
        List<File> candidates = new ArrayList<>(tracks);
        if (current != null) {
            candidates.remove(current);
        }
        if (repeatMode == RepeatMode.OFF) {
            if (current != null) {
                playedInShuffle.add(current);
            }
            candidates.removeAll(playedInShuffle);
            if (candidates.isEmpty()) {
                playedInShuffle.clear();
                shuffleHistory.clear();
                return null;
            }
        }
        if (candidates.isEmpty()) {
            return current;
        }
        return choose(candidates);
    }

    /** Explicit "next" command; always moves even when repeat is off. */
    public File next() {
        if (playlist.isEmpty()) {
            return null;
        }
        return shuffle ? randomOther() : playlist.next();
    }

    /** Explicit "previous" command; in shuffle mode it returns to the track played before. */
    public File previous() {
        if (playlist.isEmpty()) {
            return null;
        }
        if (!shuffle) {
            return playlist.previous();
        }
        while (!shuffleHistory.isEmpty()) {
            File target = shuffleHistory.pop();
            if (playlist.indexOf(target) >= 0) {
                playedInShuffle.remove(target);
                playlist.selectFile(target);
                return target;
            }
        }
        return randomOther();
    }

    private File randomOther() {
        List<File> tracks = playlist.getTracks();
        if (tracks.size() == 1) {
            return playlist.current();
        }
        List<File> candidates = new ArrayList<>(tracks);
        candidates.remove(playlist.current());
        return choose(candidates);
    }

    private File choose(List<File> candidates) {
        File current = playlist.current();
        if (current != null) {
            if (repeatMode == RepeatMode.OFF) {
                playedInShuffle.add(current);
            }
            shuffleHistory.push(current);
            if (shuffleHistory.size() > 200) {
                shuffleHistory.removeLast();
            }
        }
        File chosen = candidates.get(random.nextInt(candidates.size()));
        playlist.selectFile(chosen);
        return chosen;
    }
}
