package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.kit.KitChoice;
import com.chiragwastaken.activeduels.kit.PremadeKit;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

/** Confirmation for a premade kit with the enchanted / non-enchanted toggle. */
public final class KitConfirmMenu extends Menu {
    private final Player target;
    private final String kitId;
    private boolean enchanted;

    public KitConfirmMenu(ActiveDuelsPlugin plugin, Player viewer, Player target, String kitId, boolean enchanted) {
        super(plugin, viewer, 27, Messages.raw("menu.confirm-title"));
        this.target = target;
        this.kitId = kitId;
        this.enchanted = enchanted;
        render();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        PremadeKit kit = plugin.getKitManager().getPremade(kitId);
        if (kit == null) {
            inventory.setItem(13, ItemBuilder.of(Compat.material("barrier", "redstone_torch", "stick"))
                    .name(Messages.raw("menu.confirm-no-kit")).build());
            inventory.setItem(22, backButton());
            return;
        }
        inventory.setItem(4, head(target.getUniqueId(), target.getName(),
                "&7Duel request to &f" + target.getName(),
                "&7Choose the variant and send when ready."));

        Material icon = kit.getIcon();
        if (Compat.isAir(icon)) {
            icon = Compat.material("chest", "stone");
        }
        String description = kit.getDescription() == null || kit.getDescription().isEmpty() ? "&7Premade duel kit." : kit.getDescription();
        ItemBuilder kitIcon = ItemBuilder.of(icon).name(kit.getDisplayName()).lore(description, "");
        if (enchanted) {
            kitIcon.lore("&d&lEnchanted variant selected", "&7Every compatible enchantment is applied at maximum level.").glow(true);
        } else {
            kitIcon.lore("&7Standard unenchanted variant.", "&7Click to toggle the enchanted variant.");
        }
        inventory.setItem(11, kitIcon.build());

        ItemStack toggle = ItemBuilder.of(Compat.material("enchanted_book", "book", "paper"))
                .name("&d&lEnchanted Variant: " + (enchanted ? "&a&lON" : "&c&lOFF"))
                .lore(enchanted ? Messages.raw("kit.enchanted-toggle-on") : Messages.raw("kit.enchanted-toggle-off"),
                        "",
                        "&7Armour, tools, sword and spear all get every compatible",
                        "&7enchantment at max level (including 4 protection types,",
                        "&7Sharpness V, Looting III, Lunge III on 1.21.11+ and curses).",
                        "",
                        "&eClick to toggle.")
                .glow(enchanted).build();
        inventory.setItem(13, toggle);

        String targetLine = Messages.raw("menu.confirm-requested", target.getName());
        inventory.setItem(15, ItemBuilder.of(Compat.material("lime_wool", "emerald_block", "emerald"))
                .name(Messages.raw("menu.confirm-kit-send-name"))
                .lore(enchanted
                                ? Messages.raw("menu.confirm-kit-send-lore-enchanted", TextSafe.strip(kit.getDisplayName()), target.getName())
                                : Messages.raw("menu.confirm-kit-send-lore", TextSafe.strip(kit.getDisplayName()), target.getName()),
                        targetLine,
                        "",
                        "&aClick to send the request.")
                .glow(true).build());
        inventory.setItem(22, ItemBuilder.of(Compat.material("arrow", "arrow", "stick"))
                .name(Messages.raw("menu.confirm-back-name"))
                .lore(Messages.raw("menu.confirm-back-lore")).build());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 11 || slot == 13) {
            click();
            enchanted = !enchanted;
            render();
            return;
        }
        if (slot == 22) {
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
        if (slot == 15) {
            PremadeKit kit = plugin.getKitManager().getPremade(kitId);
            if (kit == null) {
                denyClick();
                viewer.sendMessage(Messages.msg("duel.kit-unavailable"));
                return;
            }
            Player online = Bukkit.getPlayer(target.getUniqueId());
            if (online == null) {
                viewer.sendMessage(Messages.msg("general.player-not-found", target.getName()));
                close();
                return;
            }
            boolean sent = plugin.getRequestManager().sendRequest(viewer, online, KitChoice.premade(kitId, enchanted));
            if (sent) {
                click();
                close();
            } else {
                denyClick();
            }
        }
    }

    /** Tiny local helper so this GUI does not need to import Text. */
    private static final class TextSafe {
        static String strip(String value) {
            return com.chiragwastaken.activeduels.util.Text.strip(value);
        }
    }
}
