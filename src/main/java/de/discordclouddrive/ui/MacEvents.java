package de.discordclouddrive.ui;

import com.sun.glass.ui.Application;
import javafx.application.Platform;
import lombok.RequiredArgsConstructor;

import java.util.Map;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

@RequiredArgsConstructor
final class MacEvents extends Application.EventHandler {

    private final Application.EventHandler original;
    private final Runnable show;
    private final Runnable exit;

    static void install(final Runnable show, final Runnable exit) {
        final Application application = Application.GetApplication();
        application.setEventHandler(new MacEvents(application.getEventHandler(), show, exit));
    }

    // click on the Dock icon
    @Override
    public void handleDidBecomeActiveAction(final Application application, final long time) {
        this.show.run();
    }

    // JavaFX only closes the windows on Cmd+Q
    @Override
    public void handleQuitAction(final Application application, final long time) {
        Platform.runLater(this.exit);
    }

    @Override
    public void handlePreferencesChanged(final Map<String, Object> preferences) {
        this.original.handlePreferencesChanged(preferences);
    }
}
