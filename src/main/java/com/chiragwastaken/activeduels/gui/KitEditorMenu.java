package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.CustomKit;
import com.chiragwastaken.activeduels.kit.KitManager;
import com.chiragwastaken.activeduels.kit.PremadeKit;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/**
 * Safe kit editor. Slots 0-40 hold the kit (36 storage, boots, leggings, chestplate, helmet, offhand).
 *
 * <p>Items can only flow INTO the kit: pick up an item from your own inventory, then left-click a
 * kit slot to place the stack (or right-click to place one). Clicking a kit slot with an empty cursor
 * removes that kit item. Kit items can never be put on the cursor, so they cannot be stolen or
 * duplicated. Shift-clicks, hotbar swaps, drags and double-clicks are blocked.</p>
 */
public final class KitEditorMenu extends Menu {
    private static final int EDIT_SLOTS = 41;
    private static final int SAVE_SLOT = 45;
    private static final int CLEAR_SLOT = 47;
    private static final int HELP_SLOT = 49;
    private static final int CANCEL_SLOT = 53;

    private final boolean premade;
    private final String kitKey;
    private final String displayName;
    private final Player backTarget;
    private final ItemStack[] originalContents;
    private final int originalHeldSlot;
    private boolean saved;
    private boolean restored;

    /** Personal kit editor (existing or new blank kit). */
    public KitEditorMenu(ActiveDuelsPlugin plugin, Player viewer, String kitKey, String displayName, Player backTarget) {
        super(plugin, viewer, 54, titleFor(plugin, displayName, false));
        this.premade = false;
        this.kitKey = KitManager.normalizeKey(kitKey);
        this.displayName = displayName == null || displayName.isEmpty() ? kitKey : displayName;
        this.backTarget = backTarget;
        this.originalContents = snapshotInventory(viewer);
        this.originalHeldSlot = viewer.getInventory().getHeldItemSlot();
        loadInitial(plugin.getKitManager().getCustomKit(viewer.getUniqueId(), this.kitKey));
    }

    /** Premade kit editor for admins. */
    public KitEditorMenu(ActiveDuelsPlugin plugin, Player viewer, String premadeId) {
        super(plugin, viewer, 54, titleFor(plugin, premadeTitle(plugin, premadeId), true));
        this.premade = true;
        this.kitKey = KitManager.normalizeKey(premadeId);
        this.displayName = premadeTitle(plugin, premadeId);
        this.backTarget = null;
        this.originalContents = snapshotInventory(viewer);
        this.originalHeldSlot = viewer.getInventory().getHeldItemSlot();
        PremadeKit kit = plugin.getKitManager().getPremade(this.kitKey);
        loadInitial(kit == null ? null : new CustomKit(kit.getId(), kit.getDisplayName(), kit.getItems()));
    }

    private static ItemStack[] snapshotInventory(Player player) {
        ItemStack[] contents = player.getInventory().getContents();
        ItemStack[] copy = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        return copy;
    }

    /**
     * Returns every item the player was carrying when the editor opened. Placing items into the
     * kit creates template copies; the player's own items are never consumed. This runs on save,
     * cancel, closing the GUI, quitting and plugin shutdown, and is idempotent.
     */
    public void restoreOriginalInventory() {
        if (restored) {
            return;
        }
        restored = true;
        try {
            viewer.setItemOnCursor(null);
        } catch (Throwable ignored) {
        }
        try {
            org.bukkit.inventory.PlayerInventory inv = viewer.getInventory();
            inv.clear();
            int limit = Math.min(inv.getSize(), originalContents.length);
            for (int i = 0; i < limit; i++) {
                ItemStack item = originalContents[i];
                inv.setItem(i, item == null ? null : item.clone());
            }
            inv.setHeldItemSlot(originalHeldSlot);
            viewer.updateInventory();
        } catch (Throwable ignored) {
        }
    }

    private static String titleFor(ActiveDuelsPlugin plugin, String name, boolean premade) {
        String stripped = Text.strip(stripColors(name));
        return Messages.raw("menu.edit-title") + " &8• &e" + Text.truncate(stripped, 14);
    }

    private static String stripColors(String value) {
        return value == null ? "" : value.replace('&', '\u00A7');
    }

    private static String premadeTitle(ActiveDuelsPlugin plugin, String id) {
        PremadeKit kit = plugin.getKitManager().getPremade(id);
        return kit == null ? id : kit.getDisplayName();
    }

    private void loadInitial(CustomKit kit) {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        if (kit != null) {
            List<ItemStack> items = kit.getItems();
            for (int i = 0; i < EDIT_SLOTS && i < items.size(); i++) {
                ItemStack item = items.get(i);
                inventory.setItem(i, Compat.isAir(item) ? null : item.clone());
            }
        } else {
            for (int i = 0; i < EDIT_SLOTS; i++) {
                inventory.setItem(i, null);
            }
        }
        inventory.setItem(SAVE_SLOT, ItemBuilder.of(Compat.material("lime_wool", "emerald_block", "emerald"))
                .name(Messages.raw("kit.save-close"))
                .lore("&7Save this kit and return.").glow(true).build());
        inventory.setItem(CLEAR_SLOT, ItemBuilder.of(Compat.material("red_wool", "redstone_block", "stone"))
                .name(Messages.raw("kit.clear-all"))
                .lore("&7Remove every item from this kit.").build());
        inventory.setItem(HELP_SLOT, ItemBuilder.of(Compat.material("book", "book", "paper"))
                .name(Messages.raw("kit.editor-help"))
                .lore(Messages.raw("kit.edit-help")).build());
        inventory.setItem(CANCEL_SLOT, ItemBuilder.of(Compat.material("barrier", "redstone_torch", "stick"))
                .name(Messages.raw("kit.cancel"))
                .lore("&7Discard changes and go back.").build());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        if (saved) {
            event.setCancelled(true);
            return;
        }
        int raw = event.getRawSlot();
        ClickType type = event.getClick();
        boolean shift = event.isShiftClick();
        boolean special = shift || type == ClickType.DOUBLE_CLICK || type == ClickType.NUMBER_KEY
                || "SWAP_OFFHAND".equals(type.name()) || type == ClickType.CREATIVE || type == ClickType.MIDDLE;

        if (raw < 0) {
            event.setCancelled(true);
            return;
        }

        if (raw < 54) {
            // Top inventory: every click is handled manually.
            event.setCancelled(true);
            if (raw >= EDIT_SLOTS) {
                if (type == ClickType.LEFT || type == ClickType.RIGHT) {
                    handleButton(raw);
                }
                return;
            }
            if (special || (type != ClickType.LEFT && type != ClickType.RIGHT)) {
                return;
            }
            ItemStack cursor = event.getCursor();
            if (Compat.isAir(cursor)) {
                // Empty cursor on a kit slot removes that slot's item.
                inventory.setItem(raw, null);
                click();
            } else {
                ItemStack supplied = cursor.clone();
                if (type == ClickType.RIGHT && supplied.getAmount() > 1) {
                    supplied.setAmount(1);
                    ItemStack rest = cursor.clone();
                    rest.setAmount(cursor.getAmount() - 1);
                    event.setCursor(rest);
                    setCursor(rest);
                } else {
                    event.setCursor(null);
                    setCursor(null);
                }
                inventory.setItem(raw, supplied);
                Compat.sound(viewer, "entity.item.pickup", 0.4F, 1.6F);
            }
            sync();
            return;
        }

        // Player inventory: only plain left/right clicks are allowed so the player can supply their own items.
        if (special || (type != ClickType.LEFT && type != ClickType.RIGHT)) {
            event.setCancelled(true);
        }
    }

    private void handleButton(int raw) {
        if (raw == SAVE_SLOT) {
            save();
        } else if (raw == CLEAR_SLOT) {
            click();
            for (int i = 0; i < EDIT_SLOTS; i++) {
                inventory.setItem(i, null);
            }
            sync();
        } else if (raw == HELP_SLOT) {
            click();
            viewer.sendMessage(Messages.msg("kit.edit-help"));
        } else if (raw == CANCEL_SLOT) {
            click();
            saved = true; // suppress duplicate "discarded" handling (nothing to clean up either way)
            cancelAndReturn();
        }
    }

    private void save() {
        List<ItemStack> items = new ArrayList<ItemStack>(EDIT_SLOTS);
        for (int i = 0; i < EDIT_SLOTS; i++) {
            ItemStack item = inventory.getItem(i);
            items.add(Compat.isAir(item) ? null : item.clone());
        }
        if (KitManager.countItems(items) == 0) {
            denyClick();
            viewer.sendMessage(Messages.msg("kit.empty"));
            return;
        }
        KitManager kits = plugin.getKitManager();
        if (premade) {
            PremadeKit kit = kits.getPremade(kitKey);
            if (kit == null) {
                viewer.sendMessage(Messages.msg("kit.premade-not-found", kitKey));
                close();
                return;
            }
            kit.setItems(items);
            kits.updatePremade(kit);
            saved = true;
            click();
            viewer.sendMessage(Messages.msg("kit.saved-admin", kit.getDisplayName()));
            restoreOriginalInventory();
            close();
            return;
        }
        boolean existed = kits.getCustomKit(viewer.getUniqueId(), kitKey) != null;
        boolean ok = kits.saveCustomKit(viewer.getUniqueId(), kitKey, displayName, items);
        if (!ok) {
            denyClick();
            viewer.sendMessage(Messages.msg("kit.limit-reached", String.valueOf(plugin.getSettings().customKitsPerPlayer)));
            return;
        }
        saved = true;
        click();
        viewer.sendMessage(Messages.msg("kit.saved", displayName));
        if (!existed) {
            viewer.sendMessage(Messages.msg("kit.created-empty", displayName));
        }
        restoreOriginalInventory();
        final Player target = backTarget;
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (viewer.isOnline()) {
                    viewer.openInventory(new MyKitsMenu(plugin, viewer, target, 0).getInventory());
                }
            }
        });
    }

    private void cancelAndReturn() {
        final Player target = backTarget;
        restoreOriginalInventory();
        if (premade) {
            close();
            return;
        }
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (viewer.isOnline()) {
                    viewer.openInventory(new MyKitsMenu(plugin, viewer, target, 0).getInventory());
                }
            }
        });
    }

    private void setCursor(ItemStack item) {
        try {
            viewer.setItemOnCursor(item);
        } catch (Throwable ignored) {
        }
    }

    private void sync() {
        try {
            viewer.updateInventory();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onClose(InventoryCloseEvent event) {
        // Custom inventory contents are discarded with the view. Return the player's own items
        // that were used as templates while editing.
        restoreOriginalInventory();
    }
}
