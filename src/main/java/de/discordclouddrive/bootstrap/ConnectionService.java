package de.discordclouddrive.bootstrap;

import de.discordclouddrive.configuration.Language;
import de.discordclouddrive.configuration.DrivePreferences;
import de.discordclouddrive.configuration.Login;
import de.discordclouddrive.configuration.Settings;
import de.discordclouddrive.configuration.SettingsStore;
import de.discordclouddrive.configuration.SystemKeyring;
import lombok.extern.slf4j.Slf4j;
import de.discordclouddrive.database.Profile;
import de.discordclouddrive.service.Vault;
import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.nio.file.Path;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@Slf4j
@RequiredArgsConstructor
public final class ConnectionService {

    private final SettingsStore store;

    public record Request(Settings settings, String guild, String guildName, String channelName, boolean automatic, boolean startup) {
    }

    public record Connected(DriveSession session, DrivePreferences preferences) {
    }

    public boolean fresh(final Settings settings) throws IOException {
        return !Profile.exists(this.store.profile(settings));
    }

    public Connected restore(final DrivePreferences preferences) throws IOException {
        final Settings settings = preferences.settings();
        final Path profile = this.store.profile(settings);

        if (!Profile.exists(profile)) throw new IOException(Language.text("missingIndex"));

        try (final Login login = Login.unlock(preferences)) {
            return new Connected(DriveSession.mount(settings, profile, login.password(), login.token()), preferences);
        }
    }

    public Connected connect(final Request request, final Login login, final boolean fresh) throws IOException {
        try (login) {
            final Settings settings = request.settings();
            final Path profile = this.store.profile(settings);
            if (fresh != this.fresh(settings)) throw new IOException(Language.text("profileChanged"));

            final String protectedLogin = request.automatic() ? login.protect(settings) : "";
            final DrivePreferences preferences = new DrivePreferences(settings, request.guild(), request.guildName(), request.channelName(), request.startup(), protectedLogin);
            final Vault vault = this.open(preferences, login);

            return new Connected(DriveSession.attach(settings, profile, vault), preferences);
        }
    }

    private Vault open(final DrivePreferences preferences, final Login login) throws IOException {
        try {
            final DrivePreferences previous = this.store.preferences();
            final Vault vault = DriveSession.open(preferences.settings(), this.store.profile(preferences.settings()), login.password(), login.token());

            // save before mounting, otherwise the login is lost if that fails
            try {
                this.store.save(preferences);
            } catch (final IOException | RuntimeException failure) {
                try (vault) {
                    throw failure;
                }
            }
            this.retire(previous);

            return vault;
        } catch (final IOException | RuntimeException | Error failure) {
            this.retire(preferences);
            throw failure;
        }
    }

    private void retire(final DrivePreferences preferences) {
        try {
            SystemKeyring.remove(preferences);
        } catch (final IOException failure) {
            log.warn(Language.text("keyringCleanup"), failure);
        }
    }

    public DrivePreferences forget(final DrivePreferences preferences) throws IOException {
        final DrivePreferences cleared = preferences.withoutLogin();
        SystemKeyring.remove(preferences);
        this.store.save(cleared);

        return cleared;
    }
}
