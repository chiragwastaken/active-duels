package com.chiragwastaken.activeduels.duel;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.potion.PotionEffect;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Everything needed to put a player back exactly as they were before a duel. */
public final class PlayerSnapshot {
    private final Location location;
    private final List<ItemStackHolder> inventory;
    private final int expLevel;
    private final float exp;
    private final double health;
    private final int foodLevel;
    private final float saturation;
    private final float exhaustion;
    private final int fireTicks;
    private final GameMode gameMode;
    private final boolean allowFlight;
    private final boolean flying;
    private final float walkSpeed;
    private final float flySpeed;
    private final List<PotionEffect> effects;
    private final boolean wasDead;

    private static final class ItemStackHolder {
        final org.bukkit.inventory.ItemStack stack;

        ItemStackHolder(org.bukkit.inventory.ItemStack stack) {
            this.stack = stack;
        }
    }

    public PlayerSnapshot(Player player) {
        this.location = player.getLocation().clone();
        this.inventory = new ArrayList<ItemStackHolder>();
        PlayerInventory inv = player.getInventory();
        for (int slot = 0; slot < inv.getSize(); slot++) {
            org.bukkit.inventory.ItemStack item = inv.getItem(slot);
            inventory.add(new ItemStackHolder(item == null ? null : item.clone()));
        }
        this.expLevel = player.getLevel();
        this.exp = player.getExp();
        this.health = player.getHealth();
        this.foodLevel = player.getFoodLevel();
        this.saturation = player.getSaturation();
        this.exhaustion = player.getExhaustion();
        this.fireTicks = player.getFireTicks();
        this.gameMode = player.getGameMode();
        this.allowFlight = player.getAllowFlight();
        this.flying = player.isFlying();
        float walk = 0.1F;
        float fly = 0.1F;
        try {
            walk = player.getWalkSpeed();
            fly = player.getFlySpeed();
        } catch (Throwable ignored) {
        }
        this.walkSpeed = walk;
        this.flySpeed = fly;
        this.effects = new ArrayList<PotionEffect>();
        try {
            Collection<PotionEffect> active = player.getActivePotionEffects();
            if (active != null) {
                for (PotionEffect effect : active) {
                    effects.add(copyEffect(effect));
                }
            }
        } catch (Throwable ignored) {
        }
        boolean dead = false;
        try {
            dead = player.isDead();
        } catch (Throwable ignored) {
        }
        this.wasDead = dead;
    }

    public Location getLocation() {
        return location.clone();
    }

    public double getHealth() {
        return health;
    }

    public GameMode getGameMode() {
        return gameMode;
    }

    public float getWalkSpeed() {
        return walkSpeed;
    }

    public boolean wasDead() {
        return wasDead;
    }

    /** Restores inventory, location, stats, gamemode and flight. Does not revive a dead player itself. */
    public void restore(Player player) {
        try {
            player.closeInventory();
        } catch (Throwable ignored) {
        }
        World world = location.getWorld();
        if (world != null) {
            try {
                player.teleport(location);
            } catch (Throwable ignored) {
            }
        }
        try {
            player.setGameMode(gameMode);
        } catch (Throwable ignored) {
        }
        try {
            player.setAllowFlight(allowFlight);
            player.setFlying(allowFlight && flying);
        } catch (Throwable ignored) {
        }
        try {
            player.setWalkSpeed(clampSpeed(walkSpeed, 0.1F));
            player.setFlySpeed(clampSpeed(flySpeed, 0.1F));
        } catch (Throwable ignored) {
        }
        try {
            player.setFireTicks(fireTicks);
        } catch (Throwable ignored) {
        }
        try {
            player.setFallDistance(0.0F);
            player.setVelocity(new Vector(0, 0, 0));
        } catch (Throwable ignored) {
        }
        try {
            for (PotionEffect effect : new ArrayList<PotionEffect>(player.getActivePotionEffects())) {
                player.removePotionEffect(effect.getType());
            }
            for (PotionEffect effect : effects) {
                player.addPotionEffect(copyEffect(effect));
            }
        } catch (Throwable ignored) {
        }
        restoreInventory(player);
        try {
            player.setFoodLevel(foodLevel);
            player.setSaturation(saturation);
            player.setExhaustion(exhaustion);
        } catch (Throwable ignored) {
        }
        try {
            player.setLevel(expLevel);
            player.setExp(exp);
        } catch (Throwable ignored) {
        }
        try {
            double max = 20.0D;
            try {
                max = player.getMaxHealth();
            } catch (Throwable ignored) {
            }
            player.setHealth(Math.max(1.0D, Math.min(max, health)));
        } catch (Throwable ignored) {
        }
        try {
            player.setNoDamageTicks(20);
        } catch (Throwable ignored) {
        }
        try {
            player.updateInventory();
        } catch (Throwable ignored) {
        }
    }

    private void restoreInventory(Player player) {
        PlayerInventory inv = player.getInventory();
        inv.clear();
        int limit = Math.min(inv.getSize(), inventory.size());
        for (int slot = 0; slot < limit; slot++) {
            org.bukkit.inventory.ItemStack stack = inventory.get(slot).stack;
            inv.setItem(slot, stack == null ? null : stack.clone());
        }
    }

    private static PotionEffect copyEffect(PotionEffect effect) {
        return new PotionEffect(effect.getType(), effect.getDuration(), effect.getAmplifier(),
                effect.isAmbient(), effect.hasParticles());
    }

    private static float clampSpeed(float value, float fallback) {
        if (Float.isNaN(value) || value < -1.0F || value > 1.0F) {
            return fallback;
        }
        return value;
    }
}
