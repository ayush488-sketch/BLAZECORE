package com.ayush.blazecore.spawners;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public final class VirtualSpawnerGui implements Listener {

    private final BlazeCorePlugin plugin;
    private final PlayerDataManager dataManager;
    private final VirtualSpawnerManager spawnerManager;
    private final Map<Integer, String> slotToType = new HashMap<>();

    public VirtualSpawnerGui(BlazeCorePlugin plugin, PlayerDataManager dataManager, VirtualSpawnerManager spawnerManager) {
        this.plugin = plugin;
        this.dataManager = dataManager;
        this.spawnerManager = spawnerManager;
    }

    public String getTitle() {
        return ConfigManager.color(plugin.getConfig().getString("spawners.gui-title", "&8&lVIRTUAL SPAWNERS"));
    }

    public void openMenu(Player player) {
        if (player == null) {
            return;
        }
        Inventory inv = Bukkit.createInventory(null, 27, getTitle());
        slotToType.clear();

        Map<String, Integer> owned = spawnerManager.getSpawners(player.getUniqueId());
        int index = 10;
        for (VirtualSpawnerManager.SpawnerTypeConfig cfg : spawnerManager.getSpawnerTypes()) {
            if (index >= 17) {
                break;
            }
            int count = owned.getOrDefault(cfg.typeKey(), 0);
            ItemStack item = new ItemStack(Material.SPAWNER, 1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ConfigManager.color(cfg.displayName()));
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7Owned: &a" + count));
                lore.add(ConfigManager.color("&7Produces: &f" + cfg.dropAmount() + "x " + cfg.dropMaterial().name()));
                lore.add(ConfigManager.color("&7Shard Cost: &b" + cfg.shardCost()));
                lore.add(ConfigManager.color("&7Money Cost: &6$" + cfg.moneyCost()));
                lore.add(ConfigManager.color("&eLeft-Click: &aBuy with Shards"));
                lore.add(ConfigManager.color("&eRight-Click: &6Buy with Money"));
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(index, item);
            slotToType.put(index, cfg.typeKey());
            index++;
        }

        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!event.getView().getTitle().equals(getTitle())) {
            return;
        }
        event.setCancelled(true);
        String typeKey = slotToType.get(event.getRawSlot());
        if (typeKey == null) {
            return;
        }
        VirtualSpawnerManager.SpawnerTypeConfig cfg = spawnerManager.getSpawnerType(typeKey);
        if (cfg == null) {
            return;
        }

        if (event.isRightClick()) {
            Economy econ = plugin.getEconomy();
            if (econ == null || !econ.has(player, cfg.moneyCost())) {
                player.sendMessage(ConfigManager.color("&cYou need &6$" + cfg.moneyCost() + " &cto buy this spawner!"));
                return;
            }
            econ.withdrawPlayer(player, cfg.moneyCost());
            spawnerManager.addSpawner(player.getUniqueId(), cfg.typeKey(), 1);
            player.sendMessage(ConfigManager.color("&aPurchased &e" + cfg.typeKey() + " &aVirtual Spawner for &6$" + cfg.moneyCost() + "&a!"));
        } else {
            if (!dataManager.removeShards(player.getUniqueId(), cfg.shardCost())) {
                player.sendMessage(ConfigManager.color("&cYou need &b" + cfg.shardCost() + " Shards &cto buy this spawner!"));
                return;
            }
            spawnerManager.addSpawner(player.getUniqueId(), cfg.typeKey(), 1);
            player.sendMessage(ConfigManager.color("&aPurchased &e" + cfg.typeKey() + " &aVirtual Spawner for &b" + cfg.shardCost() + " Shards&a!"));
        }
        openMenu(player);
    }
          }
                                                                
