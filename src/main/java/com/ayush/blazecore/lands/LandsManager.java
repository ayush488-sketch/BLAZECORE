package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class LandsManager {

    public record ChunkKey(String world, int x, int z) {
        public String encode() {
            return world + ":" + x + ":" + z;
        }

        public static ChunkKey fromChunk(Chunk chunk) {
            return new ChunkKey(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        }

        public static ChunkKey fromChunk(String world, int x, int z) {
            return new ChunkKey(world, x, z);
        }

        public static ChunkKey parse(String encoded) {
            if (encoded == null) return null;
            String[] parts = encoded.split(":");
            if (parts.length != 3) return null;
            try {
                return new ChunkKey(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    public record SubArea(String name, String world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Set<UUID> trusted) {
        public boolean contains(Location loc) {
            if (loc == null || loc.getWorld() == null || !loc.getWorld().getName().equalsIgnoreCase(world)) return false;
            int x = loc.getBlockX(), y = loc.getBlockY(), z = loc.getBlockZ();
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    public record ActiveWar(String attackerLand, String defenderLand, Location flagLocation, int captureProgress, long startedAt) {}

    public static final class LandData {
        private final String name;
        private UUID ownerId;
        private String description = "A peaceful BlazeSMP Land";
        private Location spawn;
        private double bankBalance = 0.0;
        private double taxRate = 0.0;
        private Double salePrice = null;
        private Double rentPrice = null;
        private UUID renterId = null;
        private String nationName = null;

        private final Set<ChunkKey> chunks = ConcurrentHashMap.newKeySet();
        private final Map<UUID, String> memberRoles = new ConcurrentHashMap<>();
        private final Set<UUID> bannedPlayers = ConcurrentHashMap.newKeySet();
        private final Map<String, Map<String, Boolean>> roleFlags = new ConcurrentHashMap<>();
        private final Map<String, Boolean> naturalFlags = new ConcurrentHashMap<>();
        private final Map<String, SubArea> subAreas = new ConcurrentHashMap<>();

        public LandData(String name, UUID ownerId) {
            this.name = name;
            this.ownerId = ownerId;
        }

        public String getName() { return name; }
        public UUID getOwnerId() { return ownerId; }
        public void setOwnerId(UUID ownerId) { this.ownerId = ownerId; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public Location getSpawn() { return spawn; }
        public void setSpawn(Location spawn) { this.spawn = spawn; }
        public double getBankBalance() { return bankBalance; }
        public void depositBank(double amount) { if (amount > 0) this.bankBalance += amount; }
        public boolean withdrawBank(double amount) {
            if (amount <= 0 || bankBalance < amount) return false;
            this.bankBalance -= amount;
            return true;
        }
        public double getTaxRate() { return taxRate; }
        public void setTaxRate(double taxRate) { this.taxRate = taxRate; }
        public Double getSalePrice() { return salePrice; }
        public void setSalePrice(Double salePrice) { this.salePrice = salePrice; }
        public Double getRentPrice() { return rentPrice; }
        public void setRentPrice(Double rentPrice) { this.rentPrice = rentPrice; }
        public UUID getRenterId() { return renterId; }
        public void setRenterId(UUID renterId) { this.renterId = renterId; }
        public String getNationName() { return nationName; }
        public void setNationName(String nationName) { this.nationName = nationName; }
        public Set<ChunkKey> getChunks() { return chunks; }
        public Map<UUID, String> getMemberRoles() { return memberRoles; }
        public Set<UUID> getBannedPlayers() { return bannedPlayers; }
        public Map<String, Map<String, Boolean>> getRoleFlags() { return roleFlags; }
        public Map<String, Boolean> getNaturalFlags() { return naturalFlags; }
        public Map<String, SubArea> getSubAreas() { return subAreas; }

        public String getRoleOf(UUID uuid) {
            if (uuid == null) return "VISITOR";
            if (uuid.equals(ownerId)) return "OWNER";
            return memberRoles.getOrDefault(uuid, "VISITOR").toUpperCase(Locale.ROOT);
        }

        public boolean hasRoleFlag(UUID uuid, String flag) {
            return hasRoleFlag(uuid, flag, false);
        }

        public boolean hasRoleFlag(UUID uuid, String flag, boolean defaultValue) {
            String role = getRoleOf(uuid);
            if ("OWNER".equals(role)) return true;
            Map<String, Boolean> flags = roleFlags.get(role);
            if (flags == null) return defaultValue;
            return flags.getOrDefault(flag.toUpperCase(Locale.ROOT), defaultValue);
        }

        public boolean getNaturalFlag(String flag) {
            return getNaturalFlag(flag, false);
        }

        public boolean getNaturalFlag(String flag, boolean defaultValue) {
            return naturalFlags.getOrDefault(flag.toUpperCase(Locale.ROOT), defaultValue);
        }
    }

    public static final class NationData {
        private final String name;
        private UUID capitalLandOwner;
        private final Set<String> memberLands = ConcurrentHashMap.newKeySet();
        private final Set<String> allies = ConcurrentHashMap.newKeySet();
        private final Set<String> enemies = ConcurrentHashMap.newKeySet();

        public NationData(String name, UUID capitalLandOwner) {
            this.name = name;
            this.capitalLandOwner = capitalLandOwner;
        }

        public String getName() { return name; }
        public UUID getCapitalLandOwner() { return capitalLandOwner; }
        public Set<String> getMemberLands() { return memberLands; }
        public Set<String> getAllies() { return allies; }
        public Set<String> getEnemies() { return enemies; }
    }

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final File landsFile;
    private YamlConfiguration landsStore;

    private final Map<String, LandData> landsByName = new ConcurrentHashMap<>();
    private final Map<String, NationData> nations = new ConcurrentHashMap<>();
    private final Map<String, ActiveWar> activeWars = new ConcurrentHashMap<>();
    private final Map<UUID, Location> selPos1 = new ConcurrentHashMap<>();
    private final Map<UUID, Location> selPos2 = new ConcurrentHashMap<>();
    private final Map<UUID, String> pendingInvites = new ConcurrentHashMap<>();
    private final Map<UUID, String> pendingNationInvites = new ConcurrentHashMap<>();
    private final Set<UUID> autoClaimPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> landChatPlayers = ConcurrentHashMap.newKeySet();

    public LandsManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsFile = new File(plugin.getDataFolder(), "lands_data.yml");
        loadAll();
    }

    public boolean createLand(Player player, String name) {
        if (player == null || name == null || name.isBlank()) return false;
        String key = name.toLowerCase(Locale.ROOT);
        if (landsByName.containsKey(key)) {
            player.sendMessage(ConfigManager.color("&cA Land with that name already exists!"));
            return false;
        }
        if (getPrimaryLandOf(player.getUniqueId()) != null) {
            player.sendMessage(ConfigManager.color("&cYou already own a Land!"));
            return false;
        }

        LandData land = new LandData(name, player.getUniqueId());
        land.setSpawn(player.getLocation());
        applyDefaultFlags(land);
        land.getChunks().add(ChunkKey.fromChunk(player.getLocation().getChunk()));
        landsByName.put(key, land);

        player.sendMessage(ConfigManager.color("&aSuccessfully created Land '&e" + name + "&a' with 1 free chunk!"));
        saveAll();
        return true;
    }

    public void applyDefaultFlags(LandData land) {
        if (land == null) return;
        land.getNaturalFlags().putIfAbsent("TNT_DAMAGE", false);
        land.getNaturalFlags().putIfAbsent("FIRE_SPREAD", false);
        land.getNaturalFlags().putIfAbsent("MONSTER_SPAWN", true);
        land.getNaturalFlags().putIfAbsent("ANIMAL_SPAWN", true);
        land.getNaturalFlags().putIfAbsent("ENTITY_GRIEF", false);
        land.getNaturalFlags().putIfAbsent("PISTON_FLOW", true);
        land.getNaturalFlags().putIfAbsent("WATER_FLOW", true);
        land.getNaturalFlags().putIfAbsent("ENTER_LEAVE_MESSAGES", true);
        land.getNaturalFlags().putIfAbsent("PVP", true);

        land.getRoleFlags().putIfAbsent("ADMIN", defaultFlags(new String[]{
                "BLOCK_BREAK", "BLOCK_PLACE", "CONTAINER_OPEN", "INTERACT_DOOR", "ATTACK_MONSTER",
                "ATTACK_ANIMAL", "MANAGE_TRUST", "MANAGE_BANK", "MANAGE_SUBAREAS", "SETSPAWN"
        }));
        land.getRoleFlags().putIfAbsent("MEMBER", defaultFlags(new String[]{
                "BLOCK_BREAK", "BLOCK_PLACE", "CONTAINER_OPEN", "INTERACT_DOOR", "ATTACK_MONSTER"
        }));
        land.getRoleFlags().putIfAbsent("VISITOR", defaultFlags(new String[]{
                "INTERACT_DOOR", "ATTACK_MONSTER"
        }));
    }

    private Map<String, Boolean> defaultFlags(String[] allowed) {
        Map<String, Boolean> flags = new ConcurrentHashMap<>();
        for (String flag : allowed) {
            flags.put(flag, true);
        }
        return flags;
    }

    public boolean claimChunk(Player player, Chunk chunk, LandData targetLand) {
        if (player == null || chunk == null) return false;
        if (targetLand == null) {
            targetLand = getPrimaryLandOf(player.getUniqueId());
            if (targetLand == null) {
                player.sendMessage(ConfigManager.color("&cYou don't own a Land to claim chunks for!"));
                return false;
            }
        }
        if (getLandAt(chunk.getBlock(8, 64, 8).getLocation()) != null) {
            player.sendMessage(ConfigManager.color("&cThis chunk is already claimed!"));
            return false;
        }
        int maxClaims = getClaimLimit(player);
        if (maxClaims > 0 && !player.hasPermission("blazecore.lands.admin")
                && targetLand.getChunks().size() >= maxClaims) {
            player.sendMessage(ConfigManager.color("&cThis Land has reached the claim limit of &e" + maxClaims + " &cchunks."));
            return false;
        }
        double claimCost = Math.max(0.0, plugin.getConfig().getDouble("lands.claim-cost-per-chunk", 0.0));
        Economy econ = plugin.getEconomy();
        boolean charged = false;
        if (econ != null && claimCost > 0.0) {
            if (!econ.has(player, claimCost)) {
                player.sendMessage(ConfigManager.color("&cYou need &6$" + claimCost + " &cto claim a chunk."));
                return false;
            }
            econ.withdrawPlayer(player, claimCost);
            charged = true;
        }
        targetLand.getChunks().add(ChunkKey.fromChunk(chunk));
        player.sendMessage(ConfigManager.color("&aClaimed chunk (&f" + chunk.getX() + ", " + chunk.getZ() + "&a) for Land '&e" + targetLand.getName() + "&a'!")
                + (charged ? ConfigManager.color(" &7(-$" + claimCost + ")") : ""));
        return true;
    }

    public void loadAll() {
        landsByName.clear();
        nations.clear();
        if (!landsFile.exists()) {
            try {
                landsFile.getParentFile().mkdirs();
                landsFile.createNewFile();
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, "Could not create lands_data.yml", e);
            }
        }
        landsStore = YamlConfiguration.loadConfiguration(landsFile);

        ConfigurationSection landsSec = landsStore.getConfigurationSection("lands");
        if (landsSec != null) {
            for (String key : landsSec.getKeys(false)) {
                ConfigurationSection sec = landsSec.getConfigurationSection(key);
                if (sec == null) continue;
                String name = sec.getString("name", key);
                UUID owner = parseUuid(sec.getString("owner"));
                LandData land = new LandData(name, owner);
                land.setDescription(sec.getString("description", "A peaceful BlazeSMP Land"));
                land.depositBank(sec.getDouble("bank", 0.0));
                land.setTaxRate(sec.getDouble("tax-rate", 0.0));
                if (sec.contains("sale-price")) land.setSalePrice(sec.getDouble("sale-price"));
                if (sec.contains("rent-price")) land.setRentPrice(sec.getDouble("rent-price"));
                land.setRenterId(parseUuid(sec.getString("renter")));
                land.setNationName(sec.getString("nation"));

                for (String ckStr : sec.getStringList("chunks")) {
                    ChunkKey ck = ChunkKey.parse(ckStr);
                    if (ck != null) land.getChunks().add(ck);
                }

                ConfigurationSection memSec = sec.getConfigurationSection("members");
                if (memSec != null) {
                    for (String uStr : memSec.getKeys(false)) {
                        UUID u = parseUuid(uStr);
                        if (u != null) land.getMemberRoles().put(u, memSec.getString(uStr, "MEMBER"));
                    }
                }

                for (String bStr : sec.getStringList("bans")) {
                    UUID u = parseUuid(bStr);
                    if (u != null) land.getBannedPlayers().add(u);
                }

                ConfigurationSection rfSec = sec.getConfigurationSection("role-flags");
                if (rfSec != null) {
                    for (String role : rfSec.getKeys(false)) {
                        ConfigurationSection rSec = rfSec.getConfigurationSection(role);
                        if (rSec != null) {
                            Map<String, Boolean> map = new ConcurrentHashMap<>();
                            for (String f : rSec.getKeys(false)) {
                                map.put(f.toUpperCase(Locale.ROOT), rSec.getBoolean(f));
                            }
                            land.getRoleFlags().put(role.toUpperCase(Locale.ROOT), map);
                        }
                    }
                }

                ConfigurationSection nfSec = sec.getConfigurationSection("natural-flags");
                if (nfSec != null) {
                    for (String f : nfSec.getKeys(false)) {
                        land.getNaturalFlags().put(f.toUpperCase(Locale.ROOT), nfSec.getBoolean(f));
                    }
                }

                if (sec.contains("spawn.world")) {
                    World w = Bukkit.getWorld(sec.getString("spawn.world", "world"));
                    if (w != null) {
                        land.setSpawn(new Location(w, sec.getDouble("spawn.x"), sec.getDouble("spawn.y"), sec.getDouble("spawn.z"),
                                (float) sec.getDouble("spawn.yaw"), (float) sec.getDouble("spawn.pitch")));
                    }
                }

                ConfigurationSection subSec = sec.getConfigurationSection("subareas");
                if (subSec != null) {
                    for (String sKey : subSec.getKeys(false)) {
                        ConfigurationSection s = subSec.getConfigurationSection(sKey);
                        if (s == null) continue;
                        Set<UUID> trusted = ConcurrentHashMap.newKeySet();
                        for (String tStr : s.getStringList("trusted")) {
                            UUID tu = parseUuid(tStr);
                            if (tu != null) trusted.add(tu);
                        }
                        land.getSubAreas().put(sKey.toLowerCase(Locale.ROOT), new SubArea(
                                sKey, s.getString("world", "world"),
                                s.getInt("min-x"), s.getInt("min-y"), s.getInt("min-z"),
                                s.getInt("max-x"), s.getInt("max-y"), s.getInt("max-z"), trusted
                        ));
                    }
                }

                applyDefaultFlags(land);
                landsByName.put(name.toLowerCase(Locale.ROOT), land);
            }
        }

        ConfigurationSection natSec = landsStore.getConfigurationSection("nations");
        if (natSec != null) {
            for (String key : natSec.getKeys(false)) {
                ConfigurationSection sec = natSec.getConfigurationSection(key);
                if (sec == null) continue;
                String name = sec.getString("name", key);
                UUID leader = parseUuid(sec.getString("leader"));
                NationData nd = new NationData(name, leader);
                nd.getMemberLands().addAll(sec.getStringList("lands"));
                nd.getAllies().addAll(sec.getStringList("allies"));
                nd.getEnemies().addAll(sec.getStringList("enemies"));
                nations.put(name.toLowerCase(Locale.ROOT), nd);
            }
        }
    }

    public void saveAll() {
        if (landsStore == null || landsFile == null) return;
        landsStore.set("lands", null);
        landsStore.set("nations", null);

        for (LandData land : landsByName.values()) {
            String base = "lands." + land.getName().toLowerCase(Locale.ROOT);
            landsStore.set(base + ".name", land.getName());
            landsStore.set(base + ".owner", land.getOwnerId() != null ? land.getOwnerId().toString() : null);
            landsStore.set(base + ".description", land.getDescription());
            landsStore.set(base + ".bank", land.getBankBalance());
            landsStore.set(base + ".tax-rate", land.getTaxRate());
            landsStore.set(base + ".sale-price", land.getSalePrice());
            landsStore.set(base + ".rent-price", land.getRentPrice());
            landsStore.set(base + ".renter", land.getRenterId() != null ? land.getRenterId().toString() : null);
            landsStore.set(base + ".nation", land.getNationName());

            List<String> chunkList = new ArrayList<>();
            for (ChunkKey ck : land.getChunks()) chunkList.add(ck.encode());
            landsStore.set(base + ".chunks", chunkList);

            for (Map.Entry<UUID, String> m : land.getMemberRoles().entrySet()) {
                landsStore.set(base + ".members." + m.getKey(), m.getValue());
            }

            List<String> banList = new ArrayList<>();
            for (UUID b : land.getBannedPlayers()) banList.add(b.toString());
            landsStore.set(base + ".bans", banList);

            for (Map.Entry<String, Map<String, Boolean>> rf : land.getRoleFlags().entrySet()) {
                for (Map.Entry<String, Boolean> f : rf.getValue().entrySet()) {
                    landsStore.set(base + ".role-flags." + rf.getKey() + "." + f.getKey(), f.getValue());
                }
            }

            for (Map.Entry<String, Boolean> nf : land.getNaturalFlags().entrySet()) {
                landsStore.set(base + ".natural-flags." + nf.getKey(), nf.getValue());
            }

            if (land.getSpawn() != null && land.getSpawn().getWorld() != null) {
                landsStore.set(base + ".spawn.world", land.getSpawn().getWorld().getName());
                landsStore.set(base + ".spawn.x", land.getSpawn().getX());
                landsStore.set(base + ".spawn.y", land.getSpawn().getY());
                landsStore.set(base + ".spawn.z", land.getSpawn().getZ());
                landsStore.set(base + ".spawn.yaw", land.getSpawn().getYaw());
                landsStore.set(base + ".spawn.pitch", land.getSpawn().getPitch());
            }

            for (SubArea sub : land.getSubAreas().values()) {
                String sBase = base + ".subareas." + sub.name().toLowerCase(Locale.ROOT);
                landsStore.set(sBase + ".world", sub.world());
                landsStore.set(sBase + ".min-x", sub.minX());
                landsStore.set(sBase + ".min-y", sub.minY());
                landsStore.set(sBase + ".min-z", sub.minZ());
                landsStore.set(sBase + ".max-x", sub.maxX());
                landsStore.set(sBase + ".max-y", sub.maxY());
                landsStore.set(sBase + ".max-z", sub.maxZ());
                List<String> tList = new ArrayList<>();
                for (UUID tu : sub.trusted()) tList.add(tu.toString());
                landsStore.set(sBase + ".trusted", tList);
            }
        }

        for (NationData nd : nations.values()) {
            String nBase = "nations." + nd.getName().toLowerCase(Locale.ROOT);
            landsStore.set(nBase + ".name", nd.getName());
                        landsStore.set(nBase + ".leader", nd.getCapitalLandOwner() != null ? nd.getCapitalLandOwner().toString() : null);
            landsStore.set(nBase + ".lands", new ArrayList<>(nd.getMemberLands()));
            landsStore.set(nBase + ".allies", new ArrayList<>(nd.getAllies()));
            landsStore.set(nBase + ".enemies", new ArrayList<>(nd.getEnemies()));
        }

        try {
            landsStore.save(landsFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save lands_data.yml", ex);
        }
    }

    public LandData getLandByName(String name) {
        if (name == null) return null;
        return landsByName.get(name.toLowerCase(Locale.ROOT));
    }

    public LandData getLandAt(Location loc) {
        if (loc == null || loc.getWorld() == null) return null;
        ChunkKey target = ChunkKey.fromChunk(loc.getWorld().getName(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
        for (LandData land : landsByName.values()) {
            if (land.getChunks().contains(target)) return land;
        }
        return null;
    }

    public LandData getPrimaryLandOf(UUID playerId) {
        if (playerId == null) return null;
        for (LandData land : landsByName.values()) {
            if (playerId.equals(land.getOwnerId())) return land;
        }
        return null;
    }

    public List<LandData> getLandsOf(UUID playerId) {
        List<LandData> result = new ArrayList<>();
        if (playerId == null) return result;
        for (LandData land : landsByName.values()) {
            if (playerId.equals(land.getOwnerId()) || land.getMemberRoles().containsKey(playerId)) result.add(land);
        }
        return result;
    }

    /** Chunks claimed by the lands this player owns. */
    public int getUsedClaims(UUID playerId) {
        if (playerId == null) return 0;
        int used = 0;
        for (LandData land : landsByName.values()) {
            if (playerId.equals(land.getOwnerId())) {
                used += land.getChunks().size();
            }
        }
        return used;
    }

    /** Claim limit for an online or offline player. 0 means unlimited. */
    public int getClaimLimit(UUID playerId) {
        Player online = playerId == null ? null : Bukkit.getPlayer(playerId);
        if (online != null) {
            return getClaimLimit(online);
        }
        return plugin.getConfig().getInt("lands.max-claims-default", 10);
    }

    public NationData getNationByName(String name) {
        if (name == null) return null;
        return nations.get(name.toLowerCase(Locale.ROOT));
    }

    public NationData getNationOfLand(LandData land) {
        if (land == null || land.getNationName() == null) return null;
        return getNationByName(land.getNationName());
    }

    public int getClaimLimit(Player player) {
        int limit = plugin.getConfig().getInt("lands.max-claims-default", 10);
        if (player == null) return limit;
        // Rank permission nodes: blazecore.lands.claims.<number>
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) continue;
            String perm = info.getPermission().toLowerCase(Locale.ROOT);
            if (!perm.startsWith("blazecore.lands.claims.")) continue;
            try {
                int value = Integer.parseInt(perm.substring("blazecore.lands.claims.".length()));
                if (value > limit) limit = value;
            } catch (NumberFormatException ignored) {
                // Named permission, handled by the config map below.
            }
        }
        // Named limits from config.yml: lands.claim-limits.<permission>: <limit>
        ConfigurationSection limits = plugin.getConfig().getConfigurationSection("lands.claim-limits");
        if (limits != null) {
            for (String permission : limits.getKeys(false)) {
                if (player.hasPermission(permission) && limits.getInt(permission, 0) > limit) {
                    limit = limits.getInt(permission, 0);
                }
            }
        }
        return limit;
    }

    public boolean removeLand(String name) {
        if (name == null) return false;
        LandData removed = landsByName.remove(name.toLowerCase(Locale.ROOT));
        if (removed == null) return false;
        activeWars.values().removeIf(war -> war.attackerLand().equalsIgnoreCase(name) || war.defenderLand().equalsIgnoreCase(name));
        for (NationData nation : nations.values()) {
            nation.getMemberLands().removeIf(member -> member.equalsIgnoreCase(name));
        }
        return true;
    }

    public NationData createNation(String name, UUID leaderId) {
        NationData nation = new NationData(name, leaderId);
        nations.put(name.toLowerCase(Locale.ROOT), nation);
        return nation;
    }

    public boolean renameLand(String oldName, String newName) {
        if (oldName == null || newName == null || newName.isBlank()) return false;
        LandData old = getLandByName(oldName);
        if (old == null || getLandByName(newName) != null) return false;
        LandData copy = new LandData(newName, old.getOwnerId());
        copy.setDescription(old.getDescription());
        copy.setSpawn(old.getSpawn());
        copy.depositBank(old.getBankBalance());
        copy.setTaxRate(old.getTaxRate());
        copy.setSalePrice(old.getSalePrice());
        copy.setRentPrice(old.getRentPrice());
        copy.setRenterId(old.getRenterId());
        copy.setNationName(old.getNationName());
        copy.getChunks().addAll(old.getChunks());
        copy.getMemberRoles().putAll(old.getMemberRoles());
        copy.getBannedPlayers().addAll(old.getBannedPlayers());
        copy.getNaturalFlags().putAll(old.getNaturalFlags());
        copy.getSubAreas().putAll(old.getSubAreas());
        for (Map.Entry<String, Map<String, Boolean>> role : old.getRoleFlags().entrySet()) {
            copy.getRoleFlags().put(role.getKey(), new ConcurrentHashMap<>(role.getValue()));
        }
        landsByName.remove(oldName.toLowerCase(Locale.ROOT));
        landsByName.put(newName.toLowerCase(Locale.ROOT), copy);
        for (NationData nation : nations.values()) {
            if (nation.getMemberLands().remove(oldName)) nation.getMemberLands().add(newName);
        }
        return true;
    }

    public boolean transferLand(String landName, UUID newOwnerId) {
        LandData land = getLandByName(landName);
        if (land == null || newOwnerId == null) return false;
        land.setOwnerId(newOwnerId);
        land.getMemberRoles().remove(newOwnerId);
        return true;
    }

    public void showLandBorders() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            showLandBorder(player);
        }
    }

    /** Draws the particle border of the claimed chunk the player stands in. */
    public void showLandBorder(Player player) {
        if (player == null) return;
        LandData land = getLandAt(player.getLocation());
        if (land == null) return;
        World world = player.getWorld();
        Chunk chunk = player.getLocation().getChunk();
        if (!land.getChunks().contains(ChunkKey.fromChunk(chunk))) return;
        int minX = chunk.getX() << 4;
        int minZ = chunk.getZ() << 4;
        double y = player.getLocation().getY() + 1.0;
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 120, 0), 1.0f);
        for (int i = 0; i <= 16; i += 2) {
            drawBorderParticle(player, dust, world, minX + i, y, minZ);
            drawBorderParticle(player, dust, world, minX + i, y, minZ + 16);
            drawBorderParticle(player, dust, world, minX, y, minZ + i);
            drawBorderParticle(player, dust, world, minX + 16, y, minZ + i);
        }
    }

    /** Lands sorted from the biggest bank balance to the smallest. */
    public List<LandData> getLandsByBankBalance(int limit) {
        List<LandData> sorted = new ArrayList<>(landsByName.values());
        sorted.sort(Comparator.comparingDouble(LandData::getBankBalance).reversed());
        if (limit > 0 && sorted.size() > limit) {
            return sorted.subList(0, limit);
        }
        return sorted;
    }

    private void drawBorderParticle(Player player, Particle.DustOptions dust, World world, double x, double y, double z) {
        player.spawnParticle(Particle.DUST, new Location(world, x + 0.5, y, z + 0.5), 1, 0, 0, 0, 0, dust);
    }

    public Collection<LandData> getAllLands() { return landsByName.values(); }
    public Map<String, NationData> getNations() { return nations; }
    public Map<String, ActiveWar> getActiveWars() { return activeWars; }
    public Map<UUID, Location> getSelPos1() { return selPos1; }
    public Map<UUID, Location> getSelPos2() { return selPos2; }
    public Map<UUID, String> getPendingInvites() { return pendingInvites; }
    public Map<UUID, String> getPendingNationInvites() { return pendingNationInvites; }
    public Set<UUID> getAutoClaimPlayers() { return autoClaimPlayers; }
    public Set<UUID> getLandChatPlayers() { return landChatPlayers; }

    private UUID parseUuid(String str) {
        if (str == null || str.isBlank()) return null;
        try {
            return UUID.fromString(str);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}

   
