package com.chiragwastaken.activeduels.duel;

import com.chiragwastaken.activeduels.util.Compat;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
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
    /** Null when the server refused to report the value; restore() then leaves the current speed alone. */
    private final Float walkSpeed;
    private final Float flySpeed;
    private final List<PotionEffect> effects;
    private final boolean wasDead;
    /** Max-health attribute base value before the duel (used to undo accidental lifesteal heart changes). */
    private final Double maxHealthBase;
    private final List<AttributeModifier> maxHealthModifiers;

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
        Float walk = null;
        Float fly = null;
        try {
            walk = player.getWalkSpeed();
            fly = player.getFlySpeed();
        } catch (Throwable ignored) {
        }
        this.walkSpeed = walk;
        this.flySpeed = fly;
        Double base = null;
        List<AttributeModifier> modifiers = new ArrayList<AttributeModifier>();
        try {
            AttributeInstance instance = maxHealthInstance(player);
            if (instance != null) {
                base = instance.getBaseValue();
                Collection<AttributeModifier> current = instance.getModifiers();
                if (current != null) {
                    modifiers.addAll(current);
                }
            }
        } catch (Throwable ignored) {
        }
        this.maxHealthBase = base;
        this.maxHealthModifiers = modifiers;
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
        return walkSpeed == null ? 0.1F : walkSpeed;
    }

    public boolean wasDead() {
        return wasDead;
    }

    /** Restores inventory, location, stats, gamemode and flight. Does not revive a dead player itself. */
    public void restore(Player player) {
        restore(player, false);
    }

    /**
     * Restores the snapshot. When {@code restoreMaxHealth} is true the player's max-health attribute
     * (base value and modifiers) is also put back to the pre-duel state, undoing lifesteal heart changes.
     */
    public void restore(Player player, boolean restoreMaxHealth) {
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
            if (walkSpeed != null) {
                player.setWalkSpeed(clampSpeed(walkSpeed, 0.2F));
            }
            if (flySpeed != null) {
                player.setFlySpeed(clampSpeed(flySpeed, 0.1F));
            }
        } catch (Throwable ignored) {
        }
        if (restoreMaxHealth) {
            restoreMaxHealth(player);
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

    /**
     * Puts the max-health attribute back to the captured base value and modifiers.
     * Safe to call repeatedly; used once during restore and again shortly after to beat delayed lifesteal tasks.
     */
    public void restoreMaxHealth(Player player) {
        if (maxHealthBase == null) {
            return;
        }
        try {
            AttributeInstance instance = maxHealthInstance(player);
            if (instance == null) {
                return;
            }
            instance.setBaseValue(maxHealthBase);
            Collection<AttributeModifier> current = new ArrayList<AttributeModifier>(instance.getModifiers());
            for (AttributeModifier modifier : current) {
                try {
                    instance.removeModifier(modifier);
                } catch (Throwable ignored) {
                }
            }
            for (AttributeModifier modifier : maxHealthModifiers) {
                try {
                    instance.addModifier(modifier);
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** Resolves the max-health attribute across versions: MAX_HEALTH (1.21.3+) or GENERIC_MAX_HEALTH (older). */
    private static AttributeInstance maxHealthInstance(Player player) {
        Object attribute = Compat.attribute("max_health", "generic_max_health");
        if (!(attribute instanceof Attribute)) {
            return null;
        }
        try {
            return player.getAttribute((Attribute) attribute);
        } catch (Throwable ignored) {
            return null;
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
