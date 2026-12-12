package com.ayush.blazecore.chat;

import net.md_5.bungee.api.ChatColor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Colour helpers that accept & codes and &#RRGGBB hex codes. */
public final class ChatColors {

    private static final Pattern HEX = Pattern.compile("&#([A-Fa-f0-9]{6})");
    private static final Pattern STRIP = Pattern.compile("(?i)[&§][0-9A-FK-ORX]");

    private ChatColors() {
    }

    public static String parse(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        Matcher matcher = HEX.matcher(input);
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(ChatColor.of("#" + matcher.group(1)).toString()));
        }
        matcher.appendTail(buffer);
        return ChatColor.translateAlternateColorCodes('&', buffer.toString());
    }

    public static String strip(String input) {
        return input == null ? "" : STRIP.matcher(parse(input)).replaceAll("");
    }

    /** Turns a display name into a stable id for permissions and files. */
    public static String id(String input) {
        String plain = strip(input).toLowerCase(java.util.Locale.ROOT).trim();
        String id = plain.replaceAll("[^a-z0-9_]+", "_").replaceAll("^_+|_+$", "");
        return id.isBlank() ? "tag" : id;
    }
}
