package org.mediaplayer.view;

import javazoom.jlgui.basicplayer.BasicPlayer;
import javazoom.jlgui.basicplayer.BasicPlayerException;
import com.formdev.flatlaf.FlatDarkLaf;
import com.formdev.flatlaf.FlatLightLaf;
import org.mediaplayer.Main;
import org.mediaplayer.core.MediaPlayer;
import org.mediaplayer.core.PlaybackListener;
import org.mediaplayer.core.TrackInfo;
import org.mediaplayer.listener.SwingPlaybackListener;
import org.mediaplayer.model.AppSettings;
import org.mediaplayer.model.AudioFiles;
import org.mediaplayer.model.M3uPlaylist;
import org.mediaplayer.model.PlaybackOrder;
import org.mediaplayer.model.Playlist;
import org.mediaplayer.model.RepeatMode;
import org.mediaplayer.model.TrackTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.AbstractAction;
import javax.swing.ActionMap;
import javax.swing.BorderFactory;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.DropMode;
import javax.swing.Icon;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JToggleButton;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.TransferHandler;
import javax.swing.UIManager;
import javax.swing.WindowConstants;
import javax.swing.event.ListSelectionEvent;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.ActionEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Main window of the player: playlist, transport controls and their wiring. */
public class MediaPlayerView extends JFrame {
    private static final Logger LOG = LoggerFactory.getLogger(MediaPlayerView.class);
    private static final String CARD_LIST = "playlist";
    private static final String CARD_EMPTY = "empty";
    private static final long SEEK_STEP_MICROS = 5_000_000L;
    private static final int VOLUME_STEP = 5;
    private static final DataFlavor TRACK_INDEX_FLAVOR = createTrackIndexFlavor();

    private final MediaPlayer mediaPlayer;
    private final AppSettings settings;
    private final Path settingsPath;
    private final Playlist playlist = new Playlist();
    private final PlaybackOrder playbackOrder = new PlaybackOrder(playlist);
    private final DefaultListModel<File> listModel = new DefaultListModel<>();
    private final JList<File> playlistView = new JList<>(listModel);
    private final JSlider positionSlider = new JSlider(0, SwingPlaybackListener.SLIDER_MAXIMUM, 0);
    private final JSlider volumeSlider = new JSlider(0, 100, AppSettings.DEFAULT_VOLUME);
    private final JLabel timeLabel = new JLabel("00:00 / 00:00");
    private final JLabel trackTitleLabel = new JLabel(" ");
    private final JLabel volumeValueLabel = new JLabel();
    private final JLabel countLabel = new JLabel();
    private final CardLayout centerCards = new CardLayout();
    private final JPanel centerPanel = new JPanel(centerCards);

    private Icon playIcon;
    private Icon pauseIcon;
    private JButton addFilesButton;
    private JButton addFolderButton;
    private JLabel volumeIconLabel;
    private JLabel emptyStateLabel;
    private JButton playPauseButton;
    private JButton stopButton;
    private JButton previousButton;
    private JButton nextButton;
    private JButton repeatButton;
    private JToggleButton shuffleButton;
    private JCheckBoxMenuItem shuffleMenuItem;
    private JCheckBoxMenuItem darkThemeMenuItem;
    private boolean refreshingList;
    private boolean updatingPosition;
    private boolean shuttingDown;
    private volatile int playbackEpoch;

    public MediaPlayerView(MediaPlayer mediaPlayer, AppSettings settings, Path settingsPath) {
        super(Main.APP_NAME);
        this.mediaPlayer = Objects.requireNonNull(mediaPlayer, "mediaPlayer");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.settingsPath = settingsPath;
        this.playIcon = PlayerIcons.play(26, controlColor());
        this.pauseIcon = PlayerIcons.pause(26, controlColor());

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setIconImages(List.of(PlayerIcons.appImage(32), PlayerIcons.appImage(64), PlayerIcons.appImage(128)));
        setJMenuBar(createMenuBar());
        setContentPane(buildContentPane());
        setMinimumSize(new Dimension(620, 460));

        wireListeners();
        restoreFromSettings();
        mediaPlayer.addPlaybackListener(new SwingPlaybackListener(
                positionSlider, timeLabel, this::setPositionFromPlayer));
        mediaPlayer.addPlaybackListener(new PlaybackListener() {
            @Override
            public void trackOpened(TrackInfo info) {
                SwingUtilities.invokeLater(() -> onTrackOpened(info));
            }

            @Override
            public void endOfMedia() {
                int epoch = playbackEpoch;
                File finished = mediaPlayer.getCurrentTrack();
                SwingUtilities.invokeLater(() -> onEndOfMedia(epoch, finished));
            }

            @Override
            public void stateChanged(int stateCode) {
                SwingUtilities.invokeLater(() -> onStateChanged());
            }
        });

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                shutdown();
            }
        });
        refreshState();
    }

    // --- construction ---

    private JPanel buildContentPane() {
        JPanel root = new JPanel(new BorderLayout(0, 10));
        root.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        root.add(buildToolbar(), BorderLayout.NORTH);
        root.add(buildCenter(), BorderLayout.CENTER);
        root.add(buildPlayerPanel(), BorderLayout.SOUTH);
        FileDropHandler dropHandler = new FileDropHandler();
        root.setTransferHandler(dropHandler);
        playlistView.setTransferHandler(dropHandler);
        return root;
    }

    private JPanel buildToolbar() {
        JPanel toolbar = new JPanel(new BorderLayout(8, 0));

        JPanel addGroup = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        addFilesButton = new JButton("Добавить файлы", PlayerIcons.plus(16, controlColor()));
        addFilesButton.setToolTipText("Добавить аудиофайлы в плейлист (Ctrl+O)");
        addFilesButton.addActionListener(event -> addFilesViaDialog());
        addFolderButton = new JButton("Добавить папку", PlayerIcons.folder(16, controlColor()));
        addFolderButton.setToolTipText("Добавить все аудиофайлы из папки (Ctrl+Shift+O)");
        addFolderButton.addActionListener(event -> addFolderViaDialog());
        nonFocusable(addFilesButton, addFolderButton);
        countLabel.setForeground(mutedColor());
        countLabel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        addGroup.add(addFilesButton);
        addGroup.add(addFolderButton);
        addGroup.add(countLabel);
        toolbar.add(addGroup, BorderLayout.WEST);

        JPanel volumeGroup = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        volumeIconLabel = new JLabel(PlayerIcons.volume(16, controlColor()));
        volumeSlider.setPreferredSize(new Dimension(110, volumeSlider.getPreferredSize().height));
        volumeSlider.setToolTipText("Громкость (Ctrl+Up / Ctrl+Down)");
        volumeValueLabel.setPreferredSize(new Dimension(42, volumeValueLabel.getPreferredSize().height));
        volumeGroup.add(volumeIconLabel);
        volumeGroup.add(volumeSlider);
        volumeGroup.add(volumeValueLabel);
        toolbar.add(volumeGroup, BorderLayout.EAST);

        return toolbar;
    }

    private JPanel buildCenter() {
        playlistView.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        playlistView.setFixedCellHeight(30);
        playlistView.setCellRenderer(new PlaylistCellRenderer());
        playlistView.setDragEnabled(true);
        playlistView.setDropMode(DropMode.INSERT);
        JScrollPane scrollPane = new JScrollPane(playlistView);

        emptyStateLabel = new JLabel("<html><div style='text-align:center'><b>Плейлист пуст</b>"
                + "<br>Нажмите «Добавить файлы» или перетащите аудиофайлы в окно</div></html>",
                SwingConstants.CENTER);
        emptyStateLabel.setForeground(mutedColor());

        centerPanel.add(scrollPane, CARD_LIST);
        centerPanel.add(emptyStateLabel, CARD_EMPTY);
        return centerPanel;
    }

    private JPanel buildPlayerPanel() {
        JPanel panel = new JPanel(new BorderLayout(0, 6));
        trackTitleLabel.setFont(trackTitleLabel.getFont().deriveFont(Font.BOLD, 15f));
        trackTitleLabel.setBorder(BorderFactory.createEmptyBorder(2, 2, 0, 2));
        panel.add(trackTitleLabel, BorderLayout.NORTH);

        JPanel positionPanel = new JPanel(new BorderLayout(10, 0));
        timeLabel.setFont(timeLabel.getFont().deriveFont(12f));
        timeLabel.setPreferredSize(new Dimension(110, timeLabel.getPreferredSize().height));
        positionSlider.setToolTipText("Позиция трека");
        positionPanel.add(timeLabel, BorderLayout.WEST);
        positionPanel.add(positionSlider, BorderLayout.CENTER);
        panel.add(positionPanel, BorderLayout.CENTER);

        JPanel controls = new JPanel(new BorderLayout());
        JPanel transport = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 0));
        previousButton = iconButton(PlayerIcons.previous(22, controlColor()), "Предыдущий трек", this::skipPrevious);
        playPauseButton = iconButton(playIcon, "Воспроизвести (Пробел)", this::togglePlayPause);
        playPauseButton.setPreferredSize(new Dimension(54, 42));
        stopButton = iconButton(PlayerIcons.stop(20, controlColor()), "Остановить", this::stopPlayback);
        nextButton = iconButton(PlayerIcons.next(22, controlColor()), "Следующий трек", this::skipNext);
        transport.add(previousButton);
        transport.add(playPauseButton);
        transport.add(stopButton);
        transport.add(nextButton);
        controls.add(transport, BorderLayout.CENTER);

        JPanel modes = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        repeatButton = new JButton(PlayerIcons.repeat(16, controlColor()));
        repeatButton.addActionListener(event -> cycleRepeatMode());
        shuffleButton = new JToggleButton("Перемешать", PlayerIcons.shuffle(16, controlColor()));
        shuffleButton.setToolTipText("Перемешивание (Ctrl+M)");
        shuffleButton.addActionListener(event -> applyShuffle(shuffleButton.isSelected()));
        nonFocusable(repeatButton, shuffleButton);
        modes.add(repeatButton);
        modes.add(shuffleButton);
        controls.add(modes, BorderLayout.EAST);
        panel.add(controls, BorderLayout.SOUTH);
        return panel;
    }

    private JMenuBar createMenuBar() {
        JMenuBar bar = new JMenuBar();

        JMenu fileMenu = new JMenu("Файл");
        fileMenu.add(menuItem("Добавить файлы…", this::addFilesViaDialog));
        fileMenu.add(menuItem("Добавить папку…", this::addFolderViaDialog));
        fileMenu.addSeparator();
        fileMenu.add(menuItem("Открыть плейлист…", this::openPlaylistViaDialog));
        fileMenu.add(menuItem("Сохранить плейлист…", this::savePlaylistViaDialog));
        fileMenu.addSeparator();
        fileMenu.add(menuItem("Очистить плейлист", this::clearPlaylist));
        fileMenu.addSeparator();
        fileMenu.add(menuItem("Выход", this::shutdown));
        bar.add(fileMenu);

        JMenu playbackMenu = new JMenu("Воспроизведение");
        playbackMenu.add(menuItem("Воспроизведение / пауза", this::togglePlayPause));
        playbackMenu.add(menuItem("Остановить", this::stopPlayback));
        playbackMenu.addSeparator();
        playbackMenu.add(menuItem("Предыдущий трек", this::skipPrevious));
        playbackMenu.add(menuItem("Следующий трек", this::skipNext));
        playbackMenu.addSeparator();
        playbackMenu.add(menuItem("Сменить режим повтора", this::cycleRepeatMode));
        shuffleMenuItem = new JCheckBoxMenuItem("Перемешивание");
        shuffleMenuItem.addActionListener(event -> applyShuffle(shuffleMenuItem.isSelected()));
        playbackMenu.add(shuffleMenuItem);
        bar.add(playbackMenu);

        JMenu viewMenu = new JMenu("Вид");
        darkThemeMenuItem = new JCheckBoxMenuItem("Тёмная тема");
        darkThemeMenuItem.addActionListener(event -> applyTheme(darkThemeMenuItem.isSelected()));
        viewMenu.add(darkThemeMenuItem);
        bar.add(viewMenu);

        JMenu helpMenu = new JMenu("Справка");
        helpMenu.add(menuItem("Горячие клавиши", this::showShortcuts));
        helpMenu.add(menuItem("О программе", this::showAbout));
        bar.add(helpMenu);
        return bar;
    }

    // --- wiring ---

    private void wireListeners() {
        playlistView.addListSelectionListener(this::selectionChanged);
        playlistView.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent event) {
                if (event.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(event)) {
                    playSelected();
                }
            }

            @Override
            public void mousePressed(MouseEvent event) {
                selectUnderPopup(event);
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                selectUnderPopup(event);
            }

            private void selectUnderPopup(MouseEvent event) {
                if (!event.isPopupTrigger()) {
                    return;
                }
                int index = playlistView.locationToIndex(event.getPoint());
                if (index >= 0) {
                    playlistView.setSelectedIndex(index);
                }
            }
        });
        JPopupMenu popup = new JPopupMenu();
        popup.add(menuItem("Воспроизвести", this::playSelected));
        popup.add(menuItem("Удалить из плейлиста", this::removeSelected));
        popup.addSeparator();
        popup.add(menuItem("Переместить вверх", () -> moveSelected(-1)));
        popup.add(menuItem("Переместить вниз", () -> moveSelected(1)));
        playlistView.setComponentPopupMenu(popup);

        positionSlider.addChangeListener(event -> positionSliderChanged());
        volumeSlider.addChangeListener(event -> {
            mediaPlayer.setVolumePercent(volumeSlider.getValue());
            volumeValueLabel.setText(volumeSlider.getValue() + "%");
        });

        installKeyBindings();
    }

    private void installKeyBindings() {
        bindGlobal("SPACE", "playPause", this::togglePlayPause);
        bindGlobal("ctrl O", "addFiles", this::addFilesViaDialog);
        bindGlobal("ctrl shift O", "addFolder", this::addFolderViaDialog);
        bindGlobal("ctrl P", "openPlaylist", this::openPlaylistViaDialog);
        bindGlobal("ctrl S", "savePlaylist", this::savePlaylistViaDialog);
        bindGlobal("ctrl R", "cycleRepeat", this::cycleRepeatMode);
        bindGlobal("ctrl M", "toggleShuffle", () -> applyShuffle(!playbackOrder.isShuffle()));
        bindGlobal("DELETE", "removeSelected", this::removeSelected);
        bindGlobal("shift LEFT", "seekBackward", () -> seekRelative(-SEEK_STEP_MICROS));
        bindGlobal("shift RIGHT", "seekForward", () -> seekRelative(SEEK_STEP_MICROS));
        bindGlobal("ctrl UP", "volumeUp", () -> changeVolume(VOLUME_STEP));
        bindGlobal("ctrl DOWN", "volumeDown", () -> changeVolume(-VOLUME_STEP));
        bindGlobal("F1", "shortcuts", this::showShortcuts);
        bindGlobal("ctrl Q", "quit", this::shutdown);

        // Swing's JList maps these keys to selection actions in its UI InputMap, which
        // takes precedence over WHEN_IN_FOCUSED_WINDOW bindings. Override them on the
        // list itself so player shortcuts keep working while the playlist has focus.
        bindOnPlaylist("SPACE", "listPlayPause", this::togglePlayPause);
        bindOnPlaylist("shift LEFT", "listSeekBackward", () -> seekRelative(-SEEK_STEP_MICROS));
        bindOnPlaylist("shift RIGHT", "listSeekForward", () -> seekRelative(SEEK_STEP_MICROS));
        bindOnPlaylist("ctrl UP", "listVolumeUp", () -> changeVolume(VOLUME_STEP));
        bindOnPlaylist("ctrl DOWN", "listVolumeDown", () -> changeVolume(-VOLUME_STEP));
        bindOnPlaylist("ENTER", "listPlaySelected", this::playSelected);
    }

    private void bindOnPlaylist(String keyStroke, String name, Runnable runnable) {
        playlistView.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(keyStroke), name);
        playlistView.getActionMap().put(name, action(runnable));
    }

    private void bindGlobal(String keyStroke, String name, Runnable runnable) {
        InputMap inputMap = getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        ActionMap actionMap = getRootPane().getActionMap();
        inputMap.put(KeyStroke.getKeyStroke(keyStroke), name);
        actionMap.put(name, action(runnable));
    }

    private static AbstractAction action(Runnable runnable) {
        return new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                runnable.run();
            }
        };
    }

    private void restoreFromSettings() {
        int volume = settings.getVolume();
        mediaPlayer.setVolumePercent(volume);
        volumeSlider.setValue(volume);
        volumeValueLabel.setText(volume + "%");

        playbackOrder.setRepeatMode(settings.getRepeatMode());
        applyShuffle(settings.isShuffle());
        updateRepeatControls();
        darkThemeMenuItem.setSelected(settings.isDarkTheme());

        List<File> existing = new ArrayList<>();
        for (File file : settings.getPlaylist()) {
            if (file.isFile()) {
                existing.add(file);
            }
        }
        if (!existing.isEmpty()) {
            playlist.addAll(existing);
            playlist.select(Math.min(settings.getSelectedIndex(), playlist.size() - 1));
            playbackOrder.resetShuffleHistory();
        }
        refreshPlaylistView();

        Rectangle bounds = settings.getWindowBounds();
        if (bounds != null) {
            setBounds(clampToScreen(bounds));
        } else {
            setSize(760, 560);
            setLocationRelativeTo(null);
        }
    }

    private static Rectangle clampToScreen(Rectangle bounds) {
        Rectangle screen = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        if (screen.width <= 0 || screen.height <= 0) {
            return bounds;
        }
        int width = Math.min(bounds.width, screen.width);
        int height = Math.min(bounds.height, screen.height);
        int x = Math.max(screen.x, Math.min(bounds.x, screen.x + screen.width - width));
        int y = Math.max(screen.y, Math.min(bounds.y, screen.y + screen.height - height));
        return new Rectangle(x, y, width, height);
    }

    // --- playback actions ---

    private void togglePlayPause() {
        int status = mediaPlayer.getStatus();
        try {
            if (status == BasicPlayer.PLAYING) {
                mediaPlayer.pause();
            } else if (status == BasicPlayer.PAUSED) {
                mediaPlayer.resume();
            } else {
                File track = selectedOrCurrent();
                if (track == null) {
                    showHint("Сначала добавьте аудиофайлы в плейлист.");
                    return;
                }
                playTrack(track);
                return;
            }
        } catch (BasicPlayerException exception) {
            showError("Не удалось переключить воспроизведение", exception);
        }
        refreshState();
    }

    private void stopPlayback() {
        playbackEpoch++;
        try {
            mediaPlayer.stop();
        } catch (BasicPlayerException exception) {
            showError("Не удалось остановить воспроизведение", exception);
        }
        resetTransportUi();
    }

    private void playSelected() {
        File track = selectedOrCurrent();
        if (track == null) {
            showHint("Сначала добавьте аудиофайлы в плейлист.");
            return;
        }
        playTrack(track);
    }

    private File selectedOrCurrent() {
        int index = playlistView.getSelectedIndex();
        if (index >= 0 && index < playlist.size()) {
            return playlist.getTracks().get(index);
        }
        return playlist.current();
    }

    private void playTrack(File track) {
        playTrack(track, true);
    }

    private boolean playTrack(File track, boolean reportError) {
        playbackEpoch++;
        playlist.selectFile(track);
        int index = playlist.indexOf(track);
        if (index >= 0) {
            playlistView.setSelectedIndex(index);
            playlistView.ensureIndexIsVisible(index);
        }
        try {
            mediaPlayer.play(track);
            updateTrackLabel();
            refreshState();
            return true;
        } catch (BasicPlayerException | IllegalArgumentException exception) {
            if (reportError) {
                showError("Не удалось воспроизвести «" + track.getName() + "»", exception);
            } else {
                LOG.warn("Skipping unplayable track: {}", track, exception);
            }
            refreshState();
            return false;
        }
    }

    private void skipNext() {
        File track = playbackOrder.next();
        if (track != null) {
            playTrack(track);
        }
    }

    private void skipPrevious() {
        File track = playbackOrder.previous();
        if (track != null) {
            playTrack(track);
        }
    }

    private void onEndOfMedia(int epoch, File finished) {
        if (epoch != playbackEpoch) {
            return;
        }
        if (finished != null && !finished.equals(mediaPlayer.getCurrentTrack())) {
            return;
        }
        int attempts = Math.max(1, playlist.size());
        for (int attempt = 0; attempt < attempts; attempt++) {
            File track = playbackOrder.nextAfterEnd();
            if (track == null) {
                stopPlayback();
                return;
            }
            if (playTrack(track, false)) {
                return;
            }
        }
        stopPlayback();
        showHint("Не удалось воспроизвести следующие треки плейлиста.");
    }

    private void onStateChanged() {
        if (shuttingDown) {
            return;
        }
        if (mediaPlayer.getStatus() == BasicPlayer.STOPPED
                && mediaPlayer.getCurrentTrack() != null) {
            resetTransportUi();
        } else {
            refreshState();
        }
    }

    private void onTrackOpened(TrackInfo info) {
        File track = mediaPlayer.getCurrentTrack();
        trackTitleLabel.setText(info.displayName(track == null ? "" : track.getName()));
        setTitle(trackTitleLabel.getText() + " - " + Main.APP_NAME);
        refreshState();
    }

    // --- playlist actions ---

    private void addFilesViaDialog() {
        JFileChooser chooser = createChooser("Добавить аудиофайлы");
        chooser.setMultiSelectionEnabled(true);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        rememberDirectory(chooser);
        File[] selected = chooser.getSelectedFiles();
        List<File> inputs = new ArrayList<>();
        if (selected != null && selected.length > 0) {
            inputs.addAll(Arrays.asList(selected));
        } else if (chooser.getSelectedFile() != null) {
            inputs.add(chooser.getSelectedFile());
        }
        addFiles(inputs);
    }

    private void addFolderViaDialog() {
        JFileChooser chooser = createChooser("Добавить папку с музыкой");
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        if (selected == null) {
            return;
        }
        settings.setLastDirectory(selected);
        addFiles(List.of(selected));
    }

    private void openPlaylistViaDialog() {
        JFileChooser chooser = createChooser("Открыть плейлист");
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        chooser.addChoosableFileFilter(new FileNameExtensionFilter("Плейлисты (M3U, M3U8)", "m3u", "m3u8"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        if (selected == null) {
            return;
        }
        rememberDirectory(chooser);
        List<File> entries;
        try {
            entries = M3uPlaylist.read(selected.toPath());
        } catch (IOException | RuntimeException exception) {
            showError("Не удалось открыть плейлист «" + selected.getName() + "»", exception);
            return;
        }
        List<File> tracks = AudioFiles.collect(entries);
        if (tracks.isEmpty()) {
            showHint("В файле плейлиста не найдено доступных аудиофайлов.");
            return;
        }
        boolean replace = playlist.isEmpty();
        if (!replace) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Заменить текущий плейлист списком из «" + selected.getName() + "»?\n"
                            + "Выберите «Нет», чтобы добавить треки в конец.",
                    "Открыть плейлист", JOptionPane.YES_NO_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
            if (answer == JOptionPane.CANCEL_OPTION || answer == JOptionPane.CLOSED_OPTION) {
                return;
            }
            replace = answer == JOptionPane.YES_OPTION;
        }
        if (replace && !playlist.isEmpty()) {
            playbackEpoch++;
            try {
                mediaPlayer.stopAndReset();
            } catch (BasicPlayerException exception) {
                showError("Не удалось остановить воспроизведение", exception);
            }
            playlist.clear();
            playbackOrder.resetShuffleHistory();
            refreshPlaylistView();
            resetTransportUi();
        }
        addFiles(tracks);
    }

    private void savePlaylistViaDialog() {
        if (playlist.isEmpty()) {
            showHint("Плейлист пуст, сохранять нечего.");
            return;
        }
        JFileChooser chooser = createChooser("Сохранить плейлист");
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        chooser.setMultiSelectionEnabled(false);
        chooser.addChoosableFileFilter(new FileNameExtensionFilter("Плейлисты (M3U, M3U8)", "m3u", "m3u8"));
        File startDirectory = settings.getLastDirectory();
        if (startDirectory == null) {
            startDirectory = new File(System.getProperty("user.home"));
        }
        chooser.setSelectedFile(new File(startDirectory, "playlist.m3u"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File selected = chooser.getSelectedFile();
        if (selected == null) {
            return;
        }
        if (!M3uPlaylist.isPlaylistFile(selected)) {
            selected = new File(selected.getParentFile(), selected.getName() + ".m3u");
        }
        if (selected.exists()) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Файл «" + selected.getName() + "» уже существует. Перезаписать?",
                    "Сохранить плейлист", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
        }
        try {
            M3uPlaylist.write(selected.toPath(), playlist.getTracks());
            rememberDirectory(chooser);
        } catch (IOException | RuntimeException exception) {
            showError("Не удалось сохранить плейлист «" + selected.getName() + "»", exception);
        }
    }

    private JFileChooser createChooser(String title) {
        File start = settings.getLastDirectory();
        JFileChooser chooser = start != null ? new JFileChooser(start) : new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setAcceptAllFileFilterUsed(true);
        chooser.addChoosableFileFilter(new FileNameExtensionFilter(
                AudioFiles.filterDescription(), AudioFiles.filterExtensions()));
        return chooser;
    }

    private void rememberDirectory(JFileChooser chooser) {
        File directory = chooser.getCurrentDirectory();
        if (directory != null) {
            settings.setLastDirectory(directory);
        }
    }

    /** Adds files or folders dropped from the window manager or passed on the command line. */
    public void addTracks(Collection<File> files) {
        addFiles(files);
    }

    private void addFiles(Collection<File> inputs) {
        List<File> found = AudioFiles.collect(inputs == null ? List.of() : new ArrayList<>(inputs));
        if (found.isEmpty()) {
            if (inputs != null && !inputs.isEmpty()) {
                showHint("Среди выбранных файлов нет поддерживаемых аудиофайлов (MP3, WAV, AIFF, AU).");
            }
            return;
        }
        int added = playlist.addAll(found);
        if (added > 0) {
            playbackOrder.resetShuffleHistory();
        }
        refreshPlaylistView();
    }

    private void removeSelected() {
        int index = playlistView.getSelectedIndex();
        if (index < 0 || index >= playlist.size()) {
            return;
        }
        File removed = playlist.getTracks().get(index);
        boolean wasActive = removed.equals(mediaPlayer.getCurrentTrack());
        if (wasActive) {
            playbackEpoch++;
            try {
                mediaPlayer.stopAndReset();
            } catch (BasicPlayerException exception) {
                showError("Не удалось остановить воспроизведение", exception);
            }
        }
        playlist.remove(index);
        playbackOrder.resetShuffleHistory();
        refreshPlaylistView();
        if (wasActive) {
            resetTransportUi();
        }
    }

    private void moveSelected(int delta) {
        int index = playlistView.getSelectedIndex();
        int target = index + delta;
        if (index < 0 || !playlist.move(index, target)) {
            return;
        }
        refreshPlaylistView();
        playlistView.setSelectedIndex(target);
        playlistView.ensureIndexIsVisible(target);
    }

    private void clearPlaylist() {
        if (playlist.isEmpty()) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, "Очистить плейлист?", Main.APP_NAME,
                JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE);
        if (answer != JOptionPane.YES_OPTION) {
            return;
        }
        playbackEpoch++;
        try {
            mediaPlayer.stopAndReset();
        } catch (BasicPlayerException exception) {
            showError("Не удалось остановить воспроизведение", exception);
        }
        playlist.clear();
        playbackOrder.resetShuffleHistory();
        refreshPlaylistView();
        resetTransportUi();
    }

    private void refreshPlaylistView() {
        refreshingList = true;
        try {
            int previousSelection = playlistView.getSelectedIndex();
            listModel.clear();
            for (File file : playlist.getTracks()) {
                listModel.addElement(file);
            }
            centerCards.show(centerPanel, playlist.isEmpty() ? CARD_EMPTY : CARD_LIST);
            int target = previousSelection >= 0 && previousSelection < listModel.size()
                    ? previousSelection
                    : playlist.currentIndex();
            if (target >= 0 && target < listModel.size()) {
                playlistView.setSelectedIndex(target);
                playlistView.ensureIndexIsVisible(target);
            } else {
                playlistView.clearSelection();
            }
        } finally {
            refreshingList = false;
        }
        updateCountLabel();
        updateTrackLabel();
        refreshState();
    }

    private void selectionChanged(ListSelectionEvent event) {
        if (event.getValueIsAdjusting() || refreshingList) {
            return;
        }
        updateTrackLabel();
    }

    // --- seeking, volume, modes ---

    private void positionSliderChanged() {
        if (updatingPosition) {
            return;
        }
        long duration = mediaPlayer.getDurationMicros();
        int value = positionSlider.getValue();
        long preview = duration > 0
                ? Math.round(duration * (value / (double) SwingPlaybackListener.SLIDER_MAXIMUM))
                : 0;
        if (positionSlider.getValueIsAdjusting()) {
            timeLabel.setText(TrackTimeFormatter.formatMicros(preview) + " / "
                    + TrackTimeFormatter.formatMicros(duration));
            return;
        }
        if (mediaPlayer.getCurrentTrack() == null) {
            return;
        }
        try {
            mediaPlayer.seekToFraction(value / (double) SwingPlaybackListener.SLIDER_MAXIMUM);
            timeLabel.setText(TrackTimeFormatter.formatMicros(preview) + " / "
                    + TrackTimeFormatter.formatMicros(duration));
        } catch (BasicPlayerException exception) {
            showError("Не удалось перемотать трек", exception);
            refreshState();
        }
    }

    private void seekRelative(long deltaMicros) {
        long duration = mediaPlayer.getDurationMicros();
        if (duration <= 0 || mediaPlayer.getCurrentTrack() == null) {
            return;
        }
        long target = Math.max(0, Math.min(duration, mediaPlayer.getPositionMicros() + deltaMicros));
        try {
            mediaPlayer.seekToFraction(target / (double) duration);
            setPositionFromPlayer((int) Math.round(target * SwingPlaybackListener.SLIDER_MAXIMUM / (double) duration));
            timeLabel.setText(TrackTimeFormatter.formatMicros(target) + " / "
                    + TrackTimeFormatter.formatMicros(duration));
        } catch (BasicPlayerException exception) {
            showError("Не удалось перемотать трек", exception);
        }
    }

    private void changeVolume(int delta) {
        volumeSlider.setValue(Math.max(0, Math.min(100, volumeSlider.getValue() + delta)));
    }

    private void cycleRepeatMode() {
        playbackOrder.cycleRepeatMode();
        updateRepeatControls();
    }

    private void updateRepeatControls() {
        RepeatMode mode = playbackOrder.getRepeatMode();
        repeatButton.setText(mode.label());
    }

    private void applyShuffle(boolean shuffle) {
        playbackOrder.setShuffle(shuffle);
        shuffleButton.setSelected(shuffle);
        if (shuffleMenuItem != null) {
            shuffleMenuItem.setSelected(shuffle);
        }
    }

    private void setPositionFromPlayer(int value) {
        if (positionSlider.getValue() == value) {
            return;
        }
        updatingPosition = true;
        try {
            positionSlider.setValue(value);
        } finally {
            updatingPosition = false;
        }
    }

    // --- UI state ---

    private void refreshState() {
        int status = mediaPlayer.getStatus();
        boolean playing = status == BasicPlayer.PLAYING;
        boolean hasTracks = !playlist.isEmpty();
        boolean active = status == BasicPlayer.OPENED || status == BasicPlayer.PLAYING
                || status == BasicPlayer.PAUSED || status == BasicPlayer.SEEKING;

        playPauseButton.setIcon(playing ? pauseIcon : playIcon);
        playPauseButton.setToolTipText(playing ? "Пауза (Пробел)" : "Воспроизвести (Пробел)");
        previousButton.setEnabled(hasTracks);
        nextButton.setEnabled(hasTracks);
        stopButton.setEnabled(status == BasicPlayer.PLAYING || status == BasicPlayer.PAUSED);
        positionSlider.setEnabled(active && mediaPlayer.getDurationMicros() > 0);
        playlistView.repaint();
    }

    private void resetTransportUi() {
        setPositionFromPlayer(0);
        timeLabel.setText(TrackTimeFormatter.formatMicros(0) + " / "
                + TrackTimeFormatter.formatMicros(mediaPlayer.getDurationMicros()));
        updateTrackLabel();
        refreshState();
    }

    private void updateTrackLabel() {
        File playing = mediaPlayer.getCurrentTrack();
        if (playing != null) {
            String title = mediaPlayer.getTrackInfo().displayName(playing.getName());
            trackTitleLabel.setText(title);
            setTitle(title + " - " + Main.APP_NAME);
            return;
        }
        setTitle(Main.APP_NAME);
        int selected = playlistView.getSelectedIndex();
        if (selected >= 0 && selected < playlist.size()) {
            trackTitleLabel.setText(playlist.getTracks().get(selected).getName());
        } else if (playlist.isEmpty()) {
            trackTitleLabel.setText("Плейлист пуст. Добавьте аудиофайлы, чтобы начать.");
        } else {
            trackTitleLabel.setText("Выберите трек в плейлисте");
        }
    }

    private void updateCountLabel() {
        countLabel.setText("Треков: " + playlist.size());
    }

    // --- shutdown and settings ---

    private void shutdown() {
        if (shuttingDown) {
            return;
        }
        shuttingDown = true;
        playbackEpoch++;
        try {
            mediaPlayer.stopAndReset();
        } catch (BasicPlayerException exception) {
            LOG.debug("Stopping playback on exit failed", exception);
        }
        saveSettings();
        dispose();
        System.exit(0);
    }

    private void saveSettings() {
        settings.setVolume(volumeSlider.getValue());
        settings.setRepeatMode(playbackOrder.getRepeatMode());
        settings.setShuffle(playbackOrder.isShuffle());
        settings.setDarkTheme(darkThemeMenuItem.isSelected());
        settings.setPlaylist(playlist.getTracks());
        int selectedIndex = playlistView.getSelectedIndex();
        settings.setSelectedIndex(Math.max(0, selectedIndex >= 0 ? selectedIndex : playlist.currentIndex()));
        int state = getExtendedState();
        if ((state & (Frame.MAXIMIZED_BOTH | Frame.ICONIFIED)) == 0) {
            settings.setWindowBounds(getBounds());
        }
        if (settingsPath != null) {
            try {
                settings.save(settingsPath);
            } catch (IOException exception) {
                LOG.warn("Cannot save settings to {}", settingsPath, exception);
            }
        }
    }

    // --- theme ---

    private void applyTheme(boolean dark) {
        try {
            if (dark) {
                FlatDarkLaf.setup();
            } else {
                FlatLightLaf.setup();
            }
        } catch (RuntimeException exception) {
            LOG.warn("Cannot switch theme", exception);
            showError("Не удалось переключить тему", exception);
            darkThemeMenuItem.setSelected(!dark);
            return;
        }
        SwingUtilities.updateComponentTreeUI(this);
        refreshThemeIcons();
        refreshState();
        repaint();
    }

    private void refreshThemeIcons() {
        Color control = controlColor();
        playIcon = PlayerIcons.play(26, control);
        pauseIcon = PlayerIcons.pause(26, control);
        addFilesButton.setIcon(PlayerIcons.plus(16, control));
        addFolderButton.setIcon(PlayerIcons.folder(16, control));
        volumeIconLabel.setIcon(PlayerIcons.volume(16, control));
        previousButton.setIcon(PlayerIcons.previous(22, control));
        stopButton.setIcon(PlayerIcons.stop(20, control));
        nextButton.setIcon(PlayerIcons.next(22, control));
        repeatButton.setIcon(PlayerIcons.repeat(16, control));
        shuffleButton.setIcon(PlayerIcons.shuffle(16, control));
        countLabel.setForeground(mutedColor());
        countLabel.setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 0));
        emptyStateLabel.setForeground(mutedColor());
        trackTitleLabel.setFont(trackTitleLabel.getFont().deriveFont(Font.BOLD, 15f));
        timeLabel.setFont(timeLabel.getFont().deriveFont(12f));
        playPauseButton.setIcon(mediaPlayer.getStatus() == BasicPlayer.PLAYING ? pauseIcon : playIcon);
        playlistView.repaint();
    }

    // --- dialogs ---

    private void showShortcuts() {
        String text = "<html><body style='width: 330px'>"
                + "<b>Горячие клавиши</b><br><br>"
                + "Пробел - воспроизведение / пауза<br>"
                + "Shift+Left / Shift+Right - перемотка на 5 секунд<br>"
                + "Ctrl+Up / Ctrl+Down - громкость ±5%<br>"
                + "Ctrl+O - добавить файлы<br>"
                + "Ctrl+Shift+O - добавить папку<br>"
                + "Ctrl+P - открыть плейлист M3U<br>"
                + "Ctrl+S - сохранить плейлист M3U<br>"
                + "Enter - воспроизвести выбранный трек<br>"
                + "Delete - удалить трек из плейлиста<br>"
                + "Ctrl+R - сменить режим повтора<br>"
                + "Ctrl+M - перемешивание<br>"
                + "F1 - эта справка<br>"
                + "Ctrl+Q - выход"
                + "</body></html>";
        JOptionPane.showMessageDialog(this, text, "Горячие клавиши", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showAbout() {
        String text = "<html><body style='width: 330px'>"
                + "<b>" + Main.APP_NAME + " " + Main.version() + "</b><br><br>"
                + "Музыкальный плеер на Java Swing и BasicPlayer.<br>"
                + "Поддерживаемые форматы: MP3, WAV, AIFF, AU.<br><br>"
                + "Тема, плейлист, громкость, режим повтора и размер окна сохраняются между запусками."
                + "</body></html>";
        JOptionPane.showMessageDialog(this, text, "О программе", JOptionPane.INFORMATION_MESSAGE);
    }

    private void showError(String message, Exception exception) {
        LOG.warn(message, exception);
        String detail = exception == null ? null : exception.getMessage();
        if (detail != null && detail.contains("SourceDataLine")) {
            detail = "Аудиоустройство недоступно или не поддерживает формат файла.\n" + detail;
        }
        String text = detail == null || detail.isBlank() ? message : message + "\n\n" + detail;
        JOptionPane.showMessageDialog(this, text, Main.APP_NAME, JOptionPane.ERROR_MESSAGE);
    }

    private void showHint(String message) {
        JOptionPane.showMessageDialog(this, message, Main.APP_NAME, JOptionPane.INFORMATION_MESSAGE);
    }

    // --- helpers ---

    private JButton iconButton(Icon icon, String tooltip, Runnable runnable) {
        JButton button = new JButton(icon);
        button.setToolTipText(tooltip);
        button.addActionListener(event -> runnable.run());
        button.setFocusable(false);
        return button;
    }

    private JMenuItem menuItem(String text, Runnable runnable) {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(event -> runnable.run());
        return item;
    }

    private static void nonFocusable(JComponent... components) {
        for (JComponent component : components) {
            component.setFocusable(false);
        }
    }

    private Color mutedColor() {
        Color color = UIManager.getColor("Label.disabledForeground");
        return color != null ? color : Color.GRAY;
    }

    private Color controlColor() {
        return colorOrDefault("Button.foreground", Color.DARK_GRAY);
    }

    private Color accentColor() {
        return colorOrDefault("Component.accentColor", new Color(0x2F6FEB));
    }

    private static Color colorOrDefault(String key, Color fallback) {
        Color color = UIManager.getColor(key);
        return color != null ? color : fallback;
    }

    private final class PlaylistCellRenderer extends DefaultListCellRenderer {
        @Override
        public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                      boolean isSelected, boolean cellHasFocus) {
            JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
            label.setOpaque(true);
            label.setBackground(isSelected ? list.getSelectionBackground() : list.getBackground());
            label.setForeground(isSelected ? list.getSelectionForeground() : list.getForeground());
            label.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
            label.setFont(list.getFont());
            label.setIcon(null);
            if (value instanceof File file) {
                label.setText((index + 1) + ". " + file.getName());
                if (file.equals(mediaPlayer.getCurrentTrack())) {
                    label.setFont(list.getFont().deriveFont(Font.BOLD));
                    Color marker = isSelected ? list.getSelectionForeground() : accentColor();
                    label.setIcon(PlayerIcons.play(11, marker));
                }
            }
            return label;
        }
    }

    private static DataFlavor createTrackIndexFlavor() {
        try {
            return new DataFlavor(DataFlavor.javaJVMLocalObjectMimeType + ";class=" + Integer.class.getName());
        } catch (ClassNotFoundException exception) {
            throw new IllegalStateException("Track index data flavor is unavailable", exception);
        }
    }

    private final class FileDropHandler extends TransferHandler {
        @Override
        public int getSourceActions(JComponent component) {
            return component == playlistView ? MOVE : NONE;
        }

        @Override
        protected Transferable createTransferable(JComponent component) {
            if (component != playlistView) {
                return null;
            }
            int index = playlistView.getSelectedIndex();
            return index >= 0 ? new TrackIndexTransferable(index) : null;
        }

        @Override
        public boolean canImport(TransferSupport support) {
            if (support.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                return true;
            }
            return support.getComponent() == playlistView && support.isDrop()
                    && support.isDataFlavorSupported(TRACK_INDEX_FLAVOR);
        }

        @Override
        public boolean importData(TransferSupport support) {
            if (support.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                try {
                    Transferable transferable = support.getTransferable();
                    @SuppressWarnings("unchecked")
                    List<File> files = (List<File>) transferable.getTransferData(DataFlavor.javaFileListFlavor);
                    addFiles(files);
                    return true;
                } catch (UnsupportedFlavorException | IOException exception) {
                    showError("Не удалось добавить перетащенные файлы", exception);
                    return false;
                }
            }
            if (support.getComponent() == playlistView && support.isDrop()
                    && support.isDataFlavorSupported(TRACK_INDEX_FLAVOR)) {
                return moveDraggedTrack(support);
            }
            return false;
        }

        private boolean moveDraggedTrack(TransferSupport support) {
            try {
                int from = (Integer) support.getTransferable().getTransferData(TRACK_INDEX_FLAVOR);
                JList.DropLocation location = (JList.DropLocation) support.getDropLocation();
                int insertIndex = location.getIndex();
                if (insertIndex < 0) {
                    insertIndex = playlist.size();
                }
                int to = insertIndex > from ? insertIndex - 1 : insertIndex;
                if (to < 0 || to >= playlist.size()) {
                    return false;
                }
                if (to == from) {
                    return true;
                }
                if (!playlist.move(from, to)) {
                    return false;
                }
                playbackOrder.resetShuffleHistory();
                refreshPlaylistView();
                playlistView.setSelectedIndex(to);
                playlistView.ensureIndexIsVisible(to);
                return true;
            } catch (UnsupportedFlavorException | IOException | ClassCastException exception) {
                LOG.debug("Cannot reorder the dragged track", exception);
                return false;
            }
        }
    }

    private static final class TrackIndexTransferable implements Transferable {
        private final int index;

        private TrackIndexTransferable(int index) {
            this.index = index;
        }

        @Override
        public DataFlavor[] getTransferDataFlavors() {
            return new DataFlavor[]{TRACK_INDEX_FLAVOR};
        }

        @Override
        public boolean isDataFlavorSupported(DataFlavor flavor) {
            return TRACK_INDEX_FLAVOR.equals(flavor);
        }

        @Override
        public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
            if (!isDataFlavorSupported(flavor)) {
                throw new UnsupportedFlavorException(flavor);
            }
            return index;
        }
    }
}
