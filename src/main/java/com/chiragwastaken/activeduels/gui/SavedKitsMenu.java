package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.kit.KitChoice;
import com.chiragwastaken.activeduels.kit.KitManager;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Pick one of your saved personal kits for a challenge. */
public final class SavedKitsMenu extends Menu {
    private final Player target;
    private final int page;
    private final List<CustomKit> kits;

    public SavedKitsMenu(ActiveDuelsPlugin plugin, Player viewer, Player target, int page) {
        super(plugin, viewer, 54, Messages.raw("menu.saved-kits-title"));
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
            inventory.setItem(i, kitIcon(kit, Messages.raw("menu.action-pick-specific", target.getName())));
        }
        if (kits.isEmpty()) {
            inventory.setItem(22, ItemBuilder.of(Compat.material("chest", "chest", "stone"))
                    .name(Messages.raw("kit.no-kits"))
                    .lore(Messages.raw("kit.no-kits-hint")).build());
        }
        inventory.setItem(45, page > 0 ? prevButton() : paneFiller());
        inventory.setItem(47, backButton());
        inventory.setItem(49, ItemBuilder.of(Compat.material("paper", "paper", "stone")).name(pageName(page + 1, pages)).build());
        inventory.setItem(53, page + 1 < pages ? nextButton() : paneFiller());
    }

    static ItemStack kitIcon(CustomKit kit, String... extraLore) {
        ItemStack base = KitManager.firstItem(kit.getItems());
        if (Compat.isAir(base)) {
            base = new ItemStack(Compat.material("chest", "chest", "stone"));
        }
        ItemBuilder builder = ItemBuilder.of(base).name("&b" + kit.getDisplayName())
                .lore(Messages.raw("menu.kit-items-count", String.valueOf(KitManager.countItems(kit.getItems()))));
        if (extraLore != null) {
            for (String line : extraLore) {
                builder.lore(line);
            }
        }
        return builder.build();
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 47) {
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
        if (slot == 45 && page > 0) {
            click();
            open(new SavedKitsMenu(plugin, viewer, target, page - 1));
            return;
        }
        int pages = Math.max(1, (kits.size() + 44) / 45);
        if (slot == 53 && page + 1 < pages) {
            click();
            open(new SavedKitsMenu(plugin, viewer, target, page + 1));
            return;
        }
        if (slot >= 0 && slot < 45) {
            int index = page * 45 + slot;
            if (index < kits.size()) {
                Player online = Bukkit.getPlayer(target.getUniqueId());
                if (online == null) {
                    viewer.sendMessage(Messages.msg("general.player-not-found", target.getName()));
                    close();
                    return;
                }
                click();
                open(new RequestConfirmMenu(plugin, viewer, online, KitChoice.customKit(kits.get(index).getKey())));
            }
        }
    }
}
