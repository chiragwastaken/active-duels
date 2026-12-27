package com.chiragwastaken.activeduels;

import com.chiragwastaken.activeduels.arena.ArenaManager;
import com.chiragwastaken.activeduels.command.DuelsCommand;
import com.chiragwastaken.activeduels.duel.DuelManager;
import com.chiragwastaken.activeduels.duel.RequestManager;
import com.chiragwastaken.activeduels.duel.StatsManager;
import com.chiragwastaken.activeduels.gui.MenuListener;
import com.chiragwastaken.activeduels.hook.LifestealHook;
import com.chiragwastaken.activeduels.kit.KitManager;
import com.chiragwastaken.activeduels.listener.ArenaListener;
import com.chiragwastaken.activeduels.listener.DuelListener;
import com.chiragwastaken.activeduels.update.UpdateManager;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Settings;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * ActiveDuels entry point.
 *
 * <p>One jar, no runtime dependencies, compiled for Java 8 against Spigot API 1.13.2. Newer items,
 * enchantments and blocks are discovered at runtime, so the same build runs on Minecraft 1.13.2
 * through 1.21.x and the 26.x calendar releases.</p>
 */
public final class ActiveDuelsPlugin extends JavaPlugin {
    private Settings settings;
    private KitManager kitManager;
    private StatsManager statsManager;
    private RequestManager requestManager;
    private DuelManager duelManager;
    private ArenaManager arenaManager;
    private LifestealHook lifestealHook;
    private UpdateManager updateManager;

    @Override
    public void onEnable() {
        long started = System.currentTimeMillis();
        saveDefaultConfig();
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        // Existing config.yml files from older versions do not have new sections yet. Append the ones
        // they are missing (currently "auto-update" and "lifesteal") without touching any value the
        // owner already set.
        if (ensureBundledConfigSections("lifesteal", "auto-update")) {
            reloadConfig();
        }
        Messages.load(this);
        settings = new Settings(getConfig());

        kitManager = new KitManager(this);
        statsManager = new StatsManager(this);
        requestManager = new RequestManager(this);
        duelManager = new DuelManager(this);
        arenaManager = new ArenaManager(this);
        lifestealHook = new LifestealHook(this);
        updateManager = new UpdateManager(this);

        kitManager.load();
        statsManager.load();
        arenaManager.load();
        requestManager.start();

        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getServer().getPluginManager().registerEvents(new DuelListener(this), this);
        getServer().getPluginManager().registerEvents(new ArenaListener(this), this);
        lifestealHook.detect();

        DuelsCommand executor = new DuelsCommand(this);
        PluginCommand command = getCommand("duels");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().severe("Command 'duels' is missing from plugin.yml!");
        }

        updateManager.start();
        getLogger().info("ActiveDuels v" + getDescription().getVersion() + " enabled on "
                + detectServerBrand() + " in " + (System.currentTimeMillis() - started) + " ms. Kits: "
                + kitManager.premadeIds().size() + ", arenas: " + arenaManager.arenaCount() + ".");
        getLogger().info("Runtime content: copper=" + (com.chiragwastaken.activeduels.util.Compat.material("copper_sword").name())
                + ", netherite=" + (com.chiragwastaken.activeduels.util.Compat.material("netherite_sword").name())
                + ", spear=" + (com.chiragwastaken.activeduels.util.Compat.material("wooden_spear").name())
                + ", lunge=" + (kitManager.resolveEnchantment("lunge") != null)
                + ", mace=" + (com.chiragwastaken.activeduels.util.Compat.material("mace").name()) + ".");
    }

    @Override
    public void onDisable() {
        // Return items to anyone who was using the kit editor when the plugin shut down.
        try {
            for (org.bukkit.entity.Player online : Bukkit.getOnlinePlayers()) {
                org.bukkit.inventory.InventoryHolder holder = online.getOpenInventory().getTopInventory().getHolder();
                if (holder instanceof com.chiragwastaken.activeduels.gui.KitEditorMenu) {
                    ((com.chiragwastaken.activeduels.gui.KitEditorMenu) holder).restoreOriginalInventory();
                }
            }
        } catch (Throwable ignored) {
        }
        if (requestManager != null) {
            requestManager.stop();
        }
        if (duelManager != null) {
            try {
                duelManager.shutdown();
            } catch (Throwable ex) {
                getLogger().warning("Error while stopping active duels: " + ex.getMessage());
            }
        }
        if (lifestealHook != null) {
            lifestealHook.shutdown();
        }
        if (kitManager != null) {
            kitManager.save();
        }
        if (arenaManager != null) {
            arenaManager.save();
        }
        if (statsManager != null) {
            statsManager.save();
        }
        if (updateManager != null) {
            try {
                updateManager.shutdown();
            } catch (Throwable ex) {
                getLogger().warning("Error while stopping the update manager: " + ex.getMessage());
            }
        }
    }

    /**
     * Appends top-level sections from the bundled config.yml when the file on disk does not have them yet.
     * Returns true when the file was changed.
     */
    private boolean ensureBundledConfigSections(String... keys) {
        File file = new File(getDataFolder(), "config.yml");
        if (!file.isFile()) {
            return false;
        }
        try {
            List<String> existing = Files.readAllLines(file.toPath(), StandardCharsets.UTF_8);
            Set<String> existingTop = new HashSet<String>();
            for (String line : existing) {
                if (line.isEmpty() || Character.isWhitespace(line.charAt(0)) || line.startsWith("#")) {
                    continue;
                }
                int colon = line.indexOf(':');
                if (colon > 0) {
                    existingTop.add(line.substring(0, colon).trim());
                }
            }
            InputStream in = getResource("config.yml");
            if (in == null) {
                return false;
            }
            List<String> bundled = new ArrayList<String>();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    bundled.add(line);
                }
            }
            StringBuilder append = new StringBuilder();
            List<String> added = new ArrayList<String>();
            for (String key : keys) {
                if (key == null || existingTop.contains(key)) {
                    continue;
                }
                int keyIndex = -1;
                for (int i = 0; i < bundled.size(); i++) {
                    if (bundled.get(i).trim().equals(key + ":")) {
                        keyIndex = i;
                        break;
                    }
                }
                if (keyIndex < 0) {
                    continue;
                }
                int start = keyIndex;
                while (start > 0 && bundled.get(start - 1).trim().startsWith("#")) {
                    start--;
                }
                int end = keyIndex + 1;
                while (end < bundled.size()) {
                    String line = bundled.get(end);
                    if (!line.isEmpty() && !Character.isWhitespace(line.charAt(0)) && !line.trim().startsWith("#")) {
                        break;
                    }
                    end++;
                }
                while (end > keyIndex + 1 && bundled.get(end - 1).trim().isEmpty()) {
                    end--;
                }
                append.append('\n');
                for (int i = start; i < end; i++) {
                    append.append(bundled.get(i)).append('\n');
                }
                added.add(key);
            }
            if (append.length() == 0) {
                return false;
            }
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            if (!text.endsWith("\n")) {
                text += "\n";
            }
            Files.write(file.toPath(), (text + "\n" + append.toString()).getBytes(StandardCharsets.UTF_8));
            getLogger().info("Added new config.yml section(s): " + Arrays.toString(added.toArray()));
            return true;
        } catch (Throwable ex) {
            getLogger().warning("Could not add new sections to config.yml: " + ex.getMessage());
            return false;
        }
    }

    /** Reloads config, messages, kits and arenas. Caller must make sure no duel is active. */
    public void reloadEverything() {
        reloadConfig();
        settings = new Settings(getConfig());
        Messages.load(this);
        kitManager.load();
        statsManager.load();
        arenaManager.load();
        lifestealHook.detect();
        requestManager.purgeExpired(false);
        if (updateManager != null) {
            updateManager.reload();
        }
    }

    private String detectServerBrand() {
        try {
            String name = Bukkit.getServer().getName();
            String version = Bukkit.getServer().getVersion();
            String bukkit = Bukkit.getBukkitVersion();
            return name + " " + version + " [" + bukkit + "]";
        } catch (Throwable ignored) {
            return "server";
        }
    }

    public Settings getSettings() {
        return settings;
    }

    public KitManager getKitManager() {
        return kitManager;
    }

    public StatsManager getStatsManager() {
        return statsManager;
    }

    public RequestManager getRequestManager() {
        return requestManager;
    }

    public DuelManager getDuelManager() {
        return duelManager;
    }

    public ArenaManager getArenaManager() {
        return arenaManager;
    }

    public LifestealHook getLifestealHook() {
        return lifestealHook;
    }

    public UpdateManager getUpdateManager() {
        return updateManager;
    }
}
