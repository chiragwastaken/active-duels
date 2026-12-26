package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.duel.DuelRequest;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Incoming request inbox: left-click accepts, right-click declines. */
public final class RequestsMenu extends Menu {
    private List<DuelRequest> requests;

    public RequestsMenu(ActiveDuelsPlugin plugin, Player viewer) {
        super(plugin, viewer, 54, Messages.raw("menu.requests-title"));
        render();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        requests = plugin.getRequestManager().incoming(viewer);
        int[] slots = contentSlots();
        if (requests.isEmpty()) {
            inventory.setItem(22, ItemBuilder.of(Compat.material("paper", "paper", "stone"))
                    .name(Messages.raw("menu.incoming-none-name"))
                    .lore(Messages.raw("menu.incoming-none-lore")).build());
        } else {
            for (int i = 0; i < requests.size() && i < slots.length; i++) {
                DuelRequest request = requests.get(i);
                String description = Text.strip(plugin.getRequestManager().describeChoice(request.getSender(), request.getChoice()));
                inventory.setItem(slots[i], head(request.getSender(), request.getSenderName(),
                        Messages.raw("menu.incoming-item-name", request.getSenderName()),
                        Messages.raw("menu.incoming-lore-kit", description),
                        "&7Status: &aReady",
                        "",
                        Messages.raw("menu.incoming-lore-accept"),
                        Messages.raw("menu.incoming-lore-deny")));
            }
            if (requests.size() > slots.length) {
                // The inbox shows the newest 28 requests; the rest can still be accepted by command.
                inventory.setItem(49, ItemBuilder.of(Compat.material("paper", "paper", "stone"))
                        .name("&eMore requests")
                        .lore("&7There are &f" + (requests.size() - slots.length) + " &7older requests.",
                                "&7Use &f/ad accept <player> &7or &f/ad deny <player>&7.").build());
            }
        }
        inventory.setItem(45, backButton());
        inventory.setItem(53, closeButton());
    }

    private int[] contentSlots() {
        int[] slots = new int[28];
        int index = 0;
        for (int row = 0; row < 4; row++) {
            for (int col = 1; col <= 7; col++) {
                slots[index++] = row * 9 + col;
            }
        }
        return slots;
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 45) {
            click();
            open(new HubMenu(plugin, viewer));
            return;
        }
        if (slot == 53) {
            click();
            close();
            return;
        }
        int index = -1;
        int[] slots = contentSlots();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == slot) {
                index = i;
                break;
            }
        }
        if (index < 0 || index >= requests.size()) {
            return;
        }
        DuelRequest request = requests.get(index);
        if (event.isRightClick()) {
            click();
            boolean denied = plugin.getRequestManager().deny(viewer, request.getSenderName());
            if (!denied) {
                viewer.sendMessage(Messages.msg("duel.request-not-found"));
            }
            render();
        } else if (event.isLeftClick()) {
            click();
            boolean wasFighter = plugin.getDuelManager().isFighter(viewer.getUniqueId());
            plugin.getRequestManager().accept(viewer, request.getSenderName());
            if (!wasFighter && plugin.getDuelManager().isFighter(viewer.getUniqueId())) {
                close();
            } else {
                render();
            }
        }
    }
}
