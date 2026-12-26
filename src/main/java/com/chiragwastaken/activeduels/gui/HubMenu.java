package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.duel.StatsManager;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Main /duels menu. */
public final class HubMenu extends Menu {
    public HubMenu(ActiveDuelsPlugin plugin, Player viewer) {
        super(plugin, viewer, 45, Messages.raw("menu.hub-title"));
        fill(paneFiller());
        StatsManager.PlayerStats stats = plugin.getStatsManager().get(viewer.getUniqueId(), viewer.getName());
        inventory.setItem(10, head(viewer.getUniqueId(), viewer.getName(), Messages.raw("menu.hub-stats-name", viewer.getName()),
                Messages.raw("menu.hub-stats-wins", String.valueOf(stats.wins)),
                Messages.raw("menu.hub-stats-losses", String.valueOf(stats.losses)),
                Messages.raw("menu.hub-stats-streak", String.valueOf(stats.streak)),
                Messages.raw("menu.hub-stats-best", String.valueOf(stats.bestStreak))));

        inventory.setItem(12, ItemBuilder.of(Compat.material("diamond_sword", "iron_sword", "stone_sword"))
                .name(Messages.raw("menu.hub-start-name"))
                .lore(Messages.raw("menu.hub-start-lore")).glow(true).build());

        inventory.setItem(14, ItemBuilder.of(Compat.material("chest", "chest", "stone"))
                .name(Messages.raw("menu.hub-kits-name"))
                .lore(Messages.raw("menu.hub-kits-lore"),
                        "&7Saved kits: &f" + plugin.getKitManager().customKitCount(viewer.getUniqueId())).build());

        int requests = plugin.getRequestManager().incomingCount(viewer);
        inventory.setItem(16, ItemBuilder.of(Compat.material("paper", "paper", "stone"))
                .name(Messages.raw("menu.hub-requests-name", String.valueOf(requests)))
                .lore(Messages.raw("menu.hub-requests-lore")).glow(requests > 0).build());

        inventory.setItem(29, ItemBuilder.of(Compat.material("compass", "compass", "stone"))
                .name(Messages.raw("menu.hub-spectate-name"))
                .lore(Messages.raw("menu.hub-spectate-lore"),
                        "&7Live duels: &f" + plugin.getDuelManager().activeDuelCount()).build());

        inventory.setItem(31, ItemBuilder.of(Compat.material("nether_star", "nether_star", "glowstone_dust"))
                .name(Messages.raw("menu.hub-leaderboard-name"))
                .lore(Messages.raw("menu.hub-leaderboard-lore")).build());

        inventory.setItem(33, ItemBuilder.of(Compat.material("book", "book", "paper"))
                .name("&e&lHow It Works")
                .lore("&7/ad <player> &8- challenge someone",
                        "&7/ad accept [player] &8- accept a request",
                        "&7/ad deny [player] &8- decline a request",
                        "&7/ad kit create <name> &8- save your inventory as a kit",
                        "&7/ad spectate &8- watch live duels",
                        "&7/ad arena ... &8- admin arena tools",
                        "&8Premade kits: Ladder, Copper, Iron, Gold, Diamond, Netherite.").build());

        inventory.setItem(40, closeButton());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 12) {
            click();
            open(new TargetMenu(plugin, viewer));
        } else if (slot == 14) {
            click();
            open(new MyKitsMenu(plugin, viewer, null, 0));
        } else if (slot == 16) {
            click();
            open(new RequestsMenu(plugin, viewer));
        } else if (slot == 29) {
            click();
            open(new SpectateMenu(plugin, viewer));
        } else if (slot == 31) {
            click();
            open(new LeaderboardMenu(plugin, viewer));
        } else if (slot == 40) {
            click();
            close();
        }
    }
}
