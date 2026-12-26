package com.chiragwastaken.activeduels.util;

import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Fluent item builder built only on ItemMeta APIs present since 1.13. */
public final class ItemBuilder {
    private final ItemStack item;
    private final ItemMeta meta;
    private String name;
    private final List<String> lore = new ArrayList<String>();
    private boolean glow;

    private ItemBuilder(ItemStack item) {
        this.item = item.clone();
        this.meta = this.item.getItemMeta();
    }

    public static ItemBuilder of(Material material) {
        return new ItemBuilder(new ItemStack(material, 1));
    }

    public static ItemBuilder of(ItemStack base) {
        if (base == null) {
            return of(Material.AIR);
        }
        return new ItemBuilder(base);
    }

    public static ItemBuilder of(String material, String fallback) {
        return of(Compat.material(material, fallback));
    }

    public ItemBuilder amount(int amount) {
        item.setAmount(Math.max(1, Math.min(64, amount)));
        return this;
    }

    public ItemBuilder name(String name) {
        this.name = Text.c(name);
        return this;
    }

    public ItemBuilder lore(String... lines) {
        for (String line : lines) {
            if (line != null) {
                this.lore.add(Text.c(line));
            }
        }
        return this;
    }

    public ItemBuilder lore(List<String> lines) {
        if (lines != null) {
            for (String line : lines) {
                if (line != null) {
                    this.lore.add(Text.c(line));
                }
            }
        }
        return this;
    }

    public ItemBuilder blankLore() {
        this.lore.add("");
        return this;
    }

    public ItemBuilder glow(boolean glow) {
        this.glow = glow;
        return this;
    }

    public ItemStack build() {
        if (meta != null) {
            if (name != null) {
                meta.setDisplayName(name);
            }
            if (!lore.isEmpty()) {
                meta.setLore(new ArrayList<String>(lore));
            }
            if (glow) {
                try {
                    Enchantment unbreaking = null;
                    try {
                        unbreaking = Enchantment.getByKey(org.bukkit.NamespacedKey.minecraft("unbreaking"));
                    } catch (Throwable ignored) {
                    }
                    if (unbreaking == null) {
                        try {
                            unbreaking = Enchantment.getByName("UNBREAKING");
                        } catch (Throwable ignored) {
                        }
                    }
                    if (unbreaking != null) {
                        meta.addEnchant(unbreaking, 1, true);
                        try {
                            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                        } catch (Throwable ignored) {
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    public static ItemStack simple(Material material, String name, String... lore) {
        return of(material).name(name).lore(lore).build();
    }

    public static ItemStack filler(Material material) {
        if (Compat.isAir(material)) {
            material = Compat.material("glass_pane", "stone_slab");
        }
        ItemStack pane = of(material).name(" ").build();
        ItemMeta meta = pane.getItemMeta();
        if (meta != null) {
            // Filler panes must never show a tooltip.
            try {
                meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_POTION_EFFECTS);
            } catch (Throwable ignored) {
            }
            pane.setItemMeta(meta);
        }
        return pane;
    }

    public static List<String> loreOf(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return new ArrayList<String>();
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasLore() || meta.getLore() == null) {
            return new ArrayList<String>();
        }
        return new ArrayList<String>(meta.getLore());
    }
}
