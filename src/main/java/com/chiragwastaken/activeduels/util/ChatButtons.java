package com.chiragwastaken.activeduels.util;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

/**
 * Clickable chat buttons through the Spigot chat component API. Loaded lazily and wrapped in
 * try/catch by {@link Chat}, so a server that ever drops Bungee chat components falls back to
 * plain text plus the equivalent command instead of breaking the plugin.
 */
final class ChatButtons {
    private ChatButtons() {
    }

    static void send(Player player, BaseComponent... components) {
        player.spigot().sendMessage(components);
    }

    static BaseComponent[] legacy(String legacyText) {
        return TextComponent.fromLegacyText(legacyText);
    }

    static TextComponent text(String legacyText) {
        BaseComponent[] parts = TextComponent.fromLegacyText(legacyText);
        TextComponent merged = new TextComponent("");
        for (BaseComponent part : parts) {
            merged.addExtra(part);
        }
        return merged;
    }

    static TextComponent button(String label, String command, String hover) {
        TextComponent button = text(label);
        button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
        button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, legacy(hover)));
        return button;
    }
}
