package de.discordclouddrive.ui;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.configuration.DrivePreferences;
import de.discordclouddrive.configuration.Login;
import de.discordclouddrive.discord.client.DiscordDirectory;
import de.discordclouddrive.discord.client.DiscordDirectory.Choice;
import de.discordclouddrive.discord.client.DiscordStorage;
import de.discordclouddrive.discord.ratelimit.RateLimiter;
import de.discordclouddrive.transfer.TransferStatus;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.function.Consumer;

import static de.discordclouddrive.ui.Design.*;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

final class DiscordPicker extends VBox {

    private static final int INPUT_DELAY = 800;
    private final URI endpoint;
    private final RateLimiter limiter = new RateLimiter(new TransferStatus());
    private final PasswordField token = new PasswordField();
    private final ComboBox<Choice> guild = new ComboBox<>();
    private final ComboBox<Choice> channel = new ComboBox<>();
    private final CheckBox consent = new CheckBox(Language.text("consent"));
    private final Label feedback = hint("");
    private final PauseTransition typing = new PauseTransition(Duration.millis(INPUT_DELAY));
    private final Button refresh = button(Language.text("reload"), "refresh");

    private DrivePreferences saved;
    private Thread worker;
    private boolean updating;

    DiscordPicker(final DrivePreferences saved) {
        this(saved, DiscordStorage.API);
    }

    DiscordPicker(final DrivePreferences saved, final URI endpoint) {
        this.endpoint = endpoint;
        this.guild.setPromptText(Language.text("chooseGuild"));
        this.channel.setPromptText(Language.text("chooseChannel"));
        this.guild.setId("guild");
        this.channel.setId("channel");
        this.token.setId("token");
        this.consent.setId("consent");
        this.refresh.setOnAction(event -> this.loadGuilds());
        this.token.setOnAction(event -> this.loadGuilds());
        this.typing.setOnFinished(event -> this.loadGuilds());
        this.token.textProperty().addListener((_, _, value) -> {
            if (this.updating) return;

            this.cancel();
            this.resetGuilds();
            this.message("");
            if (value.strip().length() >= 20) this.typing.playFromStart();
        });

        this.guild.valueProperty().addListener((_, _, value) -> {
            if (this.updating) return;
            this.resetChannels();

            if (value != null) this.loadChannels(value);
        });
        this.channel.valueProperty().addListener((_, _, value) -> {
            this.consent.setSelected(false);
            this.consent.setDisable(value == null);
        });

        final HBox input = row(10, this.token, this.refresh);
        HBox.setHgrow(this.token, Priority.ALWAYS);
        this.token.setMaxWidth(Double.MAX_VALUE);
        this.token.setAccessibleText(Language.text("token"));
        this.feedback.managedProperty().bind(this.feedback.visibleProperty());

        this.getChildren().add(card("bot", Language.text("discordConnection"), input,
            columns(field(Language.text("server"), this.guild), field(Language.text("channel"), this.channel)), this.feedback, this.consent));
        this.restore(saved);
    }

    void restore(final DrivePreferences saved) {
        this.cancel();
        this.saved = saved;
        this.updating = true;
        this.token.clear();
        this.resetGuilds();
        this.message("");

        final boolean stored = saved.automatic() && saved.settings().remote();
        this.token.setPromptText(stored ? Language.text("tokenSaved") : Language.text("tokenPrompt"));

        if (stored) {
            this.guild.getItems().add(new Choice(saved.guild(), saved.guildName()));
            this.guild.getSelectionModel().selectFirst();
            this.guild.setDisable(false);
            this.channel.getItems().add(new Choice(saved.settings().channel(), saved.channelName()));
            this.channel.getSelectionModel().selectFirst();
            this.channel.setDisable(false);
            this.consent.setSelected(true);
        }

        this.updating = false;
    }

    void cancel() {
        this.typing.stop();
        if (this.worker != null) this.worker.interrupt();

        this.worker = null;
        this.refresh.setDisable(false);
    }

    private void resetGuilds() {
        this.guild.getItems().clear();
        this.guild.setValue(null);
        this.guild.setDisable(true);
        this.resetChannels();
    }

    private void resetChannels() {
        this.channel.getItems().clear();
        this.channel.setValue(null);
        this.channel.setDisable(true);
        this.consent.setSelected(false);
        this.consent.setDisable(true);
    }

    private void message(final String message) {
        this.feedback.setText(message);
        this.feedback.setVisible(!message.isEmpty());
    }

    private record Servers(List<Choice> choices, String preferred) {
    }

    private void loadGuilds() {
        this.resetGuilds();
        final DrivePreferences previous = this.saved;

        this.fetch(Language.text("loadingGuilds"), (directory, token) -> {
            final List<Choice> choices = directory.guilds(token);
            String preferred = previous.guild();

            if (preferred.isEmpty() && previous.settings().remote() && !previous.settings().channel().isEmpty()) {
                try {
                    preferred = directory.guildForChannel(token, previous.settings().channel());
                } catch (final IOException _) {
                    preferred = "";
                }
            }

            return new Servers(choices, preferred);
        }, servers -> {
            final List<Choice> choices = servers.choices();
            this.guild.getItems().setAll(choices);
            this.guild.setDisable(choices.isEmpty());
            if (choices.isEmpty()) this.message(Language.text("noGuilds"));

            if (choices.size() == 1) this.guild.getSelectionModel().selectFirst();
            else choices.stream().filter(choice -> choice.id().equals(servers.preferred())).findFirst().ifPresent(this.guild::setValue);
        });
    }

    private void loadChannels(final Choice server) {
        this.fetch(Language.text("loadingChannels"), (directory, token) -> directory.channels(token, server.id()), channels -> {
            this.channel.getItems().setAll(channels);
            this.channel.setDisable(channels.isEmpty());
            if (channels.isEmpty()) this.message(Language.text("noChannels"));

            channels.stream().filter(choice -> choice.id().equals(this.saved.settings().channel())).findFirst().ifPresent(this.channel::setValue);
        });
    }

    @FunctionalInterface
    private interface Lookup<T> {
        T load(final DiscordDirectory directory, final String token) throws IOException;
    }

    private <T> void fetch(final String message, final Lookup<T> lookup, final Consumer<T> success) {
        this.cancel();
        final String input = this.token.getText().strip();
        final DrivePreferences previous = this.saved;

        if (input.isEmpty() && !(previous.automatic() && previous.settings().remote())) {
            this.message(Language.text("tokenFirst"));
            return;
        }

        this.message(message);
        this.refresh.setDisable(true);
        this.worker = Thread.startVirtualThread(() -> {
            final Thread current = Thread.currentThread();

            try (final DiscordDirectory directory = new DiscordDirectory(this.endpoint, this.limiter);
                 final Login stored = input.isEmpty() ? Login.unlock(previous) : null) {
                final T result = lookup.load(directory, stored == null ? input : new String(stored.token()));

                Platform.runLater(() -> {
                    if (current != this.worker) return;
                    this.worker = null;
                    this.refresh.setDisable(false);
                    this.message("");
                    success.accept(result);
                });
            } catch (final IOException | RuntimeException | LinkageError failure) {
                Platform.runLater(() -> {
                    if (current != this.worker) return;
                    this.worker = null;
                    this.refresh.setDisable(false);
                    this.message(TransferStatus.describe(failure));
                });
            }
        });
    }

    void onSelection(final Runnable listener) {
        this.channel.valueProperty().addListener((_, _, _) -> listener.run());
    }

    Choice server() {
        return this.guild.getValue();
    }

    Choice destination() {
        return this.channel.getValue();
    }

    char[] token() {
        return this.token.getText().strip().toCharArray();
    }

    void validateSelection() throws IOException {
        if (this.server() == null || this.destination() == null) throw new IOException(Language.text("selectBoth"));
        if (!this.consent.isSelected()) throw new IOException(Language.text("confirmChannel"));
    }
}
