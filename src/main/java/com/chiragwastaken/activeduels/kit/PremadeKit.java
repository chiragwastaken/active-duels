package com.chiragwastaken.activeduels.kit;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** A server-wide premade kit. Slots 0-35 storage, 36 boots, 37 leggings, 38 chestplate, 39 helmet, 40 offhand. */
public final class PremadeKit {
    public static final int SLOT_COUNT = 41;
    public static final int BOOTS = 36;
    public static final int LEGGINGS = 37;
    public static final int CHESTPLATE = 38;
    public static final int HELMET = 39;
    public static final int OFFHAND = 40;

    private final String id;
    private String displayName;
    private String description;
    private Material icon;
    private List<ItemStack> items;

    public PremadeKit(String id, String displayName, String description, Material icon, List<ItemStack> items) {
        this.id = id;
        this.displayName = displayName == null ? id : displayName;
        this.description = description == null ? "" : description;
        this.icon = icon == null ? Material.AIR : icon;
        this.items = normalize(items);
    }

    public static List<ItemStack> normalize(List<ItemStack> input) {
        List<ItemStack> result = new ArrayList<ItemStack>(SLOT_COUNT);
        for (int i = 0; i < SLOT_COUNT; i++) {
            ItemStack item = input != null && i < input.size() ? input.get(i) : null;
            result.add(item == null ? null : item.clone());
        }
        return result;
    }

    public static List<ItemStack> copyItems(List<ItemStack> input) {
        return normalize(input);
    }

    public String getId() {
        return id;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Material getIcon() {
        return icon;
    }

    public void setIcon(Material icon) {
        this.icon = icon;
    }

    public List<ItemStack> getItems() {
        return normalize(items);
    }

    public void setItems(List<ItemStack> items) {
        this.items = normalize(items);
    }
}
