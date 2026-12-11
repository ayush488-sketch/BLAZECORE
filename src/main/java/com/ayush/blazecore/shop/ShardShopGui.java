package com.ayush.blazecore.shop;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import com.ayush.blazecore.spawners.VirtualSpawnerManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.*;

public final class ShardShopGui implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;
    private final VirtualSpawnerManager spawnerManager;
    private final NamespacedKey expiryKey;

    public ShardShopGui(BlazeCorePlugin plugin, ConfigManager configManager, PlayerDataManager dataManager, VirtualSpawnerManager spawnerManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataManager = dataManager;
        this.spawnerManager = spawnerManager;
        this.expiryKey = new NamespacedKey(plugin, "expiring_tool_until");
    }

    public String getShopTitle() {
        FileConfiguration cfg = configManager.getConfig("shards.yml");
        String raw = cfg != null ? cfg.getString("shop.gui-title", "&8&lSHARD SHOP") : "&8&lSHARD SHOP";
        return ConfigManager.color(raw);
    }

    public void openShop(Player player) {
        if (player == null) {
            return;
        }
        Inventory inv = Bukkit.createInventory(null, 27, getShopTitle());
        FileConfiguration cfg = configManager.getConfig("shards.yml");
        ConfigurationSection itemsSec = cfg != null ? cfg.getConfigurationSection("shop.items") : null;
        if (itemsSec != null) {
            for (String key : itemsSec.getKeys(false)) {
                ConfigurationSection sec = itemsSec.getConfigurationSection(key);
                if (sec == null) {
                    continue;
                }
                int slot = sec.getInt("slot", 10);
                if (slot < 0 || slot >= inv.getSize()) {
                    continue;
                }
                String matName = sec.getString("material", "DIAMOND");
                Material mat = Material.matchMaterial(matName != null ? matName : "DIAMOND");
                if (mat == null || mat.isAir()) {
                    mat = Material.DIAMOND;
                }
                long cost = Math.max(0L, sec.getLong("shard-cost", 100L));
                String name = sec.getString("name", "&b" + key);
                boolean expiring = sec.getBoolean("expiring", false);
                int days = sec.getInt("duration-days", 7);

                ItemStack display = new ItemStack(mat, 1);
                ItemMeta meta = display.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(ConfigManager.color(name));
                    List<String> lore = new ArrayList<>();
                    lore.add(ConfigManager.color("&7Cost: &b" + cost + " Shards"));
                    lore.add(ConfigManager.color("&7Your Shards: &e" + dataManager.getShards(player.getUniqueId())));
                    for (String line : sec.getStringList("lore")) {
                        lore.add(ConfigManager.color(line));
                    }
                    if (expiring) {
                        lore.add(ConfigManager.color("&cExpiring Tool: &f" + days + " Days"));
                    }
                    lore.add(ConfigManager.color("&aClick to purchase!"));
                    meta.setLore(lore);
                    display.setItemMeta(meta);
                }
                inv.setItem(slot, display);
            }
        }
        player.openInventory(inv);
    }

    @EventHandler
    public void onShopClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!event.getView().getTitle().equals(getShopTitle())) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        FileConfiguration cfg = configManager.getConfig("shards.yml");
        ConfigurationSection itemsSec = cfg != null ? cfg.getConfigurationSection("shop.items") : null;
        if (itemsSec == null) {
            return;
        }

        for (String key : itemsSec.getKeys(false)) {
            ConfigurationSection sec = itemsSec.getConfigurationSection(key);
            if (sec == null || sec.getInt("slot", -1) != slot) {
                continue;
            }
            long cost = Math.max(0L, sec.getLong("shard-cost", 100L));
            if (!dataManager.removeShards(player.getUniqueId(), cost)) {
                player.sendMessage(ConfigManager.color("&cYou do not have enough Shards (&b" + cost + " &crequired)!"));
                return;
            }

            String spawnerType = sec.getString("spawner-type");
            if (spawnerType != null && !spawnerType.isBlank()) {
                int added = spawnerManager.addSpawner(player.getUniqueId(), spawnerType, 1);
                if (added == 0) {
                    dataManager.addShards(player.getUniqueId(), cost);
                    player.sendMessage(ConfigManager.color("&cYou have reached the spawner limit or this spawner is unavailable. Your shards were refunded."));
                    return;
                }
                player.sendMessage(ConfigManager.color("&aPurchased Virtual Spawner (&e" + spawnerType + "&a)!"));
                openShop(player);
                return;
            }

            String rewardCommand = sec.getString("reward-command");
            if (rewardCommand != null && !rewardCommand.isBlank()) {
                String command = rewardCommand.replace("%player%", player.getName()).replace("%amount%", "1");
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command)) {
                    dataManager.addShards(player.getUniqueId(), cost);
                    player.sendMessage(ConfigManager.color("&cThe configured reward command failed; your shards were refunded."));
                    return;
                }
                player.sendMessage(ConfigManager.color("&aPurchased &e" + key + " &afor &b" + cost + " Shards&a!"));
                openShop(player);
                return;
            }

            String matName = sec.getString("material", "DIAMOND");
            Material mat = Material.matchMaterial(matName != null ? matName : "DIAMOND");
            if (mat == null || mat.isAir()) {
                mat = Material.DIAMOND;
            }
            ItemStack purchased = new ItemStack(mat, 1);
            ItemMeta meta = purchased.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ConfigManager.color(sec.getString("name", "&bShard Item")));
                ConfigurationSection enchSec = sec.getConfigurationSection("enchants");
                if (enchSec != null) {
                    for (String enchKey : enchSec.getKeys(false)) {
                        Enchantment ench = Enchantment.getByName(enchKey.toUpperCase(Locale.ROOT));
                        int level = Math.max(1, enchSec.getInt(enchKey, 1));
                        if (ench != null) {
                            meta.addEnchant(ench, level, true);
                        }
                    }
                }
                List<String> configuredLore = sec.getStringList("lore");
                if (!configuredLore.isEmpty()) {
                    List<String> lore = new ArrayList<>();
                    for (String line : configuredLore) lore.add(ConfigManager.color(line));
                    meta.setLore(lore);
                }
                if (sec.getBoolean("expiring", false)) {
                    int days = Math.max(1, sec.getInt("duration-days", 7));
                    long expireAt = System.currentTimeMillis() + (days * 86_400_000L);
                    meta.getPersistentDataContainer().set(expiryKey, PersistentDataType.LONG, expireAt);
                    List<String> lore = meta.hasLore() && meta.getLore() != null ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                    lore.add(ConfigManager.color("&7Expires in: &e" + days + " days"));
                    meta.setLore(lore);
                }
                purchased.setItemMeta(meta);
            }

            Map<Integer, ItemStack> overflow = player.getInventory().addItem(purchased);
            for (ItemStack item : overflow.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), item);
            }
            player.sendMessage(ConfigManager.color("&aSuccessfully purchased &e" + key + " &afor &b" + cost + " Shards&a!"));
            openShop(player);
            return;
        }
    }
          }
                                                                                  
