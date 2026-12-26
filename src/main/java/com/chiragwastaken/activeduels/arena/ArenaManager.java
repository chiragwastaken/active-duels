package com.chiragwastaken.activeduels.arena;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Settings;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Owns registered arenas, their .adschem templates, generation/paste/resave and wand selections. */
public final class ArenaManager {
    private final ActiveDuelsPlugin plugin;
    private final File file;
    private final File schematicFolder;
    private final LinkedHashMap<String, Arena> arenas = new LinkedHashMap<String, Arena>();
    private final Map<UUID, Location> pos1 = new LinkedHashMap<UUID, Location>();
    private final Map<UUID, Location> pos2 = new LinkedHashMap<UUID, Location>();
    private final String wandName = Text.c("&e&lActive Duels Wand");
    private boolean autoDefaultAttempted;

    public ArenaManager(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "arenas.yml");
        this.schematicFolder = new File(plugin.getDataFolder(), "schematics");
    }

    // ------------------------------------------------------------------ persistence

    public void load() {
        arenas.clear();
        pos1.clear();
        pos2.clear();
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        if (!schematicFolder.exists()) {
            schematicFolder.mkdirs();
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        autoDefaultAttempted = yaml.getBoolean("auto-default-attempted", false);
        ConfigurationSection section = yaml.getConfigurationSection("arenas");
        if (section != null) {
            for (String name : section.getKeys(false)) {
                try {
                    Arena arena = readArena(name, section.getConfigurationSection(name));
                    if (arena != null) {
                        arenas.put(arena.getName(), arena);
                    }
                } catch (Throwable ex) {
                    plugin.getLogger().warning("Skipped unreadable arena '" + name + "': " + ex.getMessage());
                }
            }
        }
        if (arenas.isEmpty() && plugin.getSettings().autoCreateDefaultArena && !autoDefaultAttempted) {
            createAutoDefault();
        }
    }

    private Arena readArena(String name, ConfigurationSection sec) {
        if (sec == null) {
            return null;
        }
        String worldName = sec.getString("world", "");
        Arena arena = new Arena(name, worldName);
        arena.setDisplayName(sec.getString("display-name", "&e" + name));
        arena.setCenter(sec.getInt("center.x"), sec.getInt("center.y"), sec.getInt("center.z"));
        arena.setFightRadius(sec.getDouble("fight-radius", 15.0D));
        arena.setGlassRadius(sec.getDouble("glass-radius", 0.0D));
        arena.setSpectateRadius(sec.getDouble("spectate-radius", 21.0D));
        arena.setTemplateBounds(
                sec.getInt("template.min-x"), sec.getInt("template.min-y"), sec.getInt("template.min-z"),
                sec.getInt("template.size-x"), sec.getInt("template.size-y"), sec.getInt("template.size-z"));
        arena.setSpawn1(readPoint(sec.getConfigurationSection("spawn1")));
        arena.setSpawn2(readPoint(sec.getConfigurationSection("spawn2")));
        arena.setSpectatorSpawn(readPoint(sec.getConfigurationSection("spectator-spawn")));
        arena.setEnabled(sec.getBoolean("enabled", true));
        return arena;
    }

    private ArenaPoint readPoint(ConfigurationSection sec) {
        if (sec == null || !sec.contains("x")) {
            return null;
        }
        return new ArenaPoint(sec.getDouble("x"), sec.getDouble("y"), sec.getDouble("z"),
                (float) sec.getDouble("yaw", 0.0D), (float) sec.getDouble("pitch", 0.0D));
    }

    public void save() {
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("auto-default-attempted", autoDefaultAttempted);
            for (Arena arena : arenas.values()) {
                String path = "arenas." + arena.getName();
                yaml.set(path + ".display-name", arena.getDisplayName());
                yaml.set(path + ".world", arena.getWorldName());
                yaml.set(path + ".center.x", arena.getCenterX());
                yaml.set(path + ".center.y", arena.getCenterY());
                yaml.set(path + ".center.z", arena.getCenterZ());
                yaml.set(path + ".fight-radius", arena.getFightRadius());
                yaml.set(path + ".glass-radius", arena.getGlassRadius());
                yaml.set(path + ".spectate-radius", arena.getSpectateRadius());
                yaml.set(path + ".template.min-x", arena.getTemplateMinX());
                yaml.set(path + ".template.min-y", arena.getTemplateMinY());
                yaml.set(path + ".template.min-z", arena.getTemplateMinZ());
                yaml.set(path + ".template.size-x", arena.getTemplateSizeX());
                yaml.set(path + ".template.size-y", arena.getTemplateSizeY());
                yaml.set(path + ".template.size-z", arena.getTemplateSizeZ());
                writePoint(yaml, path + ".spawn1", arena.getSpawn1());
                writePoint(yaml, path + ".spawn2", arena.getSpawn2());
                writePoint(yaml, path + ".spectator-spawn", arena.getSpectatorSpawn());
                yaml.set(path + ".enabled", arena.isEnabled());
            }
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save arenas.yml: " + ex.getMessage());
        }
    }

    private void writePoint(YamlConfiguration yaml, String path, ArenaPoint point) {
        if (point == null) {
            return;
        }
        yaml.set(path + ".x", point.getX());
        yaml.set(path + ".y", point.getY());
        yaml.set(path + ".z", point.getZ());
        yaml.set(path + ".yaw", point.getYaw());
        yaml.set(path + ".pitch", point.getPitch());
    }

    // ------------------------------------------------------------------ lookups

    public Arena getArena(String name) {
        return name == null ? null : arenas.get(name.toLowerCase(Locale.ROOT));
    }

    public List<Arena> allArenas() {
        return new ArrayList<Arena>(arenas.values());
    }

    public List<String> arenaNames() {
        return new ArrayList<String>(arenas.keySet());
    }

    public int arenaCount() {
        return arenas.size();
    }

    public File schematicFolder() {
        return schematicFolder;
    }

    public File schematicFile(String name) {
        return new File(schematicFolder, name.toLowerCase(Locale.ROOT) + ".adschem");
    }

    public Arena findAvailableArena() {
        List<Arena> free = new ArrayList<Arena>();
        for (Arena arena : arenas.values()) {
            if (arena.isEnabled() && arena.getWorld() != null && !plugin.getDuelManager().hasDuelAt(arena)) {
                free.add(arena);
            }
        }
        if (free.isEmpty()) {
            return null;
        }
        return free.get(ThreadLocalRandom.current().nextInt(free.size()));
    }

    /** Arena whose protected footprint contains this location, or null. */
    public Arena getArenaAt(Location location) {
        if (location == null || location.getWorld() == null) {
            return null;
        }
        for (Arena arena : arenas.values()) {
            if (arena.isEnabled() && arena.getWorldName().equals(location.getWorld().getName()) && arena.isProtected(location)) {
                return arena;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ generation / saving

    private void createAutoDefault() {
        Settings settings = plugin.getSettings();
        World world = null;
        if (settings.defaultArenaWorld != null && !settings.defaultArenaWorld.isEmpty()) {
            world = Bukkit.getWorld(settings.defaultArenaWorld);
        }
        if (world == null && !Bukkit.getWorlds().isEmpty()) {
            world = Bukkit.getWorlds().get(0);
        }
        if (world == null) {
            plugin.getLogger().warning("No world loaded; skipping default arena auto-generation.");
            return;
        }
        try {
            int centerX = world.getSpawnLocation().getBlockX() + settings.defaultArenaOffsetX;
            int centerZ = world.getSpawnLocation().getBlockZ() + settings.defaultArenaOffsetZ;
            int floorY = DefaultArenaBuilder.suggestFloorY(world, centerX, centerZ, settings.defaultArenaWallHeight);
            String name = settings.defaultArenaName.isEmpty() ? "default" : settings.defaultArenaName;
            int suffix = 2;
            while (getArena(name) != null) {
                name = (settings.defaultArenaName.isEmpty() ? "default" : settings.defaultArenaName) + "-" + suffix++;
            }
            String display = settings.defaultArenaDisplayName == null || settings.defaultArenaDisplayName.isEmpty()
                    ? "&c&lColosseum" : settings.defaultArenaDisplayName;
            Arena arena = generateArena(name, display, world, centerX, floorY, centerZ, settings.defaultArenaWallHeight, "ActiveDuels");
            autoDefaultAttempted = true;
            save();
            plugin.getLogger().info("Generated default arena '" + arena.getName() + "' at "
                    + world.getName() + " " + centerX + ", " + floorY + ", " + centerZ + ".");
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not auto-generate the default arena: " + ex.getMessage());
        }
    }

    /**
     * Builds the bundled round arena at centerX/floorY/centerZ, captures its schematic and registers it.
     * Center Y is the top floor block Y (fighters stand at centerY + 1).
     */
    public Arena generateArena(String name, String displayName, World world, int centerX, int floorY, int centerZ,
                               int wallHeight, String creator) {
        String key = Settings.sanitizeArenaName(name);
        if (key.isEmpty()) {
            throw new IllegalArgumentException("Arena name may only use letters, numbers, underscore and dash");
        }
        if (arenas.containsKey(key)) {
            throw new IllegalArgumentException("Arena '" + key + "' already exists");
        }
        int requestedHeight = Math.max(DefaultArenaBuilder.WALL_MIN, Math.min(DefaultArenaBuilder.WALL_MAX, wallHeight));
        int maxFloor = world.getMaxHeight() - requestedHeight;
        if (floorY > maxFloor) {
            throw new IllegalArgumentException("Floor Y is too high for a " + requestedHeight + "-block wall in this world (max floor Y is " + maxFloor + ")");
        }
        DefaultArenaBuilder.Result result = DefaultArenaBuilder.build(world, centerX, floorY, centerZ, requestedHeight);
        int templateMinX = centerX - (DefaultArenaBuilder.TEMPLATE_SIZE / 2);
        int templateMinZ = centerZ - (DefaultArenaBuilder.TEMPLATE_SIZE / 2);
        int templateMinY = result.floorY - DefaultArenaBuilder.SUPPORT_DEPTH;
        int templateSizeY = result.wallHeight + DefaultArenaBuilder.SUPPORT_DEPTH;

        Schematic schematic = Schematic.capture(world, templateMinX, templateMinY, templateMinZ,
                templateMinX + DefaultArenaBuilder.TEMPLATE_SIZE - 1,
                templateMinY + templateSizeY - 1,
                templateMinZ + DefaultArenaBuilder.TEMPLATE_SIZE - 1, key, creator);
        try {
            schematic.save(schematicFile(key));
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not save schematic: " + ex.getMessage());
        }

        Arena arena = new Arena(key, world.getName());
        arena.setDisplayName(displayName == null || displayName.isEmpty() ? "&e" + key : displayName);
        arena.setCenter(centerX, result.floorY, centerZ);
        arena.setFightRadius(DefaultArenaBuilder.FIGHT_RADIUS);
        arena.setGlassRadius(DefaultArenaBuilder.GLASS_RADIUS);
        arena.setSpectateRadius(DefaultArenaBuilder.OUTER_RADIUS);
        arena.setTemplateBounds(templateMinX, templateMinY, templateMinZ,
                DefaultArenaBuilder.TEMPLATE_SIZE, templateSizeY, DefaultArenaBuilder.TEMPLATE_SIZE);
        arena.setSpawn1(new ArenaPoint(centerX + 0.5D, result.floorY + 1.0D, centerZ + 0.5D - 7.0D, 0.0F, 0.0F));
        arena.setSpawn2(new ArenaPoint(centerX + 0.5D, result.floorY + 1.0D, centerZ + 0.5D + 7.0D, 180.0F, 0.0F));
        arena.setSpectatorSpawn(new ArenaPoint(centerX + 0.5D + 18.5D, result.floorY + 3.0D, centerZ + 0.5D, 90.0F, 0.0F));
        arena.setEnabled(true);
        arenas.put(key, arena);
        save();
        return arena;
    }

    /** Deletes only the registry entry and its template file. Blocks in the world are left alone. */
    public boolean deleteArena(String name) {
        String key = Settings.sanitizeArenaName(name);
        Arena removed = arenas.remove(key);
        if (removed == null) {
            return false;
        }
        File file = schematicFile(key);
        if (file.exists()) {
            file.delete();
        }
        save();
        return true;
    }

    public void setCenter(Arena arena, Player player) {
        Location loc = player.getLocation();
        arena.setCenter(loc.getBlockX(), loc.getBlockY() - 1, loc.getBlockZ());
        save();
    }

    public void setSpawn(Arena arena, String type, Player player) {
        ArenaPoint point = ArenaPoint.from(player.getLocation());
        if ("1".equals(type)) {
            arena.setSpawn1(point);
        } else if ("2".equals(type)) {
            arena.setSpawn2(point);
        } else {
            arena.setSpectatorSpawn(point);
        }
        save();
    }

    public boolean setRadii(Arena arena, double fight, double glass, double spectate) {
        if (fight < 2.0D || spectate <= fight || spectate > 100.0D) {
            return false;
        }
        if (glass != 0.0D && (glass <= fight || glass >= spectate)) {
            return false;
        }
        arena.setFightRadius(Compat.round2(fight));
        arena.setGlassRadius(Compat.round2(glass));
        arena.setSpectateRadius(Compat.round2(spectate));
        save();
        return true;
    }

    /** Saves the current cuboid selection as a new custom arena. Throws IllegalArgumentException with a readable reason. */
    public Arena saveSelectionAsArena(String name, String displayName, String worldName, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, String creator) {
        String key = Settings.sanitizeArenaName(name);
        if (key.isEmpty()) {
            throw new IllegalArgumentException("Arena name may only use letters, numbers, underscore and dash");
        }
        if (arenas.containsKey(key)) {
            throw new IllegalArgumentException("Arena '" + key + "' already exists");
        }
        int sizeX = maxX - minX + 1;
        int sizeY = maxY - minY + 1;
        int sizeZ = maxZ - minZ + 1;
        long volume = (long) sizeX * sizeY * sizeZ;
        if (volume > plugin.getSettings().maxSchematicVolume) {
            throw new IllegalArgumentException("Selection is too large (" + volume + " blocks, limit " + plugin.getSettings().maxSchematicVolume + ")");
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            throw new IllegalArgumentException("World '" + worldName + "' is not loaded");
        }
        Schematic schematic = Schematic.capture(world, minX, minY, minZ, maxX, maxY, maxZ, key, creator);
        try {
            schematic.save(schematicFile(key));
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not save schematic: " + ex.getMessage());
        }

        Arena arena = new Arena(key, worldName);
        arena.setDisplayName(displayName == null || displayName.isEmpty() ? "&e" + key : displayName);
        int centerX = (minX + maxX) / 2;
        int centerZ = (minZ + maxZ) / 2;
        int centerY = minY;
        double half = Math.min(sizeX, sizeZ) / 2.0D;
        double fight = Math.max(3.0D, Math.min(15.0D, Math.floor(half * 0.6D * 100.0D) / 100.0D));
        double spectate = Math.max(fight + 2.0D, Math.floor((half - 0.5D) * 100.0D) / 100.0D);
        arena.setCenter(centerX, centerY, centerZ);
        arena.setFightRadius(fight);
        arena.setGlassRadius(0.0D);
        arena.setSpectateRadius(spectate);
        arena.setTemplateBounds(minX, minY, minZ, sizeX, sizeY, sizeZ);
        double spawnOffset = Math.min(3.0D, Math.max(1.0D, fight * 0.5D));
        arena.setSpawn1(new ArenaPoint(centerX + 0.5D, centerY + 1.0D, centerZ + 0.5D - spawnOffset, 0.0F, 0.0F));
        arena.setSpawn2(new ArenaPoint(centerX + 0.5D, centerY + 1.0D, centerZ + 0.5D + spawnOffset, 180.0F, 0.0F));
        double specOffset = Math.max(fight + 0.8D, spectate - 1.5D);
        arena.setSpectatorSpawn(new ArenaPoint(centerX + 0.5D + specOffset, centerY + 1.0D, centerZ + 0.5D, 90.0F, 0.0F));
        arena.setEnabled(true);
        arenas.put(key, arena);
        save();
        return arena;
    }

    /** Recaptures the blocks inside the arena's original template box. */
    public int resaveTemplate(Arena arena, String creator) {
        World world = arena.getWorld();
        if (world == null) {
            throw new IllegalArgumentException("World '" + arena.getWorldName() + "' is not loaded");
        }
        int minX = arena.getTemplateMinX();
        int minY = arena.getTemplateMinY();
        int minZ = arena.getTemplateMinZ();
        int maxX = minX + arena.getTemplateSizeX() - 1;
        int maxY = minY + arena.getTemplateSizeY() - 1;
        int maxZ = minZ + arena.getTemplateSizeZ() - 1;
        long volume = (long) arena.getTemplateSizeX() * arena.getTemplateSizeY() * arena.getTemplateSizeZ();
        if (volume <= 0) {
            throw new IllegalArgumentException("Arena has no template bounds");
        }
        if (volume > Math.max(plugin.getSettings().maxSchematicVolume, 500000)) {
            throw new IllegalArgumentException("Arena template is too large to resave");
        }
        Schematic schematic = Schematic.capture(world, minX, minY, minZ, maxX, maxY, maxZ, arena.getName(), creator);
        try {
            schematic.save(schematicFile(arena.getName()));
        } catch (IOException ex) {
            throw new IllegalArgumentException("Could not save schematic: " + ex.getMessage());
        }
        return schematic.getVolume();
    }

    /** Loads and pastes an arena's schematic at a minimum corner. Returns placed non-air blocks. */
    public int pasteSchematic(String arenaName, World world, int x, int y, int z) throws IOException {
        String key = Settings.sanitizeArenaName(arenaName);
        Schematic schematic = Schematic.load(schematicFile(key));
        return schematic.place(world, x, y, z);
    }

    // ------------------------------------------------------------------ selection & wand

    public ItemStack createWand() {
        return ItemBuilder.of(Compat.material("golden_axe", "wood_axe", "iron_axe"))
                .name(wandName)
                .lore("&7Left-click: position 1", "&7Right-click: position 2", "&7Then: &f/ad arena save <name>")
                .glow(true)
                .build();
    }

    public boolean isWand(ItemStack item) {
        String name = Compat.displayNameOf(item);
        return name != null && name.equals(wandName);
    }

    public void setPos1(Player player, Location location) {
        pos1.put(player.getUniqueId(), location.clone());
    }

    public void setPos2(Player player, Location location) {
        pos2.put(player.getUniqueId(), location.clone());
    }

    public Location getPos1(Player player) {
        return pos1.get(player.getUniqueId());
    }

    public Location getPos2(Player player) {
        return pos2.get(player.getUniqueId());
    }

    public void clearSelection(Player player) {
        pos1.remove(player.getUniqueId());
        pos2.remove(player.getUniqueId());
    }

    public Location targetBlock(Player player) {
        try {
            org.bukkit.block.Block block = player.getTargetBlock((java.util.Set<Material>) null, 8);
            if (block != null) {
                return block.getLocation();
            }
        } catch (Throwable ignored) {
        }
        return player.getLocation().getBlock().getLocation();
    }

    public List<String> arenaNamesSnapshot() {
        return Collections.unmodifiableList(new ArrayList<String>(arenas.keySet()));
    }
}
