package com.ayush.blazecore.commands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class BlazeCoreCommand implements CommandExecutor, TabCompleter {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final Runnable reloadCallback;

    public BlazeCoreCommand(BlazeCorePlugin plugin, ConfigManager configManager, Runnable reloadCallback) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.reloadCallback = reloadCallback;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("blazecore.admin")) {
            sender.sendMessage(configManager.getMessage("no-permission", "&cYou do not have permission."));
            return true;
        }

        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            sender.sendMessage(ConfigManager.color("&6&lBLAZECORE ADMIN COMMANDS"));
            sender.sendMessage(ConfigManager.color("&e/blazecore reload &7- Reload all configs & data"));
            sender.sendMessage(ConfigManager.color("&e/blazecore version &7- Show plugin version"));
            sender.sendMessage(ConfigManager.color("&e/blazecore help &7- Show this menu"));
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                configManager.loadAll();
                if (reloadCallback != null) {
                    reloadCallback.run();
                }
                sender.sendMessage(configManager.getMessage("reload-success", "&aReloaded!"));
            }
            case "version" -> sender.sendMessage(ConfigManager.color("&6BLAZECORE &ev" + plugin.getPluginMeta().getVersion() + " &7(Paper 1.21.11 | Java 25)"));
            default -> sender.sendMessage(ConfigManager.color("&cUnknown subcommand. Use &e/blazecore help&c."));
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("reload", "version", "help");
        }
        return List.of();
    }
        }
            
