package org.mediaplayer.testutil;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Control;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.Line;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.Mixer;
import javax.sound.sampled.SourceDataLine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** In-memory audio output used by tests so playback runs without a sound card. */
public final class DummyAudioDevice {
    public static final String MIXER_NAME = "Dummy Mixer";
    public static final String MIXER_VERSION = "1.0";
    public static final Mixer.Info INFO = new Mixer.Info(
            MIXER_NAME, "MediaPlayer tests", "Virtual audio output for tests", MIXER_VERSION) {
    };

    /** Playback speed multiplier; tests can speed up long tracks. */
    public static volatile double playbackSpeed = 1.0;

    private static final List<DummyLine> LINES = Collections.synchronizedList(new ArrayList<>());

    private DummyAudioDevice() {
    }

    public static void reset() {
        LINES.clear();
        playbackSpeed = 1.0;
    }

    static void register(DummyLine line) {
        LINES.add(line);
    }

    public static final class Provider extends javax.sound.sampled.spi.MixerProvider {
        private final Mixer mixer = new DummyMixer();

        @Override
        public Mixer.Info[] getMixerInfo() {
            return new Mixer.Info[]{INFO};
        }

        @Override
        public Mixer getMixer(Mixer.Info info) {
            if (info == null || MIXER_NAME.equals(info.getName())) {
                return mixer;
            }
            throw new IllegalArgumentException("Unknown mixer: " + info.getName());
        }

        @Override
        public boolean isMixerSupported(Mixer.Info info) {
            return info != null && MIXER_NAME.equals(info.getName());
        }
    }

    private static final class DummyMixer implements Mixer {
        private static final Line.Info SOURCE_LINE_INFO = new Line.Info(SourceDataLine.class);

        @Override
        public Mixer.Info getMixerInfo() {
            return INFO;
        }

        @Override
        public Line.Info[] getSourceLineInfo() {
            return new Line.Info[]{SOURCE_LINE_INFO};
        }

        @Override
        public Line.Info[] getTargetLineInfo() {
            return new Line.Info[0];
        }

        @Override
        public Line.Info[] getSourceLineInfo(Line.Info info) {
            return isLineSupported(info) ? new Line.Info[]{SOURCE_LINE_INFO} : new Line.Info[0];
        }

        @Override
        public Line.Info[] getTargetLineInfo(Line.Info info) {
            return new Line.Info[0];
        }

        @Override
        public boolean isLineSupported(Line.Info info) {
            return info != null && info.getLineClass() == SourceDataLine.class;
        }

        @Override
        public Line getLine(Line.Info info) throws LineUnavailableException {
            if (!isLineSupported(info)) {
                throw new LineUnavailableException("Unsupported line: " + info);
            }
            AudioFormat format = null;
            if (info instanceof DataLine.Info dataLineInfo) {
                AudioFormat[] formats = dataLineInfo.getFormats();
                if (formats.length > 0) {
                    format = formats[0];
                }
            }
            if (format == null) {
                format = new AudioFormat(44100f, 16, 2, true, false);
            }
            DummyLine line = new DummyLine(format);
            register(line);
            return line;
        }

        @Override
        public int getMaxLines(Line.Info info) {
            return AudioSystem.NOT_SPECIFIED;
        }

        @Override
        public Line[] getSourceLines() {
            return new Line[0];
        }

        @Override
        public Line[] getTargetLines() {
            return new Line[0];
        }

        @Override
        public void synchronize(Line[] lines, boolean maintainSync) {
            throw new IllegalArgumentException("Synchronization is not supported");
        }

        @Override
        public void unsynchronize(Line[] lines) {
            throw new IllegalArgumentException("Synchronization is not supported");
        }

        @Override
        public boolean isSynchronizationSupported(Line[] lines, boolean maintainSync) {
            return false;
        }

        @Override
        public Line.Info getLineInfo() {
            return SOURCE_LINE_INFO;
        }

        @Override
        public void open() {
        }

        @Override
        public void close() {
        }

        @Override
        public boolean isOpen() {
            return true;
        }

        @Override
        public Control[] getControls() {
            return new Control[0];
        }

        @Override
        public boolean isControlSupported(Control.Type control) {
            return false;
        }

        @Override
        public Control getControl(Control.Type control) {
            throw new IllegalArgumentException("Unsupported control: " + control);
        }

        @Override
        public void addLineListener(javax.sound.sampled.LineListener listener) {
        }

        @Override
        public void removeLineListener(javax.sound.sampled.LineListener listener) {
        }
    }

    private static final class DummyLine implements SourceDataLine {
        private final AudioFormat baseFormat;
        private volatile AudioFormat format;
        private volatile boolean open;
        private volatile boolean active;
        private volatile boolean running;
        private volatile int bufferSize = 4096;
        private volatile long writtenBytes;

        private DummyLine(AudioFormat format) {
            this.baseFormat = format;
            this.format = format;
        }

        @Override
        public void open(AudioFormat format, int bufferSize) {
            this.format = format;
            this.bufferSize = bufferSize > 0 ? bufferSize : 4096;
            this.open = true;
        }

        @Override
        public void open(AudioFormat format) {
            open(format, 4096);
        }

        @Override
        public int write(byte[] data, int offset, int length) {
            if (!open) {
                throw new IllegalStateException("Line is not open");
            }
            writtenBytes += length;
            pace(length);
            return length;
        }

        private void pace(int length) {
            int frameSize = Math.max(1, format.getFrameSize());
            float sampleRate = format.getSampleRate();
            if (sampleRate <= 0) {
                return;
            }
            double seconds = length / (double) frameSize / sampleRate / Math.max(0.1, playbackSpeed);
            long nanos = (long) (seconds * 1_000_000_000d);
            if (nanos <= 0) {
                return;
            }
            try {
                // Thread.sleep (unlike LockSupport.parkNanos) clears the interrupt flag:
                // MediaPlayer interrupts the worker to wake BasicPlayer's pause sleep.
                Thread.sleep(nanos / 1_000_000L, (int) (nanos % 1_000_000L));
            } catch (InterruptedException exception) {
                // A wake-up from player controls is expected; playback status drives the loop.
            }
        }

        @Override
        public void drain() {
        }

        @Override
        public void flush() {
        }

        @Override
        public void start() {
            active = true;
            running = true;
        }

        @Override
        public void stop() {
            active = false;
            running = false;
        }

        @Override
        public boolean isRunning() {
            return running;
        }

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public AudioFormat getFormat() {
            return format;
        }

        @Override
        public int getBufferSize() {
            return bufferSize;
        }

        @Override
        public int available() {
            return bufferSize;
        }

        @Override
        public int getFramePosition() {
            return (int) getLongFramePosition();
        }

        @Override
        public long getLongFramePosition() {
            return writtenBytes / Math.max(1, format.getFrameSize());
        }

        @Override
        public long getMicrosecondPosition() {
            int frameSize = Math.max(1, format.getFrameSize());
            float sampleRate = format.getSampleRate() > 0 ? format.getSampleRate() : baseFormat.getSampleRate();
            if (sampleRate <= 0) {
                return 0;
            }
            return (long) (writtenBytes / (double) frameSize / sampleRate * 1_000_000d);
        }

        @Override
        public float getLevel() {
            return AudioSystem.NOT_SPECIFIED;
        }

        @Override
        public Line.Info getLineInfo() {
            return new DataLine.Info(SourceDataLine.class, format);
        }

        @Override
        public void open() throws LineUnavailableException {
            open(format, bufferSize);
        }

        @Override
        public void close() {
            open = false;
            active = false;
            running = false;
        }

        @Override
        public boolean isOpen() {
            return open;
        }

        @Override
        public Control[] getControls() {
            return new Control[0];
        }

        @Override
        public boolean isControlSupported(Control.Type control) {
            return false;
        }

        @Override
        public Control getControl(Control.Type control) {
            throw new IllegalArgumentException("Unsupported control: " + control);
        }

        @Override
        public void addLineListener(javax.sound.sampled.LineListener listener) {
        }

        @Override
        public void removeLineListener(javax.sound.sampled.LineListener listener) {
        }
    }
}
