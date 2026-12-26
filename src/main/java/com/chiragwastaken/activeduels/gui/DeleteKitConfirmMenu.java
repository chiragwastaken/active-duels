package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

/** Small confirmation screen before deleting a personal kit. */
public final class DeleteKitConfirmMenu extends Menu {
    private final Player target;
    private final String kitKey;

    public DeleteKitConfirmMenu(ActiveDuelsPlugin plugin, Player viewer, Player target, String kitKey) {
        super(plugin, viewer, 27, Messages.raw("menu.delete-title"));
        this.target = target;
        this.kitKey = kitKey;
        render();
    }

    private String kitName() {
        CustomKit kit = plugin.getKitManager().getCustomKit(viewer.getUniqueId(), kitKey);
        return kit == null ? kitKey : kit.getDisplayName();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        inventory.setItem(11, ItemBuilder.of(Compat.material("red_wool", "redstone_block", "stone"))
                .name(Messages.raw("kit.delete-confirm", kitName()))
                .lore("&7This permanently removes the saved kit.", "&7Your inventory is never touched.").build());
        inventory.setItem(13, ItemBuilder.of(Compat.material("paper", "paper", "stone"))
                .name("&e" + kitName())
                .lore("&7Pick an option below.").build());
        inventory.setItem(15, ItemBuilder.of(Compat.material("lime_wool", "emerald_block", "emerald"))
                .name(Messages.raw("kit.delete-cancel"))
                .lore("&7Keep this kit.").build());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 11) {
            click();
            String removedName = kitName();
            boolean removed = plugin.getKitManager().deleteCustomKit(viewer.getUniqueId(), kitKey);
            if (removed) {
                viewer.sendMessage(Messages.msg("kit.deleted", removedName));
            } else {
                viewer.sendMessage(Messages.msg("kit.not-found", kitKey));
            }
            open(new MyKitsMenu(plugin, viewer, target, 0));
        } else if (slot == 15) {
            click();
            open(new MyKitsMenu(plugin, viewer, target, 0));
        }
    }
}
