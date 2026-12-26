package com.chiragwastaken.activeduels.duel;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Persistent win/loss/streak records. */
public final class StatsManager {
    public static final class PlayerStats {
        public final UUID uuid;
        public String name;
        public int wins;
        public int losses;
        public int streak;
        public int bestStreak;

        PlayerStats(UUID uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }

        public double winRate() {
            int total = wins + losses;
            return total == 0 ? 0.0D : (double) wins * 100.0D / total;
        }
    }

    private final ActiveDuelsPlugin plugin;
    private final File file;
    private final LinkedHashMap<UUID, PlayerStats> stats = new LinkedHashMap<UUID, PlayerStats>();

    public StatsManager(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "stats.yml");
    }

    public void load() {
        stats.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("players");
        if (section == null) {
            return;
        }
        for (String key : section.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                PlayerStats entry = new PlayerStats(uuid, section.getString(key + ".name", "Unknown"));
                entry.wins = section.getInt(key + ".wins");
                entry.losses = section.getInt(key + ".losses");
                entry.streak = section.getInt(key + ".streak");
                entry.bestStreak = section.getInt(key + ".best-streak");
                stats.put(uuid, entry);
            } catch (Throwable ignored) {
            }
        }
    }

    public void save() {
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            YamlConfiguration yaml = new YamlConfiguration();
            for (PlayerStats entry : stats.values()) {
                String path = "players." + entry.uuid;
                yaml.set(path + ".name", entry.name);
                yaml.set(path + ".wins", entry.wins);
                yaml.set(path + ".losses", entry.losses);
                yaml.set(path + ".streak", entry.streak);
                yaml.set(path + ".best-streak", entry.bestStreak);
            }
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save stats.yml: " + ex.getMessage());
        }
    }

    public PlayerStats get(UUID uuid, String name) {
        PlayerStats entry = stats.get(uuid);
        if (entry == null) {
            entry = new PlayerStats(uuid, name == null ? "Unknown" : name);
            stats.put(uuid, entry);
        } else if (name != null && !name.isEmpty()) {
            entry.name = name;
        }
        return entry;
    }

    public PlayerStats findByName(String name) {
        if (name == null) {
            return null;
        }
        for (PlayerStats entry : stats.values()) {
            if (entry.name != null && entry.name.equalsIgnoreCase(name)) {
                return entry;
            }
        }
        return null;
    }

    public void recordWin(UUID uuid, String name) {
        PlayerStats entry = get(uuid, name);
        entry.wins++;
        entry.streak++;
        if (entry.streak > entry.bestStreak) {
            entry.bestStreak = entry.streak;
        }
        save();
    }

    public void recordLoss(UUID uuid, String name) {
        PlayerStats entry = get(uuid, name);
        entry.losses++;
        entry.streak = 0;
        save();
    }

    public void recordDraw(UUID uuid, String name) {
        get(uuid, name);
        save();
    }

    public List<PlayerStats> top(int limit) {
        List<PlayerStats> list = new ArrayList<PlayerStats>(stats.values());
        Collections.sort(list, new Comparator<PlayerStats>() {
            @Override
            public int compare(PlayerStats a, PlayerStats b) {
                if (a.wins != b.wins) {
                    return Integer.compare(b.wins, a.wins);
                }
                if (a.losses != b.losses) {
                    return Integer.compare(a.losses, b.losses);
                }
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        if (list.size() > limit) {
            return new ArrayList<PlayerStats>(list.subList(0, limit));
        }
        return list;
    }

    public int totalPlayers() {
        return stats.size();
    }

    public Map<UUID, PlayerStats> snapshot() {
        return new LinkedHashMap<UUID, PlayerStats>(stats);
    }

    public static String normalizeName(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }
}
