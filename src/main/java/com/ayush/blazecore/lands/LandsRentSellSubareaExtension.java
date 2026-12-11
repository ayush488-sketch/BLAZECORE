package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class LandsRentSellSubareaExtension {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final LandsManager landsManager;

    public LandsRentSellSubareaExtension(BlazeCorePlugin plugin, ConfigManager configManager, LandsManager landsManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsManager = landsManager;
    }

    public boolean createSubArea(Player player, String subName) {
        if (player == null || subName == null || subName.isBlank()) {
            return false;
        }
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null || !land.getOwnerId().equals(player.getUniqueId())) {
            player.sendMessage(ConfigManager.color("&cOnly the Land owner can create subareas."));
            return false;
        }
        Location p1 = landsManager.getSelPos1().get(player.getUniqueId());
        Location p2 = landsManager.getSelPos2().get(player.getUniqueId());
        if (p1 == null || p2 == null || p1.getWorld() == null || !p1.getWorld().equals(p2.getWorld())) {
            player.sendMessage(ConfigManager.color("&cSet selection pos1 and pos2 in the same world first!"));
            return false;
        }

        Set<java.util.UUID> trusted = ConcurrentHashMap.newKeySet();
        trusted.add(player.getUniqueId());
        LandsManager.SubArea sub = new LandsManager.SubArea(
                subName,
                p1.getWorld().getName(),
                Math.min(p1.getBlockX(), p2.getBlockX()),
                Math.min(p1.getBlockY(), p2.getBlockY()),
                Math.min(p1.getBlockZ(), p2.getBlockZ()),
                Math.max(p1.getBlockX(), p2.getBlockX()),
                Math.max(p1.getBlockY(), p2.getBlockY()),
                Math.max(p1.getBlockZ(), p2.getBlockZ()),
                trusted
        );
        land.getSubAreas().put(subName.toLowerCase(Locale.ROOT), sub);
        player.sendMessage(ConfigManager.color("&aCreated 3D SubArea '&e" + subName + "&a' inside Land '&e" + land.getName() + "&a'!"));
        return true;
    }

    public void setLandForSale(Player player, double price) {
        if (player == null) {
            return;
        }
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null || !land.getOwnerId().equals(player.getUniqueId())) {
            player.sendMessage(ConfigManager.color("&cOnly the Land owner can list a Land for sale."));
            return;
        }
        land.setSalePrice(price > 0 ? price : null);
        player.sendMessage(ConfigManager.color(price > 0
                ? "&aLand '&e" + land.getName() + "&a' listed for sale at &6$" + price
                : "&eLand '&e" + land.getName() + "&e' removed from sale."));
    }

    public void buyLand(Player buyer, LandsManager.LandData land) {
        if (buyer == null || land == null || land.getSalePrice() == null || land.getSalePrice() <= 0) {
            return;
        }
        if (land.getOwnerId() != null && land.getOwnerId().equals(buyer.getUniqueId())) {
            buyer.sendMessage(ConfigManager.color("&cYou already own this Land!"));
            return;
        }
        double price = land.getSalePrice();
        Economy econ = plugin.getEconomy();
        if (econ == null || !econ.has(buyer, price)) {
            buyer.sendMessage(ConfigManager.color("&cYou need &6$" + price + " &cto buy Land '&e" + land.getName() + "&c'!"));
            return;
        }

        econ.withdrawPlayer(buyer, price);
        if (land.getOwnerId() != null) {
            econ.depositPlayer(Bukkit.getOfflinePlayer(land.getOwnerId()), price);
        }
        land.setOwnerId(buyer.getUniqueId());
        land.setSalePrice(null);
        buyer.sendMessage(ConfigManager.color("&aCongratulations! You purchased Land '&e" + land.getName() + "&a' for &6$" + price + "&a!"));
    }

    public void setLandForRent(Player player, double rentPrice) {
        if (player == null) {
            return;
        }
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null || !land.getOwnerId().equals(player.getUniqueId())) {
            player.sendMessage(ConfigManager.color("&cOnly the Land owner can set rent."));
            return;
        }
        land.setRentPrice(rentPrice > 0 ? rentPrice : null);
        player.sendMessage(ConfigManager.color(rentPrice > 0
                ? "&aLand '&e" + land.getName() + "&a' rent set to &6$" + rentPrice + "&a/cycle."
                : "&eLand '&e" + land.getName() + "&e' rent disabled."));
    }
            }
                         
