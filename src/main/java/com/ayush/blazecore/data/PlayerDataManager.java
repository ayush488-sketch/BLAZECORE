package com.ayush.blazecore.data;

import com.ayush.blazecore.BlazeCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class PlayerDataManager {

    private final BlazeCorePlugin plugin;
    private final File dataFile;
    private final FileConfiguration dataConfig;

    private final Map<UUID, Long> shards = new ConcurrentHashMap<>();
    private final Map<UUID, Long> playtimeSeconds = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> kills = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> deaths = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> bountyClaims = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> bountyDeaths = new ConcurrentHashMap<>();
    private final Map<UUID, Double> bountyMoneyWon = new ConcurrentHashMap<>();
    private final Map<UUID, Double> bountyMoneyLost = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> killstreak = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> bestKillstreak = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastDailyShardClaim = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastDailyRewardClaim = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> dailyStreak = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> loginCounts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastMedelClaim = new ConcurrentHashMap<>();
    private final Map<UUID, Set<String>> completedQuests = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Integer>> questProgress = new ConcurrentHashMap<>();
    private final Map<UUID, Set<Integer>> claimedPlaytimeTiers = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Boolean>> playerSettings = new ConcurrentHashMap<>();
    private final Map<String, UUID> firstDragonEggClaimers = new ConcurrentHashMap<>();

    public PlayerDataManager(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.dataFile = new File(plugin.getDataFolder(), "playerdata.yml");
        if (!this.dataFile.exists()) {
            File parent = this.dataFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try {
                this.dataFile.createNewFile();
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not create playerdata.yml", ex);
            }
        }
        this.dataConfig = YamlConfiguration.loadConfiguration(this.dataFile);
        loadAll();
    }

    public void loadAll() {
        ConfigurationSection eggSec = dataConfig.getConfigurationSection("challenge-first-eggs");
        if (eggSec != null) {
            for (String key : eggSec.getKeys(false)) {
                String uuidStr = eggSec.getString(key);
                if (uuidStr != null) {
                    try {
                        firstDragonEggClaimers.put(key.toUpperCase(Locale.ROOT), UUID.fromString(uuidStr));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
            }
        }

        ConfigurationSection playersSec = dataConfig.getConfigurationSection("players");
        if (playersSec == null) {
            return;
        }

        for (String uuidStr : playersSec.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(uuidStr);
            } catch (IllegalArgumentException ex) {
                continue;
            }
            ConfigurationSection pSec = playersSec.getConfigurationSection(uuidStr);
            if (pSec == null) {
                continue;
            }

            shards.put(uuid, pSec.getLong("shards", 0L));
            playtimeSeconds.put(uuid, pSec.getLong("playtime-seconds", 0L));
            kills.put(uuid, pSec.getInt("kills", 0));
            deaths.put(uuid, pSec.getInt("deaths", 0));
            bountyClaims.put(uuid, pSec.getInt("bounty-claims", 0));
            bountyDeaths.put(uuid, pSec.getInt("bounty-deaths", 0));
            bountyMoneyWon.put(uuid, pSec.getDouble("bounty-money-won", 0.0));
            bountyMoneyLost.put(uuid, pSec.getDouble("bounty-money-lost", 0.0));
            killstreak.put(uuid, pSec.getInt("killstreak", 0));
            bestKillstreak.put(uuid, pSec.getInt("best-killstreak", 0));
            lastDailyShardClaim.put(uuid, pSec.getLong("last-daily-shard", 0L));
            lastDailyRewardClaim.put(uuid, pSec.getLong("last-daily-reward", 0L));
            dailyStreak.put(uuid, pSec.getInt("daily-streak", 0));
            loginCounts.put(uuid, pSec.getInt("logins", 0));
            lastMedelClaim.put(uuid, pSec.getLong("last-medel", 0L));

            Set<String> qSet = ConcurrentHashMap.newKeySet();
            qSet.addAll(pSec.getStringList("completed-quests"));
            completedQuests.put(uuid, qSet);

            ConfigurationSection qpSec = pSec.getConfigurationSection("quest-progress");
            if (qpSec != null) {
                Map<String, Integer> qpMap = new ConcurrentHashMap<>();
                for (String questId : qpSec.getKeys(false)) {
                    int value = qpSec.getInt(questId, 0);
                    if (value > 0) {
                        qpMap.put(questId, value);
                    }
                }
                if (!qpMap.isEmpty()) {
                    questProgress.put(uuid, qpMap);
                }
            }

            Set<Integer> tierSet = ConcurrentHashMap.newKeySet();
            for (Integer t : pSec.getIntegerList("claimed-playtime-tiers")) {
                if (t != null) {
                    tierSet.add(t);
                }
            }
            claimedPlaytimeTiers.put(uuid, tierSet);

            Map<String, Boolean> settingsMap = new ConcurrentHashMap<>();
            ConfigurationSection sSec = pSec.getConfigurationSection("settings");
            if (sSec != null) {
                for (String sKey : sSec.getKeys(false)) {
                    settingsMap.put(sKey, sSec.getBoolean(sKey, true));
                }
            }
            playerSettings.put(uuid, settingsMap);
        }
    }

    public void saveAll() {
        if (dataConfig == null || dataFile == null) {
            return;
        }
        for (Map.Entry<String, UUID> entry : firstDragonEggClaimers.entrySet()) {
            if (entry.getKey() != null && entry.getValue() != null) {
                dataConfig.set("challenge-first-eggs." + entry.getKey(), entry.getValue().toString());
            }
        }

        Set<UUID> allUuids = new HashSet<>();
        allUuids.addAll(shards.keySet());
        allUuids.addAll(playtimeSeconds.keySet());
        allUuids.addAll(kills.keySet());
        allUuids.addAll(deaths.keySet());
        allUuids.addAll(bountyClaims.keySet());
        allUuids.addAll(bountyDeaths.keySet());
        allUuids.addAll(bountyMoneyWon.keySet());
        allUuids.addAll(bountyMoneyLost.keySet());
        allUuids.addAll(playerSettings.keySet());
        allUuids.addAll(loginCounts.keySet());
        allUuids.addAll(completedQuests.keySet());
        allUuids.addAll(questProgress.keySet());

        for (UUID uuid : allUuids) {
            if (uuid == null) {
                continue;
            }
            String base = "players." + uuid;
            dataConfig.set(base + ".shards", getShards(uuid));
            dataConfig.set(base + ".playtime-seconds", getPlaytimeSeconds(uuid));
            dataConfig.set(base + ".kills", getKills(uuid));
            dataConfig.set(base + ".deaths", getDeaths(uuid));
            dataConfig.set(base + ".bounty-claims", getBountyClaims(uuid));
            dataConfig.set(base + ".bounty-deaths", getBountyDeaths(uuid));
            dataConfig.set(base + ".bounty-money-won", getBountyMoneyWon(uuid));
            dataConfig.set(base + ".bounty-money-lost", getBountyMoneyLost(uuid));
            dataConfig.set(base + ".killstreak", getKillstreak(uuid));
            dataConfig.set(base + ".best-killstreak", getBestKillstreak(uuid));
            dataConfig.set(base + ".last-daily-shard", lastDailyShardClaim.getOrDefault(uuid, 0L));
            dataConfig.set(base + ".last-daily-reward", lastDailyRewardClaim.getOrDefault(uuid, 0L));
            dataConfig.set(base + ".daily-streak", dailyStreak.getOrDefault(uuid, 0));
            dataConfig.set(base + ".logins", loginCounts.getOrDefault(uuid, 0));
            dataConfig.set(base + ".last-medel", lastMedelClaim.getOrDefault(uuid, 0L));
            dataConfig.set(base + ".completed-quests", new ArrayList<>(getCompletedQuests(uuid)));
            dataConfig.set(base + ".quest-progress", null);
            Map<String, Integer> progressMap = questProgress.get(uuid);
            if (progressMap != null) {
                for (Map.Entry<String, Integer> qp : progressMap.entrySet()) {
                    if (qp.getKey() != null && qp.getValue() != null && qp.getValue() > 0) {
                        dataConfig.set(base + ".quest-progress." + qp.getKey(), qp.getValue());
                    }
                }
            }
            dataConfig.set(base + ".claimed-playtime-tiers", new ArrayList<>(getClaimedPlaytimeTiers(uuid)));

            Map<String, Boolean> sMap = playerSettings.get(uuid);
            if (sMap != null) {
                for (Map.Entry<String, Boolean> sEntry : sMap.entrySet()) {
                    dataConfig.set(base + ".settings." + sEntry.getKey(), sEntry.getValue());
                }
            }
        }

        try {
            dataConfig.save(dataFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save playerdata.yml", ex);
        }
    }

    public long getShards(UUID uuid) {
        return uuid == null ? 0L : shards.getOrDefault(uuid, 0L);
    }

    public void addShards(UUID uuid, long amount) {
        if (uuid == null || amount <= 0) {
            return;
        }
        shards.put(uuid, getShards(uuid) + amount);
    }

    public boolean removeShards(UUID uuid, long amount) {
        if (uuid == null || amount <= 0) {
            return false;
        }
        long current = getShards(uuid);
        if (current < amount) {
            return false;
        }
        shards.put(uuid, current - amount);
        return true;
    }

    public long getPlaytimeSeconds(UUID uuid) {
        return uuid == null ? 0L : playtimeSeconds.getOrDefault(uuid, 0L);
    }

    public void addPlaytimeSeconds(UUID uuid, long seconds) {
        if (uuid == null || seconds <= 0) {
            return;
        }
        playtimeSeconds.put(uuid, getPlaytimeSeconds(uuid) + seconds);
    }

    public int getLevel(UUID uuid) {
        double hours = getPlaytimeSeconds(uuid) / 3600.0;
        int maxLevel = Math.max(1, plugin.getConfig().getInt("levels.max-level", 200));
        double hoursPerLevel = Math.max(0.1, plugin.getConfig().getDouble("levels.hours-per-level", 2.5));
        int calculated = (int) Math.floor(hours / hoursPerLevel) + 1;
        return Math.min(maxLevel, Math.max(1, calculated));
    }

    public int getKills(UUID uuid) {
        return uuid == null ? 0 : kills.getOrDefault(uuid, 0);
    }

    public int getDeaths(UUID uuid) {
        return uuid == null ? 0 : deaths.getOrDefault(uuid, 0);
    }

    public Set<UUID> getKnownPlayerIds() {
        Set<UUID> ids = new HashSet<>();
        ids.addAll(shards.keySet());
        ids.addAll(playtimeSeconds.keySet());
        ids.addAll(kills.keySet());
        ids.addAll(deaths.keySet());
        ids.addAll(bountyClaims.keySet());
        ids.addAll(bountyDeaths.keySet());
        ids.addAll(bountyMoneyWon.keySet());
        ids.addAll(bountyMoneyLost.keySet());
        for (Player player : Bukkit.getOnlinePlayers()) {
            ids.add(player.getUniqueId());
        }
        return Collections.unmodifiableSet(ids);
    }

    public int getBountyClaims(UUID uuid) {
        return uuid == null ? 0 : bountyClaims.getOrDefault(uuid, 0);
    }

    public int getBountyDeaths(UUID uuid) {
        return uuid == null ? 0 : bountyDeaths.getOrDefault(uuid, 0);
    }

    public double getBountyMoneyWon(UUID uuid) {
        return uuid == null ? 0.0 : bountyMoneyWon.getOrDefault(uuid, 0.0);
    }

    public double getBountyMoneyLost(UUID uuid) {
        return uuid == null ? 0.0 : bountyMoneyLost.getOrDefault(uuid, 0.0);
    }

    public void addBountyPlaced(UUID uuid, double amount) {
        if (uuid == null || !Double.isFinite(amount) || amount <= 0) {
            return;
        }
        bountyMoneyLost.merge(uuid, amount, Double::sum);
    }

    public void refundBounty(UUID uuid, double amount) {
        if (uuid == null || !Double.isFinite(amount) || amount <= 0) {
            return;
        }
        bountyMoneyLost.compute(uuid, (ignored, current) -> Math.max(0.0, (current == null ? 0.0 : current) - amount));
    }

    public void recordBountyClaim(UUID killerId, UUID targetId, double amount) {
        if (!Double.isFinite(amount) || amount <= 0) {
            return;
        }
        if (killerId != null) {
            bountyClaims.merge(killerId, 1, Integer::sum);
            bountyMoneyWon.merge(killerId, amount, Double::sum);
        }
        if (targetId != null) {
            bountyDeaths.merge(targetId, 1, Integer::sum);
        }
    }

    public int getKillstreak(UUID uuid) {
        return uuid == null ? 0 : killstreak.getOrDefault(uuid, 0);
    }

    public int getBestKillstreak(UUID uuid) {
        return uuid == null ? 0 : bestKillstreak.getOrDefault(uuid, 0);
    }

    public void recordKill(UUID killerId, UUID victimId) {
        if (killerId != null) {
            int newKills = getKills(killerId) + 1;
            int newStreak = getKillstreak(killerId) + 1;
            kills.put(killerId, newKills);
            killstreak.put(killerId, newStreak);
            if (newStreak > getBestKillstreak(killerId)) {
                bestKillstreak.put(killerId, newStreak);
            }
        }
        if (victimId != null) {
            deaths.put(victimId, getDeaths(victimId) + 1);
            if (plugin.getConfig().getBoolean("killstreak.reset-on-death", true)) {
                killstreak.put(victimId, 0);
            }
        }
    }

    public long getLastDailyShardClaim(UUID uuid) {
        return uuid == null ? 0L : lastDailyShardClaim.getOrDefault(uuid, 0L);
    }

    public void setLastDailyShardClaim(UUID uuid, long timestamp) {
        if (uuid != null) {
            lastDailyShardClaim.put(uuid, timestamp);
        }
    }

    public long getLastDailyRewardClaim(UUID uuid) {
        return uuid == null ? 0L : lastDailyRewardClaim.getOrDefault(uuid, 0L);
    }

    public void setLastDailyRewardClaim(UUID uuid, long timestamp) {
        if (uuid != null) {
            lastDailyRewardClaim.put(uuid, timestamp);
        }
    }

    public int getDailyStreak(UUID uuid) {
        return uuid == null ? 0 : dailyStreak.getOrDefault(uuid, 0);
    }

    public void incrementDailyStreak(UUID uuid) {
        if (uuid != null) {
            dailyStreak.put(uuid, getDailyStreak(uuid) + 1);
        }
    }

    public int getLoginCount(UUID uuid) {
        return uuid == null ? 0 : loginCounts.getOrDefault(uuid, 0);
    }

    public int incrementLoginCount(UUID uuid) {
        if (uuid == null) {
            return 0;
        }
        return loginCounts.merge(uuid, 1, Integer::sum);
    }

    public long getLastMedelClaim(UUID uuid) {
        return uuid == null ? 0L : lastMedelClaim.getOrDefault(uuid, 0L);
    }

    public void setLastMedelClaim(UUID uuid, long timestamp) {
        if (uuid != null) {
            lastMedelClaim.put(uuid, timestamp);
        }
    }

    public Set<String> getCompletedQuests(UUID uuid) {
        if (uuid == null) {
            return Collections.emptySet();
        }
        return completedQuests.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet());
    }

    public boolean hasCompletedQuest(UUID uuid, String questId) {
        if (uuid == null || questId == null) {
            return false;
        }
        return getCompletedQuests(uuid).contains(questId);
    }

    public void markQuestCompleted(UUID uuid, String questId) {
        if (uuid != null && questId != null && !questId.isBlank()) {
            getCompletedQuests(uuid).add(questId);
        }
    }

    public int getQuestProgress(UUID uuid, String questId) {
        if (uuid == null || questId == null) {
            return 0;
        }
        Map<String, Integer> map = questProgress.get(uuid);
        return map == null ? 0 : map.getOrDefault(questId, 0);
    }

    public void setQuestProgress(UUID uuid, String questId, int value) {
        if (uuid == null || questId == null || questId.isBlank()) {
            return;
        }
        Map<String, Integer> map = questProgress.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());
        if (value <= 0) {
            map.remove(questId);
        } else {
            map.put(questId, value);
        }
    }

    public Map<String, Integer> getQuestProgressMap(UUID uuid) {
        if (uuid == null) {
            return Collections.emptyMap();
        }
        return Collections.unmodifiableMap(questProgress.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()));
    }

    public UUID getFirstDragonEggClaimer(String questId) {
        if (questId == null) {
            return null;
        }
        return firstDragonEggClaimers.get(questId.toUpperCase(Locale.ROOT));
    }

    public boolean claimFirstDragonEgg(String questId, UUID playerUuid) {
        if (questId == null || playerUuid == null) {
            return false;
        }
        String key = questId.toUpperCase(Locale.ROOT);
        return firstDragonEggClaimers.putIfAbsent(key, playerUuid) == null;
    }

    public Set<Integer> getClaimedPlaytimeTiers(UUID uuid) {
        if (uuid == null) {
            return Collections.emptySet();
        }
        return claimedPlaytimeTiers.computeIfAbsent(uuid, k -> ConcurrentHashMap.newKeySet());
    }

    public boolean getSetting(UUID uuid, String key, boolean defaultValue) {
        if (uuid == null || key == null) {
            return defaultValue;
        }
        Map<String, Boolean> map = playerSettings.get(uuid);
        if (map == null || !map.containsKey(key)) {
            return defaultValue;
        }
        return map.get(key);
    }

    public void setSetting(UUID uuid, String key, boolean value) {
        if (uuid == null || key == null) {
            return;
        }
        playerSettings.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(key, value);
    }

    public String getPlayerName(UUID uuid) {
        if (uuid == null) {
            return "Unknown";
        }
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) {
            return online.getName();
        }
        String offlineName = Bukkit.getOfflinePlayer(uuid).getName();
        return offlineName != null ? offlineName : uuid.toString().substring(0, 8);
    }
  }
  
