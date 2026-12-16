package org.mediaplayer.listener;

import org.mediaplayer.core.PlaybackListener;
import org.mediaplayer.core.TrackInfo;
import org.mediaplayer.model.TrackTimeFormatter;

import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import java.util.function.IntConsumer;

/** Mirrors playback timing onto Swing controls, always touching them on the EDT. */
public class SwingPlaybackListener implements PlaybackListener {
    public static final int SLIDER_MAXIMUM = 1_000;

    private final JSlider positionSlider;
    private final JLabel timeLabel;
    private final IntConsumer positionUpdater;

    public SwingPlaybackListener(JSlider positionSlider, JLabel timeLabel, IntConsumer positionUpdater) {
        this.positionSlider = positionSlider;
        this.timeLabel = timeLabel;
        this.positionUpdater = positionUpdater;
    }

    @Override
    public void trackOpened(TrackInfo info) {
        long duration = info == null ? 0 : info.durationMicros();
        SwingUtilities.invokeLater(() -> {
            positionUpdater.accept(0);
            positionSlider.setEnabled(duration > 0);
            timeLabel.setText(TrackTimeFormatter.formatMicros(0) + " / "
                    + TrackTimeFormatter.formatMicros(duration));
        });
    }

    @Override
    public void progress(long positionMicros, long durationMicros) {
        long position = Math.max(0, positionMicros);
        long duration = Math.max(0, durationMicros);
        int sliderValue = duration > 0
                ? (int) Math.min(SLIDER_MAXIMUM, Math.round(position * (double) SLIDER_MAXIMUM / duration))
                : 0;
        SwingUtilities.invokeLater(() -> {
            if (positionSlider.getValueIsAdjusting()) {
                return;
            }
            positionUpdater.accept(sliderValue);
            timeLabel.setText(TrackTimeFormatter.formatMicros(position) + " / "
                    + TrackTimeFormatter.formatMicros(duration));
        });
    }
}
