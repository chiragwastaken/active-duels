package com.chiragwastaken.activeduels.duel;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.arena.Arena;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.kit.KitChoice;
import com.chiragwastaken.activeduels.kit.KitManager;
import com.chiragwastaken.activeduels.kit.PremadeKit;
import com.chiragwastaken.activeduels.util.Chat;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.block.BlockState;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Runs duel lifecycle, spectators, rollback and rematch records. */
public final class DuelManager {
    private static final long REMATCH_WINDOW_MS = 5 * 60 * 1000L;

    private static final class PendingReturn {
        final Location location;
        final long at;

        PendingReturn(Location location, long at) {
            this.location = location;
            this.at = at;
        }
    }

    public static final class RematchRecord {
        public final UUID opponent;
        public final String opponentName;
        public final KitChoice choice;
        public final long createdAt;

        RematchRecord(UUID opponent, String opponentName, KitChoice choice, long createdAt) {
            this.opponent = opponent;
            this.opponentName = opponentName;
            this.choice = choice;
            this.createdAt = createdAt;
        }
    }

    private final ActiveDuelsPlugin plugin;
    private final LinkedHashMap<UUID, Duel> byPlayer = new LinkedHashMap<UUID, Duel>();
    private final LinkedHashMap<String, Duel> byArena = new LinkedHashMap<String, Duel>();
    private final LinkedHashMap<UUID, SpectatorSession> spectators = new LinkedHashMap<UUID, SpectatorSession>();
    private final LinkedHashMap<UUID, PendingReturn> pendingReturns = new LinkedHashMap<UUID, PendingReturn>();
    private final LinkedHashMap<UUID, RematchRecord> rematches = new LinkedHashMap<UUID, RematchRecord>();
    private final LinkedHashMap<UUID, Location> pendingRespawnLocations = new LinkedHashMap<UUID, Location>();
    private int nextId = 1;

    public DuelManager(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ lookups

    public boolean isFighter(UUID uuid) {
        Duel duel = byPlayer.get(uuid);
        return duel != null && !duel.isEnded();
    }

    public Duel getDuel(Player player) {
        return player == null ? null : getDuel(player.getUniqueId());
    }

    public Duel getDuel(UUID uuid) {
        Duel duel = byPlayer.get(uuid);
        return duel == null || duel.isEnded() ? null : duel;
    }

    public boolean hasDuelAt(Arena arena) {
        if (arena == null) {
            return false;
        }
        Duel duel = byArena.get(arena.getName().toLowerCase(Locale.ROOT));
        return duel != null && !duel.isEnded();
    }

    public Duel getDuelAt(Arena arena) {
        if (arena == null) {
            return null;
        }
        Duel duel = byArena.get(arena.getName().toLowerCase(Locale.ROOT));
        return duel == null || duel.isEnded() ? null : duel;
    }

    /** Active duel whose arena footprint contains this location. */
    public Duel getDuelAt(Location location) {
        Arena arena = plugin.getArenaManager().getArenaAt(location);
        return arena == null ? null : getDuelAt(arena);
    }

    public Collection<Duel> activeDuels() {
        LinkedHashSet<Duel> unique = new LinkedHashSet<Duel>(byPlayer.values());
        List<Duel> result = new ArrayList<Duel>();
        for (Duel duel : unique) {
            if (!duel.isEnded()) {
                result.add(duel);
            }
        }
        return result;
    }

    public int activeDuelCount() {
        return activeDuels().size();
    }

    public SpectatorSession getSpectatorSession(UUID uuid) {
        return spectators.get(uuid);
    }

    public boolean isSpectator(UUID uuid) {
        return spectators.containsKey(uuid);
    }

    public Location getRespawnOverride(UUID uuid) {
        return pendingRespawnLocations.get(uuid);
    }

    // ------------------------------------------------------------------ starting

    /**
     * Starts a duel. Returns null on success, or a coloured error message for the caller to show.
     * The caller is responsible for telling both players about success/failure.
     */
    public String startDuel(Player p1, Player p2, KitChoice choice, Arena arena) {
        if (p1 == null || p2 == null) {
            return Messages.raw("general.player-not-found", "?");
        }
        if (p1.getUniqueId().equals(p2.getUniqueId())) {
            return Messages.raw("duel.self");
        }
        if (plugin.getUpdateManager() != null && plugin.getUpdateManager().isRestartPending()) {
            return Messages.raw("update.restart-soon");
        }
        if (!p1.isOnline()) {
            return Messages.raw("general.player-not-found", p1.getName());
        }
        if (!p2.isOnline()) {
            return Messages.raw("general.player-not-found", p2.getName());
        }
        if (isFighter(p1.getUniqueId())) {
            return Messages.raw("duel.in-duel");
        }
        if (isFighter(p2.getUniqueId())) {
            return Messages.raw("duel.target-in-duel", p2.getName());
        }
        if (Compat.isDead(p1) || Compat.isDead(p2)) {
            return Messages.raw("duel.target-busy", p2.getName());
        }
        if (arena == null || !arena.isEnabled() || arena.getWorld() == null || hasDuelAt(arena)) {
            return Messages.raw("duel.no-arena");
        }
        World world = arena.getWorld();
        Location spawn1 = arena.spawn1Location();
        Location spawn2 = arena.spawn2Location();
        if (world == null || spawn1 == null || spawn2 == null) {
            return Messages.raw("duel.no-arena");
        }
        KitChoice resolvedChoice = choice == null ? KitChoice.ownInventory() : choice;
        List<ItemStack> kit = null;
        KitManager kitManager = plugin.getKitManager();
        switch (resolvedChoice.getMode()) {
            case PREMADE: {
                PremadeKit premade = kitManager.getPremade(resolvedChoice.getKitId());
                if (premade == null) {
                    return Messages.raw("duel.kit-unavailable");
                }
                kit = kitManager.buildPremadeItems(premade, resolvedChoice.isEnchanted());
                break;
            }
            case CUSTOM_KIT: {
                CustomKit custom = kitManager.getCustomKit(p1.getUniqueId(), resolvedChoice.getKitId());
                if (custom == null) {
                    return Messages.raw("duel.kit-unavailable");
                }
                kit = custom.getItems();
                break;
            }
            case OWN_INVENTORY:
            default:
                kit = null;
                break;
        }

        // If either player was watching another duel, return them before taking their snapshot.
        stopSpectating(p1, true, false);
        stopSpectating(p2, true, false);

        PlayerSnapshot snapshot1 = new PlayerSnapshot(p1);
        PlayerSnapshot snapshot2 = new PlayerSnapshot(p2);
        String id = "duel-" + (nextId++);
        Duel duel = new Duel(id, arena, p1.getUniqueId(), p1.getName(), snapshot1,
                p2.getUniqueId(), p2.getName(), snapshot2, resolvedChoice);
        byPlayer.put(p1.getUniqueId(), duel);
        byPlayer.put(p2.getUniqueId(), duel);
        byArena.put(arena.getName().toLowerCase(Locale.ROOT), duel);
        plugin.getLifestealHook().onDuelStart(duel);
        plugin.getRequestManager().removeAllFor(p1.getUniqueId());
        plugin.getRequestManager().removeAllFor(p2.getUniqueId());

        duel.setCountdown(plugin.getSettings().countdownSeconds);
        duel.setTotalSeconds(plugin.getSettings().duelTimeLimitSeconds);
        duel.setSecondsLeft(plugin.getSettings().duelTimeLimitSeconds);
        createBossBar(duel);

        prepareParticipant(p1, spawn1, kit, resolvedChoice.appliesKit());
        prepareParticipant(p2, spawn2, kit, resolvedChoice.appliesKit());

        final Duel running = duel;
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            @Override
            public void run() {
                tick(running);
            }
        }, 0L, 20L);
        duel.setTask(task);

        // Announce the duel with a clickable spectator button.
        if (plugin.getSettings().announceDuels) {
            String kitDescription = plugin.getRequestManager().describeChoice(p1.getUniqueId(), resolvedChoice);
            String line = Messages.raw("duel-result.start-broadcast", p1.getName(), p2.getName(), kitDescription);
            String label = Messages.raw("duel-result.spectate-button");
            String hover = Messages.raw("duel-result.spectate-hover");
            String command = "/duels spectate " + p1.getName();
            for (Player online : Bukkit.getOnlinePlayers()) {
                Chat.button(online, line, label, command, hover, command);
            }
        }
        return null;
    }

    private void prepareParticipant(Player player, Location spawn, List<ItemStack> kit, boolean applyKit) {
        try {
            player.closeInventory();
        } catch (Throwable ignored) {
        }
        try {
            player.setGameMode(GameMode.SURVIVAL);
        } catch (Throwable ignored) {
        }
        try {
            player.setAllowFlight(false);
            player.setFlying(false);
        } catch (Throwable ignored) {
        }
        clearEffects(player);
        player.teleport(spawn);
        if (applyKit) {
            KitManager.applyItems(player, kit);
        }
        try {
            player.setHealth(20.0D);
            player.setFoodLevel(20);
            player.setSaturation(5.0F);
            player.setExhaustion(0.0F);
            player.setFireTicks(0);
            player.setFallDistance(0.0F);
            player.setVelocity(new Vector(0, 0, 0));
            player.setLevel(0);
            player.setExp(0.0F);
            // Walk speed is intentionally NOT changed here. On 1.16+ Spigot's setWalkSpeed(0.1F)
            // actually sets the movement-speed attribute to 0.05 (half of vanilla), which made fighters
            // feel sluggish for the whole duel. The countdown freeze is enforced by cancelling moves.
        } catch (Throwable ignored) {
        }
        player.updateInventory();
    }

    public static void clearEffects(Player player) {
        try {
            for (PotionEffect effect : new ArrayList<PotionEffect>(player.getActivePotionEffects())) {
                player.removePotionEffect(effect.getType());
            }
        } catch (Throwable ignored) {
        }
    }

    private void createBossBar(Duel duel) {
        if (!plugin.getSettings().bossBar) {
            return;
        }
        try {
            BossBar bar = Bukkit.createBossBar(Messages.raw("duel-result.bossbar-countdown",
                    String.valueOf(duel.getCountdown()), duel.getName1(), duel.getName2()), BarColor.YELLOW, BarStyle.SOLID);
            Player p1 = Bukkit.getPlayer(duel.getPlayer1());
            Player p2 = Bukkit.getPlayer(duel.getPlayer2());
            if (p1 != null) {
                bar.addPlayer(p1);
            }
            if (p2 != null) {
                bar.addPlayer(p2);
            }
            bar.setProgress(1.0D);
            duel.setBossBar(bar);
        } catch (Throwable ex) {
            plugin.getLogger().warning("Boss bar unavailable: " + ex.getMessage());
            duel.setBossBar(null);
        }
    }

    // ------------------------------------------------------------------ ticking

    private void tick(Duel duel) {
        if (duel.isEnded() || duel.isEnding()) {
            return;
        }
        if (duel.isCountdown()) {
            if (duel.getCountdown() > 0) {
                showCountdown(duel);
                duel.setCountdown(duel.getCountdown() - 1);
            } else {
                beginActive(duel);
            }
            return;
        }
        if (duel.isActive()) {
            Player p1 = Bukkit.getPlayer(duel.getPlayer1());
            Player p2 = Bukkit.getPlayer(duel.getPlayer2());
            if (p1 == null || p2 == null) {
                UUID winner = p1 == null ? duel.getPlayer2() : duel.getPlayer1();
                finishDuel(duel, winner, "disconnected", false);
                return;
            }
            int left = duel.getSecondsLeft() - 1;
            duel.setSecondsLeft(left);
            if (left <= 0) {
                double h1 = p1.getHealth();
                double h2 = p2.getHealth();
                if (Math.abs(h1 - h2) < 0.01D) {
                    finishDuel(duel, null, "draw", false);
                } else {
                    finishDuel(duel, h1 > h2 ? duel.getPlayer1() : duel.getPlayer2(), "time", false);
                }
                return;
            }
            updateActiveBar(duel);
        }
    }

    private void showCountdown(Duel duel) {
        int count = duel.getCountdown();
        int total = Math.max(1, plugin.getSettings().countdownSeconds);
        Player p1 = Bukkit.getPlayer(duel.getPlayer1());
        Player p2 = Bukkit.getPlayer(duel.getPlayer2());
        String title = Messages.raw("duel-result.countdown-title", String.valueOf(count));
        String subtitle = Messages.raw("duel-result.countdown-subtitle", duel.getName1(), duel.getName2());
        float pitch = 0.8F + (total - count) * 0.15F;
        if (p1 != null) {
            Compat.title(p1, title, subtitle, 2, 18, 4);
            Compat.sound(p1, "block.note_block.pling", 0.9F, pitch);
        }
        if (p2 != null) {
            Compat.title(p2, title, subtitle, 2, 18, 4);
            Compat.sound(p2, "block.note_block.pling", 0.9F, pitch);
        }
        BossBar bar = duel.getBossBar();
        if (bar != null) {
            bar.setTitle(Messages.raw("duel-result.bossbar-countdown", String.valueOf(count), duel.getName1(), duel.getName2()));
            bar.setColor(BarColor.YELLOW);
            bar.setProgress(Math.max(0.0D, Math.min(1.0D, (double) count / (double) total)));
        }
    }

    private void beginActive(Duel duel) {
        if (duel.isEnded() || duel.isEnding()) {
            return;
        }
        duel.setState(Duel.State.ACTIVE);
        duel.setStartedAt(System.currentTimeMillis());
        duel.setSecondsLeft(plugin.getSettings().duelTimeLimitSeconds);
        duel.setTotalSeconds(plugin.getSettings().duelTimeLimitSeconds);
        Player p1 = Bukkit.getPlayer(duel.getPlayer1());
        Player p2 = Bukkit.getPlayer(duel.getPlayer2());
        if (p1 == null || p2 == null) {
            finishDuel(duel, p1 == null ? duel.getPlayer2() : duel.getPlayer1(), "disconnected", false);
            return;
        }
        for (Player player : new Player[]{p1, p2}) {
            try {
                player.setFireTicks(0);
                player.setFallDistance(0.0F);
            } catch (Throwable ignored) {
            }
            Compat.title(player, Messages.raw("duel-result.fight-title"),
                    Messages.raw("duel-result.fight-subtitle", duel.getName1(), duel.getName2()), 2, 14, 6);
            Compat.sound(player, "entity.ender_dragon.growl", 0.55F, 1.35F);
        }
        updateActiveBar(duel);
    }

    private void updateActiveBar(Duel duel) {
        BossBar bar = duel.getBossBar();
        if (bar == null) {
            return;
        }
        int total = Math.max(1, duel.getTotalSeconds());
        double progress = Math.max(0.0D, Math.min(1.0D, (double) duel.getSecondsLeft() / (double) total));
        bar.setTitle(Messages.raw("duel-result.bossbar-active", duel.getName1(), duel.getName2(),
                com.chiragwastaken.activeduels.util.Text.formatTime(duel.getSecondsLeft())));
        bar.setColor(BarColor.RED);
        bar.setProgress(progress);
    }

    // ------------------------------------------------------------------ ending

    /** Called from PlayerDeathEvent. Schedules the actual finish one tick later so the death event can complete. */
    public void handleDeath(final Player victim) {
        final Duel duel = getDuel(victim);
        if (duel == null || duel.isEnded() || duel.isEnding()) {
            return;
        }
        duel.setEnding(true);
        final UUID winner = duel.opponentOf(victim.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                finishDuel(duel, winner, "defeated", false);
            }
        });
    }

    /**
     * Called when a fighter takes a lethal hit while duel deaths must not count for lifesteal.
     * The hit is cancelled (so no real death occurs and no lifesteal plugin reacts) and the duel
     * finishes as a knockout on the next tick, exactly like a normal defeat.
     */
    public void handleLethalDamage(final Player victim) {
        final Duel duel = getDuel(victim);
        if (duel == null || duel.isEnded() || duel.isEnding()) {
            return;
        }
        duel.setEnding(true);
        final UUID winner = duel.opponentOf(victim.getUniqueId());
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                finishDuel(duel, winner, "defeated", false);
            }
        });
    }

    public void handleForfeit(Player player) {
        Duel duel = getDuel(player);
        if (duel == null) {
            player.sendMessage(Messages.msg("general.not-in-duel"));
            return;
        }
        if (duel.isEnding() || duel.isEnded()) {
            return;
        }
        duel.setEnding(true);
        finishDuel(duel, duel.opponentOf(player.getUniqueId()), "forfeit", false);
    }

    /**
     * Ends a duel, rolls back every recorded block change, restores spectators and fighters, updates stats,
     * broadcasts the result and stores rematch records.
     */
    public void finishDuel(Duel duel, UUID winner, String reason, boolean shutdown) {
        if (duel == null || duel.isEnded()) {
            return;
        }
        duel.setEnding(true);
        duel.setState(Duel.State.ENDED);
        BukkitTask task = duel.getTask();
        if (task != null) {
            try {
                task.cancel();
            } catch (Throwable ignored) {
            }
        }
        byPlayer.remove(duel.getPlayer1());
        byPlayer.remove(duel.getPlayer2());
        byArena.remove(duel.getArena().getName().toLowerCase(Locale.ROOT));
        removeBossBar(duel);

        rollback(duel);
        clearDroppedEntities(duel);
        plugin.getLifestealHook().onDuelFinished(duel);

        boolean draw = winner == null && !shutdown;
        if (!shutdown) {
            if (winner != null) {
                UUID loser = duel.opponentOf(winner);
                plugin.getStatsManager().recordWin(winner, duel.nameOf(winner));
                plugin.getStatsManager().recordLoss(loser, duel.nameOf(loser));
            } else {
                plugin.getStatsManager().recordDraw(duel.getPlayer1(), duel.getName1());
                plugin.getStatsManager().recordDraw(duel.getPlayer2(), duel.getName2());
            }
        }

        String kitDescription = plugin.getRequestManager().describeChoice(duel.getPlayer1(), duel.getChoice());
        String resultLine = null;
        if (!shutdown) {
            if (winner != null) {
                resultLine = Messages.raw("duel-result.broadcast-win", duel.nameOf(winner), duel.opponentNameOf(winner),
                        kitDescription, Messages.raw("duel-result.reason-" + reason));
            } else {
                resultLine = Messages.raw("duel-result.broadcast-draw", duel.getName1(), duel.getName2(), kitDescription);
            }
        }

        if (resultLine != null) {
            if (plugin.getSettings().announceDuels) {
                Bukkit.broadcastMessage(resultLine);
            } else {
                Player p1 = Bukkit.getPlayer(duel.getPlayer1());
                Player p2 = Bukkit.getPlayer(duel.getPlayer2());
                if (p1 != null) {
                    p1.sendMessage(resultLine);
                }
                if (p2 != null) {
                    p2.sendMessage(resultLine);
                }
                for (UUID spectatorId : duel.getSpectators()) {
                    Player spectator = Bukkit.getPlayer(spectatorId);
                    if (spectator != null) {
                        spectator.sendMessage(resultLine);
                    }
                }
            }
        }

        // Return spectators to where they came from.
        for (UUID spectatorId : new ArrayList<UUID>(duel.getSpectators())) {
            stopSpectatingInternal(spectatorId, true, false);
        }
        duel.getSpectators().clear();

        restoreFighter(duel, duel.getPlayer1(), winner, shutdown, draw, kitDescription);
        restoreFighter(duel, duel.getPlayer2(), winner, shutdown, draw, kitDescription);

        if (!shutdown && duel.getChoice().getMode() != KitChoice.Mode.CUSTOM_KIT) {
            long now = System.currentTimeMillis();
            rematches.put(duel.getPlayer1(), new RematchRecord(duel.getPlayer2(), duel.getName2(), duel.getChoice(), now));
            rematches.put(duel.getPlayer2(), new RematchRecord(duel.getPlayer1(), duel.getName1(), duel.getChoice(), now));
        }
        duel.getJournal().clear();
    }

    private void restoreFighter(Duel duel, UUID uuid, UUID winner, boolean shutdown, boolean draw, String kitDescription) {
        PlayerSnapshot snapshot = duel.snapshotOf(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (snapshot == null || player == null) {
            return;
        }
        if (Compat.isDead(player)) {
            pendingRespawnLocations.put(uuid, snapshot.getLocation());
            Compat.respawn(player);
            pendingRespawnLocations.remove(uuid);
        }
        // Unless the owner opted in to lifesteal applying on duel deaths, put the pre-duel max health
        // (and its modifiers) back for BOTH fighters: the loser keeps their hearts and the winner
        // does not steal one, even if a lifesteal plugin reacted to a real death (for example /kill).
        final boolean restoreMaxHealth = !plugin.getSettings().lifestealDuelDeaths;
        snapshot.restore(player, restoreMaxHealth);
        if (restoreMaxHealth && plugin.getLifestealHook().hasDetectedPlugin()) {
            final UUID targetId = uuid;
            final PlayerSnapshot captured = snapshot;
            for (long delay : new long[]{2L, 8L}) {
                Bukkit.getScheduler().runTaskLater(plugin, new Runnable() {
                    @Override
                    public void run() {
                        Player online = Bukkit.getPlayer(targetId);
                        if (online != null && online.isOnline() && !Compat.isDead(online) && !isFighter(targetId)) {
                            captured.restoreMaxHealth(online);
                        }
                    }
                }, delay);
            }
        }
        if (shutdown) {
            player.sendMessage(Messages.msg("duel.shutdown"));
            return;
        }
        String opponentName = duel.opponentNameOf(uuid);
        boolean isWinner = winner != null && winner.equals(uuid);
        if (isWinner) {
            Compat.title(player, Messages.raw("duel-result.win-title"),
                    Messages.raw("duel-result.win-subtitle", opponentName), 5, 50, 12);
            Compat.sound(player, "entity.player.levelup", 0.8F, 1.2F);
            sendResultChat(player, Messages.msg("duel-result.win-chat", opponentName, kitDescription), opponentName, duel);
        } else if (draw) {
            Compat.title(player, Messages.raw("duel-result.draw-title"),
                    Messages.raw("duel-result.draw-subtitle"), 5, 50, 12);
            Compat.sound(player, "block.note_block.pling", 0.7F, 1.0F);
            sendResultChat(player, Messages.msg("duel-result.draw-chat", opponentName, kitDescription), opponentName, duel);
        } else {
            Compat.title(player, Messages.raw("duel-result.lose-title"),
                    Messages.raw("duel-result.lose-subtitle", opponentName), 5, 50, 12);
            Compat.sound(player, "block.anvil.land", 0.6F, 0.9F);
            sendResultChat(player, Messages.msg("duel-result.lose-chat", opponentName, kitDescription), opponentName, duel);
        }
    }

    private void sendResultChat(Player player, String line, String opponentName, Duel duel) {
        if (duel.getChoice().getMode() == KitChoice.Mode.CUSTOM_KIT) {
            player.sendMessage(line);
            return;
        }
        String command = "/duels rematch " + opponentName;
        Chat.button(player, line, Messages.raw("duel-result.rematch-button"), command,
                Messages.raw("duel-result.rematch-hover", opponentName), command);
    }

    private void removeBossBar(Duel duel) {
        BossBar bar = duel.getBossBar();
        if (bar == null) {
            return;
        }
        try {
            bar.removeAll();
        } catch (Throwable ignored) {
        }
        duel.setBossBar(null);
    }

    private void removeFromBossBar(Duel duel, Player player) {
        BossBar bar = duel.getBossBar();
        if (bar != null && player != null) {
            try {
                bar.removePlayer(player);
            } catch (Throwable ignored) {
            }
        }
    }

    private void rollback(Duel duel) {
        while (!duel.getJournal().isEmpty()) {
            BlockState state = duel.getJournal().pollLast();
            if (state == null) {
                continue;
            }
            try {
                state.update(true, false);
            } catch (Throwable ignored) {
            }
        }
    }

    private void clearDroppedEntities(Duel duel) {
        World world = duel.getArena().getWorld();
        if (world == null) {
            return;
        }
        Arena arena = duel.getArena();
        for (Entity entity : new ArrayList<Entity>(world.getEntities())) {
            if (!(entity instanceof Item) && !(entity instanceof Projectile) && !(entity instanceof ExperienceOrb)) {
                continue;
            }
            Location loc = entity.getLocation();
            if (arena.distanceXZ(loc) <= arena.getFightRadius() + 1.5D
                    && loc.getY() >= arena.getBreakMinY() - 1.0D && loc.getY() <= arena.getBuildMaxY() + 8.0D) {
                try {
                    entity.remove();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    // ------------------------------------------------------------------ quitting / joining

    public void handleQuit(Player player) {
        UUID uuid = player.getUniqueId();

        SpectatorSession session = spectators.get(uuid);
        if (session != null) {
            Duel watched = session.getDuel();
            watched.getSpectators().remove(uuid);
            removeFromBossBar(watched, player);
            spectators.remove(uuid);
            pendingReturns.put(uuid, new PendingReturn(session.getOriginalLocation(), System.currentTimeMillis()));
        }

        Duel duel = byPlayer.get(uuid);
        if (duel == null || duel.isEnded()) {
            return;
        }
        PlayerSnapshot snapshot = duel.snapshotOf(uuid);
        if (snapshot != null) {
            // Put the player's real inventory/location back before the server writes player data on quit.
            try {
                if (Compat.isDead(player)) {
                    Compat.respawn(player);
                }
                snapshot.restore(player, !plugin.getSettings().lifestealDuelDeaths);
            } catch (Throwable ignored) {
            }
        }
        if (!duel.isEnding()) {
            duel.setEnding(true);
            finishDuel(duel, duel.opponentOf(uuid), "disconnected", false);
        }
    }

    public void handleJoin(final Player player) {
        final PendingReturn pending = pendingReturns.remove(player.getUniqueId());
        if (pending == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                Player online = Bukkit.getPlayer(player.getUniqueId());
                if (online == null || pending.location.getWorld() == null) {
                    return;
                }
                online.teleport(pending.location);
                online.sendMessage(Messages.msg("duel.spectate-returned"));
            }
        });
    }

    // ------------------------------------------------------------------ spectators

    public boolean startSpectating(Player player, Duel duel) {
        if (player == null || duel == null || duel.isEnded()) {
            return false;
        }
        if (duel.isParticipant(player.getUniqueId())) {
            player.sendMessage(Messages.msg("duel.cannot-spectate-self"));
            return false;
        }
        if (isFighter(player.getUniqueId())) {
            player.sendMessage(Messages.msg("duel.in-duel-action"));
            return false;
        }
        SpectatorSession existing = spectators.get(player.getUniqueId());
        if (existing != null) {
            if (existing.getDuel() == duel) {
                tellSpectator(player, existing.getDuel());
                return true;
            }
            stopSpectating(player, true, false);
        }
        Arena arena = duel.getArena();
        Location target = arena.spectatorSpawnLocation();
        if (target == null) {
            return false;
        }
        SpectatorSession session = new SpectatorSession(duel, player.getLocation(), target);
        spectators.put(player.getUniqueId(), session);
        duel.getSpectators().add(player.getUniqueId());
        BossBar bar = duel.getBossBar();
        if (bar != null) {
            try {
                bar.addPlayer(player);
            } catch (Throwable ignored) {
            }
        }
        player.teleport(target);
        tellSpectator(player, duel);
        return true;
    }

    private void tellSpectator(Player player, Duel duel) {
        player.sendMessage(Messages.msg("duel.spectate-started", duel.getName1(), duel.getName2()));
        Compat.sound(player, "entity.experience_orb.pickup", 0.6F, 1.2F);
    }

    public boolean stopSpectating(Player player, boolean teleportBack, boolean announce) {
        if (player == null) {
            return false;
        }
        boolean removed = stopSpectatingInternal(player.getUniqueId(), teleportBack, announce);
        if (removed && announce) {
            player.sendMessage(Messages.msg("duel.spectate-stop"));
        }
        return removed;
    }

    private boolean stopSpectatingInternal(UUID uuid, boolean teleportBack, boolean announce) {
        SpectatorSession session = spectators.remove(uuid);
        if (session == null) {
            return false;
        }
        Duel duel = session.getDuel();
        duel.getSpectators().remove(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            removeFromBossBar(duel, player);
        }
        if (player == null) {
            pendingReturns.put(uuid, new PendingReturn(session.getOriginalLocation(), System.currentTimeMillis()));
            return true;
        }
        if (teleportBack) {
            Location back = session.getOriginalLocation();
            if (back.getWorld() != null) {
                player.teleport(back);
            }
        }
        if (announce) {
            player.sendMessage(Messages.msg("duel.spectate-stop"));
        }
        return true;
    }

    /** Called from PlayerMoveEvent for registered spectators: keeps them outside the red glass. */
    public void handleSpectatorMove(Player player, Location to, PlayerMoveEvent event) {
        SpectatorSession session = spectators.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        Duel duel = session.getDuel();
        if (duel.isEnded()) {
            stopSpectatingInternal(player.getUniqueId(), true, false);
            return;
        }
        Arena arena = duel.getArena();
        if (to == null || to.getWorld() == null || !arena.getWorldName().equals(to.getWorld().getName())) {
            return;
        }
        double dist = arena.distanceXZ(to);
        if (dist > arena.getSpectateRadius() + 2.0D || to.getY() < arena.getCenterY() - 2.0D) {
            return;
        }
        if (dist < arena.spectatorInnerLimit()) {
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
            return;
        }
        if (dist <= arena.getSpectateRadius() + 0.25D) {
            session.setLastSafe(to);
        }
    }

    // ------------------------------------------------------------------ rematches

    public void sendRematch(Player player, String opponentName) {
        RematchRecord record = rematches.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (record == null || now - record.createdAt > REMATCH_WINDOW_MS
                || (opponentName != null && !record.opponentName.equalsIgnoreCase(opponentName))) {
            player.sendMessage(Messages.msg("duel.expired-rematch"));
            return;
        }
        Player opponent = Bukkit.getPlayer(record.opponent);
        if (opponent == null) {
            player.sendMessage(Messages.msg("general.player-not-found", record.opponentName));
            return;
        }
        plugin.getRequestManager().sendRequest(player, opponent, record.choice);
    }

    // ------------------------------------------------------------------ shutdown

    /** Ends everything safely when the plugin is disabled. No stats are recorded for interrupted duels. */
    public void shutdown() {
        LinkedHashSet<Duel> duels = new LinkedHashSet<Duel>(byPlayer.values());
        for (Duel duel : duels) {
            if (!duel.isEnded()) {
                finishDuel(duel, null, "shutdown", true);
            }
        }
        for (UUID uuid : new ArrayList<UUID>(spectators.keySet())) {
            stopSpectatingInternal(uuid, true, false);
        }
        spectators.clear();
        pendingReturns.clear();
        rematches.clear();
        byPlayer.clear();
        byArena.clear();
    }
}
