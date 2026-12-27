package com.chiragwastaken.activeduels.listener;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.arena.Arena;
import com.chiragwastaken.activeduels.duel.Duel;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

import java.util.Iterator;
import java.util.List;

/** Wand, arena protection, block journal recording and explosion filtering. */
public final class ArenaListener implements Listener {
    private static final int MAX_JOURNAL = 50000;

    private final ActiveDuelsPlugin plugin;
    private final java.util.Map<java.util.UUID, Long> protectedMessageAt = new java.util.LinkedHashMap<java.util.UUID, Long>();

    public ArenaListener(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
    }

    /** Tells a fighter why a block outside the diggable circle (bedrock, rim, glass, wall) cannot be changed. */
    private void protectedMessage(Player player, Duel duel) {
        if (player == null || duel == null || !duel.isActive() || duel.isEnding()
                || !duel.isParticipant(player.getUniqueId())) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = protectedMessageAt.get(player.getUniqueId());
        if (last == null || now - last > 1500L) {
            protectedMessageAt.put(player.getUniqueId(), now);
            player.sendMessage(Messages.msg("duel.block-protected"));
        }
    }

    // ------------------------------------------------------------------ wand

    @EventHandler(priority = EventPriority.LOWEST)
    public void onWand(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (!plugin.getArenaManager().isWand(item)) {
            return;
        }
        Player player = event.getPlayer();
        if (!player.hasPermission("activeduels.admin")) {
            return;
        }
        Block clicked = event.getClickedBlock();
        if (clicked == null) {
            return;
        }
        if (event.getAction() == org.bukkit.event.block.Action.LEFT_CLICK_BLOCK) {
            plugin.getArenaManager().setPos1(player, clicked.getLocation());
            event.setCancelled(true);
            player.sendMessage(Messages.msg("arena.pos-set", "1", String.valueOf(clicked.getX()), String.valueOf(clicked.getY()), String.valueOf(clicked.getZ()), clicked.getWorld().getName()));
        } else if (event.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
            plugin.getArenaManager().setPos2(player, clicked.getLocation());
            event.setCancelled(true);
            player.sendMessage(Messages.msg("arena.pos-set", "2", String.valueOf(clicked.getX()), String.valueOf(clicked.getY()), String.valueOf(clicked.getZ()), clicked.getWorld().getName()));
        }
    }

    // ------------------------------------------------------------------ build protection + journal

    private boolean canFighterBuild(Player player, Duel duel, Arena arena, Location location) {
        return duel != null
                && duel.isActive()
                && !duel.isEnding()
                && duel.getArena().getName().equals(arena.getName())
                && duel.isParticipant(player.getUniqueId())
                && plugin.getSettings().allowBlockChanges
                && arena.isFightZoneBlock(location)
                && duel.getJournal().size() < MAX_JOURNAL;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Location location = block.getLocation();
        Arena arena = plugin.getArenaManager().getArenaAt(location);
        if (arena == null) {
            return;
        }
        Duel duel = plugin.getDuelManager().getDuelAt(arena);
        if (canFighterBuild(event.getPlayer(), duel, arena, location)) {
            duel.recordBlock(block.getState());
        } else if (canAdminEdit(event.getPlayer(), duel)) {
            // Owners may reshape an idle arena so they can /ad arena resave it afterwards.
        } else {
            event.setCancelled(true);
            if (duel != null && duel.isParticipant(event.getPlayer().getUniqueId()) && duel.getJournal().size() >= MAX_JOURNAL) {
                event.getPlayer().sendMessage(Messages.msg("duel.journal-full"));
            } else {
                protectedMessage(event.getPlayer(), duel);
            }
        }
    }

    /** Admins can edit an enabled arena whenever no duel is running in it. */
    private boolean canAdminEdit(Player player, Duel duel) {
        return player.hasPermission("activeduels.admin") && duel == null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Location location = event.getBlock().getLocation();
        Arena arena = plugin.getArenaManager().getArenaAt(location);
        if (arena == null) {
            return;
        }
        Duel duel = plugin.getDuelManager().getDuelAt(arena);
        if (canFighterBuild(event.getPlayer(), duel, arena, location)) {
            duel.recordBlock(event.getBlockReplacedState());
        } else if (canAdminEdit(event.getPlayer(), duel)) {
            // allowed
        } else {
            event.setCancelled(true);
            if (duel != null && duel.isParticipant(event.getPlayer().getUniqueId()) && duel.getJournal().size() >= MAX_JOURNAL) {
                event.getPlayer().sendMessage(Messages.msg("duel.journal-full"));
            } else {
                protectedMessage(event.getPlayer(), duel);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        Block target = event.getBlockClicked().getRelative(event.getBlockFace());
        Arena arena = plugin.getArenaManager().getArenaAt(target.getLocation());
        if (arena == null) {
            return;
        }
        Duel duel = plugin.getDuelManager().getDuelAt(arena);
        if (canFighterBuild(event.getPlayer(), duel, arena, target.getLocation())) {
            duel.recordBlock(target.getState());
        } else if (canAdminEdit(event.getPlayer(), duel)) {
            // allowed; liquid flow inside arenas is still blocked by onFlow
        } else {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent event) {
        Location location = event.getBlockClicked().getLocation();
        Arena arena = plugin.getArenaManager().getArenaAt(location);
        if (arena != null && !canAdminEdit(event.getPlayer(), plugin.getDuelManager().getDuelAt(arena))) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ explosions

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        filterExplosion(event.blockList(), event.getLocation());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        filterExplosion(event.blockList(), event.getBlock().getLocation());
    }

    private void filterExplosion(List<Block> blocks, Location center) {
        Arena centerArena = plugin.getArenaManager().getArenaAt(center);
        Duel sourceDuel = centerArena == null ? null : plugin.getDuelManager().getDuelAt(centerArena);
        Iterator<Block> iterator = blocks.iterator();
        while (iterator.hasNext()) {
            Block block = iterator.next();
            Location location = block.getLocation();
            Arena arena = plugin.getArenaManager().getArenaAt(location);
            if (centerArena != null) {
                // An explosion inside an arena may only affect the active fighting circle of that same arena.
                Duel duel = sourceDuel;
                boolean allowed = duel != null && duel.isActive() && !duel.isEnding()
                        && duel.getArena().getName().equals(centerArena.getName())
                        && plugin.getSettings().allowBlockChanges
                        && centerArena.isFightZoneBlock(location)
                        && duel.getJournal().size() < MAX_JOURNAL;
                if (allowed) {
                    duel.recordBlock(block.getState());
                } else {
                    iterator.remove();
                }
            } else if (arena != null) {
                // An explosion outside an arena must never break protected arena blocks.
                Duel duel = plugin.getDuelManager().getDuelAt(arena);
                if (duel != null && duel.isActive() && !duel.isEnding()
                        && plugin.getSettings().allowBlockChanges
                        && arena.isFightZoneBlock(location)
                        && duel.getJournal().size() < MAX_JOURNAL) {
                    duel.recordBlock(block.getState());
                } else {
                    iterator.remove();
                }
            }
        }
    }

    // ------------------------------------------------------------------ fire, fluids, pistons, entities

    private boolean inAnyArena(Location location) {
        return plugin.getArenaManager().getArenaAt(location) != null;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent event) {
        if (inAnyArena(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (inAnyArena(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent event) {
        if (inAnyArena(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        if (inAnyArena(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        if (inAnyArena(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFlow(BlockFromToEvent event) {
        if (inAnyArena(event.getBlock().getLocation()) || inAnyArena(event.getToBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityChange(EntityChangeBlockEvent event) {
        if (inAnyArena(event.getBlock().getLocation())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (pistonTouchesArena(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (pistonTouchesArena(event.getBlocks())) {
            event.setCancelled(true);
        }
    }

    private boolean pistonTouchesArena(List<Block> blocks) {
        if (blocks == null) {
            return false;
        }
        for (Block block : blocks) {
            if (inAnyArena(block.getLocation())) {
                return true;
            }
        }
        return false;
    }
}
