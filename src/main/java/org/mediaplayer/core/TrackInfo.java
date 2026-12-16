package org.mediaplayer.core;

import java.util.Map;

/** Metadata of the opened track; empty strings mean the tag is missing. */
public record TrackInfo(String title, String artist, String album, long durationMicros) {
    public static final TrackInfo EMPTY = new TrackInfo("", "", "", 0);

    public static TrackInfo fromProperties(Map<?, ?> properties, long durationMicros) {
        if (properties == null) {
            return new TrackInfo("", "", "", durationMicros);
        }
        String title = text(properties.get("title"));
        String artist = firstNonBlank(text(properties.get("author")), text(properties.get("artist")));
        String album = text(properties.get("album"));
        return new TrackInfo(title, artist, album, durationMicros);
    }

    public boolean hasTitle() {
        return !title.isBlank();
    }

    /** Human-readable track name with a fallback when no tags were found. */
    public String displayName(String fallback) {
        if (!title.isBlank() && !artist.isBlank()) {
            return artist + " - " + title;
        }
        if (!title.isBlank()) {
            return title;
        }
        if (!artist.isBlank()) {
            return artist;
        }
        return fallback;
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString().trim();
    }

    private static String firstNonBlank(String first, String second) {
        return first.isBlank() ? second : first;
    }
}
