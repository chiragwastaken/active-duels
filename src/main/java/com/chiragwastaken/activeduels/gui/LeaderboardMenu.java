package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.duel.StatsManager;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;

/** Top ten duelists. */
public final class LeaderboardMenu extends Menu {
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21};

    public LeaderboardMenu(ActiveDuelsPlugin plugin, Player viewer) {
        super(plugin, viewer, 45, Messages.raw("menu.leaderboard-title"));
        render(plugin);
    }

    private void render(ActiveDuelsPlugin plugin) {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        List<StatsManager.PlayerStats> top = plugin.getStatsManager().top(10);
        if (top.isEmpty()) {
            inventory.setItem(22, ItemBuilder.of(Compat.material("nether_star", "glowstone_dust", "stone"))
                    .name(Messages.raw("menu.leaderboard-empty-name"))
                    .lore(Messages.raw("menu.leaderboard-empty-lore")).build());
        } else {
            for (int i = 0; i < top.size() && i < SLOTS.length; i++) {
                StatsManager.PlayerStats entry = top.get(i);
                inventory.setItem(SLOTS[i], head(entry.uuid, entry.name,
                        Messages.raw("menu.leaderboard-entry-name", String.valueOf(i + 1), entry.name),
                        Messages.raw("menu.leaderboard-entry-lore-wins", String.valueOf(entry.wins)),
                        Messages.raw("menu.leaderboard-entry-lore-losses", String.valueOf(entry.losses)),
                        Messages.raw("menu.leaderboard-entry-lore-streak", String.valueOf(entry.streak), String.valueOf(entry.bestStreak))));
            }
        }
        inventory.setItem(36, backButton());
        inventory.setItem(44, closeButton());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 36) {
            click();
            open(new HubMenu(plugin, viewer));
        } else if (slot == 44) {
            click();
            close();
        }
    }
}
