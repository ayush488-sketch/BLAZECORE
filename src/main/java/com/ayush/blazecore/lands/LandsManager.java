package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.*;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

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
            return chunk == null ? null : new ChunkKey(chunk.getWorld().getName(), chunk.getX(), chunk.getZ());
        }

        public static ChunkKey parse(String encoded) {
            if (encoded == null) {
                return null;
            }
            String[] parts = encoded.split(":");
            if (parts.length != 3) {
                return null;
            }
            try {
                return new ChunkKey(parts[0], Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
    }

    public record SubArea(
            String name,
            String world,
            int minX, int minY, int minZ,
            int maxX, int maxY, int maxZ,
            Set<UUID> trusted
    ) {
        public boolean contains(Location loc) {
            if (loc == null || loc.getWorld() == null || !loc.getWorld().getName().equalsIgnoreCase(world)) {
                return false;
            }
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    public static final class LandData {
        private final String name;
        private UUID ownerId;
        private String description;
        private Location spawn;
        private double bankBalance;
        private double taxRate;
        private Double salePrice;
        private Double rentPrice;
        private UUID renterId;
        private String nationName;
        private final Set<ChunkKey> chunks = ConcurrentHashMap.newKeySet();
        private final Map<UUID, String> memberRoles = new ConcurrentHashMap<>();
        private final Set<UUID> bannedPlayers = ConcurrentHashMap.newKeySet();
        private final Map<String, Map<String, Boolean>> roleFlags = new ConcurrentHashMap<>();
        private final Map<String, Boolean> naturalFlags = new ConcurrentHashMap<>();
        private final Map<String, SubArea> subAreas = new ConcurrentHashMap<>();

        public LandData(String name, UUID ownerId) {
            this.name = name;
            this.ownerId = ownerId;
            this.description = "A peaceful Land";
            this.bankBalance = 0.0;
            this.taxRate = 0.0;
            if (ownerId != null) {
                this.memberRoles.put(ownerId, "OWNER");
            }
        }

        public String getName() {
            return name;
        }

        public UUID getOwnerId() {
            return ownerId;
        }

        public void setOwnerId(UUID ownerId) {
            this.ownerId = ownerId;
            if (ownerId != null) {
                this.memberRoles.put(ownerId, "OWNER");
            }
        }

        public String getDescription() {
            return description;
        }

        public void setDescription(String description) {
            this.description = description != null ? description : "";
        }

        public Location getSpawn() {
            return spawn;
        }

        public void setSpawn(Location spawn) {
            this.spawn = spawn;
        }

        public double getBankBalance() {
            return bankBalance;
        }

        public void depositBank(double amount) {
            if (amount > 0) {
                this.bankBalance += amount;
            }
        }

        public boolean withdrawBank(double amount) {
            if (amount <= 0 || this.bankBalance < amount) {
                return false;
            }
            this.bankBalance -= amount;
            return true;
        }

        public double getTaxRate() {
            return taxRate;
        }

        public void setTaxRate(double taxRate) {
            this.taxRate = Math.max(0.0, Math.min(100.0, taxRate));
        }

        public Double getSalePrice() {
            return salePrice;
        }

        public void setSalePrice(Double salePrice) {
            this.salePrice = salePrice;
        }

        public Double getRentPrice() {
            return rentPrice;
        }

        public void setRentPrice(Double rentPrice) {
            this.rentPrice = rentPrice;
        }

        public UUID getRenterId() {
            return renterId;
        }

        public void setRenterId(UUID renterId) {
            this.renterId = renterId;
        }

        public String getNationName() {
            return nationName;
        }

        public void setNationName(String nationName) {
            this.nationName = nationName;
        }

        public Set<ChunkKey> getChunks() {
            return chunks;
        }

        public Map<UUID, String> getMemberRoles() {
            return memberRoles;
        }

        public Set<UUID> getBannedPlayers() {
            return bannedPlayers;
        }

        public Map<String, Map<String, Boolean>> getRoleFlags() {
            return roleFlags;
        }

        public Map<String, Boolean> getNaturalFlags() {
            return naturalFlags;
        }

        public Map<String, SubArea> getSubAreas() {
            return subAreas;
        }

        public String getRoleOf(UUID playerId) {
            if (playerId == null) {
                return "VISITOR";
            }
            if (playerId.equals(ownerId)) {
                return "OWNER";
            }
            return memberRoles.getOrDefault(playerId, "VISITOR");
        }

        public boolean hasRoleFlag(UUID playerId, String flagName, boolean fallback) {
            if (playerId != null && playerId.equals(ownerId)) {
                return true;
            }
            String role = getRoleOf(playerId);
            Map<String, Boolean> map = roleFlags.get(role);
            if (map == null || !map.containsKey(flagName)) {
                return fallback;
            }
            return map.get(flagName);
        }

        public boolean getNaturalFlag(String flagName, boolean fallback) {
            return naturalFlags.getOrDefault(flagName, fallback);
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

        public String getName() {
            return name;
        }

        public UUID getCapitalLandOwner() {
            return capitalLandOwner;
        }

        public Set<String> getMemberLands() {
            return memberLands;
        }

        public Set<String> getAllies() {
            return allies;
        }

        public Set<String> getEnemies() {
            return enemies;
        }
    }

    public record ActiveWar(String attackerLand, String defenderLand, Location flagLocation, int captureProgress, long startedAt) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final File landsFile;
    private final FileConfiguration landsStore;

    private final Map<String, LandData> landsByName = new ConcurrentHashMap<>();
    private final Map<String, LandData> chunkIndex = new ConcurrentHashMap<>();
    private final Map<String, NationData> nations = new ConcurrentHashMap<>();
    private final Map<UUID, String> pendingInvites = new ConcurrentHashMap<>();
    private final Set<UUID> autoClaimPlayers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> landChatPlayers = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Location> selPos1 = new ConcurrentHashMap<>();
    private final Map<UUID, Location> selPos2 = new ConcurrentHashMap<>();
    private final Map<String, ActiveWar> activeWars = new ConcurrentHashMap<>();

    public LandsManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsFile = new File(plugin.getDataFolder(), "lands_data.yml");
        if (!this.landsFile.exists()) {
            File parent = this.landsFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try {
                this.landsFile.createNewFile();
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not create lands_data.yml", ex);
            }
        }
        this.landsStore = YamlConfiguration.loadConfiguration(this.landsFile);
        loadAll();
    }

    public void loadAll() {
        landsByName.clear();
        chunkIndex.clear();
        nations.clear();

        ConfigurationSection landsSec = landsStore.getConfigurationSection("lands");
        if (landsSec != null) {
            for (String key : landsSec.getKeys(false)) {
                ConfigurationSection sec = landsSec.getConfigurationSection(key);
                if (sec == null) {
                    continue;
                }
                String name = sec.getString("name", key);
                UUID owner = parseUuid(sec.getString("owner"));
                LandData land = new LandData(name, owner);
                land.setDescription(sec.getString("description", "A peaceful Land"));
                land.depositBank(sec.getDouble("bank", 0.0));
                land.setTaxRate(sec.getDouble("tax-rate", 0.0));
                if (sec.contains("sale-price")) {
                    land.setSalePrice(sec.getDouble("sale-price"));
                }
                if (sec.contains("rent-price")) {
                    land.setRentPrice(sec.getDouble("rent-price"));
                }
                if (sec.contains("renter")) {
                    land.setRenterId(parseUuid(sec.getString("renter")));
                }
                if (sec.contains("nation")) {
                    land.setNationName(sec.getString("nation"));
                }

                applyDefaultFlags(land);

                ConfigurationSection rfSec = sec.getConfigurationSection("role-flags");
                if (rfSec != null) {
                    for (String role : rfSec.getKeys(false)) {
                        ConfigurationSection fSec = rfSec.getConfigurationSection(role);
                        if (fSec != null) {
                            Map<String, Boolean> map = land.getRoleFlags().computeIfAbsent(role.toUpperCase(Locale.ROOT), k -> new ConcurrentHashMap<>());
                            for (String flag : fSec.getKeys(false)) {
                                map.put(flag.toUpperCase(Locale.ROOT), fSec.getBoolean(flag));
                            }
                        }
                    }
                }

                ConfigurationSection nfSec = sec.getConfigurationSection("natural-flags");
                if (nfSec != null) {
                    for (String flag : nfSec.getKeys(false)) {
                        land.getNaturalFlags().put(flag.toUpperCase(Locale.ROOT), nfSec.getBoolean(flag));
                    }
                }

                ConfigurationSection mSec = sec.getConfigurationSection("members");
                if (mSec != null) {
                    for (String uStr : mSec.getKeys(false)) {
                        UUID u = parseUuid(uStr);
                        if (u != null) {
                            land.getMemberRoles().put(u, mSec.getString(uStr, "MEMBER").toUpperCase(Locale.ROOT));
                        }
                    }
                }

                for (String bStr : sec.getStringList("bans")) {
                    UUID b = parseUuid(bStr);
                    if (b != null) {
                        land.getBannedPlayers().add(b);
                    }
                }

                for (String cStr : sec.getStringList("chunks")) {
                    ChunkKey ck = ChunkKey.parse(cStr);
                    if (ck != null) {
                        land.getChunks().add(ck);
                        chunkIndex.put(ck.encode(), land);
                    }
                }

                String spWorld = sec.getString("spawn.world");
                if (spWorld != null && Bukkit.getWorld(spWorld) != null) {
                    land.setSpawn(new Location(
                            Bukkit.getWorld(spWorld),
                            sec.getDouble("spawn.x"),
                            sec.getDouble("spawn.y"),
                            sec.getDouble("spawn.z"),
                            (float) sec.getDouble("spawn.yaw"),
                            (float) sec.getDouble("spawn.pitch")
                    ));
                }

                ConfigurationSection subSec = sec.getConfigurationSection("subareas");
                if (subSec != null) {
                    for (String sName : subSec.getKeys(false)) {
                        ConfigurationSection sCfg = subSec.getConfigurationSection(sName);
                        if (sCfg == null) {
                            continue;
                        }
                        Set<UUID> trusted = ConcurrentHashMap.newKeySet();
                        for (String tStr : sCfg.getStringList("trusted")) {
                            UUID tu = parseUuid(tStr);
                            if (tu != null) {
                                trusted.add(tu);
                            }
                        }
                        SubArea sub = new SubArea(
                                sName,
                                sCfg.getString("world", "world"),
                                sCfg.getInt("min-x"), sCfg.getInt("min-y"), sCfg.getInt("min-z"),
                                sCfg.getInt("max-x"), sCfg.getInt("max-y"), sCfg.getInt("max-z"),
                                trusted
                        );
                        land.getSubAreas().put(sName.toLowerCase(Locale.ROOT), sub);
                    }
                }

                landsByName.put(land.getName().toLowerCase(Locale.ROOT), land);
            }
        }

        ConfigurationSection natSec = landsStore.getConfigurationSection("nations");
        if (natSec != null) {
            for (String nKey : natSec.getKeys(false)) {
                ConfigurationSection sec = natSec.getConfigurationSection(nKey);
                if (sec == null) {
                    continue;
                }
                NationData nd = new NationData(sec.getString("name", nKey), parseUuid(sec.getString("leader")));
                nd.getMemberLands().addAll(sec.getStringList("lands"));
                nd.getAllies().addAll(sec.getStringList("allies"));
                nd.getEnemies().addAll(sec.getStringList("enemies"));
                nations.put(nd.getName().toLowerCase(Locale.ROOT), nd);
            }
        }
    }

    public void saveAll() {
        if (landsStore == null || landsFile == null) {
            return;
        }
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
            for (ChunkKey ck : land.getChunks()) {
                chunkList.add(ck.encode());
            }
            landsStore.set(base + ".chunks", chunkList);

            for (Map.Entry<UUID, String> m : land.getMemberRoles().entrySet()) {
                landsStore.set(base + ".members." + m.getKey(), m.getValue());
            }

            List<String> banList = new ArrayList<>();
            for (UUID b : land.getBannedPlayers()) {
                banList.add(b.toString());
            }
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
                for (UUID tu : sub.trusted()) {
                    tList.add(tu.toString());
                }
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
            plugin.getLogger().log(Level.SEVERE, "Could not save lands.yml", ex);
        }
    }

    public LandData getLandByName(String name) {
        if (name == null) {
            return null;
        }
        return landsByName.get(name.toLowerCase(Locale.ROOT));
    }

    public LandData getLandAt(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return null;
        }
        ChunkKey target = ChunkKey.fromChunk(loc.getWorld().getName(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
        for (LandData land : landsByName.values()) {
            if (land.getChunks().contains(target)) {
                return land;
            }
        }
        return null;
    }

    public LandData getPrimaryLandOf(UUID playerId) {
        if (playerId == null) {
            return null;
        }
        for (LandData land : landsByName.values()) {
            if (playerId.equals(land.getOwnerId())) {
                return land;
            }
        }
        return null;
    }

    public List<LandData> getLandsOf(UUID playerId) {
        List<LandData> result = new ArrayList<>();
        if (playerId == null) {
            return result;
        }
        for (LandData land : landsByName.values()) {
            if (playerId.equals(land.getOwnerId()) || land.getMemberRoles().containsKey(playerId)) {
                result.add(land);
            }
        }
        return result;
    }

    public NationData getNationByName(String name) {
        if (name == null) {
            return null;
        }
        return nations.get(name.toLowerCase(Locale.ROOT));
    }

    public NationData getNationOfLand(LandData land) {
        if (land == null || land.getNationName() == null) {
            return null;
        }
        return getNationByName(land.getNationName());
    }

    public Collection<LandData> getAllLands() {
        return landsByName.values();
    }

    public Map<String, NationData> getNations() {
        return nations;
    }

    public Map<String, ActiveWar> getActiveWars() {
        return activeWars;
    }

    public Map<UUID, Location> getSelPos1() {
        return selPos1;
    }

    public Map<UUID, Location> getSelPos2() {
        return selPos2;
    }

    public Map<UUID, String> getPendingInvites() {
        return pendingInvites;
    }

    public Map<UUID, String> getPendingNationInvites() {
        return pendingNationInvites;
    }

    private UUID parseUuid(String str) {
        if (str == null || str.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(str);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}

