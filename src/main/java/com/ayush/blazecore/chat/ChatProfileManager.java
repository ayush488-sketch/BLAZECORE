package com.ayush.blazecore.chat;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/**
 * Stores tag and colour definitions (chat.yml) and each player's chosen
 * tag, chat colour, name colour and ignored players (chat-profiles.yml).
 */
public final class ChatProfileManager {

    public record Tag(String id, String display, String description) {
    }

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final File profileFile;
    private YamlConfiguration profileConfig;

    private final Map<String, Tag> tags = new LinkedHashMap<>();
    private final Map<Integer, String> chatColours = new TreeMap<>();
    private final Map<Integer, String> nameColours = new TreeMap<>();
    private final Map<UUID, String> selectedTag = new HashMap<>();
    private final Map<UUID, Integer> selectedChat = new HashMap<>();
    private final Map<UUID, Integer> selectedName = new HashMap<>();
    private final Map<UUID, Set<UUID>> ignored = new HashMap<>();

    public ChatProfileManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.profileFile = new File(plugin.getDataFolder(), "chat-profiles.yml");
        loadProfiles();
        reloadDefinitions();
    }

    // ------------------------------------------------------------------ files

    private void loadProfiles() {
        if (!profileFile.exists()) {
            File parent = profileFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try {
                profileFile.createNewFile();
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not create chat-profiles.yml", exception);
            }
        }
        profileConfig = YamlConfiguration.loadConfiguration(profileFile);
        ConfigurationSection players = profileConfig.getConfigurationSection("players");
        if (players == null) {
            return;
        }
        for (String key : players.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(key);
            } catch (IllegalArgumentException ignoredId) {
                continue;
            }
            ConfigurationSection section = players.getConfigurationSection(key);
            if (section == null) {
                continue;
            }
            String tag = section.getString("tag");
            if (tag != null && !tag.isBlank()) {
                selectedTag.put(uuid, tag);
            }
            if (section.isInt("chat-colour")) {
                selectedChat.put(uuid, section.getInt("chat-colour"));
            }
            if (section.isInt("name-colour")) {
                selectedName.put(uuid, section.getInt("name-colour"));
            }
            Set<UUID> ignoredSet = new HashSet<>();
            for (String id : section.getStringList("ignored")) {
                try {
                    ignoredSet.add(UUID.fromString(id));
                } catch (IllegalArgumentException ignoredId) {
                }
            }
            if (!ignoredSet.isEmpty()) {
                ignored.put(uuid, ignoredSet);
            }
        }
    }

    public void reloadDefinitions() {
        tags.clear();
        chatColours.clear();
        nameColours.clear();
        FileConfiguration cfg = configManager.getConfig("chat.yml");
        if (cfg == null) {
            return;
        }
        ConfigurationSection tagSection = cfg.getConfigurationSection("tags");
        if (tagSection != null) {
            for (String key : tagSection.getKeys(false)) {
                String display = tagSection.getString(key + ".display", key);
                String description = tagSection.getString(key + ".description", "");
                tags.put(key.toLowerCase(Locale.ROOT), new Tag(key.toLowerCase(Locale.ROOT),
                        display == null ? key : display, description == null ? "" : description));
            }
        }
        ConfigurationSection chatSection = cfg.getConfigurationSection("chat-colours");
        if (chatSection != null) {
            for (String key : chatSection.getKeys(false)) {
                try {
                    chatColours.put(Integer.parseInt(key), chatSection.getString(key + ".value", ""));
                } catch (NumberFormatException ignoredValue) {
                }
            }
        }
        ConfigurationSection nameSection = cfg.getConfigurationSection("name-colours");
        if (nameSection != null) {
            for (String key : nameSection.getKeys(false)) {
                try {
                    nameColours.put(Integer.parseInt(key), nameSection.getString(key + ".value", ""));
                } catch (NumberFormatException ignoredValue) {
                }
            }
        }
    }

    public void saveProfiles() {
        if (profileConfig == null) {
            return;
        }
        profileConfig.set("players", null);
        Set<UUID> ids = new HashSet<>();
        ids.addAll(selectedTag.keySet());
        ids.addAll(selectedChat.keySet());
        ids.addAll(selectedName.keySet());
        ids.addAll(ignored.keySet());
        for (UUID uuid : ids) {
            String base = "players." + uuid;
            if (selectedTag.containsKey(uuid)) {
                profileConfig.set(base + ".tag", selectedTag.get(uuid));
            }
            if (selectedChat.containsKey(uuid)) {
                profileConfig.set(base + ".chat-colour", selectedChat.get(uuid));
            }
            if (selectedName.containsKey(uuid)) {
                profileConfig.set(base + ".name-colour", selectedName.get(uuid));
            }
            Set<UUID> ignoredSet = ignored.get(uuid);
            if (ignoredSet != null && !ignoredSet.isEmpty()) {
                List<String> list = new ArrayList<>();
                for (UUID id : ignoredSet) {
                    list.add(id.toString());
                }
                profileConfig.set(base + ".ignored", list);
            }
        }
        try {
            profileConfig.save(profileFile);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not save chat-profiles.yml", exception);
        }
    }

    private void saveDefinitions() {
        FileConfiguration cfg = configManager.getConfig("chat.yml");
        if (cfg == null) {
            return;
        }
        cfg.set("tags", null);
        for (Tag tag : tags.values()) {
            cfg.set("tags." + tag.id() + ".display", tag.display());
            cfg.set("tags." + tag.id() + ".description", tag.description());
        }
        cfg.set("chat-colours", null);
        for (Map.Entry<Integer, String> entry : chatColours.entrySet()) {
            cfg.set("chat-colours." + entry.getKey() + ".value", entry.getValue());
        }
        cfg.set("name-colours", null);
        for (Map.Entry<Integer, String> entry : nameColours.entrySet()) {
            cfg.set("name-colours." + entry.getKey() + ".value", entry.getValue());
        }
        configManager.saveConfig("chat.yml");
    }

    // ------------------------------------------------------------------ tags

    public Collection<Tag> getTags() {
        return Collections.unmodifiableCollection(tags.values());
    }

    public Tag getTag(String id) {
        return id == null ? null : tags.get(id.toLowerCase(Locale.ROOT));
    }

    public boolean createTag(String display, String description) {
        String id = ChatColors.id(display);
        if (tags.containsKey(id)) {
            return false;
        }
        tags.put(id, new Tag(id, display, description == null ? "" : description));
        saveDefinitions();
        return true;
    }

    public boolean deleteTag(String id) {
        if (id == null || tags.remove(id.toLowerCase(Locale.ROOT)) == null) {
            return false;
        }
        for (Map.Entry<UUID, String> entry : new HashSet<>(selectedTag.entrySet())) {
            if (entry.getValue().equalsIgnoreCase(id)) {
                selectedTag.remove(entry.getKey());
            }
        }
        saveDefinitions();
        saveProfiles();
        return true;
    }

    public boolean canUseTag(Player player, String id) {
        if (player == null || id == null) {
            return false;
        }
        return player.isOp() || player.hasPermission("blazecore.chat.admin")
                || player.hasPermission("blazecore.tag." + id.toLowerCase(Locale.ROOT));
    }

    public String getSelectedTag(UUID uuid) {
        return selectedTag.get(uuid);
    }

    public Tag getSelectedTagOrNull(UUID uuid) {
        return getTag(selectedTag.get(uuid));
    }

    public void selectTag(Player player, String id) {
        if (id == null) {
            selectedTag.remove(player.getUniqueId());
        } else {
            selectedTag.put(player.getUniqueId(), id.toLowerCase(Locale.ROOT));
        }
        saveProfiles();
    }

    // --------------------------------------------------------------- colours

    public Map<Integer, String> getChatColours() {
        return Collections.unmodifiableMap(chatColours);
    }

    public Map<Integer, String> getNameColours() {
        return Collections.unmodifiableMap(nameColours);
    }

    public int createChatColour(String value) {
        int slot = firstFreeSlot(chatColours);
        if (slot < 0) {
            return -1;
        }
        chatColours.put(slot, value);
        saveDefinitions();
        return slot;
    }

    public int createNameColour(String value) {
        int slot = firstFreeSlot(nameColours);
        if (slot < 0) {
            return -1;
        }
        nameColours.put(slot, value);
        saveDefinitions();
        return slot;
    }

    public boolean deleteChatColour(int slot) {
        if (chatColours.remove(slot) == null) {
            return false;
        }
        selectedChat.values().removeIf(value -> value == slot);
        saveDefinitions();
        saveProfiles();
        return true;
    }

    public boolean deleteNameColour(int slot) {
        if (nameColours.remove(slot) == null) {
            return false;
        }
        selectedName.values().removeIf(value -> value == slot);
        saveDefinitions();
        saveProfiles();
        return true;
    }

    private int firstFreeSlot(Map<Integer, String> map) {
        for (int slot = 0; slot < 45; slot++) {
            if (!map.containsKey(slot)) {
                return slot;
            }
        }
        return -1;
    }

    public boolean canUseChatColour(Player player, int slot) {
        return player != null && (player.isOp() || player.hasPermission("blazecore.chat.admin")
                || player.hasPermission("blazecore.chatcolour." + slot));
    }

    public boolean canUseNameColour(Player player, int slot) {
        return player != null && (player.isOp() || player.hasPermission("blazecore.chat.admin")
                || player.hasPermission("blazecore.namecolour." + slot));
    }

    public Integer getSelectedChat(UUID uuid) {
        return selectedChat.get(uuid);
    }

    public Integer getSelectedName(UUID uuid) {
        return selectedName.get(uuid);
    }

    public String getChatColourValue(UUID uuid) {
        Integer slot = selectedChat.get(uuid);
        return slot == null ? "" : chatColours.getOrDefault(slot, "");
    }

    public String getNameColourValue(UUID uuid) {
        Integer slot = selectedName.get(uuid);
        return slot == null ? "" : nameColours.getOrDefault(slot, "");
    }

    public void selectChat(Player player, Integer slot) {
        if (slot == null) {
            selectedChat.remove(player.getUniqueId());
        } else {
            selectedChat.put(player.getUniqueId(), slot);
        }
        saveProfiles();
    }

    public void selectName(Player player, Integer slot) {
        if (slot == null) {
            selectedName.remove(player.getUniqueId());
        } else {
            selectedName.put(player.getUniqueId(), slot);
        }
        saveProfiles();
    }

    // ---------------------------------------------------------------- ignore

    public boolean isIgnoring(UUID player, UUID target) {
        if (player == null || target == null) {
            return false;
        }
        Set<UUID> set = ignored.get(player);
        return set != null && set.contains(target);
    }

    public boolean toggleIgnore(UUID player, UUID target) {
        Set<UUID> set = ignored.computeIfAbsent(player, key -> new HashSet<>());
        boolean now;
        if (set.contains(target)) {
            set.remove(target);
            now = false;
        } else {
            set.add(target);
            now = true;
        }
        saveProfiles();
        return now;
    }

    public Set<UUID> getIgnored(UUID player) {
        Set<UUID> set = ignored.get(player);
        return set == null ? Collections.emptySet() : Collections.unmodifiableSet(set);
    }
}
