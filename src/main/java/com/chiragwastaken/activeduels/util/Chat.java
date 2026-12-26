package com.chiragwastaken.activeduels.util;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.entity.Player;

/** Safe clickable-chat facade with a plain-text fallback. */
public final class Chat {
    private Chat() {
    }

    /** A chat line with one clickable button. */
    public static void button(Player player, String prefixAndText, String label, String command, String hover, String fallbackCommand) {
        if (player == null) {
            return;
        }
        try {
            BaseComponent[] line = ChatButtons.legacy(prefixAndText + " ");
            BaseComponent[] button = new BaseComponent[]{ChatButtons.button(label, command, hover)};
            BaseComponent[] all = new BaseComponent[line.length + button.length];
            System.arraycopy(line, 0, all, 0, line.length);
            System.arraycopy(button, 0, all, line.length, button.length);
            ChatButtons.send(player, all);
        } catch (Throwable ignored) {
            player.sendMessage(Text.c(prefixAndText + " " + label + " &8(" + fallbackCommand + ")"));
        }
    }

    /** Two buttons on one line: used by duel requests. */
    public static void requestButtons(Player player, String prefixAndText, String acceptLabel, String acceptCommand,
                                      String acceptHover, String denyLabel, String denyCommand, String denyHover) {
        if (player == null) {
            return;
        }
        try {
            TextComponent line = ChatButtons.text(prefixAndText + " ");
            line.addExtra(ChatButtons.text(" "));
            line.addExtra(ChatButtons.button(acceptLabel, acceptCommand, acceptHover));
            line.addExtra(ChatButtons.text(" "));
            line.addExtra(ChatButtons.button(denyLabel, denyCommand, denyHover));
            ChatButtons.send(player, line);
        } catch (Throwable ignored) {
            player.sendMessage(Text.c(prefixAndText + " " + acceptLabel + " &8(" + acceptCommand + ") "
                    + denyLabel + " &8(" + denyCommand + ")"));
        }
    }
}
