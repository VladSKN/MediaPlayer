package org.mediaplayer;

import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import org.mediaplayer.core.MediaPlayer;
import org.mediaplayer.model.AppSettings;
import org.mediaplayer.model.AudioFiles;
import org.mediaplayer.view.MediaPlayerView;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.io.File;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Application entry point. */
public final class Main {
    public static final String APP_NAME = "MediaPlayer";
    public static final String VERSION = "1.1.0";

    private Main() {
    }

    public static void main(String[] args) {
        if (hasHelpFlag(args)) {
            printUsage(System.out);
            return;
        }
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("MediaPlayer требует графическую среду.");
            System.exit(1);
        }

        Path settingsPath = AppSettings.defaultPath();
        AppSettings startupSettings = AppSettings.load(settingsPath);
        if (startupSettings.isDarkTheme()) {
            FlatDarkLaf.setup();
        } else {
            FlatLightLaf.setup();
        }

        List<File> startupInputs = new ArrayList<>();
        for (String arg : args) {
            startupInputs.add(new File(arg));
        }
        List<File> startupTracks = AudioFiles.collect(startupInputs);
        if (!startupInputs.isEmpty() && startupTracks.isEmpty()) {
            System.err.println("Среди переданных файлов нет поддерживаемых аудиофайлов (MP3, WAV, AIFF, AU).");
        }

        SwingUtilities.invokeLater(() -> {
            MediaPlayer mediaPlayer = new MediaPlayer();
            MediaPlayerView view = new MediaPlayerView(mediaPlayer, startupSettings, settingsPath);
            if (!startupTracks.isEmpty()) {
                view.addTracks(startupTracks);
            }
            view.setVisible(true);
        });
    }

    public static String version() {
        String version = Main.class.getPackage().getImplementationVersion();
        return version == null || version.isBlank() ? VERSION : version;
    }

    private static boolean hasHelpFlag(String[] args) {
        for (String arg : args) {
            if ("--help".equals(arg) || "-h".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    private static void printUsage(java.io.PrintStream out) {
        out.println(APP_NAME + " " + VERSION);
        out.println("Музыкальный плеер на Java Swing и BasicPlayer.");
        out.println();
        out.println("Использование:");
        out.println("  java -jar media-player.jar [файл или папка ...]");
        out.println();
        out.println("Поддерживаемые форматы: MP3, WAV, AIFF, AU.");
        out.println("Без аргументов открывается пустой плейлист с сохранёнными настройками.");
        out.println("Опции:");
        out.println("  -h, --help   показать эту справку и выйти");
    }
}
