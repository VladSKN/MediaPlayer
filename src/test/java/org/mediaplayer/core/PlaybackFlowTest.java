package org.mediaplayer.core;

import javazoom.jlgui.basicplayer.BasicPlayer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mediaplayer.testutil.DummyAudioDevice;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import java.io.ByteArrayInputStream;
import java.io.File;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/** End-to-end playback checks against the in-memory DummyAudioDevice mixer. */
class PlaybackFlowTest {
    @TempDir
    Path tempDir;

    private MediaPlayer player;

    @BeforeEach
    void setUp() {
        DummyAudioDevice.reset();
        player = new MediaPlayer();
        player.setMixerName(DummyAudioDevice.MIXER_NAME);
        player.setVolumePercent(60);
    }

    @AfterEach
    void tearDown() throws Exception {
        player.stopAndReset();
    }

    private File wav(String name, double seconds) throws Exception {
        AudioFormat format = new AudioFormat(44100f, 16, 1, true, false);
        int frames = (int) (44100 * seconds);
        byte[] data = new byte[frames * 2];
        for (int i = 0; i < frames; i++) {
            short sample = (short) (Math.sin(2 * Math.PI * 440 * i / 44100) * 6000);
            data[i * 2] = (byte) (sample & 0xff);
            data[i * 2 + 1] = (byte) ((sample >> 8) & 0xff);
        }
        File file = tempDir.resolve(name).toFile();
        try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(data), format, frames)) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, file);
        }
        return file;
    }

    private static void waitUntil(BooleanSupplier condition, long timeoutMillis) throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMillis;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(20);
        }
        fail("Condition was not met within " + timeoutMillis + " ms");
    }

    @Test
    void playsToTheEndReportsDurationAndProgress() throws Exception {
        DummyAudioDevice.playbackSpeed = 4.0;
        File file = wav("tone.wav", 0.6);
        CountDownLatch endOfMedia = new CountDownLatch(1);
        AtomicReference<TrackInfo> opened = new AtomicReference<>();
        List<Long> positions = new CopyOnWriteArrayList<>();
        player.addPlaybackListener(new PlaybackListener() {
            @Override
            public void trackOpened(TrackInfo info) {
                opened.set(info);
            }

            @Override
            public void progress(long positionMicros, long durationMicros) {
                positions.add(positionMicros);
            }

            @Override
            public void endOfMedia() {
                endOfMedia.countDown();
            }
        });

        player.play(file);

        assertTrue(endOfMedia.await(5, TimeUnit.SECONDS), "track should reach its natural end");
        assertNotNull(opened.get());
        long duration = opened.get().durationMicros();
        assertEquals(600_000, duration, 100_000);
        assertTrue(positions.size() > 1, "progress events expected");
        assertTrue(positions.get(positions.size() - 1) > 300_000);
        assertEquals(file, player.getCurrentTrack());
        waitUntil(() -> player.getStatus() == BasicPlayer.STOPPED, 2_000);
        assertEquals(BasicPlayer.STOPPED, player.getStatus());
        assertTrue(player.getPositionMicros() <= duration);
    }

    @Test
    void seekMovesPositionAndKeepsPlaying() throws Exception {
        DummyAudioDevice.playbackSpeed = 2.0;
        File file = wav("long.wav", 1.5);
        player.play(file);
        waitUntil(() -> player.getPositionMicros() > 150_000, 3_000);
        long duration = player.getDurationMicros();
        assertEquals(1_500_000, duration, 150_000);

        player.seekToFraction(0.5);
        waitUntil(() -> player.getPositionMicros() >= duration / 2, 2_000);
        Thread.sleep(120);

        long after = player.getPositionMicros();
        assertTrue(after >= duration / 2, "position jumped to the seek target: " + after);
        assertTrue(after < duration * 0.9, "position kept advancing after seek: " + after);
        assertTrue(player.isPlaying());
        assertTrue(player.getStatus() == BasicPlayer.PLAYING || player.getStatus() == BasicPlayer.PAUSED);

        player.stop();
        assertEquals(BasicPlayer.STOPPED, player.getStatus());
        assertEquals(0, player.getPositionMicros());
    }

    @Test
    void pauseStopsTheClockAndResumeContinues() throws Exception {
        DummyAudioDevice.playbackSpeed = 2.0;
        File file = wav("pause.wav", 1.5);
        player.play(file);
        waitUntil(() -> player.getPositionMicros() > 150_000, 3_000);

        player.pause();
        assertEquals(BasicPlayer.PAUSED, player.getStatus());
        Thread.sleep(150);
        long pausedPosition = player.getPositionMicros();
        Thread.sleep(250);
        assertEquals(pausedPosition, player.getPositionMicros(), "position must not move while paused");

        player.pauseOrResume();
        assertEquals(BasicPlayer.PLAYING, player.getStatus());
        waitUntil(() -> player.getPositionMicros() > pausedPosition + 100_000, 3_000);
        player.stop();
    }

    @Test
    void playbackStartsAndResumesWithoutTheOneSecondBasicPlayerDelay() throws Exception {
        DummyAudioDevice.playbackSpeed = 4.0;
        File file = wav("latency.wav", 2.0);

        long startedAt = System.nanoTime();
        player.play(file);
        waitUntil(() -> player.getPositionMicros() > 0, 1_000);
        long startLatencyMs = (System.nanoTime() - startedAt) / 1_000_000;
        assertTrue(startLatencyMs < 500, "start took " + startLatencyMs + " ms");

        player.pause();
        Thread.sleep(50);
        long resumedAt = System.nanoTime();
        player.resume();
        waitUntil(() -> player.getPositionMicros() > 20_000, 1_000);
        long resumeLatencyMs = (System.nanoTime() - resumedAt) / 1_000_000;
        assertTrue(resumeLatencyMs < 500, "resume took " + resumeLatencyMs + " ms");
        player.stop();
    }

    @Test
    void burstOfSeeksKeepsPlaybackStable() throws Exception {
        DummyAudioDevice.playbackSpeed = 4.0;
        File file = wav("seek-burst.wav", 10.0);
        player.play(file);
        waitUntil(() -> player.getPositionMicros() > 100_000, 3_000);

        for (int i = 0; i < 8; i++) {
            player.seekToFraction(0.1 + (i % 4) * 0.05);
            Thread.sleep(20);
        }
        Thread.sleep(150);

        assertTrue(player.isPlaying(), "player should still be playing after repeated seeks");
        long duration = player.getDurationMicros();
        assertTrue(player.getPositionMicros() >= duration * 0.1,
                "position should follow the last seek target");
        player.stop();
    }
}
