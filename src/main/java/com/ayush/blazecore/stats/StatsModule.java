package com.ayush.blazecore.stats;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import com.ayush.blazecore.spawners.VirtualSpawnerManager;
import org.bukkit.*;
import org.bukkit.command.CommandExecutor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class StatsModule implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;
    private final VirtualSpawnerManager spawnerManager;
    private final Map<UUID, Integer> lastObservedLevel = new HashMap<>();

    public StatsModule(BlazeCorePlugin plugin, ConfigManager configManager, PlayerDataManager dataManager, VirtualSpawnerManager spawnerManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataManager = dataManager;
        this.spawnerManager = spawnerManager;
        startPlaytimeTracker();
    }

    private void startPlaytimeTracker() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (Player p : Bukkit.getOnlinePlayers()) {
                    if (p != null && p.isOnline()) {
                        UUID uuid = p.getUniqueId();
                        int before = dataManager.getLevel(uuid);
                        dataManager.addPlaytimeSeconds(uuid, 1L);
                        int after = dataManager.getLevel(uuid);
                        Integer previous = lastObservedLevel.put(uuid, after);
                        if (previous != null && after > previous) {
                            p.sendMessage(configManager.getMessage("stats.level-up",
                                            "%prefix%&aCongratulations &e%player%&a, you reached level &6%level%&a!")
                                    .replace("%player%", p.getName())
                                    .replace("%level%", String.valueOf(after)));
                        } else if (previous == null && after > before) {
                            p.sendMessage(configManager.getMessage("stats.level-up",
                                            "%prefix%&aCongratulations &e%player%&a, you reached level &6%level%&a!")
                                    .replace("%player%", p.getName())
                                    .replace("%level%", String.valueOf(after)));
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        lastObservedLevel.put(player.getUniqueId(), dataManager.getLevel(player.getUniqueId()));
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        UUID killerId = killer != null ? killer.getUniqueId() : null;
        dataManager.recordKill(killerId, victim.getUniqueId());

        if (killer != null) {
            int streak = dataManager.getKillstreak(killer.getUniqueId());
            int step = Math.max(1, plugin.getConfig().getInt("killstreak.broadcast-every", 5));
            if (streak > 0 && streak % step == 0) {
                String msg = configManager.getMessage("stats.killstreak-broadcast", "&c&lKILLSTREAK &8» &e%player% &fis on a &c&l%streak% &fkillstreak!")
                        .replace("%player%", killer.getName())
                        .replace("%streak%", String.valueOf(streak));
                Bukkit.broadcastMessage(msg);
            }
        }
    }

    public void openStatsGui(Player viewer, UUID targetUuid) {
        if (viewer == null || targetUuid == null) {
            return;
        }
        String targetName = dataManager.getPlayerName(targetUuid);
        Inventory inv = Bukkit.createInventory(null, 27, ConfigManager.color("&8&lSTATS &8» &6" + targetName));

        inv.setItem(10, infoCard(Material.EXPERIENCE_BOTTLE, "&e&lLevel & Playtime", List.of(
                "&7Level: &a" + dataManager.getLevel(targetUuid),
                "&7Playtime: &b" + String.format(Locale.US, "%.2f", dataManager.getPlaytimeSeconds(targetUuid) / 3600.0) + "h",
                "&7Shards: &d" + dataManager.getShards(targetUuid),
                "&7Money: &6$" + (plugin.getEconomy() == null ? "Unavailable"
                        : String.format(Locale.US, "%.2f", plugin.getEconomy().getBalance(Bukkit.getOfflinePlayer(targetUuid)))),
                "&7First joined: &f" + getFirstJoined(targetUuid)
        )));

        inv.setItem(12, infoCard(Material.DIAMOND_SWORD, "&c&lCombat Stats", List.of(
                "&7Kills: &a" + dataManager.getKills(targetUuid),
                "&7Deaths: &c" + dataManager.getDeaths(targetUuid),
                "&7Killstreak: &e" + dataManager.getKillstreak(targetUuid),
                "&7Best Killstreak: &6" + dataManager.getBestKillstreak(targetUuid)
        )));

        inv.setItem(14, infoCard(Material.BOOK, "&a&lQuests Completed", List.of(
                "&7Completed: &e" + dataManager.getCompletedQuests(targetUuid).size()
        )));

        viewer.openInventory(inv);
    }

    private String getFirstJoined(UUID uuid) {
        OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(uuid);
        long firstPlayed = offlinePlayer.getFirstPlayed();
        if (firstPlayed <= 0L) {
            return "Unknown";
        }
        return DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT)
                .withZone(ZoneId.systemDefault())
                .format(Instant.ofEpochMilli(firstPlayed));
    }

    public void openSettingsGui(Player player) {
        if (player == null) {
            return;
        }
        String title = ConfigManager.color(plugin.getConfig().getString("settings.gui-title", "&8&lPLAYER SETTINGS"));
        Inventory inv = Bukkit.createInventory(null, 27, title);
        UUID uuid = player.getUniqueId();

        boolean sb = dataManager.getSetting(uuid, "scoreboard", plugin.getConfig().getBoolean("settings.default-scoreboard", true));
        boolean tr = dataManager.getSetting(uuid, "trade-requests", plugin.getConfig().getBoolean("settings.default-trade-requests", true));
        boolean dr = dataManager.getSetting(uuid, "duel-requests", plugin.getConfig().getBoolean("settings.default-duel-requests", true));

        inv.setItem(10, toggleCard(Material.PAINTING, "Scoreboard", sb));
        inv.setItem(12, toggleCard(Material.EMERALD, "Trade Requests", tr));
        inv.setItem(14, toggleCard(Material.IRON_SWORD, "Duel Requests", dr));

        player.openInventory(inv);
    }

    private ItemStack toggleCard(Material mat, String label, boolean enabled) {
        return infoCard(mat, (enabled ? "&a" : "&c") + label, List.of("&7Status: " + (enabled ? "&aENABLED" : "&cDISABLED"), "&eClick to toggle!"));
    }

    private ItemStack infoCard(Material mat, String name, List<String> lines) {
        ItemStack stack = new ItemStack(mat, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            List<String> colored = new ArrayList<>();
            for (String s : lines) {
                colored.add(ConfigManager.color(s));
            }
            meta.setLore(colored);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @EventHandler
    public void onStatsOrSettingsClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String title = event.getView().getTitle();
        String settingsTitle = ConfigManager.color(plugin.getConfig().getString("settings.gui-title", "&8&lPLAYER SETTINGS"));
        if (title.startsWith(ConfigManager.color("&8&lSTATS"))) {
            event.setCancelled(true);
            return;
        }
        if (title.equals(settingsTitle)) {
            event.setCancelled(true);
            UUID uuid = player.getUniqueId();
            int slot = event.getRawSlot();
            if (slot == 10) {
                dataManager.setSetting(uuid, "scoreboard", !dataManager.getSetting(uuid, "scoreboard", true));
                openSettingsGui(player);
            } else if (slot == 12) {
                dataManager.setSetting(uuid, "trade-requests", !dataManager.getSetting(uuid, "trade-requests", true));
                openSettingsGui(player);
            } else if (slot == 14) {
                dataManager.setSetting(uuid, "duel-requests", !dataManager.getSetting(uuid, "duel-requests", true));
                openSettingsGui(player);
            }
        }
    }

    public CommandExecutor statsCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            UUID target = player.getUniqueId();
            if (args.length >= 1) {
                Player online = Bukkit.getPlayerExact(args[0]);
                if (online != null) {
                    target = online.getUniqueId();
                } else {
                    target = Bukkit.getOfflinePlayer(args[0]).getUniqueId();
                }
            }
            openStatsGui(player, target);
            return true;
        };
    }

    public CommandExecutor levelCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            player.sendMessage(ConfigManager.color("&6Your Level: &e" + dataManager.getLevel(player.getUniqueId())));
            return true;
        };
    }

    public CommandExecutor playtimeCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            double hours = dataManager.getPlaytimeSeconds(player.getUniqueId()) / 3600.0;
            player.sendMessage(ConfigManager.color("&6Your Playtime: &b" + String.format(Locale.US, "%.2f", hours) + " hours"));
            return true;
        };
    }

    public CommandExecutor killstreakCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            UUID uuid = player.getUniqueId();
            player.sendMessage(ConfigManager.color("&6Killstreak: &e" + dataManager.getKillstreak(uuid) + " &7(Best: &6" + dataManager.getBestKillstreak(uuid) + "&7)"));
            return true;
        };
    }

    public CommandExecutor settingsCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            openSettingsGui(player);
            return true;
        };
    }

    public CommandExecutor infoCommand(String section) {
        return (sender, cmd, label, args) -> {
            FileConfiguration infoCfg = configManager.getConfig("information.yml");
            List<String> lines = infoCfg != null ? infoCfg.getStringList(section + ".message") : List.of();
            for (String line : lines) {
                sender.sendMessage(ConfigManager.color(line));
            }
            return true;
        };
    }

    public CommandExecutor medelCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            UUID uuid = player.getUniqueId();
            long days = Math.max(1L, plugin.getConfig().getLong("medel.cooldown-days", 30L));
            long cdMs = days * 86_400_000L;
            long elapsed = System.currentTimeMillis() - dataManager.getLastMedelClaim(uuid);
            if (elapsed < cdMs) {
                long remSec = (cdMs - elapsed) / 1000L;
                player.sendMessage(configManager.getMessage("stats.medel-cooldown", "%prefix%&cYou can claim /medel once every 30 days! Remaining: &e%time%&c.")
                        .replace("%time%", (remSec / 3600) + "h " + ((remSec % 3600) / 60) + "m"));
                return true;
            }
            String spType = plugin.getConfig().getString("medel.spawner-type", "SKELETON");
            int amount = Math.max(1, plugin.getConfig().getInt("medel.spawner-amount", 2));
            int currentTotal = spawnerManager.getSpawners(uuid).values().stream().mapToInt(Integer::intValue).sum();
            int maxSpawners = Math.max(1, plugin.getConfig().getInt("spawners.max-per-player", 50));
            if (currentTotal + amount > maxSpawners) {
                player.sendMessage(ConfigManager.color("&cYou need space for " + amount + " virtual spawners before claiming this reward."));
                return true;
            }
            int added = spawnerManager.addSpawner(uuid, spType, amount);
            if (added != amount) {
                player.sendMessage(ConfigManager.color("&cThe configured spawner reward is unavailable; your cooldown was not used."));
                return true;
            }
            dataManager.setLastMedelClaim(uuid, System.currentTimeMillis());
            player.sendMessage(configManager.getMessage("stats.medel-claimed", "%prefix%&aYou claimed your monthly &e2x Skeleton Spawners&a!"));
            return true;
        };
    }

    public CommandExecutor announcementCommand() {
        return (sender, cmd, label, args) -> {
            if (!sender.hasPermission("blazecore.announcement") && !sender.hasPermission("blazecore.admin")) {
                sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                return true;
            }
            if (args.length == 0) {
                sender.sendMessage(ConfigManager.color("&eUsage: /" + label + " <message>"));
                return true;
            }
            String message = ConfigManager.color(String.join(" ", args));
            String prefix = configManager.getMessage("stats.announcement-prefix", "&4&lANNOUNCEMENT");
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online != null && online.isOnline()) {
                    online.sendTitle(prefix, message, 10, 70, 20);
                    online.playSound(online.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0f, 1.0f);
                }
            }
            return true;
        };
    }
          }
                                 
