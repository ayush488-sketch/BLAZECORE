package com.ayush.blazecore.chat;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** /msg, /tell, /whisper and /reply with ignore support. */
public final class PrivateMessageCommand implements CommandExecutor {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final ChatProfileManager profiles;
    private final Map<UUID, UUID> lastSender = new HashMap<>();

    public PrivateMessageCommand(BlazeCorePlugin plugin, ConfigManager configManager, ChatProfileManager profiles) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.profiles = profiles;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
            return true;
        }
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("reply") || name.equals("r")) {
            if (args.length == 0) {
                player.sendMessage(configManager.getMessage("chat.msg.usage-reply", "&eUsage: /reply <message>"));
                return true;
            }
            UUID targetId = lastSender.get(player.getUniqueId());
            Player target = targetId == null ? null : Bukkit.getPlayer(targetId);
            if (target == null) {
                player.sendMessage(configManager.getMessage("chat.msg.no-reply", "&cNo one to reply to."));
                return true;
            }
            send(player, target, String.join(" ", args));
            return true;
        }
        if (args.length < 2) {
            player.sendMessage(configManager.getMessage("chat.msg.usage", "&eUsage: /msg <player> <message>"));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            player.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found.")
                    .replace("%player%", args[0]));
            return true;
        }
        send(player, target, String.join(" ", Arrays.copyOfRange(args, 1, args.length)));
        return true;
    }

    private void send(Player from, Player to, String message) {
        if (profiles.isIgnoring(to.getUniqueId(), from.getUniqueId())) {
            from.sendMessage(configManager.getMessage("chat.msg.ignored", "&cThat player is ignoring you."));
            return;
        }
        if (profiles.isIgnoring(from.getUniqueId(), to.getUniqueId())) {
            from.sendMessage(configManager.getMessage("chat.msg.you-ignore", "&cYou ignore that player. Use /ignore to stop."));
            return;
        }
        String sent = configManager.getMessage("chat.msg.sent", "&7[&6You &7-> &e%player%&7] &f%message%")
                .replace("%player%", to.getName()).replace("%message%", message);
        String received = configManager.getMessage("chat.msg.received", "&7[&e%player% &7-> &6You&7] &f%message%")
                .replace("%player%", from.getName()).replace("%message%", message);
        from.sendMessage(sent);
        to.sendMessage(received);
        lastSender.put(to.getUniqueId(), from.getUniqueId());
    }
}
