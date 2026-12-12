package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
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

import java.util.*;

public final class LandsBankRentSellGui implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final LandsManager landsManager;
    private final LandsRentSellSubareaExtension extension;
    private final Map<UUID, String> openLand = new HashMap<>();

    public LandsBankRentSellGui(BlazeCorePlugin plugin, ConfigManager configManager, LandsManager landsManager, LandsRentSellSubareaExtension extension) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsManager = landsManager;
        this.extension = extension;
    }

    public String getTitle(String landName) {
        String raw = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString("gui.bank-title", "&8&lLAND BANK &8» &6%land%")
                : "&8&lLAND BANK &8» &6%land%";
        return ConfigManager.color(raw.replace("%land%", landName));
    }

    public void openBankMenu(Player player, LandsManager.LandData land) {
        if (player == null || land == null) {
            return;
        }
        Inventory inv = Bukkit.createInventory(null, 27, getTitle(land.getName()));

        inv.setItem(10, card(Material.GOLD_INGOT, "&a&lDeposit $5,000", List.of("&7Bank Balance: &6$" + land.getBankBalance(), "&eClick to deposit")));
        inv.setItem(12, card(Material.EMERALD, "&e&lToggle Sale ($50,000)", List.of("&7Sale Price: &6" + (land.getSalePrice() != null ? "$" + land.getSalePrice() : "Not For Sale"), "&eClick to toggle")));
        inv.setItem(14, card(Material.DIAMOND, "&b&lToggle Rent ($2,500)", List.of("&7Rent Price: &6" + (land.getRentPrice() != null ? "$" + land.getRentPrice() : "Not For Rent"), "&eClick to toggle")));
        inv.setItem(16, card(Material.REDSTONE_BLOCK, "&c&lActive Wars", List.of("&7Wars Running: &f" + landsManager.getActiveWars().size(), "&7Check chat/console for status")));

        openLand.put(player.getUniqueId(), land.getName());
        player.openInventory(inv);
    }

    private ItemStack card(Material mat, String name, List<String> lore) {
        ItemStack s = new ItemStack(mat, 1);
        ItemMeta m = s.getItemMeta();
        if (m != null) {
            m.setDisplayName(ConfigManager.color(name));
            List<String> c = new ArrayList<>();
            for (String line : lore) {
                c.add(ConfigManager.color(line));
            }
            m.setLore(c);
            s.setItemMeta(m);
        }
        return s;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (!event.getView().getTitle().startsWith(ConfigManager.color("&8&lLAND BANK &8»"))) {
            return;
        }
        event.setCancelled(true);
        String name = openLand.get(player.getUniqueId());
        LandsManager.LandData land = name != null ? landsManager.getLandByName(name) : null;
        if (land == null) {
            return;
        }

        int slot = event.getRawSlot();
        if (slot == 10) {
            if (plugin.getEconomy() != null && plugin.getEconomy().has(player, 5000.0)) {
                plugin.getEconomy().withdrawPlayer(player, 5000.0);
                land.depositBank(5000.0);
                landsManager.saveAll();
                player.sendMessage(ConfigManager.color("&aDeposited &6$5,000 &ainto &e" + land.getName() + "&a!"));
                openBankMenu(player, land);
            } else {
                player.sendMessage(ConfigManager.color("&cYou need &6$5,000 &cto deposit!"));
            }
        } else if (slot == 12) {
            double nextPrice = land.getSalePrice() == null ? 50000.0 : 0.0;
            extension.setLandForSale(player, nextPrice);
            openBankMenu(player, land);
        } else if (slot == 14) {
            double nextRent = land.getRentPrice() == null ? 2500.0 : 0.0;
            extension.setLandForRent(player, nextRent);
            openBankMenu(player, land);
        }
    }
          }
          
