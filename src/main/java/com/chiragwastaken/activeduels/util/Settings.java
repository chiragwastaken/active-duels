package com.chiragwastaken.activeduels.util;

import org.bukkit.configuration.file.FileConfiguration;

/** Typed snapshot of config.yml. */
public final class Settings {
    public final int requestExpireSeconds;
    public final int countdownSeconds;
    public final int duelTimeLimitSeconds;
    public final boolean announceDuels;
    public final boolean allowBlockChanges;
    public final int customKitsPerPlayer;
    public final int maxSchematicVolume;
    public final boolean bossBar;
    /** Whether deaths inside a duel count for lifesteal plugins (loser loses a heart, winner steals one). */
    public final boolean lifestealDuelDeaths;
    public final boolean autoUpdateEnabled;
    public final boolean autoUpdateCheckOnStartup;
    public final int autoUpdateCheckIntervalMinutes;
    /** restart, shutdown or on-stop. */
    public final String autoUpdateMode;
    public final int autoUpdateRestartDelaySeconds;
    public final boolean autoUpdateRestartWhenPlayersOnline;
    public final String autoUpdateFeedUrl;
    public final boolean autoCreateDefaultArena;
    public final String defaultArenaWorld;
    public final int defaultArenaOffsetX;
    public final int defaultArenaOffsetZ;
    public final int defaultArenaWallHeight;
    public final String defaultArenaName;
    public final String defaultArenaDisplayName;

    public Settings(FileConfiguration config) {
        requestExpireSeconds = Math.max(5, config.getInt("settings.request-expire-seconds", 60));
        countdownSeconds = Math.max(0, Math.min(10, config.getInt("settings.countdown-seconds", 3)));
        duelTimeLimitSeconds = Math.max(15, config.getInt("settings.duel-time-limit-seconds", 600));
        announceDuels = config.getBoolean("settings.announce-duels", true);
        allowBlockChanges = config.getBoolean("settings.allow-block-changes", true);
        customKitsPerPlayer = Math.max(1, Math.min(45, config.getInt("settings.custom-kits-per-player", 9)));
        maxSchematicVolume = Math.max(1000, config.getInt("settings.max-schematic-volume", 500000));
        bossBar = config.getBoolean("settings.boss-bar", true);
        lifestealDuelDeaths = config.getBoolean("lifesteal.count-duel-deaths", false);
        autoUpdateEnabled = config.getBoolean("auto-update.enabled", true);
        autoUpdateCheckOnStartup = config.getBoolean("auto-update.check-on-startup", true);
        autoUpdateCheckIntervalMinutes = Math.max(1, Math.min(1440, config.getInt("auto-update.check-interval-minutes", 60)));
        String configuredMode = config.getString("auto-update.mode", "restart");
        String normalizedMode = configuredMode == null ? "restart" : configuredMode.trim().toLowerCase(java.util.Locale.ROOT);
        if (!"restart".equals(normalizedMode) && !"shutdown".equals(normalizedMode) && !"on-stop".equals(normalizedMode)) {
            normalizedMode = "restart";
        }
        autoUpdateMode = normalizedMode;
        autoUpdateRestartDelaySeconds = Math.max(0, Math.min(3600, config.getInt("auto-update.restart-delay-seconds", 30)));
        autoUpdateRestartWhenPlayersOnline = config.getBoolean("auto-update.restart-when-players-online", true);
        String configuredFeed = config.getString("auto-update.feed-url", "");
        if (configuredFeed == null || configuredFeed.trim().isEmpty()) {
            configuredFeed = "https://api.github.com/repos/chiragwastaken/active-duels/releases/latest";
        }
        autoUpdateFeedUrl = configuredFeed.trim();
        autoCreateDefaultArena = config.getBoolean("default-arena.auto-create", true);
        defaultArenaWorld = config.getString("default-arena.world", "");
        defaultArenaOffsetX = config.getInt("default-arena.offset-x", 512);
        defaultArenaOffsetZ = config.getInt("default-arena.offset-z", 512);
        defaultArenaWallHeight = Math.max(12, Math.min(200, config.getInt("default-arena.wall-height", 40)));
        defaultArenaName = sanitizeArenaName(config.getString("default-arena.name", "default"));
        defaultArenaDisplayName = config.getString("default-arena.display-name", "&c&lColosseum");
    }

    public static String sanitizeArenaName(String input) {
        if (input == null) {
            return "";
        }
        return input.toLowerCase().replaceAll("[^a-z0-9_-]", "");
    }
}
