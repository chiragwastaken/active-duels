package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Lists online players so the challenger can pick an opponent. */
public final class TargetMenu extends Menu {
    private final int page;
    private final List<Player> targets = new ArrayList<Player>();

    public TargetMenu(ActiveDuelsPlugin plugin, Player viewer) {
        this(plugin, viewer, 0);
    }

    public TargetMenu(ActiveDuelsPlugin plugin, Player viewer, int requestedPage) {
        super(plugin, viewer, 54, Messages.raw("menu.target-title"));
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (!online.getUniqueId().equals(viewer.getUniqueId()) && !plugin.getDuelManager().isFighter(online.getUniqueId())) {
                targets.add(online);
            }
        }
        Collections.sort(targets, new Comparator<Player>() {
            @Override
            public int compare(Player a, Player b) {
                return a.getName().compareToIgnoreCase(b.getName());
            }
        });
        int pages = Math.max(1, (targets.size() + 44) / 45);
        this.page = Math.max(0, Math.min(requestedPage, pages - 1));
        render();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        int pages = Math.max(1, (targets.size() + 44) / 45);
        int safePage = Math.min(page, pages - 1);
        int start = safePage * 45;
        for (int i = 0; i < 45 && start + i < targets.size(); i++) {
            Player target = targets.get(start + i);
            inventory.setItem(i, head(target.getUniqueId(), target.getName(),
                    Messages.raw("menu.target-head-name", target.getName()),
                    Messages.raw("menu.target-head-lore", target.getName())));
        }
        if (targets.isEmpty()) {
            inventory.setItem(22, ItemBuilder.of(Compat.material("paper", "paper", "stone"))
                    .name("&7No opponents available")
                    .lore("&7Everyone else is either offline or already in a duel.").build());
        }
        inventory.setItem(45, safePage > 0 ? prevButton() : paneFiller());
        inventory.setItem(47, backButton());
        inventory.setItem(49, ItemBuilder.of(Compat.material("paper", "paper", "stone"))
                .name(pageName(safePage + 1, pages)).build());
        inventory.setItem(53, safePage + 1 < pages ? nextButton() : paneFiller());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 47) {
            click();
            open(new HubMenu(plugin, viewer));
            return;
        }
        if (slot == 45 && page > 0) {
            click();
            open(new TargetMenu(plugin, viewer, page - 1));
            return;
        }
        int pages = Math.max(1, (targets.size() + 44) / 45);
        if (slot == 53 && page + 1 < pages) {
            click();
            open(new TargetMenu(plugin, viewer, page + 1));
            return;
        }
        if (slot >= 0 && slot < 45) {
            int index = page * 45 + slot;
            if (index < targets.size()) {
                Player target = targets.get(index);
                Player online = Bukkit.getPlayer(target.getUniqueId());
                if (online == null) {
                    viewer.sendMessage(Messages.msg("general.player-not-found", target.getName()));
                    render();
                    return;
                }
                if (plugin.getDuelManager().isFighter(online.getUniqueId())) {
                    viewer.sendMessage(Messages.msg("duel.target-in-duel", online.getName()));
                    open(new TargetMenu(plugin, viewer, page));
                    return;
                }
                click();
                open(new KitSelectMenu(plugin, viewer, online));
            }
        }
    }
}
