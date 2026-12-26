package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.KitChoice;
import com.chiragwastaken.activeduels.kit.PremadeKit;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.List;

/** Kit picker shown after /duels <player>. Premade kits + bring-your-own-kit entry points. */
public final class KitSelectMenu extends Menu {
    private static final int[] CONTENT_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
    };
    private static final int PAGE_SIZE = CONTENT_SLOTS.length;

    private final Player target;
    private final int page;
    private final List<PremadeKit> kits;

    public KitSelectMenu(ActiveDuelsPlugin plugin, Player viewer, Player target) {
        this(plugin, viewer, target, 0);
    }

    public KitSelectMenu(ActiveDuelsPlugin plugin, Player viewer, Player target, int page) {
        super(plugin, viewer, 54, Messages.raw("menu.kit-title"));
        this.target = target;
        this.kits = plugin.getKitManager().premades();
        int pages = Math.max(1, (kits.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        this.page = Math.max(0, Math.min(page, pages - 1));
        render();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        inventory.setItem(4, head(target.getUniqueId(), target.getName(),
                Messages.raw("menu.target-info-name", target.getName()),
                Messages.raw("menu.target-info-lore")));

        int pages = Math.max(1, (kits.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int start = page * PAGE_SIZE;
        for (int i = 0; i < PAGE_SIZE && start + i < kits.size(); i++) {
            PremadeKit kit = kits.get(start + i);
            Material icon = kit.getIcon();
            if (Compat.isAir(icon)) {
                icon = Compat.material("chest", "stone");
            }
            String description = kit.getDescription() == null || kit.getDescription().isEmpty()
                    ? "&7Premade duel kit." : kit.getDescription();
            inventory.setItem(CONTENT_SLOTS[i], ItemBuilder.of(icon)
                    .name(kit.getDisplayName())
                    .lore(description,
                            Messages.raw("menu.kit-lore-enchanted"),
                            "",
                            Messages.raw("menu.kit-lore-click"))
                    .build());
        }
        if (kits.isEmpty()) {
            inventory.setItem(22, ItemBuilder.of(Compat.material("barrier", "redstone_torch", "stick"))
                    .name("&cNo premade kits configured")
                    .lore("&7An admin can add kits with &f/ad kit create <id> <name>&7.").build());
        }

        inventory.setItem(38, ItemBuilder.of(Compat.material("chest", "chest", "stone"))
                .name(Messages.raw("menu.own-inventory-name"))
                .lore(Messages.raw("menu.own-inventory-lore")).build());
        inventory.setItem(40, ItemBuilder.of(Compat.material("ender_chest", "chest", "stone"))
                .name(Messages.raw("menu.saved-kits-name"))
                .lore(Messages.raw("menu.saved-kits-lore"),
                        "&7Saved kits: &f" + plugin.getKitManager().customKitCount(viewer.getUniqueId())).build());
        inventory.setItem(42, ItemBuilder.of(Compat.material("name_tag", "book", "paper"))
                .name(Messages.raw("menu.manage-kits-name"))
                .lore(Messages.raw("menu.manage-kits-lore")).build());

        inventory.setItem(45, page > 0 ? prevButton() : paneFiller());
        inventory.setItem(47, backButton());
        inventory.setItem(49, ItemBuilder.of(Compat.material("paper", "paper", "stone"))
                .name(Messages.raw("menu.page-info-name"))
                .lore(Messages.raw("menu.page-info-lore", String.valueOf(page + 1), String.valueOf(pages))).build());
        inventory.setItem(53, page + 1 < pages ? nextButton() : paneFiller());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        Player online = org.bukkit.Bukkit.getPlayer(target.getUniqueId());
        if (online == null) {
            viewer.sendMessage(Messages.msg("general.player-not-found", target.getName()));
            close();
            return;
        }
        if (slot == 45 && page > 0) {
            click();
            open(new KitSelectMenu(plugin, viewer, online, page - 1));
            return;
        }
        int pages = Math.max(1, (kits.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (slot == 53 && page + 1 < pages) {
            click();
            open(new KitSelectMenu(plugin, viewer, online, page + 1));
            return;
        }
        if (slot == 47) {
            click();
            open(new HubMenu(plugin, viewer));
            return;
        }
        if (slot == 38) {
            click();
            open(new RequestConfirmMenu(plugin, viewer, online, KitChoice.ownInventory()));
            return;
        }
        if (slot == 40) {
            click();
            open(new SavedKitsMenu(plugin, viewer, online, 0));
            return;
        }
        if (slot == 42) {
            click();
            open(new MyKitsMenu(plugin, viewer, online, 0));
            return;
        }
        for (int i = 0; i < CONTENT_SLOTS.length; i++) {
            if (CONTENT_SLOTS[i] == slot) {
                int index = page * PAGE_SIZE + i;
                if (index < kits.size()) {
                    click();
                    open(new KitConfirmMenu(plugin, viewer, online, kits.get(index).getId(), false));
                }
                return;
            }
        }
    }
}
