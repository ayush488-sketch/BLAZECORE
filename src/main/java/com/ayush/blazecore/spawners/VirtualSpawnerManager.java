package com.ayush.blazecore.spawners;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class VirtualSpawnerManager {

    public record SpawnerTypeConfig(
            String typeKey,
            String displayName,
            Material dropMaterial,
            int dropAmount,
            long shardCost,
            double moneyCost
    ) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final File dataFile;
    private final FileConfiguration dataConfig;
    private final Map<String, SpawnerTypeConfig> spawnerTypes = new LinkedHashMap<>();
    private final Map<UUID, Map<String, Integer>> playerSpawners = new ConcurrentHashMap<>();

    public VirtualSpawnerManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataFile = new File(plugin.getDataFolder(), "virtual_spawners.yml");
        if (!this.dataFile.exists()) {
            File parent = this.dataFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try {
                this.dataFile.createNewFile();
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not create virtual_spawners.yml", ex);
            }
        }
        this.dataConfig = YamlConfiguration.loadConfiguration(this.dataFile);
        reloadTypes();
        loadPlayerSpawners();
        startProductionTask();
    }

    public void reloadTypes() {
        spawnerTypes.clear();
        FileConfiguration cfg = configManager.getConfig("spawners.yml");
        ConfigurationSection typesSec = cfg != null ? cfg.getConfigurationSection("types") : null;
        if (typesSec == null) {
            return;
        }
        for (String key : typesSec.getKeys(false)) {
            ConfigurationSection sec = typesSec.getConfigurationSection(key);
            if (sec == null) {
                continue;
            }
            String display = sec.getString("display-name", "&e" + key + " Spawner");
            String matName = sec.getString("drop-material", "BONE");
            Material dropMat = Material.matchMaterial(matName != null ? matName : "BONE");
            if (dropMat == null || dropMat.isAir()) {
                dropMat = Material.BONE;
            }
            int amount = Math.max(1, sec.getInt("drop-amount", 2));
            long shardCost = Math.max(0L, sec.getLong("shard-cost", 250L));
            double moneyCost = Math.max(0.0, sec.getDouble("money-cost", 15000.0));

            spawnerTypes.put(key.toUpperCase(Locale.ROOT),
                    new SpawnerTypeConfig(key.toUpperCase(Locale.ROOT), display, dropMat, amount, shardCost, moneyCost));
        }
    }

    public void loadPlayerSpawners() {
        playerSpawners.clear();
        ConfigurationSection playersSec = dataConfig.getConfigurationSection("players");
        if (playersSec == null) {
            return;
        }
        for (String uuidStr : playersSec.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(uuidStr);
                ConfigurationSection pSec = playersSec.getConfigurationSection(uuidStr);
                if (pSec == null) {
                    continue;
                }
                Map<String, Integer> map = new ConcurrentHashMap<>();
                for (String typeKey : pSec.getKeys(false)) {
                    int count = Math.max(0, pSec.getInt(typeKey, 0));
                    if (count > 0) {
                        map.put(typeKey.toUpperCase(Locale.ROOT), count);
                    }
                }
                playerSpawners.put(uuid, map);
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void savePlayerSpawners() {
        if (dataConfig == null || dataFile == null) {
            return;
        }
        dataConfig.set("players", null);
        for (Map.Entry<UUID, Map<String, Integer>> entry : playerSpawners.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            for (Map.Entry<String, Integer> sp : entry.getValue().entrySet()) {
                dataConfig.set("players." + entry.getKey() + "." + sp.getKey(), sp.getValue());
            }
        }
        try {
            dataConfig.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save virtual_spawners.yml", ex);
        }
    }

    public int addSpawner(UUID playerUuid, String typeKey, int amount) {
        if (playerUuid == null || typeKey == null || amount <= 0) {
            return 0;
        }
        String upper = typeKey.toUpperCase(Locale.ROOT);
        if (!spawnerTypes.containsKey(upper)) {
            return 0;
        }
        int maxAllowed = Math.max(1, plugin.getConfig().getInt("spawners.max-per-player", 50));
        Map<String, Integer> map = playerSpawners.computeIfAbsent(playerUuid, k -> new ConcurrentHashMap<>());
        int currentTotal = map.values().stream().mapToInt(Integer::intValue).sum();
        int allowedToAdd = Math.max(0, Math.min(amount, maxAllowed - currentTotal));
        if (allowedToAdd > 0) {
            map.put(upper, map.getOrDefault(upper, 0) + allowedToAdd);
        }
        return allowedToAdd;
    }

    public Map<String, Integer> getSpawners(UUID uuid) {
        if (uuid == null) {
            return Collections.emptyMap();
        }
        return playerSpawners.getOrDefault(uuid, Collections.emptyMap());
    }

    public Collection<SpawnerTypeConfig> getSpawnerTypes() {
        return Collections.unmodifiableCollection(spawnerTypes.values());
    }

    public SpawnerTypeConfig getSpawnerType(String key) {
        return key == null ? null : spawnerTypes.get(key.toUpperCase(Locale.ROOT));
    }

    private void startProductionTask() {
        FileConfiguration spCfg = configManager.getConfig("spawners.yml");
        int intervalSec = spCfg != null ? Math.max(10, spCfg.getInt("settings.default-interval-seconds", 60)) : 60;
        long ticks = intervalSec * 20L;

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!plugin.getConfig().getBoolean("spawners.enabled", true)) {
                    return;
                }
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player == null || !player.isOnline()) {
                        continue;
                    }
                    Map<String, Integer> owned = playerSpawners.get(player.getUniqueId());
                    if (owned == null || owned.isEmpty()) {
                        continue;
                    }
                    for (Map.Entry<String, Integer> entry : owned.entrySet()) {
                        SpawnerTypeConfig cfgType = spawnerTypes.get(entry.getKey());
                        int count = entry.getValue();
                        if (cfgType == null || count <= 0) {
                            continue;
                        }
                        int totalDrop = cfgType.dropAmount() * count;
                        ItemStack drop = new ItemStack(cfgType.dropMaterial(), Math.min(totalDrop, 64));
                        Map<Integer, ItemStack> overflow = player.getInventory().addItem(drop);
                        for (ItemStack rem : overflow.values()) {
                            if (rem != null) {
                                player.getWorld().dropItemNaturally(player.getLocation(), rem);
                            }
                        }
                    }
                }
            }
        }.runTaskTimer(plugin, ticks, ticks);
    }
              }
                  
