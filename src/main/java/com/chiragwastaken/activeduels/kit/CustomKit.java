package com.chiragwastaken.activeduels.kit;

import org.bukkit.inventory.ItemStack;

import java.util.List;

/** A player's saved personal kit. */
public final class CustomKit {
    private final String key;
    private String displayName;
    private List<ItemStack> items;

    public CustomKit(String key, String displayName, List<ItemStack> items) {
        this.key = key;
        this.displayName = displayName == null ? key : displayName;
        this.items = PremadeKit.normalize(items);
    }

    public String getKey() {
        return key;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public List<ItemStack> getItems() {
        return PremadeKit.normalize(items);
    }

    public void setItems(List<ItemStack> items) {
        this.items = PremadeKit.normalize(items);
    }

    public int itemCount() {
        int count = 0;
        for (ItemStack item : items) {
            if (item != null && !com.chiragwastaken.activeduels.util.Compat.isAir(item)) {
                count++;
            }
        }
        return count;
    }
}
