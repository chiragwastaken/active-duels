package com.chiragwastaken.activeduels.arena;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** A stored spawn point/position. */
public final class ArenaPoint {
    private final double x;
    private final double y;
    private final double z;
    private final float yaw;
    private final float pitch;

    public ArenaPoint(double x, double y, double z, float yaw, float pitch) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.yaw = yaw;
        this.pitch = pitch;
    }

    public static ArenaPoint from(Location location) {
        return new ArenaPoint(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public double getZ() {
        return z;
    }

    public float getYaw() {
        return yaw;
    }

    public float getPitch() {
        return pitch;
    }

    public Location toLocation(String worldName) {
        World world = Bukkit.getWorld(worldName);
        return world == null ? null : new Location(world, x, y, z, yaw, pitch);
    }

    public String shortText() {
        return String.format("%.1f, %.1f, %.1f", x, y, z);
    }
}
