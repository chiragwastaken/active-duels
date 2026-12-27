package com.chiragwastaken.activeduels.duel;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.kit.KitChoice;
import com.chiragwastaken.activeduels.kit.PremadeKit;
import com.chiragwastaken.activeduels.util.Chat;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Handles creating, accepting, declining, cancelling and expiring duel requests. */
public final class RequestManager {
    private final ActiveDuelsPlugin plugin;
    /** target uuid -> (sender uuid -> request) */
    private final LinkedHashMap<UUID, LinkedHashMap<UUID, DuelRequest>> incoming = new LinkedHashMap<UUID, LinkedHashMap<UUID, DuelRequest>>();
    private final LinkedHashMap<UUID, Long> lastSentAt = new LinkedHashMap<UUID, Long>();
    private BukkitTask expiryTask;

    public RequestManager(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        expiryTask = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            @Override
            public void run() {
                purgeExpired(true);
            }
        }, 20L, 20L);
    }

    public void stop() {
        if (expiryTask != null) {
            try {
                expiryTask.cancel();
            } catch (Throwable ignored) {
            }
            expiryTask = null;
        }
    }

    public void clear() {
        incoming.clear();
        lastSentAt.clear();
    }

    // ------------------------------------------------------------------ sending

    public boolean sendRequest(Player sender, Player target, KitChoice choice) {
        if (sender == null || target == null || choice == null) {
            return false;
        }
        if (sender.getUniqueId().equals(target.getUniqueId())) {
            sender.sendMessage(Messages.msg("duel.self"));
            return false;
        }
        if (plugin.getUpdateManager() != null && plugin.getUpdateManager().isRestartPending()) {
            sender.sendMessage(Messages.msg("update.restart-soon"));
            return false;
        }
        DuelManager duels = plugin.getDuelManager();
        if (duels.isFighter(sender.getUniqueId())) {
            sender.sendMessage(Messages.msg("duel.in-duel-action"));
            return false;
        }
        if (duels.isFighter(target.getUniqueId())) {
            sender.sendMessage(Messages.msg("duel.target-in-duel", target.getName()));
            return false;
        }
        if (!target.isOnline()) {
            sender.sendMessage(Messages.msg("general.player-not-found", target.getName()));
            return false;
        }
        String validation = validateChoice(sender.getUniqueId(), choice);
        if (validation != null) {
            sender.sendMessage(Messages.msg(validation));
            return false;
        }
        if (plugin.getArenaManager().findAvailableArena() == null) {
            sender.sendMessage(Messages.msg("duel.no-arena"));
            return false;
        }
        long now = System.currentTimeMillis();
        Long last = lastSentAt.get(sender.getUniqueId());
        if (last != null && now - last < 1500L) {
            sender.sendMessage(Messages.msg("duel.request-cooldown"));
            return false;
        }
        lastSentAt.put(sender.getUniqueId(), now);

        DuelRequest request = new DuelRequest(sender.getUniqueId(), sender.getName(), target.getUniqueId(), target.getName(), choice, now);
        LinkedHashMap<UUID, DuelRequest> map = incoming.get(target.getUniqueId());
        if (map == null) {
            map = new LinkedHashMap<UUID, DuelRequest>();
            incoming.put(target.getUniqueId(), map);
        }
        map.put(sender.getUniqueId(), request);

        String description = describeChoice(sender.getUniqueId(), choice);
        sender.sendMessage(Messages.msg("duel.request-sent", target.getName(), description));
        Chat.requestButtons(target,
                Messages.msg("duel.request-received", sender.getName(), description),
                Messages.raw("duel.accept-button"), "/duels accept " + sender.getName(), Messages.raw("duel.accept-hover"),
                Messages.raw("duel.deny-button"), "/duels deny " + sender.getName(), Messages.raw("duel.deny-hover"));
        Compat.sound(target, "entity.experience_orb.pickup", 0.8F, 1.4F);
        return true;
    }

    /** Returns a message key explaining why a choice is invalid, or null when valid. */
    public String validateChoice(UUID owner, KitChoice choice) {
        if (choice == null) {
            return "duel.kit-unavailable";
        }
        switch (choice.getMode()) {
            case PREMADE:
                if (plugin.getKitManager().getPremade(choice.getKitId()) == null) {
                    return "duel.kit-unavailable";
                }
                return null;
            case CUSTOM_KIT:
                if (plugin.getKitManager().getCustomKit(owner, choice.getKitId()) == null) {
                    return "duel.kit-unavailable";
                }
                return null;
            case OWN_INVENTORY:
            default:
                return null;
        }
    }

    /** Coloured description of a choice, resolving personal kit names for the given owner. */
    public String describeChoice(UUID owner, KitChoice choice) {
        if (choice == null) {
            return "?";
        }
        switch (choice.getMode()) {
            case PREMADE: {
                PremadeKit kit = plugin.getKitManager().getPremade(choice.getKitId());
                String name = kit == null ? choice.getKitId() : kit.getDisplayName();
                return name + (choice.isEnchanted() ? " &d(Enchanted)" : "");
            }
            case CUSTOM_KIT: {
                CustomKit kit = plugin.getKitManager().getCustomKit(owner, choice.getKitId());
                String name = kit == null ? choice.getKitId() : kit.getDisplayName();
                return "&b" + name + " &7(personal kit)";
            }
            case OWN_INVENTORY:
            default:
                return "&aOwn Inventory";
        }
    }

    // ------------------------------------------------------------------ queries

    public List<DuelRequest> incoming(Player target) {
        purgeExpired(false);
        LinkedHashMap<UUID, DuelRequest> map = incoming.get(target.getUniqueId());
        if (map == null || map.isEmpty()) {
            return Collections.emptyList();
        }
        List<DuelRequest> list = new ArrayList<DuelRequest>(map.values());
        Collections.sort(list, new Comparator<DuelRequest>() {
            @Override
            public int compare(DuelRequest a, DuelRequest b) {
                return Long.compare(b.getCreatedAt(), a.getCreatedAt());
            }
        });
        return list;
    }

    public int incomingCount(Player target) {
        purgeExpired(false);
        LinkedHashMap<UUID, DuelRequest> map = incoming.get(target.getUniqueId());
        return map == null ? 0 : map.size();
    }

    public DuelRequest findIncoming(Player target, String senderName) {
        purgeExpired(false);
        LinkedHashMap<UUID, DuelRequest> map = incoming.get(target.getUniqueId());
        if (map == null || senderName == null) {
            return null;
        }
        for (DuelRequest request : map.values()) {
            if (request.getSenderName().equalsIgnoreCase(senderName)) {
                return request;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ accepting / denying

    /** Returns null on success, or a message key/string on failure. */
    public String accept(Player target, String senderName) {
        if (plugin.getUpdateManager() != null && plugin.getUpdateManager().isRestartPending()) {
            return "update.restart-soon";
        }
        DuelRequest request = findIncoming(target, senderName);
        if (request == null) {
            return "duel.request-none-from";
        }
        removeIncoming(target.getUniqueId(), request.getSender());
        Player sender = Bukkit.getPlayer(request.getSender());
        if (sender == null || !sender.isOnline()) {
            target.sendMessage(Messages.msg("duel.request-not-found"));
            return null;
        }
        DuelManager duels = plugin.getDuelManager();
        if (duels.isFighter(target.getUniqueId())) {
            target.sendMessage(Messages.msg("duel.in-duel"));
            return null;
        }
        if (duels.isFighter(sender.getUniqueId())) {
            target.sendMessage(Messages.msg("duel.target-in-duel", sender.getName()));
            return null;
        }
        String error = duels.startDuel(sender, target, request.getChoice(), plugin.getArenaManager().findAvailableArena());
        if (error != null) {
            target.sendMessage(Messages.msg("duel.request-failed", error));
            sender.sendMessage(Messages.msg("duel.request-failed", error));
            return null;
        }
        target.sendMessage(Messages.msg("duel.request-accepted-target", sender.getName()));
        sender.sendMessage(Messages.msg("duel.request-accepted-sender", target.getName()));
        return null;
    }

    public boolean deny(Player target, String senderName) {
        DuelRequest request = findIncoming(target, senderName);
        if (request == null) {
            return false;
        }
        removeIncoming(target.getUniqueId(), request.getSender());
        target.sendMessage(Messages.msg("duel.request-denied-target", request.getSenderName()));
        Player sender = Bukkit.getPlayer(request.getSender());
        if (sender != null) {
            sender.sendMessage(Messages.msg("duel.request-denied-sender", target.getName()));
        }
        return true;
    }

    public boolean cancel(Player sender, String targetName) {
        for (Map.Entry<UUID, LinkedHashMap<UUID, DuelRequest>> entry : incoming.entrySet()) {
            LinkedHashMap<UUID, DuelRequest> map = entry.getValue();
            DuelRequest request = map.get(sender.getUniqueId());
            if (request != null && request.getTargetName().equalsIgnoreCase(targetName)) {
                map.remove(sender.getUniqueId());
                if (map.isEmpty()) {
                    incoming.remove(entry.getKey());
                }
                sender.sendMessage(Messages.msg("duel.request-cancelled", request.getTargetName()));
                return true;
            }
        }
        return false;
    }

    public int cancelAll(Player sender) {
        int count = 0;
        Iterator<Map.Entry<UUID, LinkedHashMap<UUID, DuelRequest>>> it = incoming.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, LinkedHashMap<UUID, DuelRequest>> entry = it.next();
            if (entry.getValue().remove(sender.getUniqueId()) != null) {
                count++;
                Player target = Bukkit.getPlayer(entry.getKey());
                if (target != null) {
                    target.sendMessage(Messages.msg("duel.request-expired-target", sender.getName()));
                }
            }
            if (entry.getValue().isEmpty()) {
                it.remove();
            }
        }
        return count;
    }

    /** Removes every request involving this player, without notifications. Used when a duel starts or a player quits. */
    public void removeAllFor(UUID uuid) {
        Iterator<Map.Entry<UUID, LinkedHashMap<UUID, DuelRequest>>> it = incoming.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, LinkedHashMap<UUID, DuelRequest>> entry = it.next();
            if (entry.getKey().equals(uuid)) {
                it.remove();
                continue;
            }
            entry.getValue().remove(uuid);
            if (entry.getValue().isEmpty()) {
                it.remove();
            }
        }
        lastSentAt.remove(uuid);
    }

    private void removeIncoming(UUID target, UUID sender) {
        LinkedHashMap<UUID, DuelRequest> map = incoming.get(target);
        if (map == null) {
            return;
        }
        map.remove(sender);
        if (map.isEmpty()) {
            incoming.remove(target);
        }
    }

    // ------------------------------------------------------------------ expiry

    public void purgeExpired(boolean notify) {
        long cutoff = System.currentTimeMillis() - plugin.getSettings().requestExpireSeconds * 1000L;
        Iterator<Map.Entry<UUID, LinkedHashMap<UUID, DuelRequest>>> it = incoming.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, LinkedHashMap<UUID, DuelRequest>> entry = it.next();
            Iterator<Map.Entry<UUID, DuelRequest>> requestIt = entry.getValue().entrySet().iterator();
            while (requestIt.hasNext()) {
                DuelRequest request = requestIt.next().getValue();
                if (request.getCreatedAt() < cutoff) {
                    requestIt.remove();
                    if (notify) {
                        Player sender = Bukkit.getPlayer(request.getSender());
                        Player target = Bukkit.getPlayer(request.getTarget());
                        if (sender != null) {
                            sender.sendMessage(Messages.msg("duel.request-expired", request.getTargetName()));
                        }
                        if (target != null) {
                            target.sendMessage(Messages.msg("duel.request-expired-target", request.getSenderName()));
                        }
                    }
                }
            }
            if (entry.getValue().isEmpty()) {
                it.remove();
            }
        }
    }
}
