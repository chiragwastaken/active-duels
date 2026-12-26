package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** Base class for every ActiveDuels chest GUI. */
public abstract class Menu implements InventoryHolder {
    protected final ActiveDuelsPlugin plugin;
    protected final Player viewer;
    protected final Inventory inventory;

    protected Menu(ActiveDuelsPlugin plugin, Player viewer, int size, String title) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, size, Text.c(title));
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    public Player getViewer() {
        return viewer;
    }

    /** Default: cancel everything and let the subclass react to the raw slot. */
    public abstract void onClick(InventoryClickEvent event);

    public void onClose(InventoryCloseEvent event) {
    }

    protected void fill(ItemStack filler) {
        for (int i = 0; i < inventory.getSize(); i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler);
            }
        }
    }

    protected static ItemStack paneFiller() {
        return ItemBuilder.filler(Compat.material("gray_stained_glass_pane", "glass_pane", "stone_pressure_plate"));
    }

    protected static ItemStack paneFiller(Material material) {
        return ItemBuilder.filler(material);
    }

    protected static ItemStack button(Material material, String name, String... lore) {
        return ItemBuilder.of(material).name(name).lore(lore).build();
    }

    protected static ItemStack button(ItemStack base, String name, String... lore) {
        return ItemBuilder.of(base).name(name).lore(lore).build();
    }

    protected void open(final Menu next) {
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (next != null && viewer.isOnline()) {
                    viewer.openInventory(next.getInventory());
                }
            }
        });
    }

    protected void close() {
        Bukkit.getScheduler().runTask(plugin, new Runnable() {
            @Override
            public void run() {
                if (viewer.isOnline()) {
                    viewer.closeInventory();
                }
            }
        });
    }

    protected void click() {
        Compat.sound(viewer, "ui.button.click", 0.7F, 1.2F);
    }

    protected void denyClick() {
        Compat.sound(viewer, "block.note_block.bass", 0.6F, 0.7F);
    }

    protected static ItemStack head(java.util.UUID uuid, String ownerName, String name, String... lore) {
        ItemStack head = Compat.playerHead(uuid, ownerName);
        if (head == null) {
            head = new ItemStack(Compat.material("player_head", "skull_item", "stone"));
        }
        return ItemBuilder.of(head).name(name).lore(lore).build();
    }

    protected static List<String> loreList(String... lines) {
        List<String> list = new ArrayList<String>();
        for (String line : lines) {
            if (line != null) {
                list.add(Text.c(line));
            }
        }
        return list;
    }

    protected static String pageName(int page, int pages) {
        return Messages.raw("menu.page", String.valueOf(page), String.valueOf(Math.max(1, pages)));
    }

    protected static ItemStack backButton() {
        return ItemBuilder.of(Compat.material("arrow", "arrow", "stick"))
                .name(Messages.raw("menu.back")).lore("&7Return to the previous menu.").build();
    }

    protected static ItemStack closeButton() {
        return ItemBuilder.of(Compat.material("barrier", "redstone_torch", "stick"))
                .name(Messages.raw("menu.close")).build();
    }

    protected static ItemStack prevButton() {
        return ItemBuilder.of(Compat.material("spectral_arrow", "arrow", "stick"))
                .name(Messages.raw("menu.prev")).build();
    }

    protected static ItemStack nextButton() {
        return ItemBuilder.of(Compat.material("spectral_arrow", "arrow", "stick"))
                .name(Messages.raw("menu.next")).build();
    }
}
