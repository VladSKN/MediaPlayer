package org.mediaplayer.core;

import javazoom.jlgui.basicplayer.BasicController;
import javazoom.jlgui.basicplayer.BasicPlayer;
import javazoom.jlgui.basicplayer.BasicPlayerEvent;
import javazoom.jlgui.basicplayer.BasicPlayerException;
import javazoom.jlgui.basicplayer.BasicPlayerListener;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * BasicPlayer adapter that owns playback state, keeps timing consistent across seeks and
 * exposes high-level {@link PlaybackListener} callbacks.
 */
public class MediaPlayer extends BasicPlayer implements BasicPlayerListener {
    private static final Logger LOG = LoggerFactory.getLogger(MediaPlayer.class);
    private static final long STOP_JOIN_TIMEOUT_MS = 1_500L;

    private final List<PlaybackListener> playbackListeners = new CopyOnWriteArrayList<>();
    private volatile File currentTrack;
    private volatile int volumePercent = 70;
    private volatile long durationMicros;
    private volatile long positionMicros;
    private volatile long seekOffsetMicros;
    private volatile TrackInfo trackInfo = TrackInfo.EMPTY;
    private volatile float sampleRateHz;
    private volatile int channels;
    private volatile boolean reopeningForSeek;

    public MediaPlayer() {
        addBasicPlayerListener(this);
    }

    public void addPlaybackListener(PlaybackListener listener) {
        if (listener != null) {
            playbackListeners.add(listener);
        }
    }

    public void removePlaybackListener(PlaybackListener listener) {
        playbackListeners.remove(listener);
    }

    /** Opens and starts the given file, stopping whatever was playing before. */
    public synchronized void play(File track) throws BasicPlayerException {
        Objects.requireNonNull(track, "track");
        if (!track.isFile()) {
            throw new IllegalArgumentException("Файл не найден: " + track.getAbsolutePath());
        }
        if (!track.canRead()) {
            throw new IllegalArgumentException("Нет доступа к файлу: " + track.getAbsolutePath());
        }

        stop();
        durationMicros = 0;
        positionMicros = 0;
        seekOffsetMicros = 0;
        trackInfo = TrackInfo.EMPTY;
        currentTrack = track;
        try {
            open(track);
            applyVolume();
            super.play();
            wakePlaybackThread();
        } catch (BasicPlayerException | RuntimeException exception) {
            rollbackFailedOpen();
            throw exception;
        }
    }

    private void rollbackFailedOpen() {
        try {
            super.stop();
        } catch (BasicPlayerException exception) {
            LOG.debug("Stopping the failed playback did not succeed", exception);
        }
        wakePlaybackThread();
        try {
            joinPlaybackThread();
        } catch (BasicPlayerException exception) {
            LOG.debug("Playback thread did not finish during rollback", exception);
        }
        reset();
        currentTrack = null;
        durationMicros = 0;
        positionMicros = 0;
        seekOffsetMicros = 0;
        trackInfo = TrackInfo.EMPTY;
    }

    @Override
    public synchronized void stop() throws BasicPlayerException {
        super.stop();
        wakePlaybackThread();
        joinPlaybackThread();
        positionMicros = 0;
    }

    /** Stops playback and forgets the current track; used when it is removed from the playlist. */
    public synchronized void stopAndReset() throws BasicPlayerException {
        stop();
        reset();
        currentTrack = null;
        durationMicros = 0;
        positionMicros = 0;
        seekOffsetMicros = 0;
        trackInfo = TrackInfo.EMPTY;
    }

    /**
     * BasicPlayer starts its worker thread before switching status to PLAYING, so the thread
     * can fall into a hard-coded 1 second sleep. Interrupting it removes that delay.
     */
    private void wakePlaybackThread() {
        Thread thread = m_thread;
        if (thread != null && thread.isAlive() && thread != Thread.currentThread()) {
            thread.interrupt();
        }
    }

    @Override
    public synchronized void resume() throws BasicPlayerException {
        super.resume();
        wakePlaybackThread();
    }

    private void joinPlaybackThread() throws BasicPlayerException {
        Thread playbackThread = m_thread;
        if (playbackThread == null || playbackThread == Thread.currentThread() || !playbackThread.isAlive()) {
            return;
        }
        try {
            playbackThread.join(STOP_JOIN_TIMEOUT_MS);
            if (playbackThread.isAlive()) {
                playbackThread.interrupt();
                playbackThread.join(300);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new BasicPlayerException(BasicPlayerException.WAITERROR, exception);
        }
        if (playbackThread.isAlive()) {
            throw new BasicPlayerException(BasicPlayerException.WAITERROR);
        }
    }

    public synchronized void pauseOrResume() throws BasicPlayerException {
        int status = getStatus();
        if (status == PAUSED) {
            resume();
        } else if (status == PLAYING) {
            pause();
        } else if (currentTrack != null) {
            play(currentTrack);
        }
    }

    /** Sets volume on a 0-100 scale; missing gain control is not an error. */
    public synchronized void setVolumePercent(int value) {
        volumePercent = Math.max(0, Math.min(100, value));
        applyVolume();
    }

    public int getVolumePercent() {
        return volumePercent;
    }

    public File getCurrentTrack() {
        return currentTrack;
    }

    public long getDurationMicros() {
        return durationMicros;
    }

    public long getPositionMicros() {
        return positionMicros;
    }

    public TrackInfo getTrackInfo() {
        return trackInfo;
    }

    public boolean isPlaying() {
        return getStatus() == PLAYING;
    }

    /** Seeks to a fraction of the encoded file; BasicPlayer's seek API works on bytes. */
    public synchronized void seekToFraction(double fraction) throws BasicPlayerException {
        File track = currentTrack;
        long duration = durationMicros;
        if (track == null || track.length() <= 0 || duration <= 0) {
            return;
        }
        int status = getStatus();
        if (status != OPENED && status != PLAYING && status != PAUSED) {
            return;
        }
        double clamped = Math.max(0.0, Math.min(1.0, fraction));
        long targetMicros = Math.round(duration * clamped);
        long targetBytes = decodedBytesAt(clamped, duration, track);
        boolean wasPlaying = status == PLAYING;
        boolean wasPaused = status == PAUSED;

        // BasicPlayer's seek() restarts playback from the still-running worker thread and
        // races with it, so stop the thread first and reopen the stream while status is OPENED.
        super.stop();
        wakePlaybackThread();
        joinPlaybackThread();

        reopeningForSeek = true;
        try {
            seek(targetBytes);
        } catch (BasicPlayerException | RuntimeException exception) {
            rollbackFailedOpen();
            throw exception;
        } finally {
            reopeningForSeek = false;
        }
        seekOffsetMicros = targetMicros;
        positionMicros = targetMicros;
        applyVolume();

        if (wasPlaying) {
            super.play();
            wakePlaybackThread();
        } else if (wasPaused) {
            super.play();
            wakePlaybackThread();
            pause();
            wakePlaybackThread();
        }
    }

    /**
     * BasicPlayer skips bytes of the decoded PCM stream, not of the source file, so the
     * offset has to be derived from the duration and the PCM format.
     */
    private long decodedBytesAt(double fraction, long duration, File track) {
        float rate = sampleRateHz;
        int channelCount = channels;
        if (rate > 0 && channelCount > 0) {
            double seconds = duration / 1_000_000.0;
            return Math.round(seconds * fraction * rate * channelCount * 2.0);
        }
        return Math.round(track.length() * fraction);
    }

    private void applyVolume() {
        if (!hasGainControl()) {
            return;
        }
        try {
            setGain(volumePercent / 100.0);
        } catch (BasicPlayerException exception) {
            // Gain is a best-effort control: some mixers do not implement it.
            LOG.debug("Gain control is not available", exception);
        }
    }

    // --- BasicPlayerListener: called from BasicPlayer's internal threads ---

    @Override
    public void opened(Object source, Map properties) {
        long duration = durationFromProperties(properties);
        if (duration > 0) {
            durationMicros = duration;
        }
        if (properties != null) {
            Object rate = properties.get("audio.samplerate.hz");
            if (rate instanceof Number number && number.floatValue() > 0) {
                sampleRateHz = number.floatValue();
            }
            Object channelCount = properties.get("audio.channels");
            if (channelCount instanceof Number number && number.intValue() > 0) {
                channels = number.intValue();
            }
        }
        if (reopeningForSeek) {
            // BasicPlayer reopens the stream inside seek(); the UI already knows this track.
            return;
        }
        positionMicros = 0;
        seekOffsetMicros = 0;
        trackInfo = TrackInfo.fromProperties(properties, durationMicros);
        fireTrackOpened(trackInfo);
    }

    @Override
    public void progress(int bytesRead, long microseconds, byte[] pcmData, Map properties) {
        long duration = durationMicros;
        long position = Math.max(0, seekOffsetMicros + Math.max(0, microseconds));
        if (duration > 0) {
            position = Math.min(position, duration);
        }
        positionMicros = position;
        for (PlaybackListener listener : playbackListeners) {
            try {
                listener.progress(position, duration);
            } catch (RuntimeException exception) {
                LOG.warn("Playback listener failed during progress", exception);
            }
        }
    }

    @Override
    public void stateUpdated(BasicPlayerEvent event) {
        if (event == null) {
            return;
        }
        int code = event.getCode();
        if (code == BasicPlayerEvent.EOM) {
            for (PlaybackListener listener : playbackListeners) {
                try {
                    listener.endOfMedia();
                } catch (RuntimeException exception) {
                    LOG.warn("Playback listener failed on end of media", exception);
                }
            }
        } else {
            for (PlaybackListener listener : playbackListeners) {
                try {
                    listener.stateChanged(code);
                } catch (RuntimeException exception) {
                    LOG.warn("Playback listener failed on state change", exception);
                }
            }
        }
    }

    private void fireTrackOpened(TrackInfo info) {
        for (PlaybackListener listener : playbackListeners) {
            try {
                listener.trackOpened(info);
            } catch (RuntimeException exception) {
                LOG.warn("Playback listener failed when a track was opened", exception);
            }
        }
    }

    @Override
    public void setController(BasicController controller) {
        // BasicPlayer calls this when the listener is registered.
    }

    private static long durationFromProperties(Map<?, ?> properties) {
        if (properties == null) {
            return 0;
        }
        Object duration = properties.get("duration");
        if (duration instanceof Number number && number.longValue() > 0) {
            return number.longValue();
        }
        long fromFrames = durationFromFrames(properties.get("audio.length.frames"),
                properties.get("audio.framerate.fps"));
        if (fromFrames > 0) {
            return fromFrames;
        }
        return durationFromFrames(properties.get("mp3.length.frames"), properties.get("mp3.framerate.fps"));
    }

    private static long durationFromFrames(Object frames, Object framesPerSecond) {
        if (frames instanceof Number frameCount && framesPerSecond instanceof Number rate
                && rate.doubleValue() > 0) {
            return (long) (frameCount.doubleValue() / rate.doubleValue() * 1_000_000d);
        }
        return 0;
    }
}
