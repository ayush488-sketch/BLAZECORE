package com.ayush.blazecore.stats;

import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandExecutor;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

public final class LeaderboardManager {

    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;

    public LeaderboardManager(ConfigManager configManager, PlayerDataManager dataManager) {
        this.configManager = configManager;
        this.dataManager = dataManager;
    }

    public List<UUID> getKnownPlayers() {
        Set<UUID> ids = new HashSet<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            ids.add(p.getUniqueId());
        }
        for (OfflinePlayer op : Bukkit.getOfflinePlayers()) {
            if (op.getUniqueId() != null) {
                ids.add(op.getUniqueId());
            }
        }
        return new ArrayList<>(ids);
    }

    public void sendLevelLeaderboard(Player viewer) {
        if (viewer == null) {
            return;
        }
        List<UUID> sorted = getKnownPlayers().stream()
                .sorted((a, b) -> Integer.compare(dataManager.getLevel(b), dataManager.getLevel(a)))
                .limit(10)
                .collect(Collectors.toList());

        viewer.sendMessage(ConfigManager.color("&6&l--- TOP LEVELS ---"));
        int rank = 1;
        for (UUID id : sorted) {
            viewer.sendMessage(ConfigManager.color("&e#" + rank++ + " &f" + dataManager.getPlayerName(id) + " &7- &aLevel " + dataManager.getLevel(id)));
        }
    }

    public void sendPlaytimeLeaderboard(Player viewer) {
        if (viewer == null) {
            return;
        }
        List<UUID> sorted = getKnownPlayers().stream()
                .sorted((a, b) -> Long.compare(dataManager.getPlaytimeSeconds(b), dataManager.getPlaytimeSeconds(a)))
                .limit(10)
                .collect(Collectors.toList());

        viewer.sendMessage(ConfigManager.color("&6&l--- TOP PLAYTIME ---"));
        int rank = 1;
        for (UUID id : sorted) {
            double hours = dataManager.getPlaytimeSeconds(id) / 3600.0;
            viewer.sendMessage(ConfigManager.color("&e#" + rank++ + " &f" + dataManager.getPlayerName(id) + " &7- &b" + String.format(Locale.US, "%.1f", hours) + "h"));
        }
    }

    public void sendKillstreakLeaderboard(Player viewer) {
        if (viewer == null) {
            return;
        }
        List<UUID> sorted = getKnownPlayers().stream()
                .sorted((a, b) -> Integer.compare(dataManager.getBestKillstreak(b), dataManager.getBestKillstreak(a)))
                .limit(10)
                .collect(Collectors.toList());

        viewer.sendMessage(ConfigManager.color("&6&l--- TOP BEST KILLSTREAK ---"));
        int rank = 1;
        for (UUID id : sorted) {
            viewer.sendMessage(ConfigManager.color("&e#" + rank++ + " &f" + dataManager.getPlayerName(id) + " &7- &c" + dataManager.getBestKillstreak(id)));
        }
    }

    public CommandExecutor levelLeaderboardCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            if (args.length == 0) {
                player.sendMessage(ConfigManager.color("&6Your Level: &e" + dataManager.getLevel(player.getUniqueId())));
                return true;
            }
            if ("leaderboard".equalsIgnoreCase(args[0])) {
                sendLevelLeaderboard(player);
                return true;
            }
            OfflinePlayer target = findPlayer(args[0]);
            if (target == null) {
                player.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found."));
                return true;
            }
            player.sendMessage(ConfigManager.color("&6Level for &e" + dataManager.getPlayerName(target.getUniqueId())
                    + "&6: &e" + dataManager.getLevel(target.getUniqueId())));
            return true;
        };
    }

    public CommandExecutor playtimeLeaderboardCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            if (args.length >= 1 && "leaderboard".equalsIgnoreCase(args[0])) {
                sendPlaytimeLeaderboard(player);
                return true;
            }
            double hours = dataManager.getPlaytimeSeconds(player.getUniqueId()) / 3600.0;
            player.sendMessage(ConfigManager.color("&6Your Playtime: &b" + String.format(Locale.US, "%.2f", hours) + "h &7(Use &f/playtime leaderboard&7)"));
            return true;
        };
    }

    public CommandExecutor killstreakLeaderboardCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
                              if (args.length == 0) {
                                  UUID id = player.getUniqueId();
                                  player.sendMessage(ConfigManager.color("&6Killstreak: &e" + dataManager.getKillstreak(id)
                                          + " &7(Best: &c" + dataManager.getBestKillstreak(id) + "&7)"));
                                  return true;
                              }
                              if ("leaderboard".equalsIgnoreCase(args[0])) {
                sendKillstreakLeaderboard(player);
                return true;
            }
                              OfflinePlayer target = findPlayer(args[0]);
                              if (target == null) {
                                  player.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found."));
                                  return true;
                              }
                              UUID id = target.getUniqueId();
                              player.sendMessage(ConfigManager.color("&6Killstreak for &e" + dataManager.getPlayerName(id)
                                      + "&6: &e" + dataManager.getKillstreak(id) + " &7(Best: &c" + dataManager.getBestKillstreak(id) + "&7)"));
            return true;
        };
    }

                      private OfflinePlayer findPlayer(String name) {
                          Player online = Bukkit.getPlayerExact(name);
                          if (online != null) return online;
                          OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
                          return offline.hasPlayedBefore() ? offline : null;
                      }
                  }
             
