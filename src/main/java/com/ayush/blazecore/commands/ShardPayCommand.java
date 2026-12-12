package com.ayush.blazecore.commands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /shardpay <player> <amount> - moves virtual shards between players. */
public final class ShardPayCommand implements CommandExecutor, TabCompleter {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;

    public ShardPayCommand(BlazeCorePlugin plugin, ConfigManager configManager, PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataManager = dataManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
            return true;
        }
        if (args.length < 2) {
            player.sendMessage(configManager.getMessage("shardpay.usage", "&eUsage: /shardpay <player> <amount>"));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            player.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found.")
                    .replace("%player%", args[0]));
            return true;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage(configManager.getMessage("shardpay.self", "&cYou cannot pay yourself."));
            return true;
        }
        long amount;
        try {
            amount = Long.parseLong(args[1]);
        } catch (NumberFormatException exception) {
            player.sendMessage(configManager.getMessage("invalid-number", "&cEnter a valid positive number."));
            return true;
        }
        if (amount <= 0) {
            player.sendMessage(configManager.getMessage("invalid-number", "&cEnter a valid positive number."));
            return true;
        }
        if (!dataManager.removeShards(player.getUniqueId(), amount)) {
            player.sendMessage(configManager.getMessage("shardpay.not-enough", "&cYou do not have enough Shards."));
            return true;
        }
        dataManager.addShards(target.getUniqueId(), amount);
        plugin.requestSave();
        player.sendMessage(configManager.getMessage("shardpay.sent",
                        "&aYou paid &d%amount% Shards &ato &f%player%&a.")
                .replace("%amount%", String.valueOf(amount)).replace("%player%", target.getName()));
        target.sendMessage(configManager.getMessage("shardpay.received",
                        "&aYou received &d%amount% Shards &afrom &f%player%&a.")
                .replace("%amount%", String.valueOf(amount)).replace("%player%", player.getName()));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                out.add(player.getName());
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(value -> !value.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
