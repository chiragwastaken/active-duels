package com.chiragwastaken.activeduels.arena;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/**
 * A registered arena. Coordinates are in world blocks:
 * centerX/centerY/centerZ is the centre block at floor level (centerY is the top floor block).
 */
public final class Arena {
    private final String name;
    private String displayName;
    private String worldName;
    private int centerX;
    private int centerY;
    private int centerZ;
    private double fightRadius;
    private double glassRadius;
    private double spectateRadius;
    private int templateMinX;
    private int templateMinY;
    private int templateMinZ;
    private int templateSizeX;
    private int templateSizeY;
    private int templateSizeZ;
    private ArenaPoint spawn1;
    private ArenaPoint spawn2;
    private ArenaPoint spectatorSpawn;
    private boolean enabled = true;
    /** Lowest Y of the arena underlay. This layer is always unbreakable bedrock for generated arenas. */
    private int bedrockY = Integer.MIN_VALUE;
    /** True for arenas built by the bundled round-arena generator (they have the 10+1 underlay). */
    private boolean generated;

    public Arena(String name, String worldName) {
        this.name = name;
        this.displayName = "&e" + name;
        this.worldName = worldName;
    }

    public String getName() {
        return name;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getWorldName() {
        return worldName;
    }

    public void setWorldName(String worldName) {
        this.worldName = worldName;
    }

    public World getWorld() {
        return Bukkit.getWorld(worldName);
    }

    public int getCenterX() {
        return centerX;
    }

    public int getCenterY() {
        return centerY;
    }

    public int getCenterZ() {
        return centerZ;
    }

    public void setCenter(int centerX, int centerY, int centerZ) {
        this.centerX = centerX;
        this.centerY = centerY;
        this.centerZ = centerZ;
    }

    public double getFightRadius() {
        return fightRadius;
    }

    public void setFightRadius(double fightRadius) {
        this.fightRadius = fightRadius;
    }

    public double getGlassRadius() {
        return glassRadius;
    }

    public void setGlassRadius(double glassRadius) {
        this.glassRadius = glassRadius;
    }

    public double getSpectateRadius() {
        return spectateRadius;
    }

    public void setSpectateRadius(double spectateRadius) {
        this.spectateRadius = spectateRadius;
    }

    public int getTemplateMinX() {
        return templateMinX;
    }

    public int getTemplateMinY() {
        return templateMinY;
    }

    public int getTemplateMinZ() {
        return templateMinZ;
    }

    public int getTemplateSizeX() {
        return templateSizeX;
    }

    public int getTemplateSizeY() {
        return templateSizeY;
    }

    public int getTemplateSizeZ() {
        return templateSizeZ;
    }

    public void setTemplateBounds(int minX, int minY, int minZ, int sizeX, int sizeY, int sizeZ) {
        this.templateMinX = minX;
        this.templateMinY = minY;
        this.templateMinZ = minZ;
        this.templateSizeX = Math.max(0, sizeX);
        this.templateSizeY = Math.max(0, sizeY);
        this.templateSizeZ = Math.max(0, sizeZ);
    }

    public int getTemplateMaxY() {
        return templateMinY + Math.max(0, templateSizeY - 1);
    }

    public int getTemplateVolume() {
        return Math.max(0, templateSizeX) * Math.max(0, templateSizeY) * Math.max(0, templateSizeZ);
    }

    public ArenaPoint getSpawn1() {
        return spawn1;
    }

    public void setSpawn1(ArenaPoint spawn1) {
        this.spawn1 = spawn1;
    }

    public ArenaPoint getSpawn2() {
        return spawn2;
    }

    public void setSpawn2(ArenaPoint spawn2) {
        this.spawn2 = spawn2;
    }

    public ArenaPoint getSpectatorSpawn() {
        return spectatorSpawn;
    }

    public void setSpectatorSpawn(ArenaPoint spectatorSpawn) {
        this.spectatorSpawn = spectatorSpawn;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isGenerated() {
        return generated;
    }

    public void setGenerated(boolean generated) {
        this.generated = generated;
    }

    public boolean hasBedrockY() {
        return bedrockY != Integer.MIN_VALUE;
    }

    public void setBedrockY(int bedrockY) {
        this.bedrockY = bedrockY;
    }

    /**
     * Lowest Y of the arena underlay (the unbreakable bedrock layer for generated arenas).
     * Arenas without an explicit value fall back to the old behaviour: nothing below the floor is diggable.
     */
    public int getBedrockY() {
        if (bedrockY != Integer.MIN_VALUE) {
            return bedrockY;
        }
        if (generated) {
            return centerY - DefaultArenaBuilder.UNDERLAY_DEPTH;
        }
        return centerY - 1;
    }

    /** Lowest Y a fighter is allowed to stand on and break blocks above. Sits directly on the bedrock layer. */
    public int getBreakMinY() {
        return getBedrockY() + 1;
    }

    public double distanceXZ(double x, double z) {
        double dx = x - (centerX + 0.5D);
        double dz = z - (centerZ + 0.5D);
        return Math.sqrt(dx * dx + dz * dz);
    }

    public double distanceXZ(Location location) {
        if (location == null || location.getWorld() == null || !worldName.equals(location.getWorld().getName())) {
            return Double.MAX_VALUE;
        }
        return distanceXZ(location.getX(), location.getZ());
    }

    public Location centerLocation() {
        World world = getWorld();
        return world == null ? null : new Location(world, centerX + 0.5D, centerY, centerZ + 0.5D);
    }

    public Location templateOrigin() {
        World world = getWorld();
        return world == null ? null : new Location(world, templateMinX, templateMinY, templateMinZ);
    }

    public Location spawn1Location() {
        if (spawn1 != null) {
            Location loc = spawn1.toLocation(worldName);
            if (loc != null) {
                return loc;
            }
        }
        World world = getWorld();
        if (world == null) {
            return null;
        }
        Location result = new Location(world, centerX + 0.5D, centerY + 1.0D, centerZ + 0.5D - Math.min(7.0D, fightRadius * 0.5D), 0.0F, 0.0F);
        return result;
    }

    public Location spawn2Location() {
        if (spawn2 != null) {
            Location loc = spawn2.toLocation(worldName);
            if (loc != null) {
                return loc;
            }
        }
        World world = getWorld();
        if (world == null) {
            return null;
        }
        return new Location(world, centerX + 0.5D, centerY + 1.0D, centerZ + 0.5D + Math.min(7.0D, fightRadius * 0.5D), 180.0F, 0.0F);
    }

    public Location spectatorSpawnLocation() {
        if (spectatorSpawn != null) {
            Location loc = spectatorSpawn.toLocation(worldName);
            if (loc != null) {
                return loc;
            }
        }
        World world = getWorld();
        if (world == null) {
            return null;
        }
        double offset = Math.max(fightRadius + 1.5D, spectateRadius - 2.5D);
        double y = centerY + (glassRadius > fightRadius ? 3.0D : 1.0D);
        float yaw = com.chiragwastaken.activeduels.util.Compat.yawToward(centerX + 0.5D + offset, centerZ + 0.5D, centerX + 0.5D, centerZ + 0.5D);
        return new Location(world, centerX + 0.5D + offset, y, centerZ + 0.5D, yaw, 0.0F);
    }

    /** Radius a registered spectator may not cross. Sits just outside the red glass wall when one exists. */
    public double spectatorInnerLimit() {
        if (glassRadius > fightRadius + 0.01D) {
            return glassRadius + 0.3D;
        }
        return fightRadius + 0.8D;
    }

    /** Whether a block at this location belongs to the protected arena footprint. */
    public boolean isProtected(Location location) {
        if (location == null || location.getWorld() == null || !worldName.equals(location.getWorld().getName())) {
            return false;
        }
        if (distanceXZ(location) <= spectateRadius + 1.0D && location.getY() >= getBedrockY() && location.getY() <= centerY + 300.0D) {
            return true;
        }
        if (templateSizeX > 0 && templateSizeY > 0 && templateSizeZ > 0) {
            int x = location.getBlockX();
            int y = location.getBlockY();
            int z = location.getBlockZ();
            return x >= templateMinX - 2 && x < templateMinX + templateSizeX + 2
                    && y >= templateMinY - 2 && y < templateMinY + templateSizeY + 2
                    && z >= templateMinZ - 2 && z < templateMinZ + templateSizeZ + 2;
        }
        return false;
    }

    /**
     * Whether a fighter may break or place this block during an active duel.
     * Fighters may dig down through the floor and all 10 underlay layers, but never the bedrock layer,
     * the obsidian/glass rim or anything above the build ceiling.
     */
    public boolean isFightZoneBlock(Location location) {
        if (location == null || location.getWorld() == null || !worldName.equals(location.getWorld().getName())) {
            return false;
        }
        int y = location.getBlockY();
        return distanceXZ(location) <= fightRadius - 0.2D && y >= getBreakMinY() && y <= getBuildMaxY();
    }

    public int getBuildMaxY() {
        int max = getTemplateMaxY() + 4;
        World world = getWorld();
        if (world != null) {
            max = Math.min(max, world.getMaxHeight() - 1);
        }
        return Math.max(centerY, max);
    }

    /** Clamp a fighter's location back inside the circle. */
    public Location clampInside(Location location, double margin) {
        World world = getWorld();
        if (world == null) {
            return location;
        }
        double cx = centerX + 0.5D;
        double cz = centerZ + 0.5D;
        double dx = location.getX() - cx;
        double dz = location.getZ() - cz;
        double length = Math.sqrt(dx * dx + dz * dz);
        double radius = Math.max(0.5D, fightRadius - margin);
        if (length < 0.0001D) {
            dx = 0.0D;
            dz = 1.0D;
            length = 1.0D;
        }
        double x = cx + (dx / length) * radius;
        double z = cz + (dz / length) * radius;
        double y = location.getY();
        // Digging down is allowed down to the bedrock layer, so keep the current height when it is valid.
        if (y < getBreakMinY() - 0.01D) {
            y = getBreakMinY();
        }
        return new Location(world, x, y, z, location.getYaw(), location.getPitch());
    }

    public Location outsideGlass(Location safe, Location attempted) {
        World world = getWorld();
        if (world == null) {
            return safe;
        }
        if (safe != null && safe.getWorld() != null && safe.getWorld().getName().equals(worldName)
                && distanceXZ(safe) > spectatorInnerLimit()) {
            return safe.clone();
        }
        return spectatorSpawnLocation();
    }
}
