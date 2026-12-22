package pro.gravit.launcher.runtime.gui;

import pro.gravit.launcher.base.request.auth.password.AuthPlainPassword;
import pro.gravit.launcher.core.api.features.ProfileFeatureAPI;
import pro.gravit.launcher.core.api.method.AuthMethod;
import pro.gravit.launcher.core.backend.LauncherBackendAPI;
import pro.gravit.launcher.core.backend.LauncherBackendAPIHolder;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JProgressBar;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CountDownLatch;

/** Simple branded Swing frontend backed by the launcher runtime API. */
public final class HaswellRuntimeProvider implements RuntimeProvider {
    private static final Color BACKGROUND = new Color(13, 18, 30);
    private static final Color SURFACE = new Color(23, 31, 48);
    private static final Color SURFACE_LIGHT = new Color(34, 45, 66);
    private static final Color TEXT = new Color(239, 243, 250);
    private static final Color MUTED = new Color(151, 165, 186);
    private static final Color ACCENT = new Color(81, 190, 255);

    private LauncherBackendAPI backend;
    private JFrame frame;
    private JPanel cards;
    private CardLayout cardLayout;
    private JTextField loginField;
    private JPasswordField passwordField;
    private JButton loginButton;
    private JButton launchButton;
    private JComboBox<ProfileItem> profileSelector;
    private JLabel accountLabel;
    private JLabel statusLabel;
    private JLabel profileDescription;
    private JProgressBar progressBar;
    private volatile long totalDownload;
    private final CountDownLatch windowClosed = new CountDownLatch(1);

    @Override
    public void init(boolean clientInstance) {
        // This provider is used for the launcher process, not the game client process.
    }

    @Override
    public void preLoad() {
        // The backend is installed by LauncherBackendModule before run() is called.
    }

    @Override
    public void run(String[] args) {
        backend = LauncherBackendAPIHolder.getApi();
        if (backend == null) {
            showStartupError("Не удалось инициализировать серверную часть лаунчера.");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            createWindow();
            backend.setCallback(new LauncherBackendAPI.MainCallback() {
                @Override
                public void onChangeStatus(String status) {
                    setStatus(status);
                }

                @Override
                public void onProfiles(List<ProfileFeatureAPI.ClientProfile> profiles) {
                    SwingUtilities.invokeLater(() -> showProfiles(profiles));
                }

                @Override
                public void onAuthorize(pro.gravit.launcher.core.api.model.SelfUser user) {
                    SwingUtilities.invokeLater(() -> {
                        accountLabel.setText("ВХОД ВЫПОЛНЕН  ·  " + user.getUsername());
                        cardLayout.show(cards, "home");
                    });
                    backend.fetchProfiles().whenComplete((profiles, error) -> {
                        if (error != null) {
                            setStatus("Не удалось загрузить игровые профили: " + messageOf(error));
                        }
                    });
                }

                @Override
                public void onNotify(String header, String description) {
                    SwingUtilities.invokeLater(() -> javax.swing.JOptionPane.showMessageDialog(
                            frame, description, header, javax.swing.JOptionPane.INFORMATION_MESSAGE));
                }

                @Override
                public void onExit() {
                    SwingUtilities.invokeLater(() -> {
                        cardLayout.show(cards, "login");
                        accountLabel.setText("Аккаунт не подключён");
                        setStatus("Вы вышли из аккаунта.");
                    });
                }

                @Override
                public void onShutdown() {
                    SwingUtilities.invokeLater(() -> frame.dispose());
                }
            });

            setStatus("Подключаемся к HaswellTest…");
            backend.init().whenComplete((initData, initError) -> {
                if (initError != null) {
                    setStatus("Не удалось подключиться: " + messageOf(initError));
                    return;
                }
                AuthMethod method = initData.methods().stream()
                        .filter(AuthMethod::isVisible)
                        .findFirst()
                        .orElseGet(() -> initData.methods().stream().findFirst().orElse(null));
                if (method == null) {
                    setStatus("Сервер не предоставил доступный способ авторизации.");
                    return;
                }
                backend.selectAuthMethod(method);
                setStatus("Способ входа: " + method.getDisplayName());
                backend.tryAuthorize().whenComplete((user, authError) -> {
                    if (authError != null) {
                        SwingUtilities.invokeLater(() -> cardLayout.show(cards, "login"));
                        setStatus("Войдите, чтобы продолжить.");
                    }
                });
            });
        });
        try {
            windowClosed.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            SwingUtilities.invokeLater(() -> {
                if (frame != null) frame.dispose();
            });
        }
    }

    private void createWindow() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
        }
        frame = new JFrame("HaswellTest");
        frame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        frame.setMinimumSize(new Dimension(760, 540));
        frame.setSize(960, 640);
        frame.setLocationRelativeTo(null);
        frame.getContentPane().setBackground(BACKGROUND);
        frame.setLayout(new BorderLayout());
        frame.add(createHeader(), BorderLayout.NORTH);

        cardLayout = new CardLayout();
        cards = new JPanel(cardLayout);
        cards.setOpaque(false);
        cards.add(createLoginCard(), "login");
        cards.add(createHomeCard(), "home");
        frame.add(cards, BorderLayout.CENTER);
        frame.add(createFooter(), BorderLayout.SOUTH);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosed(WindowEvent event) {
                if (backend != null) {
                    backend.shutdown();
                }
                windowClosed.countDown();
            }
        });
        cardLayout.show(cards, "login");
        frame.setVisible(true);
    }

    private JPanel createHeader() {
        JPanel header = new GradientPanel();
        header.setLayout(new BorderLayout(18, 0));
        header.setBorder(BorderFactory.createEmptyBorder(24, 32, 24, 32));

        JLabel mark = new JLabel("H", SwingConstants.CENTER);
        mark.setOpaque(true);
        mark.setBackground(new Color(12, 28, 46));
        mark.setForeground(ACCENT);
        mark.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 28));
        mark.setPreferredSize(new Dimension(54, 54));

        JPanel titleBlock = new JPanel();
        titleBlock.setOpaque(false);
        titleBlock.setLayout(new BoxLayout(titleBlock, BoxLayout.Y_AXIS));
        JLabel title = label("HASWELL TEST", 24, TEXT, true);
        JLabel subtitle = label("Игровой лаунчер", 13, new Color(210, 226, 241), false);
        titleBlock.add(title);
        titleBlock.add(Box.createVerticalStrut(4));
        titleBlock.add(subtitle);
        header.add(mark, BorderLayout.WEST);
        header.add(titleBlock, BorderLayout.CENTER);
        return header;
    }

    private JPanel createLoginCard() {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setOpaque(false);
        outer.setBorder(BorderFactory.createEmptyBorder(28, 36, 24, 36));

        JPanel card = cardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(30, 34, 30, 34));
        card.setMaximumSize(new Dimension(430, 420));
        card.add(label("С возвращением", 25, TEXT, true));
        card.add(Box.createVerticalStrut(8));
        card.add(label("Войди в аккаунт, чтобы открыть игровые профили.", 13, MUTED, false));
        card.add(Box.createVerticalStrut(26));
        card.add(label("ЛОГИН", 11, MUTED, true));
        card.add(Box.createVerticalStrut(7));
        loginField = textField("Имя пользователя");
        card.add(loginField);
        card.add(Box.createVerticalStrut(16));
        card.add(label("ПАРОЛЬ", 11, MUTED, true));
        card.add(Box.createVerticalStrut(7));
        passwordField = new JPasswordField();
        styleTextField(passwordField);
        passwordField.setEchoChar('\u2022');
        card.add(passwordField);
        card.add(Box.createVerticalStrut(22));
        loginButton = primaryButton("Войти");
        loginButton.addActionListener(event -> authorize());
        card.add(loginButton);
        card.add(Box.createVerticalStrut(14));
        JLabel notice = label("Данные аккаунта используются только для входа.", 11, MUTED, false);
        card.add(notice);
        outer.add(card, BorderLayout.CENTER);
        return outer;
    }

    private JPanel createHomeCard() {
        JPanel outer = new JPanel(new BorderLayout());
        outer.setOpaque(false);
        outer.setBorder(BorderFactory.createEmptyBorder(28, 36, 24, 36));
        JPanel card = cardPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBorder(BorderFactory.createEmptyBorder(28, 32, 28, 32));
        accountLabel = label("Аккаунт не подключён", 13, MUTED, true);
        card.add(accountLabel);
        card.add(Box.createVerticalStrut(25));
        card.add(label("Выбери игровой профиль", 23, TEXT, true));
        card.add(Box.createVerticalStrut(8));
        card.add(label("Лаунчер проверит и загрузит необходимые файлы перед запуском.", 13, MUTED, false));
        card.add(Box.createVerticalStrut(20));
        profileSelector = new JComboBox<>();
        profileSelector.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        profileSelector.setPreferredSize(new Dimension(400, 46));
        profileSelector.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));
        profileSelector.addActionListener(event -> updateProfileDescription());
        card.add(profileSelector);
        card.add(Box.createVerticalStrut(10));
        profileDescription = label("Игровые профили появятся после входа.", 12, MUTED, false);
        card.add(profileDescription);
        card.add(Box.createVerticalStrut(20));
        progressBar = new JProgressBar(0, 100);
        progressBar.setStringPainted(true);
        progressBar.setString("Ожидание");
        progressBar.setForeground(ACCENT);
        progressBar.setBackground(SURFACE_LIGHT);
        progressBar.setBorderPainted(false);
        progressBar.setMaximumSize(new Dimension(Integer.MAX_VALUE, 18));
        card.add(progressBar);
        card.add(Box.createVerticalStrut(20));
        JPanel buttons = new JPanel(new BorderLayout(12, 0));
        buttons.setOpaque(false);
        JButton exitButton = secondaryButton("Выйти");
        exitButton.addActionListener(event -> {
            setBusy(true, "Выходим из аккаунта…");
            backend.userExit().whenComplete((ignored, error) -> {
                if (error != null) {
                    setBusy(false, "Не удалось выйти: " + messageOf(error));
                } else {
                    setBusy(false, "Вы вышли из аккаунта.");
                }
            });
        });
        launchButton = primaryButton("Играть");
        launchButton.setEnabled(false);
        launchButton.addActionListener(event -> launchSelectedProfile());
        buttons.add(exitButton, BorderLayout.WEST);
        buttons.add(launchButton, BorderLayout.CENTER);
        card.add(buttons);
        outer.add(card, BorderLayout.CENTER);
        return outer;
    }

    private JPanel createFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createEmptyBorder(8, 36, 18, 36));
        statusLabel = label("Запуск лаунчера…", 12, MUTED, false);
        footer.add(statusLabel, BorderLayout.WEST);
        footer.add(label("JAVA 27  ·  HASWELL.TECH", 11, MUTED, true), BorderLayout.EAST);
        return footer;
    }

    private void authorize() {
        String login = loginField.getText().trim();
        char[] password = passwordField.getPassword();
        if (login.isEmpty() || password.length == 0) {
            setStatus("Введи логин и пароль.");
            return;
        }
        String passwordText = new String(password);
        java.util.Arrays.fill(password, '\0');
        passwordField.setText("");
        setLoginBusy(true);
        setStatus("Проверяем данные аккаунта…");
        backend.authorize(login, new AuthPlainPassword(passwordText)).whenComplete((user, error) -> {
            if (error != null) {
                setLoginBusy(false);
                setStatus("Не удалось войти: " + messageOf(error));
            } else {
                setLoginBusy(false);
                setStatus("Вход выполнен.");
            }
        });
    }

    private void launchSelectedProfile() {
        ProfileItem item = (ProfileItem) profileSelector.getSelectedItem();
        if (item == null) {
            setStatus("Сначала выбери игровой профиль.");
            return;
        }
        setBusy(true, "Подготавливаем профиль…");
        LauncherBackendAPI.ClientProfileSettings settings = backend.makeClientProfileSettings(item.profile());
        backend.downloadProfile(item.profile(), settings, new LauncherBackendAPI.DownloadCallback() {
            @Override
            public void onStartPhase(UpdatePhase phase) {
                setProgress(0, true, switch (phase) {
                    case JAVA -> "Подготавливаем Java 27…";
                    case ASSETS -> "Проверяем игровые ресурсы…";
                    case CLIENT -> "Проверяем файлы игры…";
                    case LAUNCH -> "Запускаем игру…";
                });
            }

            @Override
            public void onStage(String stage) {
                setStatus("Подготовка: " + stage);
            }

            @Override
            public void onTotalDownload(long total) {
                totalDownload = total;
                setProgress(0, total <= 0, total > 0 ? "Загрузка файлов…" : "Проверяем файлы…");
            }

            @Override
            public void onCurrentDownloaded(long current) {
                SwingUtilities.invokeLater(() -> {
                    if (progressBar != null && totalDownload > 0) {
                        int value = (int) Math.min(100, current * 100 / totalDownload);
                        progressBar.setIndeterminate(false);
                        progressBar.setValue(value);
                        progressBar.setString("Загрузка файлов… " + value + "%");
                    }
                });
            }

            @Override
            public void onDownloadFailed(java.nio.file.Path path, Throwable error) {
                setStatus("Ошибка загрузки " + path.getFileName() + ": " + messageOf(error));
            }
        }).whenComplete((readyProfile, error) -> {
            if (error != null) {
                setBusy(false, "Не удалось подготовить игру: " + messageOf(error));
                return;
            }
            setProgress(0, true, "Запускаем Minecraft…");
            try {
                readyProfile.run(new LauncherBackendAPI.RunCallback() {
                    @Override
                    public void onStarted() {
                        setProgress(100, false, "Игра запущена");
                        setStatus("Minecraft запущен.");
                    }

                    @Override
                    public void onFinished(int code) {
                        setBusy(false, code == 0 ? "Игра завершена." : "Игра завершилась с кодом " + code + ".");
                    }

                    @Override
                    public void onErrorOutput(byte[] buffer, int offset, int size) {
                        String output = new String(buffer, offset, size).strip();
                        if (!output.isEmpty()) {
                            setStatus(output.lines().reduce((first, second) -> second).orElse(output));
                        }
                    }
                });
            } catch (Exception runError) {
                setBusy(false, "Не удалось запустить игру: " + messageOf(runError));
            }
        });
    }

    private void showProfiles(List<ProfileFeatureAPI.ClientProfile> profiles) {
        profileSelector.removeAllItems();
        for (ProfileFeatureAPI.ClientProfile profile : profiles) {
            profileSelector.addItem(new ProfileItem(profile));
        }
        launchButton.setEnabled(!profiles.isEmpty());
        if (profiles.isEmpty()) {
            profileDescription.setText("Для аккаунта пока нет доступных профилей.");
            setStatus("Список игровых профилей пуст.");
        } else {
            setStatus("Профили загружены. Можно играть.");
            updateProfileDescription();
        }
    }

    private void updateProfileDescription() {
        if (profileDescription == null || profileSelector == null) {
            return;
        }
        ProfileItem item = (ProfileItem) profileSelector.getSelectedItem();
        if (item == null) {
            return;
        }
        String description = item.profile().getDescription();
        String version = item.profile().getMinecraftVersion();
        profileDescription.setText((version == null ? "Minecraft" : "Minecraft " + version)
                + (description == null || description.isBlank() ? "" : "  ·  " + description));
    }

    private void setLoginBusy(boolean busy) {
        SwingUtilities.invokeLater(() -> {
            if (loginButton != null) loginButton.setEnabled(!busy);
            if (loginField != null) loginField.setEnabled(!busy);
            if (passwordField != null) passwordField.setEnabled(!busy);
        });
    }

    private void setBusy(boolean busy, String message) {
        setStatus(message);
        SwingUtilities.invokeLater(() -> {
            if (launchButton != null) launchButton.setEnabled(!busy && profileSelector.getItemCount() > 0);
            if (loginButton != null) loginButton.setEnabled(!busy);
            if (progressBar != null && !busy) {
                progressBar.setIndeterminate(false);
                progressBar.setValue(0);
                progressBar.setString("Ожидание");
            }
        });
    }

    private void setProgress(int value, boolean indeterminate, String message) {
        SwingUtilities.invokeLater(() -> {
            if (progressBar != null) {
                progressBar.setIndeterminate(indeterminate);
                progressBar.setValue(value);
                progressBar.setString(message);
                progressBar.setMaximum(100);
            }
            if (launchButton != null) launchButton.setEnabled(false);
            if (statusLabel != null) statusLabel.setText(message);
        });
    }

    private void setStatus(String message) {
        SwingUtilities.invokeLater(() -> {
            if (statusLabel != null) {
                statusLabel.setText(message == null ? "" : message);
            }
        });
    }

    private void showStartupError(String message) {
        SwingUtilities.invokeLater(() -> javax.swing.JOptionPane.showMessageDialog(null, message,
                "HaswellTest", javax.swing.JOptionPane.ERROR_MESSAGE));
    }

    private static String messageOf(Throwable error) {
        Throwable current = error;
        while ((current instanceof CompletionException || current.getCause() != null) && current.getCause() != null) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank() ? current.getClass().getSimpleName() : message;
    }

    private static JPanel cardPanel() {
        JPanel panel = new JPanel();
        panel.setBackground(SURFACE);
        panel.setOpaque(true);
        panel.setBorder(BorderFactory.createLineBorder(new Color(45, 59, 82), 1, true));
        return panel;
    }

    private static JLabel label(String text, int size, Color color, boolean bold) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        return label;
    }

    private static JTextField textField(String placeholder) {
        JTextField field = new JTextField();
        field.putClientProperty("JTextField.placeholderText", placeholder);
        styleTextField(field);
        return field;
    }

    private static void styleTextField(JTextField field) {
        field.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 15));
        field.setForeground(TEXT);
        field.setCaretColor(ACCENT);
        field.setBackground(SURFACE_LIGHT);
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(58, 76, 103)),
                BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));
    }

    private static JButton primaryButton(String text) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 15));
        button.setForeground(new Color(7, 18, 29));
        button.setBackground(ACCENT);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(13, 18, 13, 18));
        button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        return button;
    }

    private static JButton secondaryButton(String text) {
        JButton button = new JButton(text);
        button.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        button.setForeground(TEXT);
        button.setBackground(SURFACE_LIGHT);
        button.setFocusPainted(false);
        button.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        button.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        return button;
    }

    private record ProfileItem(ProfileFeatureAPI.ClientProfile profile) {
        @Override
        public String toString() {
            return profile.getName();
        }
    }

    private static final class GradientPanel extends JPanel {
        private GradientPanel() {
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setPaint(new GradientPaint(0, 0, new Color(20, 45, 70), getWidth(), getHeight(), new Color(24, 34, 57)));
            g.fillRect(0, 0, getWidth(), getHeight());
            g.dispose();
            super.paintComponent(graphics);
        }
    }
}
