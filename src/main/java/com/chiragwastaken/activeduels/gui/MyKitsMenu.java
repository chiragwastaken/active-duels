package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.kit.KitChoice;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/**
 * Manage personal kits. When opened with a challenge target:
 * left-click picks the kit, shift-left edits it, right-click deletes it.
 * Without a target: left-click edits, right-click deletes.
 */
public final class MyKitsMenu extends Menu {
    private final Player target;
    private final int page;
    private final List<CustomKit> kits;

    public MyKitsMenu(ActiveDuelsPlugin plugin, Player viewer, Player target, int page) {
        super(plugin, viewer, 54, Messages.raw("menu.kits-title"));
        this.target = target;
        this.kits = new ArrayList<CustomKit>(plugin.getKitManager().listCustomKits(viewer.getUniqueId()).values());
        int pages = Math.max(1, (kits.size() + 44) / 45);
        this.page = Math.max(0, Math.min(page, pages - 1));
        render();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        int pages = Math.max(1, (kits.size() + 44) / 45);
        int start = page * 45;
        for (int i = 0; i < 45 && start + i < kits.size(); i++) {
            CustomKit kit = kits.get(start + i);
            String editHint = target == null ? Messages.raw("kit.action-edit") : "&eShift-left-click &7to edit this kit.";
            String pickHint = target == null ? null : Messages.raw("menu.action-pick-specific", target.getName());
            java.util.List<String> lines = new java.util.ArrayList<String>();
            if (pickHint != null) {
                lines.add(pickHint);
            }
            lines.add(editHint);
            lines.add(Messages.raw("kit.action-delete"));
            inventory.setItem(i, SavedKitsMenu.kitIcon(kit, lines.toArray(new String[0])));
        }
        if (kits.isEmpty()) {
            inventory.setItem(22, ItemBuilder.of(Compat.material("chest", "chest", "stone"))
                    .name(Messages.raw("kit.no-kits"))
                    .lore(Messages.raw("kit.no-kits-hint")).build());
        }
        inventory.setItem(45, page > 0 ? prevButton() : paneFiller());
        inventory.setItem(47, backButton());
        inventory.setItem(49, ItemBuilder.of(Compat.material("emerald", "emerald", "diamond"))
                .name(Messages.raw("menu.create-from-inv-name"))
                .lore(Messages.raw("menu.create-from-inv-lore")).build());
        inventory.setItem(53, page + 1 < pages ? nextButton() : closeButton());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 47) {
            click();
            if (target != null) {
                Player online = Bukkit.getPlayer(target.getUniqueId());
                if (online != null) {
                    open(new KitSelectMenu(plugin, viewer, online));
                    return;
                }
            }
            open(new HubMenu(plugin, viewer));
            return;
        }
        if (slot == 49) {
            click();
            close();
            viewer.sendMessage(Messages.msg("kit.creator-hint"));
            return;
        }
        if (slot == 45 && page > 0) {
            click();
            open(new MyKitsMenu(plugin, viewer, target, page - 1));
            return;
        }
        int pages = Math.max(1, (kits.size() + 44) / 45);
        if (slot == 53) {
            click();
            if (page + 1 < pages) {
                open(new MyKitsMenu(plugin, viewer, target, page + 1));
            } else {
                close();
            }
            return;
        }
        if (slot >= 0 && slot < 45) {
            int index = page * 45 + slot;
            if (index >= kits.size()) {
                return;
            }
            CustomKit kit = kits.get(index);
            if (event.isRightClick()) {
                click();
                open(new DeleteKitConfirmMenu(plugin, viewer, target, kit.getKey()));
                return;
            }
            if (event.isShiftClick()) {
                click();
                closeForEditor(kit.getKey());
                return;
            }
            // Plain left click.
            click();
            if (target != null) {
                Player online = Bukkit.getPlayer(target.getUniqueId());
                if (online == null) {
                    viewer.sendMessage(Messages.msg("general.player-not-found", target.getName()));
                    open(new MyKitsMenu(plugin, viewer, null, page));
                    return;
                }
                open(new RequestConfirmMenu(plugin, viewer, online, KitChoice.customKit(kit.getKey())));
            } else {
                closeForEditor(kit.getKey());
            }
        }
    }

    private void closeForEditor(final String key) {
        final Player backTarget = target;
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (viewer.isOnline()) {
                    viewer.openInventory(new KitEditorMenu(plugin, viewer, key, key, backTarget).getInventory());
                }
            }
        });
    }
}
