package com.ayush.blazecore.quests;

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

public final class QuestCommand implements CommandExecutor, TabCompleter {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final QuestGui questGui;

    public QuestCommand(BlazeCorePlugin plugin, ConfigManager configManager, QuestGui questGui) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.questGui = questGui;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            questGui.openCategoryMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help" -> {
                sender.sendMessage(ConfigManager.color("&6&lBLAZE QUESTS HELP"));
                sender.sendMessage(ConfigManager.color("&e/quests &7- Open the quests GUI"));
                sender.sendMessage(ConfigManager.color("&e/quest help &7- Show this help"));
                sender.sendMessage(ConfigManager.color("&e/quest reload &7- Reload configuration (operators)"));
                sender.sendMessage(ConfigManager.color("&e/quest version &7- Show version (operators)"));
            }
            case "reload" -> {
                if (!sender.hasPermission("blazecore.quests.admin") && !sender.hasPermission("blazecore.admin")) {
                    sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                    return true;
                }
                configManager.loadAll();
                questGui.reload();
                sender.sendMessage(configManager.getMessage("reload-success", "&aReloaded!"));
            }
            case "version" -> {
                if (!sender.isOp() && !sender.hasPermission("blazecore.admin")) {
                    sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                    return true;
                }
                sender.sendMessage(ConfigManager.color("&6BLAZECORE &ev" + plugin.getPluginMeta().getVersion()));
            }
            default -> {
                if (sender instanceof Player player) {
                    questGui.openCategoryMenu(player);
                } else {
                    sender.sendMessage(ConfigManager.color("&eUsage: /quests <help|reload|version>"));
                }
            }
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("help", "reload", "version");
        }
        return List.of();
    }
                             }
            
