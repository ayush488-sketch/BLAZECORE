package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class LandsUpkeepTask {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final LandsManager landsManager;

    public LandsUpkeepTask(BlazeCorePlugin plugin, ConfigManager configManager, LandsManager landsManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsManager = landsManager;
        startTasks();
    }

    private void startTasks() {
        long intervalHours = Math.max(1L, plugin.getConfig().getLong("lands.upkeep-interval-hours", 24L));
        long upkeepTicks = intervalHours * 3600L * 20L;

        new BukkitRunnable() {
            @Override
            public void run() {
                runUpkeepCycle();
            }
        }.runTaskTimer(plugin, upkeepTicks, upkeepTicks);

        long rentHours = Math.max(1L, plugin.getConfig().getLong("lands.rent.cycle-hours", 24L));
        long rentTicks = rentHours * 3600L * 20L;
        new BukkitRunnable() {
            @Override
            public void run() {
                runRentCycle();
            }
        }.runTaskTimer(plugin, rentTicks, rentTicks);

        long taxHours = Math.max(1L, plugin.getConfig().getLong("lands.taxes.cycle-hours", 24L));
        long taxTicks = taxHours * 3600L * 20L;
        new BukkitRunnable() {
            @Override
            public void run() {
                runTaxCycle();
            }
        }.runTaskTimer(plugin, taxTicks, taxTicks);

        new BukkitRunnable() {
            @Override
            public void run() {
                tickWars();
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    /** Takes rent from the renter and puts it in the Land bank. */
    public void runRentCycle() {
        if (!plugin.getConfig().getBoolean("lands.rent.enabled", true)) {
            return;
        }
        Economy econ = plugin.getEconomy();
        if (econ == null) {
            return;
        }
        boolean changed = false;
        for (LandsManager.LandData land : landsManager.getAllLands()) {
            Double rent = land.getRentPrice();
            UUID renterId = land.getRenterId();
            if (rent == null || rent <= 0.0 || renterId == null) {
                continue;
            }
            OfflinePlayer renter = Bukkit.getOfflinePlayer(renterId);
            if (!econ.has(renter, rent)) {
                land.setRenterId(null);
                changed = true;
                Player online = renter.getPlayer();
                if (online != null) {
                    online.sendMessage(ConfigManager.color(
                            "&cYou could not pay the rent for Land '&e" + land.getName() + "&c' and lost it."));
                }
                continue;
            }
            econ.withdrawPlayer(renter, rent);
            land.depositBank(rent);
            changed = true;
            Player online = renter.getPlayer();
            if (online != null) {
                online.sendMessage(ConfigManager.color(
                        "&7Paid &6$" + rent + " &7rent for Land '&e" + land.getName() + "&7'."));
            }
            if (land.getOwnerId() != null) {
                Player owner = Bukkit.getPlayer(land.getOwnerId());
                if (owner != null) {
                    owner.sendMessage(ConfigManager.color(
                            "&7Rent &6$" + rent + " &7from &e" + renter.getName() + " &7went into the bank of '&e"
                                    + land.getName() + "&7'."));
                }
            }
        }
        if (changed) {
            landsManager.saveAll();
        }
    }

    /** Takes the Land tax rate from the Land bank on every tax cycle. */
    public void runTaxCycle() {
        if (!plugin.getConfig().getBoolean("lands.taxes.enabled", false)) {
            return;
        }
        boolean changed = false;
        for (LandsManager.LandData land : landsManager.getAllLands()) {
            double rate = Math.min(100.0, Math.max(0.0, land.getTaxRate()));
            double balance = land.getBankBalance();
            if (rate <= 0.0 || balance <= 0.0) {
                continue;
            }
            double tax = balance * rate / 100.0;
            if (tax <= 0.0 || !land.withdrawBank(tax)) {
                continue;
            }
            changed = true;
            if (land.getOwnerId() != null) {
                Player owner = Bukkit.getPlayer(land.getOwnerId());
                if (owner != null) {
                    owner.sendMessage(ConfigManager.color(
                            "&7Land '&e" + land.getName() + "&7' paid &6$" + tax + " &7tax (" + rate + "%)."));
                }
            }
        }
        if (changed) {
            landsManager.saveAll();
        }
    }

    public void runUpkeepCycle() {
        double perChunk = Math.max(0.0, plugin.getConfig().getDouble("lands.upkeep-per-chunk", 50.0));
        boolean autoUnclaim = plugin.getConfig().getBoolean("lands.auto-unclaim-on-unpaid-upkeep", false);
        boolean changed = false;
        for (LandsManager.LandData land : landsManager.getAllLands()) {
            double totalUpkeep = perChunk * land.getChunks().size();
            if (totalUpkeep <= 0.0) {
                continue;
            }
            if (land.withdrawBank(totalUpkeep)) {
                changed = true;
                if (land.getOwnerId() != null && Bukkit.getPlayer(land.getOwnerId()) != null) {
                    Bukkit.getPlayer(land.getOwnerId()).sendMessage(ConfigManager.color(
                            "&7Land '&e" + land.getName() + "&7' paid &6$" + totalUpkeep + " &7upkeep from bank."));
                }
            } else if (autoUnclaim && !land.getChunks().isEmpty()) {
                LandsManager.ChunkKey removed = land.getChunks().iterator().next();
                land.getChunks().remove(removed);
                if (land.getOwnerId() != null && Bukkit.getPlayer(land.getOwnerId()) != null) {
                    Bukkit.getPlayer(land.getOwnerId()).sendMessage(ConfigManager.color(
                            "&cInsufficient Land bank funds for upkeep! Chunk (&f" + removed.x() + ", " + removed.z() + "&c) unclaimed."));
                }
            }
        }
        if (changed) {
            landsManager.saveAll();
        }
    }

    private void tickWars() {
        if (landsManager.getActiveWars().isEmpty()) {
            return;
        }
        int reqSeconds = Math.max(15, plugin.getConfig().getInt("lands.wars.capture-flag-seconds", 120));
        List<String> keys = new ArrayList<>(landsManager.getActiveWars().keySet());
        for (String key : keys) {
            LandsManager.ActiveWar war = landsManager.getActiveWars().get(key);
            if (war == null) continue;
            int nextProgress = war.captureProgress() + 1;
            if (nextProgress >= reqSeconds) {
                Bukkit.broadcastMessage(ConfigManager.color(
                        "&4&lWAR WON &8» &e&l" + war.attackerLand() + " &fcaptured the flag against &c&l" + war.defenderLand() + "&f!"));
                landsManager.getActiveWars().remove(key);
            } else {
                landsManager.getActiveWars().put(key, new LandsManager.ActiveWar(
                        war.attackerLand(), war.defenderLand(), war.flagLocation(), nextProgress, war.startedAt()));
            }
        }
    }
        }
            
