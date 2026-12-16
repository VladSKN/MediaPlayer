package org.mediaplayer.core;

/** High-level playback callbacks delivered by {@link MediaPlayer}. */
public interface PlaybackListener {
    /** A new track was opened and its metadata and duration are known. */
    default void trackOpened(TrackInfo info) {
    }

    /** Playback position changed; both values are in microseconds from the start of the track. */
    default void progress(long positionMicros, long durationMicros) {
    }

    /** The current track reached its natural end. */
    default void endOfMedia() {
    }

    /** BasicPlayer reported a low-level state transition. */
    default void stateChanged(int stateCode) {
    }
}
