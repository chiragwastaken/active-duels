package com.chiragwastaken.activeduels.command;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.arena.Arena;
import com.chiragwastaken.activeduels.duel.Duel;
import com.chiragwastaken.activeduels.duel.DuelRequest;
import com.chiragwastaken.activeduels.duel.StatsManager;
import com.chiragwastaken.activeduels.gui.HubMenu;
import com.chiragwastaken.activeduels.gui.KitEditorMenu;
import com.chiragwastaken.activeduels.gui.KitSelectMenu;
import com.chiragwastaken.activeduels.gui.LeaderboardMenu;
import com.chiragwastaken.activeduels.gui.MyKitsMenu;
import com.chiragwastaken.activeduels.gui.RequestsMenu;
import com.chiragwastaken.activeduels.gui.SpectateMenu;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.kit.KitManager;
import com.chiragwastaken.activeduels.kit.PremadeKit;
import com.chiragwastaken.activeduels.update.UpdateManager;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Settings;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.logging.Level;

/** /duels (alias /ad) command: players, requests, kits, stats, arena tools and admin kit tools. */
public final class DuelsCommand implements CommandExecutor, TabCompleter {
    private static final Set<String> RESERVED = new LinkedHashSet<String>(Arrays.asList(
            "help", "accept", "deny", "decline", "cancel", "requests", "spectate", "leave", "forfeit",
            "stats", "top", "leaderboard", "rematch", "kit", "kits", "arena", "kitadmin", "premade",
            "admin", "reload", "integrations", "hooks", "update"
    ));

    private final ActiveDuelsPlugin plugin;

    public DuelsCommand(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        try {
            return dispatch(sender, args);
        } catch (Throwable ex) {
            plugin.getLogger().log(Level.SEVERE, "Error while running /" + label, ex);
            sender.sendMessage(Text.c("&cActiveDuels hit an internal error. Check the console for details."));
            return true;
        }
    }

    private boolean dispatch(CommandSender sender, String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player)) {
                sendHelp(sender);
                return true;
            }
            Player player = (Player) sender;
            if (!requireUse(player)) {
                return true;
            }
            if (plugin.getDuelManager().isFighter(player.getUniqueId())) {
                player.sendMessage(Messages.msg("duel.in-duel-action"));
                return true;
            }
            player.openInventory(new HubMenu(plugin, player).getInventory());
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help":
                sendHelp(sender);
                return true;
            case "accept":
                return cmdAccept(sender, args);
            case "deny":
            case "decline":
                return cmdDeny(sender, args);
            case "cancel":
                return cmdCancel(sender, args);
            case "requests":
                return cmdRequests(sender);
            case "spectate":
                return cmdSpectate(sender, args);
            case "leave":
                return cmdLeave(sender, false);
            case "forfeit":
                return cmdLeave(sender, true);
            case "stats":
                return cmdStats(sender, args);
            case "top":
            case "leaderboard":
                return cmdTop(sender);
            case "rematch":
                return cmdRematch(sender, args);
            case "kit":
            case "kits":
                return cmdKit(sender, args);
            case "kitadmin":
            case "premade":
                return cmdKitAdmin(sender, args);
            case "arena":
                return cmdArena(sender, args);
            case "admin":
                return cmdAdminHelp(sender);
            case "reload":
                return cmdReload(sender);
            case "integrations":
            case "hooks":
                return cmdIntegrations(sender);
            case "update":
                return cmdUpdate(sender, args);
            default:
                return cmdPlayer(sender, args[0]);
        }
    }

    // ------------------------------------------------------------------ player challenge

    private boolean cmdPlayer(CommandSender sender, String name) {
        Player viewer = requirePlayer(sender);
        if (viewer == null) {
            return true;
        }
        if (!requireUse(viewer)) {
            return true;
        }
        Player target = findOnline(name);
        if (target == null) {
            viewer.sendMessage(Messages.msg("general.player-not-found", name));
            return true;
        }
        if (target.getUniqueId().equals(viewer.getUniqueId())) {
            viewer.sendMessage(Messages.msg("duel.self"));
            return true;
        }
        if (plugin.getDuelManager().isFighter(viewer.getUniqueId())) {
            viewer.sendMessage(Messages.msg("duel.in-duel-action"));
            return true;
        }
        if (plugin.getDuelManager().isFighter(target.getUniqueId())) {
            viewer.sendMessage(Messages.msg("duel.target-in-duel", target.getName()));
            return true;
        }
        viewer.openInventory(new KitSelectMenu(plugin, viewer, target).getInventory());
        return true;
    }

    // ------------------------------------------------------------------ requests

    private boolean cmdAccept(CommandSender sender, String[] args) {
        Player target = requirePlayer(sender);
        if (target == null) {
            return true;
        }
        if (!requireUse(target)) {
            return true;
        }
        if (args.length >= 2) {
            String error = plugin.getRequestManager().accept(target, args[1]);
            if (error != null) {
                target.sendMessage(Messages.msg(error, args[1]));
            }
            return true;
        }
        List<DuelRequest> incoming = plugin.getRequestManager().incoming(target);
        if (incoming.isEmpty()) {
            target.sendMessage(Messages.msg("duel.request-none"));
            return true;
        }
        if (incoming.size() > 1) {
            target.sendMessage(Messages.msg("duel.request-multiple", names(incoming)));
            return true;
        }
        String error = plugin.getRequestManager().accept(target, incoming.get(0).getSenderName());
        if (error != null) {
            target.sendMessage(Messages.msg(error, incoming.get(0).getSenderName()));
        }
        return true;
    }

    private boolean cmdDeny(CommandSender sender, String[] args) {
        Player target = requirePlayer(sender);
        if (target == null) {
            return true;
        }
        if (args.length >= 2) {
            if (!plugin.getRequestManager().deny(target, args[1])) {
                target.sendMessage(Messages.msg("duel.request-none-from", args[1]));
            }
            return true;
        }
        List<DuelRequest> incoming = plugin.getRequestManager().incoming(target);
        if (incoming.isEmpty()) {
            target.sendMessage(Messages.msg("duel.request-none"));
            return true;
        }
        if (incoming.size() > 1) {
            target.sendMessage(Messages.msg("duel.request-multiple", names(incoming)));
            return true;
        }
        plugin.getRequestManager().deny(target, incoming.get(0).getSenderName());
        return true;
    }

    private boolean cmdCancel(CommandSender sender, String[] args) {
        Player target = requirePlayer(sender);
        if (target == null) {
            return true;
        }
        if (args.length >= 2) {
            if (!plugin.getRequestManager().cancel(target, args[1])) {
                target.sendMessage(Messages.msg("duel.request-none-from", args[1]));
            }
            return true;
        }
        int cancelled = plugin.getRequestManager().cancelAll(target);
        if (cancelled == 0) {
            target.sendMessage(Messages.msg("duel.request-none"));
        } else {
            target.sendMessage(Messages.msg("duel.requests-cancelled", String.valueOf(cancelled)));
        }
        return true;
    }

    private String names(List<DuelRequest> requests) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < requests.size(); i++) {
            if (i > 0) {
                builder.append("&7, &f");
            }
            builder.append(requests.get(i).getSenderName());
        }
        return builder.toString();
    }

    private boolean cmdRequests(CommandSender sender) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }
        if (!requireUse(player)) {
            return true;
        }
        player.openInventory(new RequestsMenu(plugin, player).getInventory());
        return true;
    }

    // ------------------------------------------------------------------ spectating / leaving

    private boolean cmdSpectate(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }
        if (!player.hasPermission("activeduels.spectate")) {
            player.sendMessage(Messages.msg("general.no-permission"));
            return true;
        }
        if (args.length < 2) {
            player.openInventory(new SpectateMenu(plugin, player).getInventory());
            return true;
        }
        Duel duel = findDuelByParticipant(args[1]);
        if (duel == null) {
            player.sendMessage(Messages.msg("duel.spectate-not-found", args[1]));
            return true;
        }
        if (plugin.getDuelManager().isFighter(player.getUniqueId())) {
            player.sendMessage(Messages.msg("duel.in-duel-action"));
            return true;
        }
        plugin.getDuelManager().startSpectating(player, duel);
        return true;
    }

    private Duel findDuelByParticipant(String name) {
        for (Duel duel : plugin.getDuelManager().activeDuels()) {
            if (duel.getName1().equalsIgnoreCase(name) || duel.getName2().equalsIgnoreCase(name)) {
                return duel;
            }
        }
        return null;
    }

    private boolean cmdLeave(CommandSender sender, boolean forfeitCommand) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }
        if (plugin.getDuelManager().isSpectator(player.getUniqueId())) {
            plugin.getDuelManager().stopSpectating(player, true, true);
            return true;
        }
        if (plugin.getDuelManager().isFighter(player.getUniqueId())) {
            plugin.getDuelManager().handleForfeit(player);
            return true;
        }
        player.sendMessage(Messages.msg(forfeitCommand ? "general.not-in-duel" : "duel.not-spectating-or-fighting"));
        return true;
    }

    // ------------------------------------------------------------------ stats / leaderboard / rematch

    private boolean cmdStats(CommandSender sender, String[] args) {
        String name;
        if (args.length >= 2) {
            name = args[1];
        } else if (sender instanceof Player) {
            name = sender.getName();
        } else {
            sender.sendMessage(Messages.msg("general.usage", "/ad stats <player>"));
            return true;
        }
        StatsManager.PlayerStats stats = null;
        Player online = findOnline(name);
        if (online != null) {
            stats = plugin.getStatsManager().get(online.getUniqueId(), online.getName());
        }
        if (stats == null) {
            stats = plugin.getStatsManager().findByName(name);
        }
        if (stats == null) {
            sender.sendMessage(Messages.msg("stats.none", name));
            return true;
        }
        sender.sendMessage(Messages.raw("stats.header", stats.name));
        sender.sendMessage(Messages.raw("stats.wins", String.valueOf(stats.wins)));
        sender.sendMessage(Messages.raw("stats.losses", String.valueOf(stats.losses)));
        sender.sendMessage(Messages.raw("stats.winrate", String.format(Locale.ROOT, "%.1f", stats.winRate())));
        sender.sendMessage(Messages.raw("stats.streak", String.valueOf(stats.streak)));
        sender.sendMessage(Messages.raw("stats.best", String.valueOf(stats.bestStreak)));
        return true;
    }

    private boolean cmdTop(CommandSender sender) {
        if (sender instanceof Player) {
            ((Player) sender).openInventory(new LeaderboardMenu(plugin, (Player) sender).getInventory());
            return true;
        }
        List<StatsManager.PlayerStats> top = plugin.getStatsManager().top(10);
        sender.sendMessage(Messages.raw("stats.top-header", String.valueOf(top.size())));
        int rank = 1;
        for (StatsManager.PlayerStats entry : top) {
            sender.sendMessage(Messages.raw("stats.top-entry", String.valueOf(rank++), entry.name,
                    String.valueOf(entry.wins), String.valueOf(entry.losses), String.valueOf(entry.streak)));
        }
        return true;
    }

    private boolean cmdRematch(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }
        if (!requireUse(player)) {
            return true;
        }
        plugin.getDuelManager().sendRematch(player, args.length >= 2 ? args[1] : null);
        return true;
    }

    // ------------------------------------------------------------------ personal kits

    private boolean cmdKit(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }
        if (!player.hasPermission("activeduels.kits")) {
            player.sendMessage(Messages.msg("general.no-permission"));
            return true;
        }
        if (args.length < 2) {
            player.openInventory(new MyKitsMenu(plugin, player, null, 0).getInventory());
            return true;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        KitManager kits = plugin.getKitManager();
        if ("list".equals(action)) {
            java.util.Map<String, CustomKit> map = kits.listCustomKits(player.getUniqueId());
            if (map.isEmpty()) {
                player.sendMessage(Messages.msg("kit.no-kits"));
                player.sendMessage(Messages.msg("kit.no-kits-hint"));
                return true;
            }
            player.sendMessage(Messages.raw("kit.list-header", String.valueOf(map.size())));
            for (CustomKit kit : map.values()) {
                player.sendMessage(Messages.raw("kit.list-entry", kit.getDisplayName(), String.valueOf(kit.itemCount())));
            }
            return true;
        }
        if ("create".equals(action)) {
            if (args.length < 3) {
                player.sendMessage(Messages.msg("general.usage", "/ad kit create <name>"));
                return true;
            }
            String rawName = args[2];
            if (!KitManager.isValidKitName(rawName)) {
                player.sendMessage(Messages.msg("kit.invalid-name"));
                return true;
            }
            String key = KitManager.normalizeKey(rawName);
            if (kits.getCustomKit(player.getUniqueId(), key) != null) {
                player.sendMessage(Messages.msg("kit.already-exists", rawName));
                return true;
            }
            if (kits.customKitCount(player.getUniqueId()) >= plugin.getSettings().customKitsPerPlayer) {
                player.sendMessage(Messages.msg("kit.limit-reached", String.valueOf(plugin.getSettings().customKitsPerPlayer)));
                return true;
            }
            if (KitManager.inventoryIsEmpty(player)) {
                player.sendMessage(Messages.msg("kit.current-empty"));
                return true;
            }
            List<ItemStack> items = KitManager.captureInventory(player);
            if (!kits.saveCustomKit(player.getUniqueId(), key, rawName, items)) {
                player.sendMessage(Messages.msg("kit.limit-reached", String.valueOf(plugin.getSettings().customKitsPerPlayer)));
                return true;
            }
            player.sendMessage(Messages.msg("kit.created", rawName));
            player.openInventory(new KitEditorMenu(plugin, player, key, rawName, null).getInventory());
            return true;
        }
        if ("edit".equals(action)) {
            if (args.length < 3) {
                player.sendMessage(Messages.msg("general.usage", "/ad kit edit <name>"));
                return true;
            }
            String rawName = args[2];
            if (!KitManager.isValidKitName(rawName)) {
                player.sendMessage(Messages.msg("kit.invalid-name"));
                return true;
            }
            String key = KitManager.normalizeKey(rawName);
            CustomKit existing = kits.getCustomKit(player.getUniqueId(), key);
            if (existing == null && kits.customKitCount(player.getUniqueId()) >= plugin.getSettings().customKitsPerPlayer) {
                player.sendMessage(Messages.msg("kit.limit-reached", String.valueOf(plugin.getSettings().customKitsPerPlayer)));
                return true;
            }
            String display = existing == null ? rawName : existing.getDisplayName();
            player.openInventory(new KitEditorMenu(plugin, player, key, display, null).getInventory());
            return true;
        }
        if ("delete".equals(action)) {
            if (args.length < 3) {
                player.sendMessage(Messages.msg("general.usage", "/ad kit delete <name>"));
                return true;
            }
            String key = KitManager.normalizeKey(args[2]);
            CustomKit existing = kits.getCustomKit(player.getUniqueId(), key);
            if (existing == null) {
                player.sendMessage(Messages.msg("kit.not-found", args[2]));
                return true;
            }
            kits.deleteCustomKit(player.getUniqueId(), key);
            player.sendMessage(Messages.msg("kit.deleted", existing.getDisplayName()));
            return true;
        }
        player.sendMessage(Messages.msg("general.usage", "/ad kit <list|create|edit|delete> [name]"));
        return true;
    }

    // ------------------------------------------------------------------ admin: help / reload

    private boolean cmdAdminHelp(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return true;
        }
        sender.sendMessage(Text.c("&8&m-----&r &cActiveDuels Admin &8&m-----"));
        sender.sendMessage(Text.c("&e/ad arena generate <name> &7- build a round arena where you stand"));
        sender.sendMessage(Text.c("&e/ad arena generate <name> <x> <y> <z> [wallHeight] &7- console build"));
        sender.sendMessage(Text.c("&e/ad arena wand &7- selection wand; &e/ad arena pos1 | pos2 &7- set corners"));
        sender.sendMessage(Text.c("&e/ad arena save <name> &7- save your selection/world build as an arena"));
        sender.sendMessage(Text.c("&e/ad arena setspawn <name> <1|2|spectator> &7- stand where the player should appear"));
        sender.sendMessage(Text.c("&e/ad arena setcenter <name> &7- stand on the floor centre to calibrate bounds"));
        sender.sendMessage(Text.c("&e/ad arena setradius <name> <fight> <spectate> [glass]"));
        sender.sendMessage(Text.c("&e/ad arena resave <name> &7- refresh the schematic after editing"));
        sender.sendMessage(Text.c("&e/ad arena paste <name> [x y z] &7- paste the saved schematic"));
        sender.sendMessage(Text.c("&e/ad arena list | info <name> | tp <name> | enable <name> | disable <name> | delete <name>"));
        sender.sendMessage(Text.c("&e/ad kitadmin list | preview <id> [true|false] | create <id> <name> | edit <id> | icon <id> | rename <id> <name> | describe <id> <text> | setinv <id> | delete <id>"));
        sender.sendMessage(Text.c("&e/ad integrations &7- show detected lifesteal plugins and whether duel deaths count for them"));
        sender.sendMessage(Text.c("&e/ad update [status|check|install] &7- check for / install ActiveDuels updates"));
        sender.sendMessage(Text.c("&7Premade kits are stored in kits.yml and can be edited in-game. Arena backups are .adschem files."));
        return true;
    }

    private boolean cmdIntegrations(CommandSender sender) {
        com.chiragwastaken.activeduels.hook.LifestealHook hook = plugin.getLifestealHook();
        sender.sendMessage(Messages.raw("integrations.header"));
        sender.sendMessage(Messages.raw(hook.isBlocking() ? "integrations.lifesteal-mode-blocked" : "integrations.lifesteal-mode-allowed"));
        List<String> plugins = hook.detectedPlugins();
        if (plugins.isEmpty()) {
            sender.sendMessage(Messages.raw("integrations.lifesteal-none"));
        } else {
            StringBuilder builder = new StringBuilder();
            for (String name : plugins) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(name);
            }
            sender.sendMessage(Messages.raw("integrations.lifesteal-found", builder.toString()));
        }
        sender.sendMessage(Text.c("&7Change this with &flifesteal.count-duel-deaths &7in &fconfig.yml&7, then &f/ad reload&7."));
        return true;
    }

    private boolean cmdUpdate(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return true;
        }
        final UpdateManager updates = plugin.getUpdateManager();
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "status";
        if ("status".equals(action)) {
            Settings settings = plugin.getSettings();
            sender.sendMessage(Messages.raw("update.header"));
            sender.sendMessage(Messages.raw("update.current", plugin.getDescription().getVersion()));
            if (settings.autoUpdateEnabled) {
                sender.sendMessage(Messages.raw("update.auto-enabled", settings.autoUpdateMode,
                        String.valueOf(settings.autoUpdateCheckIntervalMinutes)));
            } else {
                sender.sendMessage(Messages.raw("update.auto-disabled"));
            }
            String latest = updates.getLatestVersion();
            sender.sendMessage(Messages.raw("update.latest", latest == null ? Messages.raw("update.latest-unknown") : "v" + latest));
            long lastCheck = updates.getLastCheckAt();
            String lastCheckText = lastCheck <= 0L ? Messages.raw("update.never") : describeAge(System.currentTimeMillis() - lastCheck) + " ago";
            sender.sendMessage(Messages.raw("update.last-check", lastCheckText));
            UpdateManager.StagedUpdate staged = updates.getStagedUpdate();
            if (updates.isChecking()) {
                sender.sendMessage(Messages.raw("update.checking"));
            } else if (updates.isHelperLaunched()) {
                sender.sendMessage(Messages.raw("update.install-starting", staged == null ? "?" : staged.version));
            } else if (updates.isRestartPending()) {
                if (updates.getCountdownSeconds() >= 0 && staged != null) {
                    sender.sendMessage(Messages.raw("update.restarting-in", String.valueOf(updates.getCountdownSeconds()), staged.version));
                } else if (updates.isWaitingForDuel() && staged != null) {
                    sender.sendMessage(Messages.raw("update.waiting-duel", staged.version));
                } else if (updates.isWaitingForEmpty() && staged != null) {
                    sender.sendMessage(Messages.raw("update.waiting-empty", staged.version));
                } else if (staged != null) {
                    sender.sendMessage(Messages.raw("update.staged", staged.version));
                }
            } else if (staged != null) {
                if (settings.autoUpdateEnabled && "on-stop".equals(settings.autoUpdateMode)) {
                    sender.sendMessage(Messages.raw("update.staged-on-stop", staged.version));
                } else {
                    sender.sendMessage(Messages.raw("update.staged", staged.version));
                }
            } else if (updates.getLastError() != null) {
                sender.sendMessage(Messages.raw("update.status-error"));
            } else if (lastCheck <= 0L) {
                sender.sendMessage(Messages.raw("update.never-checked"));
            } else {
                sender.sendMessage(Messages.raw("update.up-to-date"));
            }
            String error = updates.getLastError();
            if (error != null) {
                sender.sendMessage(Messages.raw("update.last-error", error));
            }
            return true;
        }
        if ("check".equals(action)) {
            sender.sendMessage(Messages.msg("update.check-started"));
            updates.checkNow(new UpdateManager.CheckCallback() {
                @Override
                public void onResult(UpdateManager.CheckResult result) {
                    if ("busy".equals(result.status)) {
                        sender.sendMessage(Messages.msg("update.check-busy"));
                    } else if ("staged".equals(result.status) && result.update != null) {
                        sender.sendMessage(Messages.msg("update.check-staged", result.update.version));
                    } else if ("up-to-date".equals(result.status) || "unchanged".equals(result.status)) {
                        sender.sendMessage(Messages.msg("update.check-uptodate", plugin.getDescription().getVersion()));
                    } else {
                        sender.sendMessage(Messages.msg("update.check-error", result.message));
                    }
                }
            });
            return true;
        }
        if ("install".equals(action) || "apply".equals(action) || "now".equals(action)) {
            if (plugin.getDuelManager().activeDuelCount() > 0) {
                sender.sendMessage(Messages.msg("update.install-busy"));
                return true;
            }
            UpdateManager.StagedUpdate staged = updates.getStagedUpdate();
            if (staged != null && staged.file.isFile()) {
                startUpdateInstall(sender, staged);
                return true;
            }
            sender.sendMessage(Messages.msg("update.check-started"));
            updates.checkNow(new UpdateManager.CheckCallback() {
                @Override
                public void onResult(UpdateManager.CheckResult result) {
                    if ("staged".equals(result.status) && result.update != null) {
                        if (plugin.getDuelManager().activeDuelCount() > 0) {
                            sender.sendMessage(Messages.msg("update.install-busy"));
                            return;
                        }
                        startUpdateInstall(sender, result.update);
                    } else if ("busy".equals(result.status)) {
                        sender.sendMessage(Messages.msg("update.check-busy"));
                    } else if ("up-to-date".equals(result.status) || "unchanged".equals(result.status)) {
                        sender.sendMessage(Messages.msg("update.check-uptodate", plugin.getDescription().getVersion()));
                    } else {
                        sender.sendMessage(Messages.msg("update.check-error", result.message));
                    }
                }
            });
            return true;
        }
        sender.sendMessage(Messages.msg("update.usage"));
        return true;
    }

    private void startUpdateInstall(CommandSender sender, UpdateManager.StagedUpdate update) {
        Settings settings = plugin.getSettings();
        boolean relaunch = !("shutdown".equals(settings.autoUpdateMode) || "on-stop".equals(settings.autoUpdateMode));
        sender.sendMessage(Messages.msg(relaunch ? "update.install-restarting" : "update.install-starting", update.version));
        if (!plugin.getUpdateManager().installStagedNow(relaunch)) {
            String error = plugin.getUpdateManager().getLastError();
            sender.sendMessage(Messages.msg("update.check-error", error == null ? "installer failed" : error));
        }
    }

    private static String describeAge(long millis) {
        long seconds = Math.max(0L, millis / 1000L);
        if (seconds < 60L) {
            return seconds + "s";
        }
        long minutes = seconds / 60L;
        if (minutes < 60L) {
            return minutes + "m";
        }
        long hours = minutes / 60L;
        if (hours < 24L) {
            return hours + "h";
        }
        return (hours / 24L) + "d";
    }

    private boolean cmdReload(CommandSender sender) {
        if (!requireAdmin(sender)) {
            return true;
        }
        if (plugin.getDuelManager().activeDuelCount() > 0) {
            sender.sendMessage(Messages.msg("general.reload-busy"));
            return true;
        }
        plugin.reloadEverything();
        sender.sendMessage(Messages.msg("general.reloaded"));
        return true;
    }

    // ------------------------------------------------------------------ admin: premade kits

    private boolean cmdKitAdmin(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(Messages.msg("arena.kit-usage"));
            return true;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        KitManager kits = plugin.getKitManager();
        if ("list".equals(action)) {
            sender.sendMessage(Messages.raw("kitadmin.list-header", String.valueOf(kits.premadeIds().size())));
            for (PremadeKit kit : kits.premades()) {
                sender.sendMessage(Messages.raw("kitadmin.list-entry", kit.getId(), kit.getDisplayName(),
                        String.valueOf(KitManager.countItems(kit.getItems())), kit.getIcon().name()));
            }
            return true;
        }
        if ("preview".equals(action)) {
            if (args.length < 3) {
                sender.sendMessage(Messages.msg("arena.kit-usage"));
                return true;
            }
            String previewId = KitManager.normalizeKey(args[2]);
            PremadeKit preview = kits.getPremade(previewId);
            if (preview == null) {
                sender.sendMessage(Messages.msg("kit.premade-not-found", previewId));
                return true;
            }
            boolean enchanted = args.length >= 4 && Boolean.parseBoolean(args[3]);
            sender.sendMessage(Messages.raw("kitadmin.preview-header", previewId, String.valueOf(enchanted)));
            for (int slot = 0; slot < PremadeKit.SLOT_COUNT; slot++) {
                ItemStack base = preview.getItems().get(slot);
                if (Compat.isAir(base)) {
                    continue;
                }
                ItemStack shown = enchanted ? kits.enchantedCopy(base) : base;
                String summary = "&7(none)";
                if (enchanted) {
                    List<String> lines = kits.enchantmentSummary(shown);
                    if (!lines.isEmpty()) {
                        StringBuilder builder = new StringBuilder();
                        for (int i = 0; i < lines.size(); i++) {
                            if (i > 0) {
                                builder.append("&7, ");
                            }
                            builder.append(Text.strip(lines.get(i)));
                        }
                        summary = builder.toString();
                    }
                }
                sender.sendMessage(Messages.raw("kitadmin.preview-entry", slotLabel(slot), shown.getType().name(), summary));
            }
            return true;
        }
        if ("create".equals(action)) {
            if (args.length < 4) {
                sender.sendMessage(Messages.msg("arena.kit-usage"));
                return true;
            }
            String id = KitManager.normalizeKey(args[2]);
            if (!KitManager.isValidKitName(id)) {
                sender.sendMessage(Messages.msg("kit.invalid-name"));
                return true;
            }
            if (kits.getPremade(id) != null) {
                sender.sendMessage(Messages.msg("kit.premade-exists", id));
                return true;
            }
            String display = join(args, 3);
            kits.addPremade(id, display, Messages.raw("kit.description-placeholder"), Compat.material("chest", "chest", "stone"), KitManager.emptySlots());
            sender.sendMessage(Messages.msg("kit.premade-created", id));
            if (sender instanceof Player) {
                ((Player) sender).openInventory(new KitEditorMenu(plugin, (Player) sender, id).getInventory());
            }
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(Messages.msg("arena.kit-usage"));
            return true;
        }
        String id = KitManager.normalizeKey(args[2]);
        PremadeKit kit = kits.getPremade(id);
        if (kit == null) {
            sender.sendMessage(Messages.msg("kit.premade-not-found", id));
            return true;
        }
        if ("edit".equals(action)) {
            Player player = requirePlayer(sender);
            if (player != null) {
                player.openInventory(new KitEditorMenu(plugin, player, id).getInventory());
            }
            return true;
        }
        if ("icon".equals(action)) {
            Player player = requirePlayer(sender);
            if (player == null) {
                return true;
            }
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (Compat.isAir(hand) || plugin.getArenaManager().isWand(hand)) {
                player.sendMessage(Messages.msg("kit.icon-empty"));
                return true;
            }
            kit.setIcon(hand.getType());
            kits.updatePremade(kit);
            player.sendMessage(Messages.msg("kit.icon-set", id));
            return true;
        }
        if ("rename".equals(action)) {
            if (args.length < 4) {
                sender.sendMessage(Messages.msg("general.usage", "/ad kitadmin rename <id> <display name>"));
                return true;
            }
            kit.setDisplayName(join(args, 3));
            kits.updatePremade(kit);
            sender.sendMessage(Messages.msg("kit.renamed", id));
            return true;
        }
        if ("describe".equals(action)) {
            if (args.length < 4) {
                sender.sendMessage(Messages.msg("general.usage", "/ad kitadmin describe <id> <description>"));
                return true;
            }
            kit.setDescription(join(args, 3));
            kits.updatePremade(kit);
            sender.sendMessage(Messages.msg("kit.described", id));
            return true;
        }
        if ("setinv".equals(action)) {
            Player player = requirePlayer(sender);
            if (player == null) {
                return true;
            }
            if (KitManager.inventoryIsEmpty(player)) {
                player.sendMessage(Messages.msg("kit.current-empty"));
                return true;
            }
            kit.setItems(KitManager.captureInventory(player));
            kits.updatePremade(kit);
            player.sendMessage(Messages.msg("kit.inventory-applied", id));
            return true;
        }
        if ("delete".equals(action)) {
            kits.removePremade(id);
            sender.sendMessage(Messages.msg("kit.premade-deleted", id));
            return true;
        }
        sender.sendMessage(Messages.msg("arena.kit-usage"));
        return true;
    }

    // ------------------------------------------------------------------ admin: arenas

    private boolean cmdArena(CommandSender sender, String[] args) {
        if (!requireAdmin(sender)) {
            return true;
        }
        if (args.length < 2) {
            return cmdAdminHelp(sender);
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if ("list".equals(action)) {
            List<Arena> arenas = plugin.getArenaManager().allArenas();
            sender.sendMessage(Messages.raw("arena.list-header", String.valueOf(arenas.size())));
            for (Arena arena : arenas) {
                sender.sendMessage(Messages.raw("arena.list-entry", arena.getName(),
                        arena.isEnabled() ? Messages.raw("arena.status-enabled") : Messages.raw("arena.status-disabled"),
                        Text.strip(arena.getDisplayName()), String.valueOf(arena.getCenterX()), String.valueOf(arena.getCenterY()),
                        String.valueOf(arena.getCenterZ()), arena.getWorldName()));
            }
            return true;
        }
        if ("wand".equals(action)) {
            Player player = requirePlayer(sender);
            if (player == null) {
                return true;
            }
            ItemStack wand = plugin.getArenaManager().createWand();
            java.util.Map<Integer, ItemStack> leftover = player.getInventory().addItem(wand);
            for (ItemStack stack : leftover.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), stack);
            }
            player.sendMessage(Messages.msg("arena.wand-given"));
            return true;
        }
        if ("pos1".equals(action) || "pos2".equals(action)) {
            Player player = requirePlayer(sender);
            if (player == null) {
                return true;
            }
            Location loc = plugin.getArenaManager().targetBlock(player);
            if ("pos1".equals(action)) {
                plugin.getArenaManager().setPos1(player, loc);
                player.sendMessage(Messages.msg("arena.pos-set", "1", String.valueOf(loc.getBlockX()), String.valueOf(loc.getBlockY()),
                        String.valueOf(loc.getBlockZ()), loc.getWorld().getName()));
            } else {
                plugin.getArenaManager().setPos2(player, loc);
                player.sendMessage(Messages.msg("arena.pos-set", "2", String.valueOf(loc.getBlockX()), String.valueOf(loc.getBlockY()),
                        String.valueOf(loc.getBlockZ()), loc.getWorld().getName()));
            }
            return true;
        }
        if ("generate".equals(action)) {
            return arenaGenerate(sender, args);
        }
        if ("save".equals(action)) {
            return arenaSave(sender, args);
        }
        if (args.length < 3) {
            sender.sendMessage(Messages.msg("general.usage", "/ad arena " + action + " <name>"));
            return true;
        }
        String name = args[2].toLowerCase(Locale.ROOT);
        Arena arena = plugin.getArenaManager().getArena(name);
        if (arena == null) {
            sender.sendMessage(Messages.msg("arena.not-found", name));
            return true;
        }
        switch (action) {
            case "info":
                sendArenaInfo(sender, arena);
                return true;
            case "resave":
                if (plugin.getDuelManager().hasDuelAt(arena)) {
                    sender.sendMessage(Messages.msg("arena.busy", name));
                    return true;
                }
                try {
                    int volume = plugin.getArenaManager().resaveTemplate(arena, sender.getName());
                    sender.sendMessage(Messages.msg("arena.resaved", name, String.valueOf(volume)));
                } catch (IllegalArgumentException ex) {
                    sender.sendMessage(Messages.msg("arena.paste-failed", name, ex.getMessage()));
                }
                return true;
            case "paste":
                return arenaPaste(sender, arena, args);
            case "setcenter": {
                Player player = requirePlayer(sender);
                if (player == null) {
                    return true;
                }
                plugin.getArenaManager().setCenter(arena, player);
                sender.sendMessage(Messages.msg("arena.center-set", name, String.valueOf(arena.getCenterX()),
                        String.valueOf(arena.getCenterY()), String.valueOf(arena.getCenterZ())));
                return true;
            }
            case "setspawn": {
                Player player = requirePlayer(sender);
                if (player == null) {
                    return true;
                }
                if (args.length < 4) {
                    sender.sendMessage(Messages.msg("general.usage", "/ad arena setspawn " + name + " <1|2|spectator>"));
                    return true;
                }
                String type = args[3].toLowerCase(Locale.ROOT);
                if (!"1".equals(type) && !"2".equals(type) && !"spectator".equals(type)) {
                    sender.sendMessage(Messages.msg("arena.spawn-invalid"));
                    return true;
                }
                plugin.getArenaManager().setSpawn(arena, type, player);
                sender.sendMessage(Messages.msg("arena.spawn-set", name, type, player.getLocation().getBlockX() + ", "
                        + player.getLocation().getBlockY() + ", " + player.getLocation().getBlockZ()));
                return true;
            }
            case "setradius": {
                if (args.length < 5) {
                    sender.sendMessage(Messages.msg("general.usage", "/ad arena setradius " + name + " <fight> <spectate> [glass]"));
                    return true;
                }
                try {
                    double fight = Double.parseDouble(args[3]);
                    double spectate = Double.parseDouble(args[4]);
                    double glass = args.length >= 6 ? Double.parseDouble(args[5]) : 0.0D;
                    if (!plugin.getArenaManager().setRadii(arena, fight, glass, spectate)) {
                        sender.sendMessage(Messages.msg("arena.radius-invalid"));
                    } else {
                        sender.sendMessage(Messages.msg("arena.radius-set", name, String.valueOf(arena.getFightRadius()),
                                String.valueOf(arena.getGlassRadius()), String.valueOf(arena.getSpectateRadius())));
                    }
                } catch (NumberFormatException ex) {
                    sender.sendMessage(Messages.msg("general.invalid-number", ex.getMessage()));
                }
                return true;
            }
            case "enable":
                arena.setEnabled(true);
                plugin.getArenaManager().save();
                sender.sendMessage(Messages.msg("arena.enabled", name));
                return true;
            case "disable":
                if (plugin.getDuelManager().hasDuelAt(arena)) {
                    sender.sendMessage(Messages.msg("arena.busy", name));
                    return true;
                }
                arena.setEnabled(false);
                plugin.getArenaManager().save();
                sender.sendMessage(Messages.msg("arena.disabled", name));
                return true;
            case "delete":
                if (plugin.getDuelManager().hasDuelAt(arena)) {
                    sender.sendMessage(Messages.msg("arena.busy", name));
                    return true;
                }
                plugin.getArenaManager().deleteArena(name);
                sender.sendMessage(Messages.msg("arena.deleted", name));
                return true;
            case "tp": {
                Player player = requirePlayer(sender);
                if (player == null) {
                    return true;
                }
                String type = args.length >= 4 ? args[3].toLowerCase(Locale.ROOT) : "spectator";
                Location destination;
                if ("1".equals(type)) {
                    destination = arena.spawn1Location();
                } else if ("2".equals(type)) {
                    destination = arena.spawn2Location();
                } else {
                    destination = arena.spectatorSpawnLocation();
                }
                if (destination == null) {
                    sender.sendMessage(Messages.msg("arena.not-found", name));
                    return true;
                }
                player.teleport(destination);
                sender.sendMessage(Messages.msg("arena.tp", name));
                return true;
            }
            default:
                return cmdAdminHelp(sender);
        }
    }

    private boolean arenaGenerate(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Messages.msg("arena.generate-usage"));
            return true;
        }
        String name = Settings.sanitizeArenaName(args[2]);
        if (name.isEmpty()) {
            sender.sendMessage(Messages.msg("arena.generation-failed", "name may only contain letters, numbers, _ and -"));
            return true;
        }
        if (plugin.getArenaManager().getArena(name) != null) {
            sender.sendMessage(Messages.msg("arena.exists", name));
            return true;
        }
        World world;
        int x;
        int y;
        int z;
        int wallHeight = plugin.getSettings().defaultArenaWallHeight;
        if (args.length >= 6) {
            Player player = sender instanceof Player ? (Player) sender : null;
            world = player != null ? player.getWorld() : (!Bukkit.getWorlds().isEmpty() ? Bukkit.getWorlds().get(0) : null);
            if (world == null) {
                sender.sendMessage(Messages.msg("arena.generation-failed", "no world loaded"));
                return true;
            }
            try {
                x = Integer.parseInt(args[3]);
                y = Integer.parseInt(args[4]);
                z = Integer.parseInt(args[5]);
                if (args.length >= 7) {
                    wallHeight = Integer.parseInt(args[6]);
                }
            } catch (NumberFormatException ex) {
                sender.sendMessage(Messages.msg("general.invalid-number", ex.getMessage()));
                return true;
            }
        } else if (args.length == 3) {
            Player player = requirePlayer(sender);
            if (player == null) {
                return true;
            }
            world = player.getWorld();
            Location loc = player.getLocation();
            x = loc.getBlockX();
            y = loc.getBlockY() - 1;
            z = loc.getBlockZ();
        } else {
            sender.sendMessage(Messages.msg("arena.generate-usage"));
            return true;
        }
        try {
            String display = "&e" + name.substring(0, 1).toUpperCase(Locale.ROOT) + name.substring(1);
            Arena arena = plugin.getArenaManager().generateArena(name, display, world, x, y, z, wallHeight, sender.getName());
            sender.sendMessage(Messages.msg("arena.generated", arena.getName(), String.valueOf(arena.getCenterX()),
                    String.valueOf(arena.getCenterY()), String.valueOf(arena.getCenterZ())));
        } catch (IllegalArgumentException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("already exists")) {
                sender.sendMessage(Messages.msg("arena.exists", name));
            } else {
                sender.sendMessage(Messages.msg("arena.generation-failed", ex.getMessage()));
            }
        }
        return true;
    }

    private boolean arenaSave(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage(Messages.msg("general.usage", "/ad arena save <name> [display name...]"));
            return true;
        }
        Location first = plugin.getArenaManager().getPos1(player);
        Location second = plugin.getArenaManager().getPos2(player);
        if (first == null || second == null) {
            player.sendMessage(Messages.msg("arena.selection-missing"));
            return true;
        }
        if (first.getWorld() == null || second.getWorld() == null || !first.getWorld().getName().equals(second.getWorld().getName())) {
            player.sendMessage(Messages.msg("arena.selection-different-world"));
            return true;
        }
        int minX = Math.min(first.getBlockX(), second.getBlockX());
        int minY = Math.min(first.getBlockY(), second.getBlockY());
        int minZ = Math.min(first.getBlockZ(), second.getBlockZ());
        int maxX = Math.max(first.getBlockX(), second.getBlockX());
        int maxY = Math.max(first.getBlockY(), second.getBlockY());
        int maxZ = Math.max(first.getBlockZ(), second.getBlockZ());
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume > plugin.getSettings().maxSchematicVolume) {
            player.sendMessage(Messages.msg("arena.selection-too-large", String.valueOf(volume), String.valueOf(plugin.getSettings().maxSchematicVolume)));
            return true;
        }
        String name = args[2];
        String display = args.length >= 4 ? join(args, 3) : "&e" + name;
        try {
            Arena arena = plugin.getArenaManager().saveSelectionAsArena(name, display, first.getWorld().getName(),
                    minX, minY, minZ, maxX, maxY, maxZ, player.getName());
            player.sendMessage(Messages.msg("arena.saved-from-selection", arena.getName()));
            plugin.getArenaManager().clearSelection(player);
        } catch (IllegalArgumentException ex) {
            if (ex.getMessage() != null && ex.getMessage().contains("already exists")) {
                player.sendMessage(Messages.msg("arena.exists", Settings.sanitizeArenaName(name)));
            } else {
                player.sendMessage(Messages.msg("arena.generation-failed", ex.getMessage()));
            }
        }
        return true;
    }

    private boolean arenaPaste(CommandSender sender, Arena arena, String[] args) {
        World world = arena.getWorld();
        if (world == null) {
            sender.sendMessage(Messages.msg("arena.paste-failed", arena.getName(), "world '" + arena.getWorldName() + "' is not loaded"));
            return true;
        }
        int x = arena.getTemplateMinX();
        int y = arena.getTemplateMinY();
        int z = arena.getTemplateMinZ();
        if (args.length >= 6) {
            try {
                x = Integer.parseInt(args[3]);
                y = Integer.parseInt(args[4]);
                z = Integer.parseInt(args[5]);
            } catch (NumberFormatException ex) {
                sender.sendMessage(Messages.msg("general.invalid-number", ex.getMessage()));
                return true;
            }
        } else if (args.length != 3) {
            sender.sendMessage(Messages.msg("general.usage", "/ad arena paste " + arena.getName() + " [x y z]"));
            return true;
        }
        try {
            int placed = plugin.getArenaManager().pasteSchematic(arena.getName(), world, x, y, z);
            sender.sendMessage(Messages.msg("arena.pasted", arena.getName(), String.valueOf(x), String.valueOf(y), String.valueOf(z))
                    + Text.c(" &7(" + placed + " blocks)"));
        } catch (Throwable ex) {
            sender.sendMessage(Messages.msg("arena.paste-failed", arena.getName(), ex.getMessage()));
        }
        return true;
    }

    private void sendArenaInfo(CommandSender sender, Arena arena) {
        sender.sendMessage(Messages.raw("arena.info-header", arena.getName()));
        sender.sendMessage(Messages.raw("arena.info-enabled", Messages.raw(arena.isEnabled() ? "arena.info-enabled-yes" : "arena.info-enabled-no")));
        sender.sendMessage(Messages.raw("arena.info-world", arena.getWorldName()));
        sender.sendMessage(Messages.raw("arena.info-center", String.valueOf(arena.getCenterX()), String.valueOf(arena.getCenterY()), String.valueOf(arena.getCenterZ())));
        sender.sendMessage(Messages.raw("arena.info-radii", String.valueOf(arena.getFightRadius()), String.valueOf(arena.getGlassRadius()), String.valueOf(arena.getSpectateRadius())));
        sender.sendMessage(Messages.raw("arena.info-bedrock", String.valueOf(arena.getBedrockY()), String.valueOf(arena.getBreakMinY())));
        sender.sendMessage(Messages.raw("arena.info-spawn1", arena.getSpawn1() == null ? "&cnot set (using fallback)" : arena.getSpawn1().shortText()));
        sender.sendMessage(Messages.raw("arena.info-spawn2", arena.getSpawn2() == null ? "&cnot set (using fallback)" : arena.getSpawn2().shortText()));
        sender.sendMessage(Messages.raw("arena.info-spectator", arena.getSpectatorSpawn() == null ? "&cnot set (using fallback)" : arena.getSpectatorSpawn().shortText()));
        sender.sendMessage(Messages.raw("arena.info-template", arena.getName() + ".adschem", String.valueOf(arena.getTemplateVolume())));
        sender.sendMessage(Messages.raw("arena.info-schematic", String.valueOf(arena.getTemplateSizeX()), String.valueOf(arena.getTemplateSizeY()), String.valueOf(arena.getTemplateSizeZ())));
    }

    // ------------------------------------------------------------------ helpers

    private Player requirePlayer(CommandSender sender) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(Messages.msg("general.player-only"));
            return null;
        }
        return (Player) sender;
    }

    private boolean requireUse(Player player) {
        if (!player.hasPermission("activeduels.use")) {
            player.sendMessage(Messages.msg("general.no-permission"));
            return false;
        }
        return true;
    }

    private boolean requireAdmin(CommandSender sender) {
        if (!sender.hasPermission("activeduels.admin")) {
            sender.sendMessage(Messages.msg("general.no-permission"));
            return false;
        }
        return true;
    }

    private Player findOnline(String name) {
        if (name == null) {
            return null;
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getName().equalsIgnoreCase(name)) {
                return online;
            }
        }
        return null;
    }

    private static String slotLabel(int slot) {
        switch (slot) {
            case 0: return "0 sword";
            case 1: return "1 pickaxe";
            case 2: return "2 axe";
            case 3: return "3 spear";
            case PremadeKit.BOOTS: return "36 boots";
            case PremadeKit.LEGGINGS: return "37 leggings";
            case PremadeKit.CHESTPLATE: return "38 chestplate";
            case PremadeKit.HELMET: return "39 helmet";
            case PremadeKit.OFFHAND: return "40 offhand";
            default: return String.valueOf(slot);
        }
    }

    private static String join(String[] args, int from) {
        StringBuilder builder = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(args[i]);
        }
        return builder.toString();
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Text.c("&8&m-----&r &cActive&fDuels &8&m-----"));
        sender.sendMessage(Text.c("&e/ad <player> &7- choose a kit and send a duel request"));
        sender.sendMessage(Text.c("&e/ad accept [player] &7/ &e/ad deny [player] &7- answer a request"));
        sender.sendMessage(Text.c("&e/ad cancel [player] &7- cancel your outgoing request"));
        sender.sendMessage(Text.c("&e/ad &7- open the main menu; &e/ad requests &7- incoming requests"));
        sender.sendMessage(Text.c("&e/ad spectate [player] &7- watch a live duel; &e/ad leave &7- stop watching"));
        sender.sendMessage(Text.c("&e/ad forfeit &7- concede your duel"));
        sender.sendMessage(Text.c("&e/ad stats [player] &7/ &e/ad top &7- statistics and leaderboard"));
        sender.sendMessage(Text.c("&e/ad kit create <name> &7- save your inventory as a personal kit"));
        sender.sendMessage(Text.c("&e/ad kit edit <name> &7/ &e/ad kit delete <name> &7/ &e/ad kit list"));
        sender.sendMessage(Text.c("&e/ad integrations &7- show lifesteal plugin status"));
        if (sender.hasPermission("activeduels.admin")) {
            sender.sendMessage(Text.c("&cAdmin: &e/ad arena ...&7, &e/ad kitadmin ...&7, &e/ad update ...&7, &e/ad reload &7(see &f/ad admin&7)"));
        }
    }

    // ------------------------------------------------------------------ tab completion

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        try {
            return complete(sender, args);
        } catch (Throwable ignored) {
            return Collections.emptyList();
        }
    }

    private List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<String>(Arrays.asList(
                    "help", "accept", "deny", "cancel", "requests", "spectate", "leave", "forfeit",
                    "stats", "top", "rematch", "kit", "integrations", "admin"
            ));
            if (sender.hasPermission("activeduels.spectate")) {
                options.add("spectate");
            }
            if (sender.hasPermission("activeduels.admin")) {
                options.addAll(Arrays.asList("arena", "kitadmin", "update", "reload"));
            }
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.getName().equalsIgnoreCase(sender.getName())) {
                    options.add(online.getName());
                }
            }
            return filter(options, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            if ("accept".equals(sub) || "deny".equals(sub) || "decline".equals(sub)) {
                List<String> names = new ArrayList<String>();
                if (sender instanceof Player) {
                    for (DuelRequest request : plugin.getRequestManager().incoming((Player) sender)) {
                        names.add(request.getSenderName());
                    }
                }
                return filter(names, args[1]);
            }
            if ("cancel".equals(sub) || "rematch".equals(sub) || "stats".equals(sub)) {
                return filter(onlineNames(), args[1]);
            }
            if ("spectate".equals(sub)) {
                List<String> names = new ArrayList<String>();
                for (Duel duel : plugin.getDuelManager().activeDuels()) {
                    names.add(duel.getName1());
                    names.add(duel.getName2());
                }
                return filter(names, args[1]);
            }
            if ("kit".equals(sub) || "kits".equals(sub)) {
                List<String> options = new ArrayList<String>(Arrays.asList("list", "create", "edit", "delete"));
                if (args[1].equalsIgnoreCase("edit") || args[1].equalsIgnoreCase("delete")) {
                    // Not reached: args[1] is still the partial action here.
                }
                return filter(options, args[1]);
            }
            if ("arena".equals(sub) && sender.hasPermission("activeduels.admin")) {
                List<String> options = new ArrayList<String>(Arrays.asList(
                        "list", "info", "generate", "save", "resave", "paste", "setcenter", "setspawn",
                        "setradius", "tp", "enable", "disable", "delete", "pos1", "pos2", "wand"));
                options.addAll(plugin.getArenaManager().arenaNames());
                return filter(options, args[1]);
            }
            if (("kitadmin".equals(sub) || "premade".equals(sub)) && sender.hasPermission("activeduels.admin")) {
                List<String> options = new ArrayList<String>(Arrays.asList(
                        "list", "preview", "create", "edit", "icon", "rename", "describe", "setinv", "delete"));
                options.addAll(plugin.getKitManager().premadeIds());
                return filter(options, args[1]);
            }
            if ("update".equals(sub) && sender.hasPermission("activeduels.admin")) {
                return filter(Arrays.asList("status", "check", "install"), args[1]);
            }
            return Collections.emptyList();
        }
        if (args.length == 3) {
            if (("kit".equals(sub) || "kits".equals(sub)) && sender instanceof Player
                    && ("edit".equalsIgnoreCase(args[1]) || "delete".equalsIgnoreCase(args[1]))) {
                List<String> keys = new ArrayList<String>(plugin.getKitManager().listCustomKits(((Player) sender).getUniqueId()).keySet());
                return filter(keys, args[2]);
            }
            if ("arena".equals(sub) && sender.hasPermission("activeduels.admin")) {
                String action = args[1].toLowerCase(Locale.ROOT);
                if ("setspawn".equals(action)) {
                    return filter(plugin.getArenaManager().arenaNames(), args[2]);
                }
                if (Arrays.asList("info", "resave", "paste", "setcenter", "setradius", "tp", "enable", "disable", "delete").contains(action)) {
                    return filter(plugin.getArenaManager().arenaNames(), args[2]);
                }
            }
            if (("kitadmin".equals(sub) || "premade".equals(sub)) && sender.hasPermission("activeduels.admin")) {
                String action = args[1].toLowerCase(Locale.ROOT);
                if (Arrays.asList("preview", "edit", "icon", "rename", "describe", "setinv", "delete").contains(action)) {
                    return filter(plugin.getKitManager().premadeIds(), args[2]);
                }
            }
            return Collections.emptyList();
        }
        if (args.length == 4) {
            if (("kitadmin".equals(sub) || "premade".equals(sub)) && sender.hasPermission("activeduels.admin") && "preview".equalsIgnoreCase(args[1])) {
                return filter(Arrays.asList("true", "false"), args[3]);
            }
            if ("arena".equals(sub) && sender.hasPermission("activeduels.admin") && "setspawn".equalsIgnoreCase(args[1])) {
                return filter(Arrays.asList("1", "2", "spectator"), args[3]);
            }
            if ("arena".equals(sub) && sender.hasPermission("activeduels.admin") && "tp".equalsIgnoreCase(args[1])) {
                return filter(Arrays.asList("1", "2", "spectator"), args[3]);
            }
        }
        return Collections.emptyList();
    }

    private List<String> onlineNames() {
        List<String> names = new ArrayList<String>();
        for (Player online : Bukkit.getOnlinePlayers()) {
            names.add(online.getName());
        }
        return names;
    }

    private static List<String> filter(List<String> options, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> result = new ArrayList<String>();
        for (String option : options) {
            if (option != null && option.toLowerCase(Locale.ROOT).startsWith(lower) && !result.contains(option)) {
                result.add(option);
            }
        }
        return result;
    }
}
