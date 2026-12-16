package org.mediaplayer.model;

/** Repeat behaviour applied when the current track ends. */
public enum RepeatMode {
    OFF("Повтор: выкл"),
    ALL("Повтор: список"),
    ONE("Повтор: трек");

    private final String label;

    RepeatMode(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public RepeatMode next() {
        return switch (this) {
            case OFF -> ALL;
            case ALL -> ONE;
            case ONE -> OFF;
        };
    }
}
