package com.chiragwastaken.activeduels.listener;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.arena.Arena;
import com.chiragwastaken.activeduels.duel.Duel;
import com.chiragwastaken.activeduels.duel.SpectatorSession;
import com.chiragwastaken.activeduels.gui.KitEditorMenu;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Gameplay rules for fighters and spectators: boundaries, damage, death, quit, interactions. */
public final class DuelListener implements Listener {
    private final ActiveDuelsPlugin plugin;
    private final Map<UUID, Long> boundaryMessageAt = new LinkedHashMap<UUID, Long>();

    public DuelListener(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean moved(Location from, Location to) {
        return Math.abs(from.getX() - to.getX()) > 0.0001D
                || Math.abs(from.getY() - to.getY()) > 0.0001D
                || Math.abs(from.getZ() - to.getZ()) > 0.0001D
                || from.getWorld() != to.getWorld();
    }

    private void boundaryMessage(Player player) {
        long now = System.currentTimeMillis();
        Long last = boundaryMessageAt.get(player.getUniqueId());
        if (last == null || now - last > 1500L) {
            boundaryMessageAt.put(player.getUniqueId(), now);
            player.sendMessage(Messages.msg("duel.boundary-blocked"));
        }
    }

    private boolean outsideFight(Arena arena, Location location) {
        // Fighters may dig down through the floor and the support layers, but not below the bedrock layer
        // and never sideways through the fighting circle.
        return location == null || location.getWorld() == null
                || !arena.getWorldName().equals(location.getWorld().getName())
                || arena.distanceXZ(location) > arena.getFightRadius() - 0.05D
                || location.getY() < arena.getBreakMinY() - 0.05D;
    }

    // ------------------------------------------------------------------ movement

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from == null || to == null || !moved(from, to)) {
            return;
        }
        Player player = event.getPlayer();
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel != null) {
            Arena arena = duel.getArena();
            if (duel.isCountdown() || duel.isEnding() || !duel.isActive()) {
                event.setCancelled(true);
                return;
            }
            if (outsideFight(arena, to)) {
                event.setCancelled(true);
                if (outsideFight(arena, from)) {
                    player.teleport(arena.clampInside(from, 1.5D));
                }
                boundaryMessage(player);
            }
            return;
        }
        if (plugin.getDuelManager().isSpectator(player.getUniqueId())) {
            plugin.getDuelManager().handleSpectatorMove(player, to, event);
            return;
        }
        // A non-participant walking into an active fighting circle becomes a spectator and is moved to the gallery.
        Duel atTo = plugin.getDuelManager().getDuelAt(to);
        if (atTo != null && atTo.isActive() && !atTo.isEnding()
                && atTo.getArena().distanceXZ(to) < atTo.getArena().getFightRadius() + 0.1D) {
            event.setCancelled(true);
            plugin.getDuelManager().startSpectating(player, atTo);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        Location to = event.getTo();
        if (to == null) {
            return;
        }
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel != null) {
            if (outsideFight(duel.getArena(), to)) {
                event.setCancelled(true);
                boundaryMessage(player);
            }
            return;
        }
        SpectatorSession session = plugin.getDuelManager().getSpectatorSession(player.getUniqueId());
        if (session != null) {
            Arena arena = session.getDuel().getArena();
            if (to.getWorld() != null && arena.getWorldName().equals(to.getWorld().getName())) {
                double dist = arena.distanceXZ(to);
                if (dist <= arena.getSpectateRadius() + 2.0D && to.getY() >= arena.getCenterY() - 2.0D
                        && dist < arena.spectatorInnerLimit()) {
                    event.setCancelled(true);
                    Location safe = session.getLastSafe();
                    if (safe == null || arena.distanceXZ(safe) <= arena.spectatorInnerLimit()) {
                        safe = arena.spectatorSpawnLocation();
                    }
                    if (safe != null) {
                        player.teleport(safe);
                    }
                    if (session.canMessage(System.currentTimeMillis())) {
                        player.sendMessage(Messages.msg("duel.spectator-blocked"));
                    }
                }
            }
            return;
        }
        Duel atTo = plugin.getDuelManager().getDuelAt(to);
        if (atTo != null && atTo.isActive() && !atTo.isEnding()
                && atTo.getArena().distanceXZ(to) < atTo.getArena().getFightRadius() + 0.5D) {
            event.setCancelled(true);
            plugin.getDuelManager().startSpectating(player, atTo);
        }
    }

    // ------------------------------------------------------------------ damage

    private Player resolvePlayerAttacker(Entity damager) {
        Player direct = null;
        if (damager instanceof Player) {
            direct = (Player) damager;
        } else if (damager instanceof Projectile) {
            Object shooter = ((Projectile) damager).getShooter();
            if (shooter instanceof Player) {
                direct = (Player) shooter;
            }
        }
        return direct;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        Arena arena = plugin.getArenaManager().getArenaAt(victim.getLocation());
        Duel duel = plugin.getDuelManager().getDuel(victim);
        if (duel == null) {
            // Spectators and visitors inside an arena footprint are completely safe.
            if (arena != null) {
                event.setCancelled(true);
            }
            return;
        }
        if (!duel.isActive() || duel.isEnding()) {
            event.setCancelled(true);
            return;
        }
        Player attacker = null;
        if (event instanceof EntityDamageByEntityEvent) {
            attacker = resolvePlayerAttacker(((EntityDamageByEntityEvent) event).getDamager());
        }
        if (attacker != null) {
            if (attacker.getUniqueId().equals(victim.getUniqueId())) {
                event.setCancelled(true);
                return;
            }
            if (!duel.isParticipant(attacker.getUniqueId())
                    || !duel.opponentOf(victim.getUniqueId()).equals(attacker.getUniqueId())) {
                event.setCancelled(true);
            }
            // Damage between the two fighters is allowed.
            return;
        }
        // Environmental / explosion / mob damage is allowed for active fighters; only players can be attackers here.
    }

    /**
     * When duel deaths must not count for lifesteal (the default), a lethal hit ends the duel as a knockout
     * instead of letting the player die. Because no real death occurs, lifesteal plugins never see the death:
     * the loser cannot lose a heart, get eliminated or banned, and the winner cannot steal one.
     * Totems of undying still work and prevent the knockout.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLethalDamage(EntityDamageEvent event) {
        if (plugin.getSettings().lifestealDuelDeaths) {
            return;
        }
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player victim = (Player) event.getEntity();
        Duel duel = plugin.getDuelManager().getDuel(victim);
        if (duel == null || !duel.isActive() || duel.isEnding()) {
            return;
        }
        double absorption = com.chiragwastaken.activeduels.util.Compat.absorption(victim);
        if (event.getFinalDamage() < victim.getHealth() + absorption - 0.0001D) {
            return; // Not lethal: normal damage applies.
        }
        if (holdsTotem(victim)) {
            return; // Let the totem save the fighter; the duel continues.
        }
        event.setCancelled(true);
        plugin.getDuelManager().handleLethalDamage(victim);
    }

    private static boolean holdsTotem(Player player) {
        try {
            org.bukkit.inventory.ItemStack main = player.getInventory().getItemInMainHand();
            org.bukkit.inventory.ItemStack off = player.getInventory().getItemInOffHand();
            return isTotem(main) || isTotem(off);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isTotem(org.bukkit.inventory.ItemStack item) {
        if (item == null) {
            return false;
        }
        String name = item.getType().name();
        return "TOTEM_OF_UNDYING".equals(name) || "TOTEM".equals(name);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByPlayer(EntityDamageByEntityEvent event) {
        if (event.getEntity() instanceof Player) {
            return;
        }
        Player attacker = resolvePlayerAttacker(event.getDamager());
        if (attacker == null) {
            return;
        }
        Arena arena = plugin.getArenaManager().getArenaAt(event.getEntity().getLocation());
        if (arena == null) {
            return;
        }
        Duel duel = plugin.getDuelManager().getDuel(attacker);
        if (duel == null || !duel.isActive() || duel.isEnding() || !duel.getArena().getName().equals(arena.getName())) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ death / respawn

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel == null) {
            return;
        }
        // Never drop or steal anything from a duel: both kits and own inventories are restored afterwards.
        try {
            event.getDrops().clear();
        } catch (Throwable ignored) {
        }
        try {
            event.setDroppedExp(0);
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.setDeathMessage(null);
        } catch (Throwable ignored) {
        }
        plugin.getDuelManager().handleDeath(player);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Location override = plugin.getDuelManager().getRespawnOverride(event.getPlayer().getUniqueId());
        if (override != null && override.getWorld() != null) {
            event.setRespawnLocation(override);
        }
    }

    // ------------------------------------------------------------------ connection

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        boundaryMessageAt.remove(player.getUniqueId());
        try {
            InventoryHolder holder = player.getOpenInventory().getTopInventory().getHolder();
            if (holder instanceof KitEditorMenu) {
                ((KitEditorMenu) holder).restoreOriginalInventory();
            }
        } catch (Throwable ignored) {
        }
        plugin.getDuelManager().handleQuit(player);
        plugin.getRequestManager().removeAllFor(player.getUniqueId());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getDuelManager().handleJoin(event.getPlayer());
    }

    // ------------------------------------------------------------------ items / interactions

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        InventoryHolder holder = null;
        try {
            holder = player.getOpenInventory().getTopInventory().getHolder();
        } catch (Throwable ignored) {
        }
        if (holder instanceof KitEditorMenu) {
            event.setCancelled(true);
            return;
        }
        if (plugin.getDuelManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel != null && !duel.isActive()) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        if (plugin.getDuelManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel != null && !duel.isActive()) {
            event.setCancelled(true);
            return;
        }
        if (duel == null && plugin.getArenaManager().getArenaAt(player.getLocation()) != null
                && !player.hasPermission("activeduels.admin")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFood(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        Player player = (Player) event.getEntity();
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel != null && !duel.isActive()) {
            event.setCancelled(true);
        } else if (duel == null && plugin.getArenaManager().getArenaAt(player.getLocation()) != null
                && !player.hasPermission("activeduels.admin")) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        if (plugin.getArenaManager().isWand(event.getItem())) {
            return; // handled by ArenaListener
        }
        if (plugin.getDuelManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel != null && !duel.isActive()) {
            event.setCancelled(true);
            return;
        }
        if (duel != null && duel.isActive()) {
            return; // active fighters may use buttons, chests, etc. inside their arena
        }
        org.bukkit.Location location = player.getLocation();
        Arena arena = plugin.getArenaManager().getArenaAt(location);
        if (arena != null) {
            boolean runningDuel = plugin.getDuelManager().getDuelAt(arena) != null;
            if (runningDuel || !player.hasPermission("activeduels.admin")) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player player = event.getPlayer();
        if (plugin.getArenaManager().isWand(player.getInventory().getItemInMainHand())
                || plugin.getArenaManager().isWand(player.getInventory().getItemInOffHand())) {
            return;
        }
        if (plugin.getDuelManager().isSpectator(player.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        Duel duel = plugin.getDuelManager().getDuel(player);
        if (duel != null && !duel.isActive()) {
            event.setCancelled(true);
            return;
        }
        if (duel != null && duel.isActive()) {
            return;
        }
        Arena arena = plugin.getArenaManager().getArenaAt(player.getLocation());
        if (arena != null) {
            boolean runningDuel = plugin.getDuelManager().getDuelAt(arena) != null;
            if (runningDuel || !player.hasPermission("activeduels.admin")) {
                event.setCancelled(true);
            }
        }
    }
}
