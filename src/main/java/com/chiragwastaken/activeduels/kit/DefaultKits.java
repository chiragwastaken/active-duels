package com.chiragwastaken.activeduels.kit;

import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Builds the six starter ladder kits. Every item is looked up by name at runtime with
 * version-appropriate fallbacks:
 *
 * <ul>
 *   <li>Copper gear needs 1.21.9+; before that the kit falls back to chainmail + stone.</li>
 *   <li>Netherite needs 1.16+; before that the kit falls back to diamond.</li>
 *   <li>Spears need 1.21.11+; before that a tier-matched sword takes the spear slot.</li>
 * </ul>
 */
public final class DefaultKits {
    private DefaultKits() {
    }

    public static LinkedHashMap<String, PremadeKit> create() {
        LinkedHashMap<String, PremadeKit> kits = new LinkedHashMap<String, PremadeKit>();

        kits.put("ladder", build(
                "ladder", "&a&lLadder", "&7Leather armour and wooden tools. The first rung of the ladder.",
                new String[]{"wooden_sword"}, "wooden", null, "leather", null,
                "&7Leather + wood. A fair starting point."));

        kits.put("copper", build(
                "copper", "&6&lCopper", "&7Copper armour and tools on 1.21.9+. Older servers use chainmail and stone.",
                new String[]{"copper_sword", "stone_sword"}, "copper", "stone", "copper", "chainmail",
                "&7Copper gear with chainmail + stone fallback."));

        kits.put("iron", build(
                "iron", "&f&lIron", "&7Full iron armour with iron tools. The classic reliable duel kit.",
                new String[]{"iron_sword"}, "iron", null, "iron", null,
                "&7Full iron gear."));

        kits.put("gold", build(
                "gold", "&e&lGold", "&7Golden armour and tools. Fast and enchantable, but fragile.",
                new String[]{"golden_sword"}, "golden", null, "golden", null,
                "&7Golden gear: high enchantability, low durability."));

        kits.put("diamond", build(
                "diamond", "&b&lDiamond", "&7Full diamond armour with diamond tools. Strong, balanced, iconic.",
                new String[]{"diamond_sword"}, "diamond", null, "diamond", null,
                "&7Full diamond gear."));

        kits.put("netherite", build(
                "netherite", "&5&lNetherite", "&7Top-tier netherite armour and tools. Older servers fall back to diamond.",
                new String[]{"netherite_sword", "diamond_sword"}, "netherite", "diamond", "netherite", "diamond",
                "&7Full netherite gear with diamond fallback."));

        return kits;
    }

    private static PremadeKit build(String id, String displayName, String description, String[] iconCandidates,
                                    String toolTier, String toolFallback, String armorTier, String armorFallback,
                                    String tierLore) {
        List<ItemStack> items = new ArrayList<ItemStack>();
        for (int i = 0; i < PremadeKit.SLOT_COUNT; i++) {
            items.add(null);
        }

        items.set(0, tierItem(toolTier, toolFallback, "sword", tierLore));
        items.set(1, tierItem(toolTier, toolFallback, "pickaxe", tierLore));
        items.set(2, tierItem(toolTier, toolFallback, "axe", tierLore));
        items.set(3, spearItem(toolTier, toolFallback, tierLore));
        // Starter supplies carried by every kit: 16 building blocks and 4 golden apples.
        items.set(KitManager.SUPPLY_BLOCKS_SLOT, new ItemStack(Compat.material("cobblestone", "stone"), KitManager.SUPPLY_BLOCKS_AMOUNT));
        items.set(KitManager.SUPPLY_GAPPLES_SLOT, new ItemStack(Compat.material("golden_apple", "apple"), KitManager.SUPPLY_GAPPLES_AMOUNT));
        items.set(PremadeKit.BOOTS, tierItem(armorTier, armorFallback, "boots", tierLore));
        items.set(PremadeKit.LEGGINGS, tierItem(armorTier, armorFallback, "leggings", tierLore));
        items.set(PremadeKit.CHESTPLATE, tierItem(armorTier, armorFallback, "chestplate", tierLore));
        items.set(PremadeKit.HELMET, tierItem(armorTier, armorFallback, "helmet", tierLore));

        Material icon = Compat.material(iconCandidates);
        if (Compat.isAir(icon)) {
            icon = Compat.material("chest", "stone");
        }
        return new PremadeKit(id, displayName, description, icon, items);
    }

    private static ItemStack tierItem(String tier, String fallbackTier, String suffix, String tierLore) {
        List<String> candidates = new ArrayList<String>();
        ItemStack chosen = null;
        String usedTier = null;
        if (tier != null) {
            candidates.add(tier + "_" + suffix);
        }
        chosen = Compat.item(candidates.toArray(new String[0]));
        if (chosen != null) {
            usedTier = tier;
        } else if (fallbackTier != null) {
            candidates.clear();
            candidates.add(fallbackTier + "_" + suffix);
            chosen = Compat.item(candidates.toArray(new String[0]));
            usedTier = fallbackTier;
        }
        if (chosen == null) {
            // Very defensive: every tier must produce an item, even on unusual forks.
            chosen = Compat.item("iron_" + suffix, "stone_" + suffix, "wooden_" + suffix);
            usedTier = fallbackTier == null ? tier : fallbackTier;
        }
        if (chosen == null) {
            return null;
        }
        boolean fellBack = tier != null && fallbackTier != null && fallbackTier.equals(usedTier) && !tier.equals(usedTier);
        if (fellBack) {
            addLore(chosen, Text.c("&8Version fallback"), Text.c(tierLore), Text.c("&7This server does not have &f" + pretty(tier) + " " + suffix + "&7, so a tier-matched &f" + pretty(usedTier) + " &7piece is used instead."));
        }
        return chosen;
    }

    private static ItemStack spearItem(String toolTier, String fallbackTier, String tierLore) {
        ItemStack spear = Compat.item(toolTier + "_spear", fallbackTier == null ? "diamond_spear" : fallbackTier + "_spear");
        if (spear != null) {
            return spear;
        }
        // Pre-1.21.11 server: keep the slot useful with a tier-matched backup sword.
        ItemStack blade = Compat.item(toolTier + "_sword", fallbackTier == null ? "diamond_sword" : fallbackTier + "_sword");
        if (blade != null) {
            addLore(blade, Text.c("&8Spear slot"),
                    Text.c("&7Spears and Lunge require Minecraft &f1.21.11+&7. On this server a tier-matched blade fills the spear slot."));
        }
        return blade;
    }

    private static void addLore(ItemStack item, String... lines) {
        if (item == null || item.getType() == Material.AIR) {
            return;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return;
        }
        List<String> lore = meta.hasLore() && meta.getLore() != null ? new ArrayList<String>(meta.getLore()) : new ArrayList<String>();
        for (String line : lines) {
            lore.add(line);
        }
        meta.setLore(lore);
        item.setItemMeta(meta);
    }

    private static String pretty(String tier) {
        if (tier == null) {
            return "";
        }
        if ("golden".equals(tier)) {
            return "gold";
        }
        return tier.substring(0, 1).toUpperCase() + tier.substring(1);
    }

    /** Fallback icon helper for menus. */
    public static ItemStack simpleIcon(String material, String fallback) {
        return ItemBuilder.of(Compat.material(material, fallback)).name("&eKit").build();
    }
}
