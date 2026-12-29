package de.discordclouddrive.ui;

import com.sun.glass.ui.Application;
import lombok.RequiredArgsConstructor;

import java.util.Map;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
final class MacQuit extends Application.EventHandler {

    private final Application.EventHandler original;
    private final Runnable exit;

    static void install(final Runnable exit) {
        final Application application = Application.GetApplication();
        application.setEventHandler(new MacQuit(application.getEventHandler(), exit));
    }

    // JavaFX only closes the windows on Cmd+Q
    @Override
    public void handleQuitAction(final Application application, final long time) {
        this.exit.run();
    }

    @Override
    public void handlePreferencesChanged(final Map<String, Object> preferences) {
        this.original.handlePreferencesChanged(preferences);
    }
}
