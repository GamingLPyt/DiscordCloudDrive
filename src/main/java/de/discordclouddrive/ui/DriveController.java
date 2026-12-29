package de.discordclouddrive.ui;

import de.discordclouddrive.bootstrap.ConnectionService;
import de.discordclouddrive.bootstrap.ConnectionService.Connected;
import de.discordclouddrive.bootstrap.ConnectionService.Request;
import de.discordclouddrive.bootstrap.DesktopStartup;
import de.discordclouddrive.bootstrap.DriveSession;
import de.discordclouddrive.configuration.*;
import de.discordclouddrive.database.Profile;
import de.discordclouddrive.database.entity.TrashItem;
import de.discordclouddrive.exception.TemporaryNetworkException;
import de.discordclouddrive.filesystem.DriveIcon;
import de.discordclouddrive.service.Vault;
import de.discordclouddrive.transfer.DeletionStats;
import de.discordclouddrive.transfer.TransferStatus;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.PauseTransition;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.awt.*;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public final class DriveController {

    private final Stage stage;
    private DriveWindow window;
    private final SettingsStore store;
    private final ConnectionService connections;
    private final Runnable shutdown;
    private final Timeline timer = new Timeline(new KeyFrame(Duration.seconds(1), event -> this.refresh()));
    private final PauseTransition reconnect = new PauseTransition(Duration.seconds(30));
    private DrivePreferences saved;
    private DriveSession session;
    private TrayMenu tray;
    private boolean refreshing;
    private boolean restoring;
    private boolean notified;
    private boolean waitingForNetwork;
    private Thread operation;

    public DriveController(final Stage stage, final SettingsStore store, final DrivePreferences preferences, final Runnable shutdown) {
        this.stage = stage;
        this.store = store;
        this.saved = preferences;
        this.shutdown = shutdown;
        this.window = new DriveWindow(stage, preferences, store.home());
        this.connections = new ConnectionService(store);
    }

    public void start(final boolean background) {
        this.window.bind(this);
        if (Host.MAC) MacEvents.install(this::activated, this::exit);
        this.timer.setCycleCount(Animation.INDEFINITE);
        this.reconnect.setOnFinished(event -> this.restore());

        if (SystemTray.isSupported()) {
            final TrayMenu menu = new TrayMenu(this);
            if (menu.install()) this.tray = menu;
        }

        this.updateTray();
        if (!background || !this.saved.automatic() || this.tray == null || !this.saved.settings().cleanup().tray()) this.show();
        if (this.saved.automatic()) this.restore();
    }

    void language(final String code) {
        if (Language.code().equals(code) || this.operation != null) return;
        if (this.session == null && !this.window.confirm(Language.text("switchLanguage"))) return;

        this.run(() -> {
            Language.save(this.store.home(), code);
            return code;
        }, selected -> {
            this.window.getForm().cancelLookup();
            final String page = this.window.getSelectedPage();
            Language.use(selected);
            this.window = new DriveWindow(this.stage, this.saved, this.store.home());
            this.window.bind(this);

            if (this.session != null) {
                this.window.connection(true, this.session.profile());
                this.window.destinationInfo(this.saved);
                this.session.vault().getStatus().setActivity(Language.text("ready"));
                this.refresh();
            }
            this.window.select(page);

            if (this.tray != null) {
                this.tray.remove();
                final TrayMenu replacement = new TrayMenu(this);
                this.tray = replacement.install() ? replacement : null;
                this.updateTray();
            }
        });
    }

    public void show() {
        if (this.waitingForNetwork) {
            this.reconnect.stop();
            this.window.notice(Language.text("unavailableRetry"), true);
        }

        this.stage.show();
        this.stage.setIconified(false);
        this.stage.toFront();
        this.stage.requestFocus();

        if (this.session != null) {
            this.refresh();
            this.timer.play();
        }
    }

    private void activated() {
        if (!this.stage.isShowing()) this.show();
    }

    void show(final String page) {
        this.show();
        this.window.select(page);
    }

    void hide() {
        if (this.tray == null || !this.saved.settings().cleanup().tray()) {
            this.exit();
            return;
        }

        this.stage.hide();

        if (this.waitingForNetwork) this.reconnect.playFromStart();

        if (!this.notified) {
            this.notified = true;
            this.tray.notifyUser(Language.text("stillRunning"));
        }
    }

    private void updateTray() {
        if (this.tray == null) return;

        final boolean connected = this.session != null;
        final boolean paused = connected && this.session.vault().getStatus().isPaused();
        this.tray.update(connected, paused, connected ? this.session.root() + (paused ? Language.text("pauseSuffix") : Language.text("onlineSuffix")) : Language.text("disconnected"), paused ? "paused" : "icon");
    }

    @FunctionalInterface
    private interface Task<T> {
        T run() throws IOException;
    }

    private <T> void run(final Task<T> task, final Consumer<T> success) {
        if (this.operation != null) return;

        this.window.busy(true);
        this.operation = Thread.startVirtualThread(() -> {
            try {
                final T result = task.run();

                Platform.runLater(() -> {
                    this.operation = null;
                    this.window.busy(false);
                    success.accept(result);
                });
            } catch (final Exception | LinkageError failure) {
                Platform.runLater(() -> this.failed(failure));
            }
        });
    }

    private void failed(final Throwable failure) {
        this.operation = null;
        this.window.busy(false);

        if (this.restoring && failure instanceof TemporaryNetworkException) {
            this.waitingForNetwork = true;

            if (!this.stage.isShowing() || this.tray == null) {
                this.reconnect.playFromStart();
                this.window.notice(Language.text("reconnect"), true);
            } else this.window.notice(Language.text("unavailableRetry"), true);

            if (this.tray != null) this.tray.update(false, false, Language.text("waiting"), "offline");
        } else {
            this.show();
            this.window.notice(TransferStatus.describe(failure), true);
        }

        this.restoring = false;
    }

    private void restore() {
        if (this.operation != null || this.session != null || !this.saved.automatic()) return;

        this.waitingForNetwork = false;
        this.restoring = true;
        this.window.notice(Language.text("connectingAuto"), false);
        this.run(() -> this.connections.restore(this.saved), this::connected);
    }

    void connect() {
        if (this.operation != null || this.session != null) return;

        this.waitingForNetwork = false;
        this.reconnect.stop();
        final SetupPanel form = this.window.getForm();

        try {
            final Request request = form.request();
            final Login input = form.input(request.settings());
            final DrivePreferences previous = this.saved;
            this.window.notice(Language.text("checking"), false);

            this.run(() -> {
                try (input) {
                    final boolean fresh = this.connections.fresh(request.settings());
                    final Login login = resolveLogin(input, previous, request.settings(), fresh);

                    return new Prepared(request, login, fresh);
                }
            }, this::mount);
        } catch (final IOException failure) {
            this.failed(failure);
        }
    }

    private record Prepared(Request request, Login login, boolean fresh) {
    }

    static Login resolveLogin(final Login input, final DrivePreferences saved, final Settings settings, final boolean fresh) throws IOException {
        final boolean needsPassword = input.password().length == 0;
        final boolean needsToken = settings.remote() && input.token().length == 0;
        final boolean sameProfile = saved.settings().remote() == settings.remote() && (!settings.remote() || saved.settings().channel().equals(settings.channel()));

        if (needsPassword && (fresh || !sameProfile || !saved.automatic()))
            throw new IOException(Language.text("enterPassword"));

        if (needsToken && (!saved.automatic() || !saved.settings().remote()))
            throw new IOException(Language.text("enterToken"));

        try (final Login stored = needsPassword || needsToken ? Login.unlock(saved) : null) {
            final char[] password = needsPassword ? stored.password() : input.password();
            final char[] token = needsToken ? stored.token() : input.token();

            if (password.length < Profile.MIN_PASSWORD_LENGTH) throw new IOException(Language.text("minPassword"));

            return new Login(password.clone(), token.clone());
        }
    }

    private void mount(final Prepared prepared) {
        try {
            if (prepared.fresh() && !this.window.confirmPassword(prepared.login().password())) {
                prepared.login().close();
                this.window.notice("", false);

                return;
            }

            this.window.notice(Language.text("connecting"), false);
            this.run(() -> this.connect(prepared), this::connected);
        } catch (final IOException failure) {
            prepared.login().close();
            this.failed(failure);
        }
    }

    private Connected connect(final Prepared prepared) throws IOException {
        try {
            return this.connections.connect(prepared.request(), prepared.login(), prepared.fresh());
        } catch (final IOException | RuntimeException | LinkageError failure) {
            try {
                final DrivePreferences stored = this.store.preferences();
                Platform.runLater(() -> this.stored(stored));
                DesktopStartup.apply(stored.startWithWindows());
            } catch (final IOException unreadable) {
                failure.addSuppressed(unreadable);
            }
            throw failure;
        }
    }

    private void stored(final DrivePreferences preferences) {
        if (preferences.equals(this.saved)) return;

        this.saved = preferences;
        if (preferences.automatic()) this.window.getForm().restore(preferences);
    }

    private void connected(final Connected connected) {
        final boolean manual = !this.restoring;
        this.restoring = false;
        this.session = connected.session();
        this.saved = connected.preferences();
        this.window.getForm().restore(this.saved);
        this.window.connection(true, this.session.profile());
        this.window.destinationInfo(this.saved);
        this.window.notice("", false);
        this.updateTray();
        this.refresh();
        this.timer.play();

        if (manual) this.configureStartup(this.saved.startWithWindows());
    }

    private void configureStartup(final boolean enabled) {
        this.run(() -> {
            DesktopStartup.apply(enabled);
            return enabled;
        }, _ -> this.updateTray());
    }

    void forget() {
        if (this.operation != null || this.session != null) return;
        if (!this.window.confirm(Language.text("forgetConfirm"))) return;

        this.waitingForNetwork = false;
        this.reconnect.stop();
        this.run(() -> this.connections.forget(this.saved), preferences -> {
            this.saved = preferences;
            this.window.getForm().restore(this.saved);
            this.window.getForm().getAutomatic().setSelected(false);
            this.window.getForm().getStartup().setSelected(false);
            this.window.notice(Language.text("forgotten"), false);
            this.configureStartup(false);
        });
    }

    private void refresh() {
        if (this.refreshing || this.session == null || this.operation != null) return;

        final DriveSession current = this.session;
        final Vault vault = current.vault();
        final boolean visible = this.stage.isShowing();
        this.refreshing = true;

        Thread.startVirtualThread(() -> {
            try {
                final int pending = vault.pending();
                final int failures = vault.failures();
                final DeletionStats stats = vault.deletions();
                final List<TrashItem> items = visible ? vault.trash() : List.of();

                Platform.runLater(() -> {
                    if (current != this.session) return;
                    final TransferStatus status = vault.getStatus();

                    if (visible) this.window.update(status, pending, failures, stats, items);
                    if (this.tray != null)
                        this.tray.update(true, status.isPaused(), current.root() + " · " + status.display(), TrayMenu.badge(status, pending, failures, stats));
                });
            } catch (final IOException failure) {
                vault.getStatus().problem(failure);
            } finally {
                Platform.runLater(() -> this.refreshing = false);
            }
        });
    }

    void pause() {
        if (this.operation != null || this.session == null) return;

        final TransferStatus status = this.session.vault().getStatus();
        status.setPaused(!status.isPaused());
        this.updateTray();
        this.refresh();
    }

    void retry() {
        if (this.session == null) return;

        final Vault vault = this.session.vault();
        if (vault.getStatus().isPaused()) {
            this.window.notice(Language.text("resumeFirst"), true);
            return;
        }

        this.run(() -> {
            vault.retry();
            return true;
        }, _ -> this.refresh());
    }

    void explore() {
        if (this.session != null) this.open(this.session.root());
    }

    void openProfile() {
        this.open(this.session == null ? this.store.home() : this.session.profile());
    }

    private void open(final Path folder) {
        this.run(() -> {
            Desktop.getDesktop().open(folder.toFile());
            return null;
        }, _ -> this.window.notice("", false));
    }

    void restoreItem(final TrashItem item) {
        final DriveSession current = this.session;
        if (current == null || item == null) return;

        this.run(() -> {
            current.vault().restore(item.id());
            DriveIcon.refresh(current.root());
            return Language.text("restored") + item.path();
        }, message -> {
            this.window.notice(message, false);
            this.refresh();
        });
    }

    void emptyTrash() {
        final DriveSession current = this.session;
        if (current == null || !this.window.confirm(Language.text("emptyConfirm"))) return;

        this.run(() -> {
            current.vault().emptyTrash();
            return Language.text("emptied");
        }, message -> {
            this.window.notice(message, false);
            this.refresh();
        });
    }

    void clean() {
        if (this.session == null || !this.window.confirm(Language.text("cleanConfirm"))) return;

        this.run(this.session.vault()::clean, count -> this.window.notice(count + Language.text("cleanCount"), false));
    }

    void backup() {
        final DriveSession current = this.session;
        if (current == null) return;

        final Path destination = this.window.destination(current.profile());
        if (destination == null) return;

        this.run(() -> {
            current.backup(destination);
            return Language.text("exported");
        }, message -> this.window.notice(message, false));
    }

    private static boolean uploaded(final Vault vault) {
        try {
            return vault.pending() == 0;
        } catch (final IOException _) {
            return false;
        }
    }

    void disconnect(final boolean exit) {
        final DriveSession current = this.session;
        if (this.operation != null || current == null) return;

        // nothing to ask when quitting without pending uploads
        final boolean ask = this.stage.isShowing() && !(exit && uploaded(current.vault()));
        if (ask && !this.window.confirm(Language.text("disconnectConfirm"))) return;

        this.window.notice(Language.text("disconnecting"), false);
        this.run(() -> {
            current.close();
            return exit;
        }, quit -> {
            this.timer.stop();
            this.session = null;
            this.updateTray();
            if (quit) this.exit();
            else {
                this.window.connection(false, this.store.home());
                this.window.notice("", false);
            }
        });
    }

    void exit() {
        this.reconnect.stop();
        if (this.operation != null) {
            this.show();
            this.window.notice(Language.text("busy"), true);
            return;
        }

        if (this.session != null) {
            this.disconnect(true);
            return;
        }

        this.window.getForm().cancelLookup();
        if (this.tray != null) this.tray.remove();

        this.stage.hide();
        this.shutdown.run();
    }
}
