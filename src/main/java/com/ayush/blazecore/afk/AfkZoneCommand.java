package com.ayush.blazecore.afk;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class AfkZoneCommand implements CommandExecutor, TabCompleter {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final AfkZoneManager afkZoneManager;

    public AfkZoneCommand(BlazeCorePlugin plugin, ConfigManager configManager, AfkZoneManager afkZoneManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.afkZoneManager = afkZoneManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("blazecore.afkzone.admin") && !sender.hasPermission("blazecore.admin")) {
            sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
            return true;
        }

        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            sender.sendMessage(ConfigManager.color("&6&lAFK ZONE COMMANDS"));
            sender.sendMessage(ConfigManager.color("&e/afkzone wand &7- Get selection wand"));
            sender.sendMessage(ConfigManager.color("&e/afkzone create <name> &7- Create AFK zone"));
            sender.sendMessage(ConfigManager.color("&e/afkzone delete <name> &7- Delete AFK zone"));
            sender.sendMessage(ConfigManager.color("&e/afkzone reload &7- Reload AFK zones"));
            sender.sendMessage(ConfigManager.color("&e/afkzone version &7- Show version"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "wand" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can receive the wand."));
                    return true;
                }
                afkZoneManager.giveWand(player);
            }
            case "create" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can create zones."));
                    return true;
                }
                if (args.length < 2) {
                    player.sendMessage(ConfigManager.color("&cUsage: /afkzone create <name>"));
                    return true;
                }
                afkZoneManager.createZone(player, args[1]);
            }
            case "delete" -> {
                if (args.length < 2) {
                    sender.sendMessage(ConfigManager.color("&cUsage: /afkzone delete <name>"));
                    return true;
                }
                Player p = sender instanceof Player pl ? pl : null;
                afkZoneManager.deleteZone(p, args[1]);
            }
            case "reload" -> {
                configManager.loadAll();
                afkZoneManager.loadZones();
                sender.sendMessage(configManager.getMessage("reload-success", "&aReloaded!"));
            }
            case "ver", "version" -> sender.sendMessage(ConfigManager.color("&6BLAZECORE &ev" + plugin.getPluginMeta().getVersion()));
            default -> sender.sendMessage(ConfigManager.color("&cUnknown subcommand. Use &e/afkzone help&c."));
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("wand", "create", "delete", "help", "reload", "ver", "version");
        }
        if (args.length == 2 && "delete".equalsIgnoreCase(args[0])) {
            return new ArrayList<>(afkZoneManager.getZoneNames());
        }
        return List.of();
    }
              }
                  
