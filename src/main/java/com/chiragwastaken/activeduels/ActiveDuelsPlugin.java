package com.chiragwastaken.activeduels;

import com.chiragwastaken.activeduels.arena.ArenaManager;
import com.chiragwastaken.activeduels.command.DuelsCommand;
import com.chiragwastaken.activeduels.duel.DuelManager;
import com.chiragwastaken.activeduels.duel.RequestManager;
import com.chiragwastaken.activeduels.duel.StatsManager;
import com.chiragwastaken.activeduels.gui.MenuListener;
import com.chiragwastaken.activeduels.kit.KitManager;
import com.chiragwastaken.activeduels.listener.ArenaListener;
import com.chiragwastaken.activeduels.listener.DuelListener;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Settings;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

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

    @Override
    public void onEnable() {
        long started = System.currentTimeMillis();
        saveDefaultConfig();
        if (!getDataFolder().exists()) {
            getDataFolder().mkdirs();
        }
        Messages.load(this);
        settings = new Settings(getConfig());

        kitManager = new KitManager(this);
        statsManager = new StatsManager(this);
        requestManager = new RequestManager(this);
        duelManager = new DuelManager(this);
        arenaManager = new ArenaManager(this);

        kitManager.load();
        statsManager.load();
        arenaManager.load();
        requestManager.start();

        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getServer().getPluginManager().registerEvents(new DuelListener(this), this);
        getServer().getPluginManager().registerEvents(new ArenaListener(this), this);

        DuelsCommand executor = new DuelsCommand(this);
        PluginCommand command = getCommand("duels");
        if (command != null) {
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().severe("Command 'duels' is missing from plugin.yml!");
        }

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
        if (kitManager != null) {
            kitManager.save();
        }
        if (arenaManager != null) {
            arenaManager.save();
        }
        if (statsManager != null) {
            statsManager.save();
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
        requestManager.purgeExpired(false);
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
}
