package com.ayush.blazecore.antialt;

import com.ayush.blazecore.BlazeCorePlugin;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Watches alt accounts. Every UUID is linked to the IP address it used.
 * A new account is flagged only when the same IP already has an established
 * account (old enough or played enough). The username is never used, so a
 * renamed alt is still caught.
 * Staff see the result in /sus.
 */
public class SuspicionManager implements Listener {

    private final BlazeCorePlugin plugin;
    private final File file;
    private final Map<UUID, Suspect> suspects = new ConcurrentHashMap<>();
    private final Map<String, Set<UUID>> ipAccounts = new ConcurrentHashMap<>();
    // When staff cleared an account, and when each IP last got a new account.
    private final Map<UUID, Long> clearedAt = new ConcurrentHashMap<>();
    private final Map<String, Long> ipUpdatedAt = new ConcurrentHashMap<>();

    public SuspicionManager(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "suspicion.yml");
        load();
    }

    public static final class Suspect {
        public final UUID uuid;
        public String name;
        public int score;
        public long lastSeen;
        public final List<String> reasons = new ArrayList<>();

        Suspect(UUID uuid, String name) {
            this.uuid = uuid;
            this.name = name;
        }
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("anti-alt.enabled", true);
    }

    private int intOption(String key, int fallback) {
        return plugin.getConfig().getInt("anti-alt." + key, fallback);
    }

    public void flag(Player player, String reason) {
        flag((OfflinePlayer) player, reason);
    }

    public void flag(OfflinePlayer player, String reason) {
        if (!enabled() || player == null) {
            return;
        }
        flag(player.getUniqueId(), player.getName(), reason);
    }

    public void flag(UUID uuid, String name, String reason) {
        if (!enabled() || uuid == null) {
            return;
        }
        Suspect suspect = suspects.computeIfAbsent(uuid, key -> new Suspect(key, name == null ? key.toString() : name));
        if (name != null) {
            suspect.name = name;
        }
        // One flag per reason, so a player cannot build a score by re-joining.
        if (suspect.reasons.contains(reason)) {
            suspect.lastSeen = System.currentTimeMillis();
            saveSoon();
            return;
        }
        suspect.score += 10;
        suspect.lastSeen = System.currentTimeMillis();
        String line = reason;
        if (suspect.reasons.size() < 8) {
            suspect.reasons.add(line);
        }
        saveSoon();

        String alert = plugin.getConfigManager().getMessage("antialt.sus-alert",
                "&c&l[SUS] &e%player% &7flagged: &f%reason% &7(score %score%)")
                .replace("%player%", suspect.name)
                .replace("%reason%", line)
                .replace("%score%", String.valueOf(suspect.score));
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.hasPermission("blazecore.sus") || online.isOp()) {
                online.sendMessage(alert);
            }
        }
    }

    /**
     * Called on join. The account is linked to its IP address and to its UUID.
     * The check runs on every join, not only on the very first one, so waiting
     * a few days and logging in again does not hide an alt.
     */
    public void watchJoin(Player player) {
        if (!enabled()) {
            return;
        }
        String ip = player.getAddress() == null || player.getAddress().getAddress() == null
                ? null : player.getAddress().getAddress().getHostAddress();
        if (ip == null) {
            return;
        }
        UUID id = player.getUniqueId();
        String key = ipKey(ip);
        Set<UUID> accounts = ipAccounts.computeIfAbsent(key, k -> ConcurrentHashMap.newKeySet());
        if (accounts.add(id)) {
            // This IP got a new account, which is new evidence for every old one.
            ipUpdatedAt.put(key, System.currentTimeMillis());
            saveSoon();
            if (plugin.getConfig().getBoolean("anti-alt.log-new-accounts", true)) {
                plugin.getLogger().info("[SUS] New account " + player.getName() + " joined ("
                        + accounts.size() + " accounts on this IP)");
            }
        }
        Long cleared = clearedAt.get(id);
        if (cleared != null) {
            Long updated = ipUpdatedAt.get(key);
            if (updated == null || updated <= cleared) {
                // Staff cleared this account and the IP has no new account since.
                return;
            }
        }
        int limit = Math.max(1, intOption("max-accounts-per-ip", 2));
        if (accounts.size() <= limit) {
            return;
        }
        if (isEstablished(id)) {
            // This account is old enough to be a real player, so it is not flagged.
            return;
        }
        UUID main = establishedAccount(accounts, id);
        if (main == null) {
            // Only new accounts on this IP (for example two friends or siblings).
            // They are not flagged.
            return;
        }
        String mainName = Bukkit.getOfflinePlayer(main).getName();
        // A stable reason: joining again must not add score.
        flag(player, "alt account on the IP of "
                + (mainName == null ? main.toString() : mainName));
    }

    /** True when this account is old enough or played long enough to be a real player. */
    private boolean isEstablished(UUID uuid) {
        return established(Bukkit.getOfflinePlayer(uuid));
    }

    private boolean established(OfflinePlayer other) {
        if (other == null) {
            return false;
        }
        int minDays = intOption("min-account-age-days", 3);
        int minMinutes = intOption("min-main-playtime-minutes", 60);
        long firstPlayed = other.getFirstPlayed();
        if (firstPlayed > 0L && (System.currentTimeMillis() - firstPlayed) / 86_400_000L >= minDays) {
            return true;
        }
        long minutes = 0L;
        try {
            minutes = other.getStatistic(org.bukkit.Statistic.PLAY_ONE_MINUTE) / 1200L;
        } catch (Throwable ignored) {
        }
        // At least one minute, so a just-joined account never counts as old.
        return minutes >= Math.max(1L, minMinutes);
    }

    /** Finds one old account on the IP, which makes the new account likely an alt. */
    private UUID establishedAccount(Set<UUID> accounts, UUID joiner) {
        for (UUID uuid : accounts) {
            if (uuid.equals(joiner)) {
                continue;
            }
            if (established(Bukkit.getOfflinePlayer(uuid))) {
                return uuid;
            }
        }
        return null;
    }

    public List<Suspect> topSuspects() {
        List<Suspect> list = new ArrayList<>(suspects.values());
        list.sort(Comparator.comparingInt((Suspect s) -> s.score).reversed());
        return list;
    }

    public Suspect get(UUID uuid) {
        return suspects.get(uuid);
    }

    /**
     * Removes the flags of one account. The account stays linked to its IP, so the
     * link cannot be reset, but the same evidence will not flag it again. A new
     * account on that IP is new evidence and can flag it again.
     */
    public void clear(UUID uuid) {
        if (uuid == null) {
            return;
        }
        suspects.remove(uuid);
        clearedAt.put(uuid, System.currentTimeMillis());
        saveSoon();
    }

    // ------------------------------------------------------------------
    // Persistence
    // ------------------------------------------------------------------
    private void load() {
        if (!file.exists()) {
            try {
                if (file.getParentFile() != null) {
                    file.getParentFile().mkdirs();
                }
                file.createNewFile();
            } catch (IOException ignored) {
            }
        }
        FileConfiguration data = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = data.getConfigurationSection("suspects");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    Suspect suspect = new Suspect(uuid, section.getString(key + ".name", key));
                    suspect.score = section.getInt(key + ".score", 0);
                    suspect.lastSeen = section.getLong(key + ".last-seen", 0L);
                    suspect.reasons.addAll(section.getStringList(key + ".reasons"));
                    suspects.put(uuid, suspect);
                } catch (Exception ignored) {
                }
            }
        }
        ConfigurationSection ips = data.getConfigurationSection("ips");
        if (ips != null) {
            for (String ip : ips.getKeys(false)) {
                Set<UUID> set = ConcurrentHashMap.newKeySet();
                for (String raw : ips.getStringList(ip)) {
                    try {
                        set.add(UUID.fromString(raw));
                    } catch (Exception ignored) {
                    }
                }
                ipAccounts.put(ip, set);
            }
        }
        ConfigurationSection updated = data.getConfigurationSection("ip-updated");
        if (updated != null) {
            for (String key : updated.getKeys(false)) {
                ipUpdatedAt.put(key, updated.getLong(key));
            }
        }
        ConfigurationSection cleared = data.getConfigurationSection("cleared");
        if (cleared != null) {
            for (String key : cleared.getKeys(false)) {
                try {
                    clearedAt.put(UUID.fromString(key), cleared.getLong(key));
                } catch (Exception ignored) {
                }
            }
        }
    }

    /** A safe YAML key for an IP address (dots would split the path). */
    private static String ipKey(String ip) {
        return ip == null ? "" : ip.replace('.', '_').replace(':', '_');
    }

    private boolean saveQueued;

    private void saveSoon() {
        if (saveQueued) {
            return;
        }
        saveQueued = true;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            saveQueued = false;
            save();
        }, 40L);
    }

    public void save() {
        FileConfiguration data = new YamlConfiguration();
        for (Suspect suspect : suspects.values()) {
            String base = "suspects." + suspect.uuid;
            data.set(base + ".name", suspect.name);
            data.set(base + ".score", suspect.score);
            data.set(base + ".last-seen", suspect.lastSeen);
            data.set(base + ".reasons", suspect.reasons);
        }
        for (Map.Entry<String, Set<UUID>> entry : ipAccounts.entrySet()) {
            List<String> ids = new ArrayList<>();
            for (UUID uuid : entry.getValue()) {
                ids.add(uuid.toString());
            }
            // Dots in a YAML path would split the IP into nested keys.
            data.set("ips." + entry.getKey(), ids);
        }
        ipUpdatedAt.forEach((key, time) -> data.set("ip-updated." + key, time));
        clearedAt.forEach((uuid, time) -> data.set("cleared." + uuid, time));
        try {
            data.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save suspicion data: " + exception.getMessage());
        }
    }

    /** Simple snapshot for the GUI. */
    public Map<UUID, String> names() {
        Map<UUID, String> map = new LinkedHashMap<>();
        for (Suspect suspect : topSuspects()) {
            map.put(suspect.uuid, suspect.name);
        }
        return map;
    }

    public Map<String, Set<UUID>> ipSnapshot() {
        Map<String, Set<UUID>> copy = new HashMap<>();
        ipAccounts.forEach((ip, set) -> copy.put(ip, new HashSet<>(set)));
        return copy;
    }
}
