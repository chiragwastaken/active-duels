package com.chiragwastaken.activeduels.util;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;

/** Small text helpers. Kept on legacy chat codes so one jar works from 1.13 through 26.x. */
public final class Text {
    private Text() {
    }

    public static String c(String input) {
        if (input == null) {
            return "";
        }
        return ChatColor.translateAlternateColorCodes('&', input);
    }

    public static String strip(String input) {
        return input == null ? "" : ChatColor.stripColor(c(input));
    }

    public static List<String> lines(String... lines) {
        List<String> out = new ArrayList<String>();
        if (lines != null) {
            for (String line : lines) {
                out.add(c(line));
            }
        }
        return out;
    }

    public static String formatTime(long totalSeconds) {
        if (totalSeconds < 0) {
            totalSeconds = 0;
        }
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        return String.format("%02d:%02d", minutes, seconds);
    }

    public static String roman(int number) {
        switch (number) {
            case 1: return "I";
            case 2: return "II";
            case 3: return "III";
            case 4: return "IV";
            case 5: return "V";
            case 6: return "VI";
            case 7: return "VII";
            case 8: return "VIII";
            case 9: return "IX";
            case 10: return "X";
            default: return String.valueOf(number);
        }
    }

    public static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, Math.max(0, max - 1)) + "…";
    }
}
