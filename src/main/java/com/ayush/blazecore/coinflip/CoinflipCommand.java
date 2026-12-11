package com.ayush.blazecore.coinflip;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class CoinflipCommand implements CommandExecutor, TabCompleter {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final CoinflipManager coinflipManager;
    private final CoinflipGui coinflipGui;

    public CoinflipCommand(BlazeCorePlugin plugin, ConfigManager configManager, CoinflipManager coinflipManager, CoinflipGui coinflipGui) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.coinflipManager = coinflipManager;
        this.coinflipGui = coinflipGui;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            coinflipGui.openMainGui(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "create" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(ConfigManager.color("&eUsage: /" + label + " create <amount>"));
                    return true;
                }
                try {
                    double amount = Double.parseDouble(args[1]);
                    if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
                        player.sendMessage(configManager.getMessage("invalid-number", "&cPlease enter a valid positive number."));
                        return true;
                    }
                    coinflipManager.createBet(player, amount);
                } catch (NumberFormatException ex) {
                    player.sendMessage(configManager.getMessage("invalid-number", "&cPlease enter a valid positive number."));
                }
            }
            case "remove" -> {
                if (args.length >= 2 && "all".equalsIgnoreCase(args[1])) {
                    if (!(sender instanceof Player player)) {
                        sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can execute this command."));
                        return true;
                    }
                    int removed = coinflipManager.removePlayerBets(player);
                    player.sendMessage(configManager.getMessage("coinflip.removed-own", "%prefix%&aRemoved &e%count% &aof your coinflips and refunded your bets.")
                            .replace("%count%", String.valueOf(removed)));
                } else {
                    sender.sendMessage(ConfigManager.color("&eUsage: /" + label + " remove all"));
                }
            }
            case "reload" -> {
                if (!sender.hasPermission("blazecore.coinflip.admin") && !sender.hasPermission("blazecore.admin")) {
                    sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                    return true;
                }
                configManager.loadAll();
                sender.sendMessage(configManager.getMessage("reload-success", "&aReloaded!"));
            }
            case "version", "ver" -> {
                if (!sender.isOp() && !sender.hasPermission("blazecore.admin")) {
                    sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                    return true;
                }
                sender.sendMessage(ConfigManager.color("&6BLAZECORE &ev" + plugin.getPluginMeta().getVersion()));
            }
            default -> {
                if (sender instanceof Player player) {
                    coinflipGui.openMainGui(player);
                }
            }
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("create", "remove", "reload", "version", "ver");
        }
        if (args.length == 2 && "remove".equalsIgnoreCase(args[0])) {
            return List.of("all");
        }
        return List.of();
    }
                                                            }
                  
