package com.chiragwastaken.activeduels.gui;

import com.chiragwastaken.activeduels.ActiveDuelsPlugin;
import com.chiragwastaken.activeduels.duel.Duel;
import com.chiragwastaken.activeduels.util.Compat;
import com.chiragwastaken.activeduels.util.ItemBuilder;
import com.chiragwastaken.activeduels.util.Messages;
import com.chiragwastaken.activeduels.util.Text;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/** Lists active duels; clicking one teleports the viewer to its spectator gallery. */
public final class SpectateMenu extends Menu {
    private final List<Duel> duels;

    public SpectateMenu(ActiveDuelsPlugin plugin, Player viewer) {
        super(plugin, viewer, 54, Messages.raw("menu.spectate-title"));
        this.duels = new ArrayList<Duel>(plugin.getDuelManager().activeDuels());
        render();
    }

    private void render() {
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, paneFiller());
        }
        if (duels.isEmpty()) {
            inventory.setItem(22, ItemBuilder.of(Compat.material("compass", "compass", "stone"))
                    .name(Messages.raw("menu.spectate-none-name"))
                    .lore(Messages.raw("menu.spectate-none-lore")).build());
        } else {
            for (int i = 0; i < duels.size() && i < 45; i++) {
                Duel duel = duels.get(i);
                String kit = Text.strip(plugin.getRequestManager().describeChoice(duel.getPlayer1(), duel.getChoice()));
                String clickLine;
                if (duel.isParticipant(viewer.getUniqueId())) {
                    clickLine = Messages.raw("menu.duel-item-fighting");
                } else if (plugin.getDuelManager().isSpectator(viewer.getUniqueId())) {
                    clickLine = Messages.raw("menu.duel-item-watching");
                } else {
                    clickLine = Messages.raw("menu.duel-item-lore-click");
                }
                inventory.setItem(i, head(duel.getPlayer1(), duel.getName1(),
                        Messages.raw("menu.duel-item-name", duel.getName1(), duel.getName2()),
                        Messages.raw("menu.duel-item-lore-arena", Text.strip(duel.getArena().getDisplayName())),
                        Messages.raw("menu.duel-item-lore-kit", kit),
                        Messages.raw("menu.duel-item-lore-time", Text.formatTime(Math.max(0, duel.getSecondsLeft()))),
                        "",
                        clickLine));
            }
        }
        inventory.setItem(45, backButton());
        inventory.setItem(53, closeButton());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 45) {
            click();
            open(new HubMenu(plugin, viewer));
            return;
        }
        if (slot == 53) {
            click();
            close();
            return;
        }
        if (slot >= 0 && slot < 45 && slot < duels.size()) {
            Duel duel = duels.get(slot);
            if (duel.isEnded()) {
                denyClick();
                open(new SpectateMenu(plugin, viewer));
                return;
            }
            if (duel.isParticipant(viewer.getUniqueId())) {
                denyClick();
                viewer.sendMessage(Messages.msg("duel.cannot-spectate-self"));
                return;
            }
            Duel live = plugin.getDuelManager().getDuel(duel.getPlayer1());
            if (live == null) {
                denyClick();
                open(new SpectateMenu(plugin, viewer));
                return;
            }
            if (plugin.getDuelManager().startSpectating(viewer, live)) {
                click();
                close();
            } else {
                denyClick();
            }
        }
    }
}
