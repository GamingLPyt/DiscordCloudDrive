package de.discordclouddrive.configuration;

import java.util.Properties;

/**
 * #  || Project ||
 * #      Name >> DiscordCloudDrive
 */

public record DrivePreferences(Settings settings, String guild, String guildName, String channelName,
                               boolean startWithWindows, String protectedLogin) {

    public static DrivePreferences from(final Properties properties) {
        return new DrivePreferences(Settings.from(properties), properties.getProperty("guild", ""), properties.getProperty("guildName", ""), properties.getProperty("channelName", ""), Boolean.parseBoolean(properties.getProperty("startWithWindows")), properties.getProperty("protectedLogin", ""));
    }

    public boolean automatic() {
        return !this.protectedLogin.isBlank();
    }

    public Properties properties() {
        final Properties properties = this.settings.properties();
        properties.setProperty("guild", this.guild);
        properties.setProperty("guildName", this.guildName);
        properties.setProperty("channelName", this.channelName);
        properties.setProperty("startWithWindows", Boolean.toString(this.startWithWindows));

        if (this.automatic()) properties.setProperty("protectedLogin", this.protectedLogin);

        return properties;
    }

    public DrivePreferences withoutLogin() {
        return new DrivePreferences(this.settings, this.guild, this.guildName, this.channelName, false, "");
    }
}
