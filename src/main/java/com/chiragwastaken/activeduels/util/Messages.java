package com.chiragwastaken.activeduels.util;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/** Loads messages.yml and formats {0}, {1}, ... placeholders. */
public final class Messages {
    private static YamlConfiguration file;
    private static YamlConfiguration defaults;

    private Messages() {
    }

    public static void load(JavaPlugin plugin) {
        File target = new File(plugin.getDataFolder(), "messages.yml");
        if (!target.exists()) {
            try {
                plugin.saveResource("messages.yml", false);
            } catch (Throwable ignored) {
            }
        }
        file = YamlConfiguration.loadConfiguration(target);
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
            defaults = null;
        }
    }

    /** Raw coloured text (no prefix). */
    public static String raw(String key, Object... placeholders) {
        String value = null;
        if (file != null) {
            value = file.getString(key);
        }
        if (value == null && defaults != null) {
            value = defaults.getString(key);
        }
        if (value == null) {
            value = key;
        }
        String result = value;
        if (placeholders != null) {
            for (int i = 0; i < placeholders.length; i++) {
                result = result.replace("{" + i + "}", String.valueOf(placeholders[i]));
            }
        }
        return Text.c(result);
    }

    /** Coloured text with the configured prefix. */
    public static String msg(String key, Object... placeholders) {
        String prefix = raw("prefix");
        return prefix + raw(key, placeholders);
    }
}
