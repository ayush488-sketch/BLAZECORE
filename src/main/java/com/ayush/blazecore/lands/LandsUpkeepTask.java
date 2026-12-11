package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.Iterator;
import java.util.Map;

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

        new BukkitRunnable() {
            @Override
            public void run() {
                tickWars();
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    public void runUpkeepCycle() {
        double perChunk = Math.max(0.0, plugin.getConfig().getDouble("lands.upkeep-per-chunk", 50.0));
        boolean autoUnclaim = plugin.getConfig().getBoolean("lands.auto-unclaim-on-unpaid-upkeep", false);

        for (LandsManager.LandData land : landsManager.getAllLands()) {
            double totalUpkeep = perChunk * land.getChunks().size();
            if (totalUpkeep <= 0.0) {
                continue;
            }
            if (land.withdrawBank(totalUpkeep)) {
                if (land.getOwnerId() != null && Bukkit.getPlayer(land.getOwnerId()) != null) {
                    Bukkit.getPlayer(land.getOwnerId()).sendMessage(ConfigManager.color(
                            "&7Land '&e" + land.getName() + "&7' paid &6$" + totalUpkeep + " &7upkeep from bank."));
                }
            } else if (autoUnclaim && !land.getChunks().isEmpty()) {
                Iterator<LandsManager.ChunkKey> it = land.getChunks().iterator();
                if (it.hasNext()) {
                    LandsManager.ChunkKey removed = it.next();
                    it.remove();
                    if (land.getOwnerId() != null && Bukkit.getPlayer(land.getOwnerId()) != null) {
                        Bukkit.getPlayer(land.getOwnerId()).sendMessage(ConfigManager.color(
                                "&cInsufficient Land bank funds for upkeep! Chunk (&f" + removed.x() + ", " + removed.z() + "&c) unclaimed."));
                    }
                }
            }
        }
    }

    private void tickWars() {
        if (landsManager.getActiveWars().isEmpty()) {
            return;
        }
        int reqSeconds = Math.max(15, plugin.getConfig().getInt("lands.wars.capture-flag-seconds", 120));
        Iterator> it = landsManager.getActiveWars().entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, LandsManager.ActiveWar> entry = it.next();
            LandsManager.ActiveWar war = entry.getValue();
            int nextProgress = war.captureProgress() + 1;
            if (nextProgress >= reqSeconds) {
                Bukkit.broadcastMessage(ConfigManager.color(
                        "&4&lWAR WON &8» &e&l" + war.attackerLand() + " &fcaptured the flag against &c&l" + war.defenderLand() + "&f!"));
                it.remove();
            } else {
                entry.setValue(new LandsManager.ActiveWar(
                        war.attackerLand(), war.defenderLand(), war.flagLocation(), nextProgress, war.startedAt()));
            }
        }
    }
                            }
                    
