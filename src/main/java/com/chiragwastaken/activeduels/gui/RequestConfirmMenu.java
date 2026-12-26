package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.kit.KitChoice;
import com.chiragwastaken.activeduels.kit.KitManager;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Confirmation screen for own-inventory and personal-kit challenges. */
public final class RequestConfirmMenu extends Menu {
    private final Player target;
    private final KitChoice choice;

    public RequestConfirmMenu(ActiveDuelsPlugin plugin, Player viewer, Player target, KitChoice choice) {
        super(plugin, viewer, 27, Messages.raw("menu.confirm-title"));
        this.target = target;
        this.choice = choice;
        render();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        inventory.setItem(4, head(target.getUniqueId(), target.getName(),
                "&7Duel request to &f" + target.getName(),
                "&7Check the details and send when ready."));

        boolean valid = plugin.getRequestManager().validateChoice(viewer.getUniqueId(), choice) == null;
        ItemStack icon;
        if (!valid) {
            icon = ItemBuilder.of(Compat.material("barrier", "redstone_torch", "stick"))
                    .name(Messages.raw("menu.confirm-no-kit")).build();
        } else if (choice.getMode() == KitChoice.Mode.OWN_INVENTORY) {
            icon = ItemBuilder.of(Compat.material("chest", "chest", "stone"))
                    .name(Messages.raw("menu.confirm-own-name"))
                    .lore(Messages.raw("menu.confirm-own-lore", target.getName()),
                            "",
                            Messages.raw("menu.confirm-own-note"),
                            "",
                            Messages.raw("menu.confirm-requested", target.getName()))
                    .build();
        } else {
            CustomKit kit = plugin.getKitManager().getCustomKit(viewer.getUniqueId(), choice.getKitId());
            if (kit == null) {
                icon = ItemBuilder.of(Compat.material("barrier", "redstone_torch", "stick"))
                        .name(Messages.raw("menu.confirm-no-kit")).build();
                valid = false;
            } else {
                ItemStack base = KitManager.firstItem(kit.getItems());
                if (Compat.isAir(base)) {
                    base = new ItemStack(Compat.material("chest", "chest", "stone"));
                }
                icon = ItemBuilder.of(base)
                        .name("&b" + kit.getDisplayName())
                        .lore(Messages.raw("menu.confirm-custom-note"),
                                Messages.raw("menu.kit-items-count", String.valueOf(KitManager.countItems(kit.getItems()))),
                                "",
                                Messages.raw("menu.confirm-requested", target.getName()))
                        .build();
            }
        }
        inventory.setItem(11, icon);

        if (valid) {
            inventory.setItem(15, ItemBuilder.of(Compat.material("lime_wool", "emerald_block", "emerald"))
                    .name(Messages.raw("menu.confirm-kit-send-name"))
                    .lore("&7Send a &f" + Text.strip(plugin.getRequestManager().describeChoice(viewer.getUniqueId(), choice)) + " &7request to &f" + target.getName() + "&7.",
                            "",
                            "&aClick to send the request.")
                    .glow(true).build());
        }
        inventory.setItem(22, ItemBuilder.of(Compat.material("arrow", "arrow", "stick"))
                .name(Messages.raw("menu.confirm-back-name"))
                .lore(Messages.raw("menu.confirm-back-lore")).build());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 22) {
            click();
            Player online = Bukkit.getPlayer(target.getUniqueId());
            if (online == null) {
                viewer.sendMessage(Messages.msg("general.player-not-found", target.getName()));
                close();
            } else {
                open(new KitSelectMenu(plugin, viewer, online));
            }
            return;
        }
        if (slot == 15) {
            if (plugin.getRequestManager().validateChoice(viewer.getUniqueId(), choice) != null) {
                denyClick();
                viewer.sendMessage(Messages.msg("duel.kit-unavailable"));
                close();
                return;
            }
            Player online = Bukkit.getPlayer(target.getUniqueId());
            if (online == null) {
                viewer.sendMessage(Messages.msg("general.player-not-found", target.getName()));
                close();
                return;
            }
            if (plugin.getRequestManager().sendRequest(viewer, online, choice)) {
                click();
                close();
            } else {
                denyClick();
            }
        }
    }
}
