package com.chiragwastaken.activeduels.kit;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.util.Compat;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Owns premade kits (persisted, fully editable by admins) and personal kits.
 * Also contains the cross-version "all enchantments at maximum level" engine.
 */
public final class KitManager {
    /** Bumped whenever bundled kit contents change so existing kits.yml files are upgraded in place. */
    private static final int PREMADE_SCHEMA_VERSION = 2;
    /** Hotbar slots used by the starter supplies added to every premade kit in schema 2. */
    public static final int SUPPLY_BLOCKS_SLOT = 7;
    public static final int SUPPLY_GAPPLES_SLOT = 8;
    public static final int SUPPLY_BLOCKS_AMOUNT = 16;
    public static final int SUPPLY_GAPPLES_AMOUNT = 4;

    /**
     * Every vanilla armor enchantment, applied to every armor piece. Mutually exclusive enchantments
     * (the four protections, Depth Strider + Frost Walker) are all included at max level.
     */
    private static final String[] ARMOR_ALL = {
            "protection", "fire_protection", "blast_protection", "projectile_protection",
            "thorns", "unbreaking", "mending", "binding_curse", "vanishing_curse",
            "respiration", "aqua_affinity", "feather_falling", "depth_strider", "frost_walker",
            "soul_speed", "swift_sneak"
    };
    private static final String[] MELEE = {
            "sharpness", "smite", "bane_of_arthropods", "knockback", "fire_aspect", "looting",
            "unbreaking", "mending", "vanishing_curse"
    };
    private static final String[] SWORD = {"sweeping"};
    private static final String[] SPEAR = {"lunge"};
    private static final String[] AXE_EXTRA = {"efficiency", "silk_touch", "fortune"};
    private static final String[] TOOL = {"efficiency", "silk_touch", "fortune", "unbreaking", "mending", "vanishing_curse"};
    private static final String[] BOW = {"power", "punch", "flame", "infinity", "unbreaking", "mending", "vanishing_curse"};
    private static final String[] CROSSBOW = {"multishot", "quick_charge", "piercing", "unbreaking", "mending", "vanishing_curse"};
    private static final String[] TRIDENT = {"loyalty", "impaling", "riptide", "channeling", "unbreaking", "mending", "vanishing_curse"};
    private static final String[] MACE = {"density", "breach", "wind_burst", "smite", "bane_of_arthropods", "fire_aspect", "unbreaking", "mending", "vanishing_curse"};
    private static final String[] ELYTRA = {"unbreaking", "mending", "vanishing_curse", "binding_curse"};
    private static final String[] SHIELD = {"unbreaking", "mending", "vanishing_curse"};
    private static final String[] FISHING = {"unbreaking", "mending", "vanishing_curse", "luck_of_the_sea", "lure"};
    private static final String[] SHEARS = {"efficiency", "silk_touch", "unbreaking", "mending", "vanishing_curse", "fortune"};
    private static final String[] GENERIC = {"unbreaking", "mending", "vanishing_curse"};

    private final ActiveDuelsPlugin plugin;
    private final File file;
    private final LinkedHashMap<String, PremadeKit> premades = new LinkedHashMap<String, PremadeKit>();
    private final LinkedHashMap<UUID, LinkedHashMap<String, CustomKit>> playerKits = new LinkedHashMap<UUID, LinkedHashMap<String, CustomKit>>();
    private final LinkedHashSet<String> warnedEnchantments = new LinkedHashSet<String>();

    public KitManager(ActiveDuelsPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "kits.yml");
    }

    // ------------------------------------------------------------------ persistence

    public void load() {
        premades.clear();
        playerKits.clear();
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        boolean seeded = yaml.getBoolean("premade-seeded", false);
        if (!seeded) {
            premades.putAll(DefaultKits.create());
            save();
            return;
        }
        ConfigurationSection premadeSection = yaml.getConfigurationSection("premade");
        if (premadeSection != null) {
            for (String id : premadeSection.getKeys(false)) {
                String path = "premade." + id;
                String display = yaml.getString(path + ".display-name", id);
                String description = yaml.getString(path + ".description", "");
                String iconName = yaml.getString(path + ".icon", "chest");
                Material icon = Compat.material(iconName, "chest", "stone");
                List<ItemStack> items = readItems(yaml, path + ".items");
                premades.put(id.toLowerCase(Locale.ROOT), new PremadeKit(id.toLowerCase(Locale.ROOT), display, description, icon, items));
            }
        }
        ConfigurationSection players = yaml.getConfigurationSection("player-kits");
        if (players != null) {
            for (String uuidText : players.getKeys(false)) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(uuidText);
                } catch (IllegalArgumentException ex) {
                    continue;
                }
                LinkedHashMap<String, CustomKit> map = new LinkedHashMap<String, CustomKit>();
                ConfigurationSection playerSection = players.getConfigurationSection(uuidText);
                if (playerSection != null) {
                    for (String key : playerSection.getKeys(false)) {
                        String display = playerSection.getString(key + ".name", key);
                        List<ItemStack> items = readItems(playerSection, key + ".items");
                        map.put(key.toLowerCase(Locale.ROOT), new CustomKit(key.toLowerCase(Locale.ROOT), display, items));
                    }
                }
                if (!map.isEmpty()) {
                    playerKits.put(uuid, map);
                }
            }
        }
        // Schema 1 kits had no starter supplies; add 16 cobblestone and 4 golden apples to empty slots.
        if (yaml.getInt("premade-schema", 1) < PREMADE_SCHEMA_VERSION) {
            addStarterSupplies();
            save();
        }
    }

    /** Adds the schema-2 starter supplies (16 cobblestone + 4 golden apples) to premade kits with empty supply slots. */
    private void addStarterSupplies() {
        Material blocks = Compat.material("cobblestone", "stone");
        Material apples = Compat.material("golden_apple", "apple");
        for (PremadeKit kit : premades.values()) {
            List<ItemStack> items = kit.getItems();
            boolean changed = false;
            if (Compat.isAir(items.get(SUPPLY_BLOCKS_SLOT)) && !Compat.isAir(blocks)) {
                items.set(SUPPLY_BLOCKS_SLOT, new ItemStack(blocks, SUPPLY_BLOCKS_AMOUNT));
                changed = true;
            }
            if (Compat.isAir(items.get(SUPPLY_GAPPLES_SLOT)) && !Compat.isAir(apples)) {
                items.set(SUPPLY_GAPPLES_SLOT, new ItemStack(apples, SUPPLY_GAPPLES_AMOUNT));
                changed = true;
            }
            if (changed) {
                kit.setItems(items);
            }
        }
    }

    private List<ItemStack> readItems(ConfigurationSection parent, String path) {
        List<ItemStack> items = new ArrayList<ItemStack>();
        for (int i = 0; i < PremadeKit.SLOT_COUNT; i++) {
            items.add(null);
        }
        ConfigurationSection itemSection = parent.getConfigurationSection(path);
        if (itemSection == null) {
            return items;
        }
        for (String slotKey : itemSection.getKeys(false)) {
            int slot;
            try {
                slot = Integer.parseInt(slotKey);
            } catch (NumberFormatException ex) {
                continue;
            }
            if (slot < 0 || slot >= PremadeKit.SLOT_COUNT) {
                continue;
            }
            try {
                ItemStack stack = itemSection.getItemStack(slotKey);
                if (stack != null) {
                    items.set(slot, stack.clone());
                }
            } catch (Throwable ex) {
                plugin.getLogger().warning("Skipped unreadable item in " + path + "." + slotKey + ": " + ex.getMessage());
            }
        }
        return items;
    }

    public void save() {
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.set("premade-seeded", true);
            yaml.set("premade-schema", PREMADE_SCHEMA_VERSION);
            for (PremadeKit kit : premades.values()) {
                String path = "premade." + kit.getId();
                yaml.set(path + ".display-name", kit.getDisplayName());
                yaml.set(path + ".description", kit.getDescription());
                yaml.set(path + ".icon", kit.getIcon().name());
                writeItems(yaml, path + ".items", kit.getItems());
            }
            for (Map.Entry<UUID, LinkedHashMap<String, CustomKit>> player : playerKits.entrySet()) {
                for (CustomKit kit : player.getValue().values()) {
                    String path = "player-kits." + player.getKey() + "." + kit.getKey();
                    yaml.set(path + ".name", kit.getDisplayName());
                    writeItems(yaml, path + ".items", kit.getItems());
                }
            }
            yaml.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save kits.yml: " + ex.getMessage());
        } catch (Throwable ex) {
            plugin.getLogger().severe("Could not serialize kits.yml: " + ex.getMessage());
        }
    }

    private void writeItems(YamlConfiguration yaml, String path, List<ItemStack> items) {
        for (int i = 0; i < PremadeKit.SLOT_COUNT && i < items.size(); i++) {
            ItemStack item = items.get(i);
            if (!Compat.isAir(item)) {
                yaml.set(path + "." + i, item.clone());
            }
        }
    }

    // ------------------------------------------------------------------ premade kits

    public List<String> premadeIds() {
        return new ArrayList<String>(premades.keySet());
    }

    public PremadeKit getPremade(String id) {
        return id == null ? null : premades.get(id.toLowerCase(Locale.ROOT));
    }

    public List<PremadeKit> premades() {
        return new ArrayList<PremadeKit>(premades.values());
    }

    public PremadeKit addPremade(String id, String displayName, String description, Material icon, List<ItemStack> items) {
        String key = id.toLowerCase(Locale.ROOT);
        PremadeKit kit = new PremadeKit(key, displayName, description, icon == null ? Compat.material("chest", "stone") : icon, items);
        premades.put(key, kit);
        save();
        return kit;
    }

    public boolean removePremade(String id) {
        boolean removed = premades.remove(id == null ? "" : id.toLowerCase(Locale.ROOT)) != null;
        if (removed) {
            save();
        }
        return removed;
    }

    public void updatePremade(PremadeKit kit) {
        if (kit != null && premades.containsKey(kit.getId())) {
            premades.put(kit.getId(), kit);
            save();
        }
    }

    /**
     * Applies the enchanted variant to every item that supports enchantments.
     * Only vanilla ({@code minecraft:} namespace) enchantments are ever used; custom enchantments
     * registered by other plugins, potion effects and non-enchantable items (food, blocks) are left alone.
     * Explicit family lists guarantee the maximum loadout including mutually exclusive enchantments
     * (all four protections, Depth Strider + Frost Walker, Sharpness + Smite + Bane of Arthropods, ...).
     */
    public List<ItemStack> buildPremadeItems(PremadeKit kit, boolean enchanted) {
        List<ItemStack> base = kit.getItems();
        if (!enchanted) {
            return base;
        }
        List<ItemStack> result = new ArrayList<ItemStack>(base.size());
        for (ItemStack item : base) {
            result.add(enchantedCopy(item));
        }
        return result;
    }

    public ItemStack enchantedCopy(ItemStack base) {
        if (Compat.isAir(base)) {
            return base == null ? null : base.clone();
        }
        ItemStack result = base.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null) {
            return result;
        }
        String type = result.getType().name();
        List<String> keys = enchantKeysFor(type);
        if (keys.isEmpty()) {
            return result; // Food, blocks and other non-enchantable items never receive enchantments.
        }
        LinkedHashSet<Enchantment> chosen = new LinkedHashSet<Enchantment>();
        for (String key : keys) {
            Enchantment enchantment = resolveEnchantment(key);
            if (enchantment != null) {
                chosen.add(enchantment);
            }
        }
        // Future-proofing for NEW VANILLA enchantments only: pick up anything in the vanilla registry that
        // can go on this item but is missing from the explicit lists. Custom enchantments are ignored.
        // Curses are left to the explicit lists so Binding Curse never leaks onto weapons or tools.
        try {
            Enchantment[] all = Enchantment.values();
            if (all != null) {
                for (Enchantment enchantment : all) {
                    if (enchantment == null || !isVanilla(enchantment) || chosen.contains(enchantment)) {
                        continue;
                    }
                    String key = keyOf(enchantment);
                    if (key != null && key.contains("curse")) {
                        continue;
                    }
                    boolean applies = false;
                    try {
                        applies = enchantment.canEnchantItem(result);
                    } catch (Throwable ignored) {
                    }
                    if (applies) {
                        chosen.add(enchantment);
                    }
                }
            }
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not enumerate enchantments: " + ex.getMessage());
        }
        for (Enchantment enchantment : chosen) {
            if (!isVanilla(enchantment)) {
                continue;
            }
            try {
                int level = Math.max(1, enchantment.getMaxLevel());
                meta.addEnchant(enchantment, level, true);
            } catch (Throwable ex) {
                String key = keyOf(enchantment);
                if (key == null || warnedEnchantments.add(key)) {
                    plugin.getLogger().warning("Could not apply enchantment " + key + " to " + type + ": " + ex.getMessage());
                }
            }
        }
        result.setItemMeta(meta);
        return result;
    }

    /**
     * Vanilla enchantment keys for an item. Returns an empty list for items that should not be
     * enchanted at all (food, blocks, potions, ...). Every armor piece receives the full armor family.
     */
    private List<String> enchantKeysFor(String type) {
        List<String> keys = new ArrayList<String>();
        if (isArmor(type)) {
            keys.addAll(Arrays.asList(ARMOR_ALL));
        } else if (type.equals("ELYTRA")) {
            keys.addAll(Arrays.asList(ELYTRA));
        } else if (type.equals("SHIELD")) {
            keys.addAll(Arrays.asList(SHIELD));
        } else if (type.endsWith("_SWORD") || type.equals("SWORD")) {
            keys.addAll(Arrays.asList(MELEE));
            keys.addAll(Arrays.asList(SWORD));
        } else if (type.endsWith("_SPEAR") || type.equals("SPEAR")) {
            keys.addAll(Arrays.asList(MELEE));
            keys.addAll(Arrays.asList(SPEAR));
        } else if (type.endsWith("_AXE") && !type.endsWith("_PICKAXE") && !type.equals("PICKAXE")) {
            keys.addAll(Arrays.asList(MELEE));
            keys.addAll(Arrays.asList(AXE_EXTRA));
        } else if (type.endsWith("_PICKAXE") || type.equals("PICKAXE")
                || type.endsWith("_SHOVEL") || type.equals("SHOVEL")
                || type.endsWith("_HOE") || type.equals("HOE")) {
            keys.addAll(Arrays.asList(TOOL));
        } else if (type.equals("BOW")) {
            keys.addAll(Arrays.asList(BOW));
        } else if (type.equals("CROSSBOW")) {
            keys.addAll(Arrays.asList(CROSSBOW));
        } else if (type.equals("TRIDENT")) {
            keys.addAll(Arrays.asList(TRIDENT));
        } else if (type.equals("MACE")) {
            keys.addAll(Arrays.asList(MACE));
        } else if (type.equals("FISHING_ROD")) {
            keys.addAll(Arrays.asList(FISHING));
        } else if (type.equals("SHEARS")) {
            keys.addAll(Arrays.asList(SHEARS));
        } else if (type.equals("FLINT_AND_STEEL") || type.equals("BRUSH") || type.equals("CARROT_ON_A_STICK")
                || type.equals("WARPED_FUNGUS_ON_A_STICK")) {
            keys.addAll(Arrays.asList(GENERIC));
        }
        return keys;
    }

    private static boolean isArmor(String type) {
        return type.endsWith("_HELMET") || type.equals("HELMET")
                || type.endsWith("_CHESTPLATE") || type.equals("CHESTPLATE")
                || type.endsWith("_LEGGINGS") || type.equals("LEGGINGS")
                || type.endsWith("_BOOTS") || type.equals("BOOTS")
                || type.equals("TURTLE_HELMET") || type.equals("WOLF_ARMOR");
    }

    /** True when the enchantment belongs to the vanilla {@code minecraft} namespace. */
    public static boolean isVanilla(Enchantment enchantment) {
        if (enchantment == null) {
            return false;
        }
        try {
            NamespacedKey key = enchantment.getKey();
            if (key != null) {
                return "minecraft".equalsIgnoreCase(key.getNamespace());
            }
        } catch (Throwable ignored) {
        }
        // Legacy servers without NamespacedKey support only have vanilla enchantments registered anyway,
        // but reject anything whose name is not a known vanilla key.
        try {
            String name = enchantment.getName();
            if (name == null) {
                return false;
            }
            String normalized = name.toLowerCase(Locale.ROOT);
            return !normalized.contains(":") && !normalized.startsWith("custom");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String keyOf(Enchantment enchantment) {
        try {
            NamespacedKey key = enchantment.getKey();
            return key == null ? null : key.getKey().toLowerCase(Locale.ROOT);
        } catch (Throwable ignored) {
            try {
                return enchantment.getName() == null ? null : enchantment.getName().toLowerCase(Locale.ROOT);
            } catch (Throwable ignored2) {
                return null;
            }
        }
    }

    /** Resolves an enchantment by modern key, old key/name or enum name. */
    public Enchantment resolveEnchantment(String requested) {
        if (requested == null || requested.isEmpty()) {
            return null;
        }
        String normalized = requested.toLowerCase(Locale.ROOT);
        List<String> candidates = new ArrayList<String>();
        candidates.add(normalized);
        if ("sweeping".equals(normalized) || "sweeping_edge".equals(normalized) || "sweepingedge".equals(normalized)) {
            candidates.add("sweeping_edge");
            candidates.add("sweeping");
        }
        if ("luck_of_the_sea".equals(normalized) || "luck".equals(normalized)) {
            candidates.add("luck_of_the_sea");
            candidates.add("luck");
        }
        if ("lure".equals(normalized)) {
            candidates.add("lure");
        }
        for (String candidate : candidates) {
            try {
                Enchantment enchantment = Enchantment.getByKey(NamespacedKey.minecraft(candidate));
                if (enchantment != null && isVanilla(enchantment)) {
                    return enchantment;
                }
            } catch (Throwable ignored) {
            }
            try {
                Enchantment byName = Enchantment.getByName(candidate.toUpperCase(Locale.ROOT));
                if (byName != null && isVanilla(byName)) {
                    return byName;
                }
            } catch (Throwable ignored) {
            }
            try {
                Enchantment byEnum = Enchantment.getByName(candidate.replace("_", "").toUpperCase(Locale.ROOT));
                if (byEnum != null && isVanilla(byEnum)) {
                    return byEnum;
                }
            } catch (Throwable ignored) {
            }
        }
        // Last resort: scan registered enchantments by key or enum name (vanilla namespace only).
        try {
            Enchantment[] all = Enchantment.values();
            if (all != null) {
                for (Enchantment enchantment : all) {
                    if (enchantment == null || !isVanilla(enchantment)) {
                        continue;
                    }
                    String key = keyOf(enchantment);
                    if (key != null && candidates.contains(key)) {
                        return enchantment;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    /** List of "Name Level" strings for display. */
    public List<String> enchantmentSummary(ItemStack item) {
        List<String> lines = new ArrayList<String>();
        if (item == null || !item.hasItemMeta()) {
            return lines;
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null || meta.getEnchants() == null) {
            return lines;
        }
        for (Map.Entry<Enchantment, Integer> entry : meta.getEnchants().entrySet()) {
            String name = prettyEnchant(keyOf(entry.getKey()));
            lines.add("&7- &f" + name + " &e" + com.chiragwastaken.activeduels.util.Text.roman(entry.getValue()));
        }
        return lines;
    }

    public static String prettyEnchant(String key) {
        if (key == null) {
            return "Enchantment";
        }
        String[] words = key.split("_");
        StringBuilder builder = new StringBuilder();
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            if ("of".equals(word) || "the".equals(word) || "and".equals(word)) {
                builder.append(word).append(' ');
            } else {
                builder.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
            }
        }
        return builder.toString().trim();
    }

    public static boolean isValidKitName(String name) {
        return name != null && name.matches("[A-Za-z0-9_-]{1,20}");
    }

    public static String normalizeKey(String name) {
        return name == null ? "" : name.toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ personal kits

    public Map<String, CustomKit> listCustomKits(UUID owner) {
        LinkedHashMap<String, CustomKit> map = playerKits.get(owner);
        if (map == null) {
            return Collections.emptyMap();
        }
        return new LinkedHashMap<String, CustomKit>(map);
    }

    public CustomKit getCustomKit(UUID owner, String key) {
        LinkedHashMap<String, CustomKit> map = playerKits.get(owner);
        return map == null || key == null ? null : map.get(normalizeKey(key));
    }

    public CustomKit getAnyCustomKitByKey(String key) {
        if (key == null) {
            return null;
        }
        for (LinkedHashMap<String, CustomKit> map : playerKits.values()) {
            CustomKit kit = map.get(normalizeKey(key));
            if (kit != null) {
                return kit;
            }
        }
        return null;
    }

    public int customKitCount(UUID owner) {
        LinkedHashMap<String, CustomKit> map = playerKits.get(owner);
        return map == null ? 0 : map.size();
    }

    public boolean saveCustomKit(UUID owner, String key, String displayName, List<ItemStack> items) {
        String normalized = normalizeKey(key);
        LinkedHashMap<String, CustomKit> map = playerKits.get(owner);
        if (map == null) {
            map = new LinkedHashMap<String, CustomKit>();
            playerKits.put(owner, map);
        }
        CustomKit existing = map.get(normalized);
        boolean creating = existing == null;
        if (creating && map.size() >= plugin.getSettings().customKitsPerPlayer) {
            return false;
        }
        if (existing == null) {
            existing = new CustomKit(normalized, displayName == null ? normalized : displayName, items);
            map.put(normalized, existing);
        } else {
            existing.setDisplayName(displayName == null ? normalized : displayName);
            existing.setItems(items);
        }
        save();
        return true;
    }

    public boolean deleteCustomKit(UUID owner, String key) {
        LinkedHashMap<String, CustomKit> map = playerKits.get(owner);
        if (map == null) {
            return false;
        }
        boolean removed = map.remove(normalizeKey(key)) != null;
        if (removed) {
            if (map.isEmpty()) {
                playerKits.remove(owner);
            }
            save();
        }
        return removed;
    }

    // ------------------------------------------------------------------ inventory helpers

    public static List<ItemStack> captureInventory(Player player) {
        List<ItemStack> result = emptySlots();
        PlayerInventory inventory = player.getInventory();
        int size = inventory.getSize();
        boolean fullLayout = size >= PremadeKit.SLOT_COUNT;
        if (fullLayout) {
            for (int slot = 0; slot < PremadeKit.SLOT_COUNT; slot++) {
                ItemStack item = inventory.getItem(slot);
                if (!Compat.isAir(item)) {
                    result.set(slot, item.clone());
                }
            }
            return result;
        }
        // Defensive fallback for unusual server implementations.
        ItemStack[] storage = inventory.getStorageContents();
        if (storage != null) {
            for (int slot = 0; slot < Math.min(36, storage.length); slot++) {
                if (!Compat.isAir(storage[slot])) {
                    result.set(slot, storage[slot].clone());
                }
            }
        }
        ItemStack[] armor = inventory.getArmorContents();
        if (armor != null) {
            for (int i = 0; i < Math.min(4, armor.length); i++) {
                if (!Compat.isAir(armor[i])) {
                    result.set(PremadeKit.BOOTS + i, armor[i].clone());
                }
            }
        }
        try {
            ItemStack offhand = inventory.getItemInOffHand();
            if (!Compat.isAir(offhand)) {
                result.set(PremadeKit.OFFHAND, offhand.clone());
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    public static List<ItemStack> cloneItems(List<ItemStack> items) {
        return PremadeKit.normalize(items);
    }

    public static List<ItemStack> emptySlots() {
        List<ItemStack> list = new ArrayList<ItemStack>(PremadeKit.SLOT_COUNT);
        for (int i = 0; i < PremadeKit.SLOT_COUNT; i++) {
            list.add(null);
        }
        return list;
    }

    public static void applyItems(Player player, List<ItemStack> items) {
        List<ItemStack> normalized = PremadeKit.normalize(items);
        PlayerInventory inventory = player.getInventory();
        inventory.clear();
        int size = inventory.getSize();
        if (size >= PremadeKit.SLOT_COUNT) {
            for (int slot = 0; slot < PremadeKit.SLOT_COUNT; slot++) {
                inventory.setItem(slot, cloneOrNull(normalized.get(slot)));
            }
        } else {
            ItemStack[] storage = new ItemStack[36];
            for (int slot = 0; slot < 36; slot++) {
                storage[slot] = cloneOrNull(normalized.get(slot));
            }
            inventory.setStorageContents(storage);
            ItemStack[] armor = new ItemStack[]{
                    cloneOrNull(normalized.get(PremadeKit.BOOTS)),
                    cloneOrNull(normalized.get(PremadeKit.LEGGINGS)),
                    cloneOrNull(normalized.get(PremadeKit.CHESTPLATE)),
                    cloneOrNull(normalized.get(PremadeKit.HELMET))
            };
            inventory.setArmorContents(armor);
            try {
                inventory.setItemInOffHand(cloneOrNull(normalized.get(PremadeKit.OFFHAND)));
            } catch (Throwable ignored) {
            }
        }
        player.updateInventory();
    }

    private static ItemStack cloneOrNull(ItemStack item) {
        return Compat.isAir(item) ? null : item.clone();
    }

    public static boolean inventoryIsEmpty(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (int slot = 0; slot < Math.min(PremadeKit.SLOT_COUNT, inventory.getSize()); slot++) {
            if (!Compat.isAir(inventory.getItem(slot))) {
                return false;
            }
        }
        return true;
    }

    public static int countItems(List<ItemStack> items) {
        int count = 0;
        if (items != null) {
            for (ItemStack item : items) {
                if (!Compat.isAir(item)) {
                    count++;
                }
            }
        }
        return count;
    }

    public static ItemStack firstItem(List<ItemStack> items) {
        if (items != null) {
            for (ItemStack item : items) {
                if (!Compat.isAir(item)) {
                    return item.clone();
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ misc

    public static int storageCount(Player player) {
        int count = 0;
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < Math.min(36, inventory.getSize()); slot++) {
            if (!Compat.isAir(inventory.getItem(slot))) {
                count++;
            }
        }
        return count;
    }
}
