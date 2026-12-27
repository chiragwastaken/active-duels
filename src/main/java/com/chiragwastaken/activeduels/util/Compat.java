package com.chiragwastaken.activeduels.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.lang.reflect.Method;
import java.util.UUID;

/**
 * Version-proof lookups.
 *
 * <p>ActiveDuels is compiled against Spigot API 1.13.2, but almost never references a
 * Material, Sound or Enchantment constant directly. Items added later (copper gear,
 * netherite, maces, spears, lunge, ...) are discovered through {@link Material#matchMaterial(String)}
 * and the enchantment registry at runtime. That is why the same class files run on 1.13.2
 * all the way through modern 26.x servers.</p>
 */
public final class Compat {
    private Compat() {
    }

    /** First material that exists on this server. Returns AIR if none do. */
    public static Material material(String... names) {
        if (names == null) {
            return Material.AIR;
        }
        for (String name : names) {
            if (name == null || name.isEmpty()) {
                continue;
            }
            try {
                Material match = Material.matchMaterial(name);
                if (match != null) {
                    return match;
                }
            } catch (Throwable ignored) {
                // fall through to the next candidate
            }
        }
        return Material.AIR;
    }

    public static boolean isAir(Material material) {
        if (material == null) {
            return true;
        }
        String name = material.name();
        return "AIR".equals(name) || "CAVE_AIR".equals(name) || "VOID_AIR".equals(name);
    }

    public static boolean isAir(ItemStack item) {
        return item == null || isAir(item.getType());
    }

    /** First non-air ItemStack from the given candidate material names. */
    public static ItemStack item(String... names) {
        for (String name : names) {
            Material material = material(name);
            if (!isAir(material)) {
                return new ItemStack(material, 1);
            }
        }
        return null;
    }

    public static String displayNameOf(ItemStack item) {
        if (item == null || isAir(item) || !item.hasItemMeta()) {
            return null;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName()) {
            return null;
        }
        return meta.getDisplayName();
    }

    public static ItemStack playerHead(UUID uuid, String name) {
        Material head = material("player_head", "skull_item");
        if (isAir(head)) {
            return null;
        }
        ItemStack stack = new ItemStack(head, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta instanceof SkullMeta) {
            SkullMeta skull = (SkullMeta) meta;
            OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
            try {
                Method setOwningPlayer = skull.getClass().getMethod("setOwningPlayer", OfflinePlayer.class);
                setOwningPlayer.invoke(skull, offline);
            } catch (Throwable ignored) {
                try {
                    Method setOwner = skull.getClass().getMethod("setOwner", String.class);
                    setOwner.invoke(skull, name);
                } catch (Throwable ignored2) {
                    // head without owner texture is still a valid button
                }
            }
        }
        stack.setItemMeta(meta);
        return stack;
    }

    public static void sound(Player player, String key, float volume, float pitch) {
        if (player == null) {
            return;
        }
        try {
            player.playSound(player.getLocation(), key, volume, pitch);
        } catch (Throwable ignored) {
            // Sound names change occasionally; sound is never critical.
        }
    }

    public static void title(Player player, String title, String subtitle, int in, int stay, int out) {
        if (player == null) {
            return;
        }
        try {
            player.sendTitle(title, subtitle, in, stay, out);
        } catch (Throwable ignored) {
        }
    }

    /** Absorption hearts as a health amount. Missing on the 1.13.2 API, so resolved reflectively. */
    public static double absorption(Player player) {
        if (player == null) {
            return 0.0D;
        }
        try {
            Method method = org.bukkit.entity.LivingEntity.class.getMethod("getAbsorptionAmount");
            Object value = method.invoke(player);
            if (value instanceof Number) {
                return ((Number) value).doubleValue();
            }
        } catch (Throwable ignored) {
        }
        try {
            Method method = player.getClass().getMethod("getAbsorptionAmount");
            Object value = method.invoke(player);
            if (value instanceof Number) {
                return ((Number) value).doubleValue();
            }
        } catch (Throwable ignored) {
        }
        return 0.0D;
    }

    public static boolean isDead(Player player) {
        try {
            return player.isDead();
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Forces the vanilla respawn screen away without touching NMS. */
    public static void respawn(Player player) {
        if (player == null) {
            return;
        }
        try {
            player.spigot().respawn();
        } catch (Throwable ignored) {
        }
    }

    public static Location center(Location location) {
        return new Location(location.getWorld(), location.getBlockX() + 0.5D, location.getBlockY(),
                location.getBlockZ() + 0.5D, location.getYaw(), location.getPitch());
    }

    public static float yawToward(double fromX, double fromZ, double toX, double toZ) {
        double dx = toX - fromX;
        double dz = toZ - fromZ;
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    public static Location face(Location from, Location target) {
        if (from == null) {
            return null;
        }
        Location result = from.clone();
        if (target != null) {
            result.setYaw(yawToward(from.getX(), from.getZ(), target.getX(), target.getZ()));
        }
        return result;
    }

    public static boolean sameBlock(Location a, Location b) {
        if (a == null || b == null) {
            return false;
        }
        return a.getBlockX() == b.getBlockX() && a.getBlockY() == b.getBlockY() && a.getBlockZ() == b.getBlockZ();
    }

    public static String worldName(Location location) {
        return location == null || location.getWorld() == null ? "?" : location.getWorld().getName();
    }

    public static double round2(double value) {
        return Math.round(value * 100.0D) / 100.0D;
    }

    /**
     * Resolves a Bukkit {@link org.bukkit.attribute.Attribute} constant by field name across versions.
     * For example max health is GENERIC_MAX_HEALTH before 1.21.3 and MAX_HEALTH afterwards.
     */
    public static Object attribute(String... names) {
        if (names == null) {
            return null;
        }
        for (String name : names) {
            if (name == null || name.isEmpty()) {
                continue;
            }
            try {
                java.lang.reflect.Field field = org.bukkit.attribute.Attribute.class.getField(name.toUpperCase(java.util.Locale.ROOT));
                Object value = field.get(null);
                if (value != null) {
                    return value;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    /** Lowest buildable Y. 0 before 1.17, -64 in 1.18+ worlds. */
    public static int worldMinY(org.bukkit.World world) {
        if (world == null) {
            return 0;
        }
        try {
            Method method = world.getClass().getMethod("getMinHeight");
            Object value = method.invoke(world);
            if (value instanceof Integer) {
                return (Integer) value;
            }
        } catch (Throwable ignored) {
        }
        return 0;
    }
}
