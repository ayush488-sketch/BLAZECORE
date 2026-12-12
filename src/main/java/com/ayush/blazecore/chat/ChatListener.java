package com.ayush.blazecore.chat;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.social.NicknameManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.title.Title;
import net.kyori.adventure.title.Title.Times;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Builds the chat line from the name colour, tag and chat colour, highlights
 * mentions, hides ignored players, and shows the mention title.
 */
public final class ChatListener implements Listener {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final ChatProfileManager profiles;
    private final NicknameManager nicknames;
    private volatile Pattern mentionPattern;

    public ChatListener(BlazeCorePlugin plugin, ConfigManager configManager, ChatProfileManager profiles,
                        NicknameManager nicknames) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.profiles = profiles;
        this.nicknames = nicknames;
        rebuildMentionPattern();
        // TAB and similar plugins also write the tablist name. Re-apply the
        // chosen name colour so it is not replaced by a plain white name.
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (profiles.getSelectedName(online.getUniqueId()) != null
                        || (nicknames != null && nicknames.getNick(online.getUniqueId()) != null)) {
                    updateTablist(online);
                }
            }
        }, 60L, 40L);
    }

    private void rebuildMentionPattern() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        names.sort(Comparator.comparingInt(String::length).reversed());
        if (names.isEmpty()) {
            mentionPattern = null;
            return;
        }
        StringBuilder builder = new StringBuilder("(?<![A-Za-z0-9_])(");
        for (int i = 0; i < names.size(); i++) {
            if (i > 0) {
                builder.append('|');
            }
            builder.append(Pattern.quote(names.get(i)));
        }
        builder.append(")(?![A-Za-z0-9_])");
        mentionPattern = Pattern.compile(builder.toString(), Pattern.CASE_INSENSITIVE);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        rebuildMentionPattern();
        Bukkit.getScheduler().runTaskLater(plugin, () -> updateTablist(event.getPlayer()), 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        rebuildMentionPattern();
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onChat(AsyncChatEvent event) {
        if (event.isCancelled()) {
            return;
        }
        Player sender = event.getPlayer();
        String plain = PlainTextComponentSerializer.plainText().serialize(event.message());
        Pattern pattern = mentionPattern;
        List<Player> mentioned = new ArrayList<>();
        if (pattern != null) {
            Matcher matcher = pattern.matcher(plain);
            while (matcher.find()) {
                Player target = Bukkit.getPlayerExact(matcher.group());
                if (target != null && !target.getUniqueId().equals(sender.getUniqueId())
                        && !mentioned.contains(target)
                        && !profiles.isIgnoring(target.getUniqueId(), sender.getUniqueId())) {
                    mentioned.add(target);
                }
            }
        }
        Component line = renderLine(sender, plain, pattern);
        // Send the finished line ourselves. Other chat plugins (for example TAB)
        // replace the AsyncChatEvent renderer, so a renderer would lose the tag
        // and colours on those servers.
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player viewer : Bukkit.getOnlinePlayers()) {
                if (!profiles.isIgnoring(viewer.getUniqueId(), sender.getUniqueId())) {
                    viewer.sendMessage(line);
                }
            }
            Bukkit.getConsoleSender().sendMessage(line);
        });
        if (!mentioned.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (Player target : mentioned) {
                    target.showTitle(Title.title(
                            Component.text("Player mentioned you in chat", NamedTextColor.GREEN, TextDecoration.BOLD),
                            Component.text(sender.getName(), NamedTextColor.WHITE),
                            Times.times(Duration.ofMillis(500), Duration.ofSeconds(2), Duration.ofMillis(500))));
                    target.sendActionBar(Component.text(sender.getName() + " mentioned you in chat",
                            NamedTextColor.GREEN, TextDecoration.BOLD));
                }
            });
        }
    }

    private Component renderLine(Player source, String plain, Pattern pattern) {
        String colour = profiles.getNameColourValue(source.getUniqueId());
        Style nameStyle = styleOf(colour, NamedTextColor.WHITE);
        Component line = displayName(source, colour, nameStyle);
        ChatProfileManager.Tag tag = profiles.getSelectedTagOrNull(source.getUniqueId());
        if (tag != null && profiles.canUseTag(source, tag.id())) {
            line = line.append(Component.text(" "))
                    .append(LEGACY.deserialize(ChatColors.parse(tag.display())));
        }
        line = line.append(Component.text(" "));
        Style chatStyle = styleOf(profiles.getChatColourValue(source.getUniqueId()), NamedTextColor.WHITE);
        if (pattern == null) {
            return line.append(Component.text(plain).style(chatStyle));
        }
        Matcher matcher = pattern.matcher(plain);
        Component message = Component.empty();
        int last = 0;
        while (matcher.find()) {
            if (matcher.start() > last) {
                message = message.append(Component.text(plain.substring(last, matcher.start())).style(chatStyle));
            }
            message = message.append(Component.text(matcher.group(), NamedTextColor.GREEN, TextDecoration.BOLD));
            last = matcher.end();
        }
        if (last < plain.length()) {
            message = message.append(Component.text(plain.substring(last)).style(chatStyle));
        }
        return line.append(message);
    }

    private Component displayName(Player player, String colour, Style nameStyle) {
        String nick = nicknames == null ? null : nicknames.getNick(player.getUniqueId());
        if (nick == null) {
            return Component.text(player.getName()).style(nameStyle);
        }
        Component name = LEGACY.deserialize(ChatColors.parse(nick));
        if (colour == null || colour.isBlank()) {
            return name;
        }
        return name.style(nameStyle);
    }

    private Style styleOf(String codes, TextColor fallback) {
        if (codes == null || codes.isBlank()) {
            return Style.style(fallback);
        }
        Component parsed = LEGACY.deserialize(ChatColors.parse(codes));
        Style style = parsed.style();
        if (style.color() == null) {
            style = style.color(fallback);
        }
        return style;
    }

    public void updateTablist(Player player) {
        String colour = profiles.getNameColourValue(player.getUniqueId());
        Style style = styleOf(colour, NamedTextColor.WHITE);
        String nick = nicknames == null ? null : nicknames.getNick(player.getUniqueId());
        if (nick == null) {
            player.playerListName(Component.text(player.getName()).style(style));
            applyTabPluginName(player, colour, player.getName());
        } else {
            Component name = LEGACY.deserialize(ChatColors.parse(nick));
            player.playerListName((colour == null || colour.isBlank()) ? name : name.style(style));
            applyTabPluginName(player, colour, PlainTextComponentSerializer.plainText().serialize(name));
        }
    }

    /**
     * TAB rewrites the tablist name with its own customtabname setting, which
     * removes the chosen colour. Use the TAB API when it is installed.
     */
    private void applyTabPluginName(Player player, String colour, String visibleName) {
        if (!Bukkit.getPluginManager().isPluginEnabled("TAB")) {
            return;
        }
        try {
            Class<?> apiClass = Class.forName("me.neznamy.tab.api.TabAPI");
            Object api = apiClass.getMethod("getInstance").invoke(null);
            if (api == null) {
                return;
            }
            Object tabPlayer = apiClass.getMethod("getPlayer", java.util.UUID.class)
                    .invoke(api, player.getUniqueId());
            if (tabPlayer == null) {
                return;
            }
            Object manager = apiClass.getMethod("getTabListFormatManager").invoke(api);
            if (manager == null) {
                return;
            }
            String name = (colour == null || colour.isEmpty())
                    ? (visibleName.equals(player.getName()) ? null : visibleName)
                    : colour + visibleName;
            manager.getClass()
                    .getMethod("setName", Class.forName("me.neznamy.tab.api.TabPlayer"), String.class)
                    .invoke(manager, tabPlayer, name);
        } catch (Throwable ignored) {
            // TAB is optional and its API version can differ.
        }
    }

    public String format(String path, String fallback) {
        return configManager.getMessage(path, fallback);
    }
}
