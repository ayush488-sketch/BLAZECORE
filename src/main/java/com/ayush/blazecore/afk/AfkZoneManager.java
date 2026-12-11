package com.ayush.blazecore.afk;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import org.bukkit.*;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class AfkZoneManager implements Listener {

    public record AfkZone(
            String name,
            String worldName,
            int minX, int minY, int minZ,
            int maxX, int maxY, int maxZ,
            int shardsPerReward,
            int intervalSeconds
    ) {
        public boolean contains(Location loc) {
            if (loc == null || loc.getWorld() == null) {
                return false;
            }
            if (!loc.getWorld().getName().equalsIgnoreCase(worldName)) {
                return false;
            }
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;
    private final File zonesFolder;
    private final Map<String, AfkZone> zones = new ConcurrentHashMap<>();
    private final Map<UUID, Location> pos1Map = new ConcurrentHashMap<>();
    private final Map<UUID, Location> pos2Map = new ConcurrentHashMap<>();
    private final Map<UUID, String> activeZoneMap = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastRewardTime = new ConcurrentHashMap<>();

    public AfkZoneManager(BlazeCorePlugin plugin, ConfigManager configManager, PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataManager = dataManager;
        this.zonesFolder = new File(plugin.getDataFolder(), "afkzones");
        if (!this.zonesFolder.exists()) {
            this.zonesFolder.mkdirs();
        }
        loadZones();
        startLoop();
    }

    public void loadZones() {
        zones.clear();
        File[] files = zonesFolder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) {
            return;
        }
        for (File file : files) {
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
            String name = cfg.getString("name", file.getName().replace(".yml", ""));
            String world = cfg.getString("world", "world");
            int x1 = cfg.getInt("pos1.x", 0);
            int y1 = cfg.getInt("pos1.y", 0);
            int z1 = cfg.getInt("pos1.z", 0);
            int x2 = cfg.getInt("pos2.x", 0);
            int y2 = cfg.getInt("pos2.y", 0);
            int z2 = cfg.getInt("pos2.z", 0);

            FileConfiguration afkCfg = configManager.getConfig("afkzone.yml");
            int defaultShards = afkCfg != null ? afkCfg.getInt("global.default-shards-per-reward", 5) : 5;
            int defaultSec = afkCfg != null ? afkCfg.getInt("global.default-reward-interval-seconds", 120) : 120;

            int shards = cfg.getInt("shards-per-reward", defaultShards);
            int interval = cfg.getInt("interval-seconds", defaultSec);

            AfkZone zone = new AfkZone(
                    name,
                    world,
                    Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
                    Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2),
                    Math.max(1, shards),
                    Math.max(5, interval)
            );
            zones.put(name.toLowerCase(Locale.ROOT), zone);
        }
    }

    public boolean createZone(Player player, String name) {
        if (player == null || name == null || name.isBlank()) {
            return false;
        }
        if (!name.matches("[A-Za-z0-9_-]{1,32}")) {
            player.sendMessage(ConfigManager.color("&cZone names may only contain letters, numbers, underscores, and hyphens (max 32 characters)."));
            return false;
        }
        Location p1 = pos1Map.get(player.getUniqueId());
        Location p2 = pos2Map.get(player.getUniqueId());
        if (p1 == null || p2 == null || p1.getWorld() == null || p2.getWorld() == null) {
            player.sendMessage(ConfigManager.color("&cSet both Position 1 and Position 2 with the AFK wand first!"));
            return false;
        }
        if (!p1.getWorld().equals(p2.getWorld())) {
            player.sendMessage(ConfigManager.color("&cPosition 1 and Position 2 must be in the same world!"));
            return false;
        }

        File zoneFile = new File(zonesFolder, name.toLowerCase(Locale.ROOT) + ".yml");
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("name", name);
        cfg.set("world", p1.getWorld().getName());
        cfg.set("pos1.x", p1.getBlockX());
        cfg.set("pos1.y", p1.getBlockY());
        cfg.set("pos1.z", p1.getBlockZ());
        cfg.set("pos2.x", p2.getBlockX());
        cfg.set("pos2.y", p2.getBlockY());
        cfg.set("pos2.z", p2.getBlockZ());

        FileConfiguration afkCfg = configManager.getConfig("afkzone.yml");
        cfg.set("shards-per-reward", afkCfg != null ? afkCfg.getInt("global.default-shards-per-reward", 5) : 5);
        cfg.set("interval-seconds", afkCfg != null ? afkCfg.getInt("global.default-reward-interval-seconds", 120) : 120);

        try {
            cfg.save(zoneFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save AFK zone " + name, ex);
            return false;
        }

        loadZones();
        player.sendMessage(configManager.getMessage("afk.created", "%prefix%&aAFK Zone '&e%zone%&a' created!")
                .replace("%zone%", name));
        return true;
    }

    public boolean deleteZone(Player player, String name) {
        if (name == null || name.isBlank()) {
            return false;
        }
        String key = name.toLowerCase(Locale.ROOT);
        if (!zones.containsKey(key)) {
            if (player != null) {
                player.sendMessage(ConfigManager.color("&cAFK Zone '&f" + name + "&c' does not exist."));
            }
            return false;
        }
        File zoneFile = new File(zonesFolder, key + ".yml");
        if (zoneFile.exists() && !zoneFile.delete()) {
            if (player != null) {
                player.sendMessage(ConfigManager.color("&cFailed to delete AFK zone file."));
            }
            return false;
        }
        zones.remove(key);
        if (player != null) {
            player.sendMessage(configManager.getMessage("afk.deleted", "%prefix%&aAFK Zone '&e%zone%&a' deleted!")
                    .replace("%zone%", name));
        }
        return true;
    }

    public void giveWand(Player player) {
        if (player == null) {
            return;
        }
        FileConfiguration afkCfg = configManager.getConfig("afkzone.yml");
        String matName = afkCfg != null ? afkCfg.getString("wand.material", "BLAZE_ROD") : "BLAZE_ROD";
        Material mat = Material.matchMaterial(matName != null ? matName : "BLAZE_ROD");
        if (mat == null || mat.isAir()) {
            mat = Material.BLAZE_ROD;
        }
        ItemStack wand = new ItemStack(mat, 1);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            String dName = afkCfg != null ? afkCfg.getString("wand.display-name", "&6&lAFK ZONE WAND") : "&6&lAFK ZONE WAND";
            meta.setDisplayName(ConfigManager.color(dName));
            List<String> rawLore = afkCfg != null ? afkCfg.getStringList("wand.lore") : List.of();
            List<String> lore = new ArrayList<>();
            for (String line : rawLore) {
                lore.add(ConfigManager.color(line));
            }
            meta.setLore(lore);
            wand.setItemMeta(meta);
        }
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(wand);
        for (ItemStack item : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), item);
        }
        player.sendMessage(configManager.getMessage("afk.wand-given", "%prefix%&aGiven AFK Zone Selection Wand!"));
    }

    private void startLoop() {
        FileConfiguration afkCfg = configManager.getConfig("afkzone.yml");
        long periodTicks = afkCfg != null ? Math.max(10L, afkCfg.getLong("global.check-interval-ticks", 20L)) : 20L;

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!plugin.getConfig().getBoolean("afk-zones.enabled", true)) {
                    return;
                }
                long now = System.currentTimeMillis();
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (player == null || !player.isOnline()) {
                        continue;
                    }
                    AfkZone found = null;
                    for (AfkZone zone : zones.values()) {
                        if (zone.contains(player.getLocation())) {
                            found = zone;
                            break;
                        }
                    }

                    String prevZone = activeZoneMap.get(player.getUniqueId());
                    if (found != null) {
                        if (!found.name().equalsIgnoreCase(prevZone)) {
                            activeZoneMap.put(player.getUniqueId(), found.name());
                            lastRewardTime.put(player.getUniqueId(), now);
                            player.sendMessage(configManager.getMessage(
                                            "afk.entered",
                                            "%prefix%&aYou entered an AFK Zone! Earning &b%shards% Shards &aevery &e%seconds%s&a.")
                                    .replace("%shards%", String.valueOf(found.shardsPerReward()))
                                    .replace("%seconds%", String.valueOf(found.intervalSeconds())));
                        }

                        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1.0, 0), 3, 0.3, 0.4, 0.3, 0.01);

                        long last = lastRewardTime.getOrDefault(player.getUniqueId(), now);
                        long intervalMs = found.intervalSeconds() * 1000L;
                        if (now - last >= intervalMs) {
                            lastRewardTime.put(player.getUniqueId(), now);
                            dataManager.addShards(player.getUniqueId(), found.shardsPerReward());
                            player.sendMessage(ConfigManager.color("&a+ &b" + found.shardsPerReward() + " Shards &7from AFK Zone &e" + found.name()));
                        }
                    } else if (prevZone != null) {
                        activeZoneMap.remove(player.getUniqueId());
                        lastRewardTime.remove(player.getUniqueId());
                        player.sendMessage(configManager.getMessage("afk.left", "%prefix%&eYou left the AFK Zone."));
                    }
                }
            }
        }.runTaskTimer(plugin, periodTicks, periodTicks);
    }

    @EventHandler
    public void onWandUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) {
            return;
        }
        ItemStack hand = event.getPlayer().getInventory().getItemInMainHand();
        if (hand.getType().isAir() || !hand.hasItemMeta() || hand.getItemMeta() == null) {
            return;
        }
        FileConfiguration afkCfg = configManager.getConfig("afkzone.yml");
        String expectedName = ConfigManager.color(afkCfg != null ? afkCfg.getString("wand.display-name", "&6&lAFK ZONE WAND") : "&6&lAFK ZONE WAND");
        if (!expectedName.equals(hand.getItemMeta().getDisplayName())) {
            return;
        }

        event.setCancelled(true);
        Location loc = event.getClickedBlock().getLocation();
        Player player = event.getPlayer();
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            pos1Map.put(player.getUniqueId(), loc);
            player.sendMessage(configManager.getMessage("afk.pos1-set", "%prefix%&aPosition 1 set to &f%x%, %y%, %z%&a.")
                    .replace("%x%", String.valueOf(loc.getBlockX()))
                    .replace("%y%", String.valueOf(loc.getBlockY()))
                    .replace("%z%", String.valueOf(loc.getBlockZ())));
        } else if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            pos2Map.put(player.getUniqueId(), loc);
            player.sendMessage(configManager.getMessage("afk.pos2-set", "%prefix%&aPosition 2 set to &f%x%, %y%, %z%&a.")
                    .replace("%x%", String.valueOf(loc.getBlockX()))
                    .replace("%y%", String.valueOf(loc.getBlockY()))
                    .replace("%z%", String.valueOf(loc.getBlockZ())));
        }
    }

    public Set<String> getZoneNames() {
        return zones.keySet();
    }
                }
        
