package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

public final class LandsCommand implements CommandExecutor, TabCompleter {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final LandsManager landsManager;
    private final LandsGui landsGui;

    public LandsCommand(BlazeCorePlugin plugin, ConfigManager configManager, LandsManager landsManager, LandsGui landsGui) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsManager = landsManager;
        this.landsGui = landsGui;
    }

    public void openMainMenu(Player player) {
        if (player == null) return;
        Inventory inv = Bukkit.createInventory(null, 27, ConfigManager.color("&6&lBLAZECORE &8» &eLands Menu"));
        player.openInventory(inv);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
            return true;
        }

        if (args.length == 0) {
            openMainMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "create" -> {
                if (args.length < 2) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands create <name>"));
                    return true;
                }
                landsManager.createLand(player, args[1]);
            }
            case "claim" -> {
                LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
                if (land == null) {
                    player.sendMessage(ConfigManager.color("&cCreate a Land first with &e/lands create <name>&c."));
                    return true;
                }
                landsManager.claimChunk(player, player.getLocation().getChunk(), land);
            }
            case "autoclaim" -> {
                if (landsManager.getAutoClaimPlayers().remove(player.getUniqueId())) {
                    player.sendMessage(ConfigManager.color("&eAuto-claim disabled."));
                } else {
                    landsManager.getAutoClaimPlayers().add(player.getUniqueId());
                    player.sendMessage(ConfigManager.color("&aAuto-claim enabled."));
                }
            }
            case "chat" -> {
                if (landsManager.getLandChatPlayers().remove(player.getUniqueId())) {
                    player.sendMessage(ConfigManager.color("&eLand chat disabled."));
                } else {
                    landsManager.getLandChatPlayers().add(player.getUniqueId());
                    player.sendMessage(ConfigManager.color("&aLand chat enabled."));
                }
            }
            case "pos1" -> {
                landsManager.getSelPos1().put(player.getUniqueId(), player.getLocation());
                player.sendMessage(ConfigManager.color("&aSelection Pos1 set!"));
            }
            case "pos2" -> {
                landsManager.getSelPos2().put(player.getUniqueId(), player.getLocation());
                player.sendMessage(ConfigManager.color("&aSelection Pos2 set!"));
            }
            case "save" -> {
                landsManager.saveAll();
                player.sendMessage(ConfigManager.color("&aLands data saved!"));
            }
            default -> openMainMenu(player);
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("create", "claim", "autoclaim", "chat", "pos1", "pos2", "save");
        }
        return List.of();
    }
                }
            
