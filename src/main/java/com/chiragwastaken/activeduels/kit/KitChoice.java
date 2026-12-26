package com.chiragwastaken.activeduels.kit;

/** What kind of fight was requested. Stored in duel requests and rematch records. */
public final class KitChoice {
    public enum Mode {
        PREMADE,
        CUSTOM_KIT,
        OWN_INVENTORY
    }

    private final Mode mode;
    private final String kitId;
    private final boolean enchanted;

    private KitChoice(Mode mode, String kitId, boolean enchanted) {
        this.mode = mode;
        this.kitId = kitId == null ? "" : kitId;
        this.enchanted = enchanted;
    }

    public static KitChoice premade(String kitId, boolean enchanted) {
        return new KitChoice(Mode.PREMADE, kitId, enchanted);
    }

    public static KitChoice customKit(String kitKey) {
        return new KitChoice(Mode.CUSTOM_KIT, kitKey, false);
    }

    public static KitChoice ownInventory() {
        return new KitChoice(Mode.OWN_INVENTORY, "", false);
    }

    public Mode getMode() {
        return mode;
    }

    public String getKitId() {
        return kitId;
    }

    public boolean isEnchanted() {
        return enchanted;
    }

    public boolean appliesKit() {
        return mode != Mode.OWN_INVENTORY;
    }

    /** Human readable description used in chat and item lore. */
    public String describe(KitManager kits) {
        switch (mode) {
            case PREMADE: {
                PremadeKit kit = kits.getPremade(kitId);
                String name = kit == null ? kitId : kit.getDisplayName();
                return name + (enchanted ? " &d(Enchanted)" : "");
            }
            case CUSTOM_KIT: {
                CustomKit kit = kits.getAnyCustomKitByKey(kitId);
                return kit == null ? kitId : kit.getDisplayName() + " &7(personal kit)";
            }
            case OWN_INVENTORY:
            default:
                return "&aOwn Inventory";
        }
    }

    public String describeForLog(KitManager kits) {
        return com.chiragwastaken.activeduels.util.Text.strip(describe(kits));
    }
}
