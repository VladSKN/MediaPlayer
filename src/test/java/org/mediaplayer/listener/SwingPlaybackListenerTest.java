package org.mediaplayer.listener;

import org.junit.jupiter.api.Test;
import org.mediaplayer.core.TrackInfo;

import javax.swing.JLabel;
import javax.swing.JSlider;
import javax.swing.SwingUtilities;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SwingPlaybackListenerTest {
    @Test
    void sendsProgressUpdatesToTheEdtAndReportsTheCorrectFraction() throws Exception {
        JSlider slider = new JSlider(0, SwingPlaybackListener.SLIDER_MAXIMUM, 0);
        JLabel timeLabel = new JLabel();
        AtomicBoolean updateRanOnEdt = new AtomicBoolean(false);
        SwingPlaybackListener listener = new SwingPlaybackListener(slider, timeLabel, value -> {
            updateRanOnEdt.set(SwingUtilities.isEventDispatchThread());
            slider.setValue(value);
        });

        listener.trackOpened(new TrackInfo("", "", "", 120_000_000L));
        listener.progress(60_000_000L, 120_000_000L);
        SwingUtilities.invokeAndWait(() -> { });

        assertEquals(500, slider.getValue());
        assertTrue(slider.isEnabled());
        assertEquals("01:00 / 02:00", timeLabel.getText());
        assertTrue(updateRanOnEdt.get());
    }

    @Test
    void disablesSliderWhenDurationIsUnknown() throws Exception {
        JSlider slider = new JSlider(0, SwingPlaybackListener.SLIDER_MAXIMUM, 0);
        JLabel timeLabel = new JLabel();
        SwingPlaybackListener listener = new SwingPlaybackListener(slider, timeLabel, slider::setValue);

        listener.trackOpened(TrackInfo.EMPTY);
        SwingUtilities.invokeAndWait(() -> { });

        assertFalse(slider.isEnabled());
        assertEquals("00:00 / 00:00", timeLabel.getText());
    }

    @Test
    void progressWithoutDurationKeepsSliderAtZero() throws Exception {
        JSlider slider = new JSlider(0, SwingPlaybackListener.SLIDER_MAXIMUM, 0);
        SwingPlaybackListener listener = new SwingPlaybackListener(slider, new JLabel(), slider::setValue);

        listener.progress(5_000_000L, 0);
        SwingUtilities.invokeAndWait(() -> { });

        assertEquals(0, slider.getValue());
    }
}
