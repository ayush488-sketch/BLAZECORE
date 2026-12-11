package com.ayush.blazecore.lands;

import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class LandsSubareaGui implements Listener {

    private final ConfigManager configManager;
    private final LandsManager landsManager;

    public LandsSubareaGui(ConfigManager configManager, LandsManager landsManager) {
        this.configManager = configManager;
        this.landsManager = landsManager;
    }

    public String getTitle(String landName) {
        String raw = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString("gui.subareas-title", "&8&lSUBAREAS &8» &6%land%")
                : "&8&lSUBAREAS &8» &6%land%";
        return ConfigManager.color(raw.replace("%land%", landName));
    }

    public void openSubareasMenu(Player player, LandsManager.LandData land) {
        if (player == null || land == null) {
            return;
        }
        Inventory inv = Bukkit.createInventory(null, 27, getTitle(land.getName()));
        int slot = 0;
        for (LandsManager.SubArea sub : land.getSubAreas().values()) {
            if (slot >= 27) {
                break;
            }
            ItemStack item = new ItemStack(Material.GLASS, 1);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ConfigManager.color("&d&l" + sub.name()));
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7World: &f" + sub.world()));
                lore.add(ConfigManager.color("&7Min: &f" + sub.minX() + "," + sub.minY() + "," + sub.minZ()));
                lore.add(ConfigManager.color("&7Max: &f" + sub.maxX() + "," + sub.maxY() + "," + sub.maxZ()));
                lore.add(ConfigManager.color("&7Trusted: &a" + sub.trusted().size()));
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(slot++, item);
        }
        player.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (event.getView().getTitle().startsWith(ConfigManager.color("&8&lSUBAREAS &8»"))) {
            event.setCancelled(true);
        }
    }
              }
                                                        
