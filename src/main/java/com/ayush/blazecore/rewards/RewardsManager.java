package com.ayush.blazecore.rewards;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public final class RewardsManager implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;
    private final Map<UUID, Integer> playtimePage = new HashMap<>();

    public RewardsManager(BlazeCorePlugin plugin, ConfigManager configManager, PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataManager = dataManager;
    }

    public void claimDailyShards(Player player) {
        if (player == null) {
            return;
        }
        if (!plugin.getConfig().getBoolean("daily-shards.enabled", true)) {
            player.sendMessage(ConfigManager.color("&cDaily shards are currently disabled."));
            return;
        }
        UUID uuid = player.getUniqueId();
        long cooldownMs = Math.max(1L, plugin.getConfig().getLong("daily-shards.cooldown-hours", 24L)) * 3600_000L;
        long elapsed = System.currentTimeMillis() - dataManager.getLastDailyShardClaim(uuid);
        if (elapsed < cooldownMs) {
            long remSec = (cooldownMs - elapsed) / 1000L;
            player.sendMessage(configManager.getMessage("daily-shards.cooldown", "%prefix%&cDaily shards on cooldown! Remaining: &e%time%&c.")
                    .replace("%time%", formatDuration(remSec)));
            return;
        }

        long amount = Math.max(1L, plugin.getConfig().getLong("daily-shards.amount", 50L));
        dataManager.setLastDailyShardClaim(uuid, System.currentTimeMillis());
        dataManager.addShards(uuid, amount);
        player.sendMessage(configManager.getMessage("daily-shards.claimed", "%prefix%&aYou claimed &b+%amount% Shards&a! Come back in &e24 hours&a.")
                .replace("%amount%", String.valueOf(amount)));
    }

    public void openDailyRewardsGui(Player player) {
        if (player == null) {
            return;
        }
        String title = ConfigManager.color(plugin.getConfig().getString("daily-rewards.gui-title", "&8&lDAILY REWARDS"));
        Inventory inv = Bukkit.createInventory(null, 27, title);

        UUID uuid = player.getUniqueId();
        long cooldownMs = Math.max(1L, plugin.getConfig().getLong("daily-rewards.cooldown-hours", 24L)) * 3600_000L;
        long elapsed = System.currentTimeMillis() - dataManager.getLastDailyRewardClaim(uuid);
        if (elapsed < cooldownMs) {
            long remSec = (cooldownMs - elapsed) / 1000L;
            ItemStack unavailable = createButton(Material.GRAY_STAINED_GLASS_PANE, "&cNo more daily rewards",
                    "&7Available in: &e" + formatDuration(remSec));
            inv.setItem(13, unavailable);
            player.openInventory(inv);
            return;
        }
        int nextDay = (dataManager.getDailyStreak(uuid) % 7) + 1;
        double money = plugin.getConfig().getDouble("daily-rewards.money", 10000.0);
        int xpLevels = plugin.getConfig().getInt("daily-rewards.xp-levels", 30);

        ConfigurationSection itemSec = plugin.getConfig().getConfigurationSection("daily-rewards.rotating-items.day-" + nextDay);
        Material mat = Material.DIAMOND;
        int amt = 1;
        String itemName = "&bDaily Item";
        if (itemSec != null) {
            Material parsed = Material.matchMaterial(itemSec.getString("material", "DIAMOND"));
            if (parsed != null && !parsed.isAir()) {
                mat = parsed;
            }
            amt = Math.max(1, itemSec.getInt("amount", 1));
            itemName = itemSec.getString("name", "&bDaily Item");
        }

        ItemStack claimBtn = new ItemStack(mat, amt);
        ItemMeta meta = claimBtn.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color("&a&lCLAIM DAY " + nextDay + " REWARD"));
            List<String> lore = new ArrayList<>();
            lore.add(ConfigManager.color("&7Money: &6+$" + money));
            lore.add(ConfigManager.color("&7XP Levels: &e+" + xpLevels));
            lore.add(ConfigManager.color("&7Bonus Item: &f" + amt + "x " + ConfigManager.color(itemName)));
            lore.add(ConfigManager.color("&aClick to claim!"));
            meta.setLore(lore);
            claimBtn.setItemMeta(meta);
        }
        inv.setItem(13, claimBtn);
        player.openInventory(inv);
    }

    public void claimDailyReward(Player player) {
        if (player == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        long cooldownMs = Math.max(1L, plugin.getConfig().getLong("daily-rewards.cooldown-hours", 24L)) * 3600_000L;
        long elapsed = System.currentTimeMillis() - dataManager.getLastDailyRewardClaim(uuid);
        if (elapsed < cooldownMs) {
            long remSec = (cooldownMs - elapsed) / 1000L;
            player.sendMessage(configManager.getMessage("rewards.daily-cooldown", "%prefix%&cYou already claimed your daily reward! Remaining: &e%time%&c.")
                    .replace("%time%", formatDuration(remSec)));
            return;
        }

        int day = (dataManager.getDailyStreak(uuid) % 7) + 1;
        double money = plugin.getConfig().getDouble("daily-rewards.money", 10000.0);
        int xpLevels = Math.max(0, plugin.getConfig().getInt("daily-rewards.xp-levels", 30));

        Economy econ = plugin.getEconomy();
        if (econ != null && money > 0) {
            econ.depositPlayer(player, money);
        }
        if (xpLevels > 0) {
            player.giveExpLevels(xpLevels);
        }

        ConfigurationSection itemSec = plugin.getConfig().getConfigurationSection("daily-rewards.rotating-items.day-" + day);
        Material mat = Material.DIAMOND;
        int amt = 1;
        String itemName = "Daily Reward";
        if (itemSec != null) {
            Material parsed = Material.matchMaterial(itemSec.getString("material", "DIAMOND"));
            if (parsed != null && !parsed.isAir()) {
                mat = parsed;
            }
            amt = Math.max(1, itemSec.getInt("amount", 1));
            itemName = ConfigManager.color(itemSec.getString("name", "Daily Reward"));
        }

        ItemStack stack = new ItemStack(mat, amt);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(stack);
        for (ItemStack rem : overflow.values()) {
            if (rem != null) {
                player.getWorld().dropItemNaturally(player.getLocation(), rem);
            }
        }

        dataManager.setLastDailyRewardClaim(uuid, System.currentTimeMillis());
        dataManager.incrementDailyStreak(uuid);

        player.sendMessage(configManager.getMessage(
                        "rewards.daily-claimed",
                        "%prefix%&aClaimed Day &e%day% &aDaily Reward: &6+$%money%&a, &e+%xp% XP Levels&a, and &b%item%&a!")
                .replace("%day%", String.valueOf(day))
                .replace("%money%", String.valueOf(money))
                .replace("%xp%", String.valueOf(xpLevels))
                .replace("%item%", amt + "x " + itemName));
    }

    public void openPlaytimeGui(Player player, int page) {
        if (player == null) {
            return;
        }
        int maxLevels = Math.max(1, plugin.getConfig().getInt("playtime-rewards.max-levels", 200));
        int perPage = 45;
        int maxPage = Math.max(0, (maxLevels - 1) / perPage);
        int safePage = Math.max(0, Math.min(page, maxPage));

        String baseTitle = plugin.getConfig().getString("playtime-rewards.gui-title", "&8&lPLAYTIME REWARDS (200 TIERS)");
        Inventory inv = Bukkit.createInventory(null, 54, ConfigManager.color(baseTitle + " &7(" + (safePage + 1) + "/" + (maxPage + 1) + ")"));

        double maxHours = Math.max(1.0, plugin.getConfig().getDouble("playtime-rewards.max-hours", 500.0));
        double baseMoney = plugin.getConfig().getDouble("playtime-rewards.base-money-per-tier", 2500.0);
        int baseXp = plugin.getConfig().getInt("playtime-rewards.base-xp-per-tier", 5);
        long baseShards = plugin.getConfig().getLong("playtime-rewards.base-shards-per-tier", 15L);

        double playerHours = dataManager.getPlaytimeSeconds(player.getUniqueId()) / 3600.0;
        Set<Integer> claimed = dataManager.getClaimedPlaytimeTiers(player.getUniqueId());

        int start = safePage * perPage + 1;
        int end = Math.min(maxLevels, start + perPage - 1);

        for (int tier = start; tier <= end; tier++) {
            double reqHours = Math.round(((tier / (double) maxLevels) * maxHours) * 100.0) / 100.0;
            boolean isClaimed = claimed.contains(tier);
            boolean unlocked = playerHours >= reqHours;

            Material mat = isClaimed ? Material.GRAY_DYE : (unlocked ? Material.EMERALD : Material.REDSTONE);
            ItemStack item = new ItemStack(mat, 1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ConfigManager.color("&e&lTier #" + tier + " &7(" + reqHours + "h)"));
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7Money: &6+$" + (baseMoney * tier)));
                lore.add(ConfigManager.color("&7XP Levels: &e+" + (baseXp * tier)));
                lore.add(ConfigManager.color("&7Shards: &b+" + (baseShards * tier)));
                if (isClaimed) {
                    lore.add(ConfigManager.color("&7Status: &aClaimed"));
                } else if (unlocked) {
                    lore.add(ConfigManager.color("&aClick to claim reward!"));
                } else {
                    lore.add(ConfigManager.color("&cLocked (Need " + reqHours + "h)"));
                }
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(tier - start, item);
        }

        if (safePage > 0) {
            inv.setItem(45, createButton(Material.ARROW, "&ePrevious Page"));
        }
        if (safePage < maxPage) {
            inv.setItem(53, createButton(Material.ARROW, "&aNext Page"));
        }

        playtimePage.put(player.getUniqueId(), safePage);
        player.openInventory(inv);
    }

    private ItemStack createButton(Material mat, String name) {
        ItemStack stack = new ItemStack(mat, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @EventHandler
    public void onRewardClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String dailyTitle = ConfigManager.color(plugin.getConfig().getString("daily-rewards.gui-title", "&8&lDAILY REWARDS"));
        String ptBase = ConfigManager.color(plugin.getConfig().getString("playtime-rewards.gui-title", "&8&lPLAYTIME REWARDS (200 TIERS)"));
        String title = event.getView().getTitle();

        if (title.equals(dailyTitle)) {
            event.setCancelled(true);
            if (event.getRawSlot() == 13) {
                claimDailyReward(player);
                player.closeInventory();
            }
            return;
        }

        if (title.startsWith(ptBase)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            int curPage = playtimePage.getOrDefault(player.getUniqueId(), 0);
            if (slot == 45 && curPage > 0) {
                openPlaytimeGui(player, curPage - 1);
                return;
            }
            if (slot == 53) {
                openPlaytimeGui(player, curPage + 1);
                return;
            }
            if (slot >= 0 && slot < 45) {
                int tier = curPage * 45 + slot + 1;
                claimPlaytimeTier(player, tier);
                openPlaytimeGui(player, curPage);
            }
        }
    }

    private void claimPlaytimeTier(Player player, int tier) {
        int maxLevels = Math.max(1, plugin.getConfig().getInt("playtime-rewards.max-levels", 200));
        if (tier < 1 || tier > maxLevels) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (dataManager.getClaimedPlaytimeTiers(uuid).contains(tier)) {
            player.sendMessage(ConfigManager.color("&cYou already claimed Tier #" + tier + "!"));
            return;
        }
        double maxHours = Math.max(1.0, plugin.getConfig().getDouble("playtime-rewards.max-hours", 500.0));
        double reqHours = (tier / (double) maxLevels) * maxHours;
        double playerHours = dataManager.getPlaytimeSeconds(uuid) / 3600.0;
        if (playerHours < reqHours) {
            player.sendMessage(ConfigManager.color("&cYou need &e" + String.format(Locale.US, "%.2f", reqHours) + "h &cplaytime for Tier #" + tier + "!"));
            return;
        }

        double money = plugin.getConfig().getDouble("playtime-rewards.base-money-per-tier", 2500.0) * tier;
        int xp = plugin.getConfig().getInt("playtime-rewards.base-xp-per-tier", 5) * tier;
        long shards = plugin.getConfig().getLong("playtime-rewards.base-shards-per-tier", 15L) * tier;

        dataManager.getClaimedPlaytimeTiers(uuid).add(tier);
        Economy econ = plugin.getEconomy();
        if (econ != null && money > 0) {
            econ.depositPlayer(player, money);
        }
        if (xp > 0) {
            player.giveExpLevels(xp);
        }
        if (shards > 0) {
            dataManager.addShards(uuid, shards);
        }

        player.sendMessage(configManager.getMessage(
                        "rewards.playtime-claimed",
                        "%prefix%&aClaimed Playtime Tier &e%tier% &a(&e%hours%h&a): &6+$%money%&a, &e+%xp% XP&a, &b+%shards% Shards&a!")
                .replace("%tier%", String.valueOf(tier))
                .replace("%hours%", String.format(Locale.US, "%.1f", reqHours))
                .replace("%money%", String.valueOf(money))
                .replace("%xp%", String.valueOf(xp))
                .replace("%shards%", String.valueOf(shards)));
    }

    public CommandExecutor dailyCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            claimDailyShards(player);
            return true;
        };
    }

    public CommandExecutor dailyRewardsCommand() {
        return (sender, cmd, label, args) -> {
            if (args.length > 0) {
                switch (args[0].toLowerCase(Locale.ROOT)) {
                    case "help" -> {
                        sender.sendMessage(ConfigManager.color("&6&lDAILY REWARDS COMMANDS"));
                        sender.sendMessage(ConfigManager.color("&e/dailyrewards &7- Open rewards"));
                        sender.sendMessage(ConfigManager.color("&e/dailyrewards help &7- Show this help"));
                        sender.sendMessage(ConfigManager.color("&e/dailyrewards reload &7- Reload config (operators)"));
                        sender.sendMessage(ConfigManager.color("&e/dailyrewards version &7- Show version (operators)"));
                        return true;
                    }
                    case "reload" -> {
                        if (!sender.isOp() && !sender.hasPermission("blazecore.dailyrewards.admin")) {
                            sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                            return true;
                        }
                        configManager.loadAll();
                        sender.sendMessage(configManager.getMessage("reload-success", "&aReloaded!"));
                        return true;
                    }
                    case "version", "ver" -> {
                        if (!sender.isOp() && !sender.hasPermission("blazecore.dailyrewards.admin")) {
                            sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                            return true;
                        }
                        sender.sendMessage(ConfigManager.color("&6BLAZECORE &ev" + plugin.getPluginMeta().getVersion()));
                        return true;
                    }
                    default -> {
                        sender.sendMessage(ConfigManager.color("&cUnknown subcommand. Use &e/dailyrewards help&c."));
                        return true;
                    }
                }
            }
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            openDailyRewardsGui(player);
            return true;
        };
    }

    private ItemStack createButton(Material material, String name, String... loreLines) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            List<String> lore = new ArrayList<>();
            for (String line : loreLines) {
                lore.add(ConfigManager.color(line));
            }
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    public CommandExecutor playtimeRewardsCommand() {
        return (sender, cmd, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                return true;
            }
            openPlaytimeGui(player, 0);
            return true;
        };
    }

    private String formatDuration(long seconds) {
        long h = seconds / 3600L;
        long m = (seconds % 3600L) / 60L;
        long s = seconds % 60L;
        return h + "h " + m + "m " + s + "s";
    }
          }
          
