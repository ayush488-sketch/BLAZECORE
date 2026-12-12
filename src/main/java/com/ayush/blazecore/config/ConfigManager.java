package com.ayush.blazecore.config;

import com.ayush.blazecore.BlazeCorePlugin;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ConfigManager {

    private final BlazeCorePlugin plugin;
    private final Map<String, File> files = new HashMap<>();
    private final Map<String, FileConfiguration> configs = new HashMap<>();

    private static final String[] RESOURCE_FILES = {
            "messages.yml",
            "afkzone.yml",
            "spawners.yml",
            "shards.yml",
            "information.yml",
            "lands.yml",
            "chat.yml",
            "CHATGAMES.yml",
            "warps.yml",
            "maintenance.yml"
    };

    public ConfigManager(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        loadAll();
    }

    public void loadAll() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();

        for (String fileName : RESOURCE_FILES) {
            loadCustomConfig(fileName);
        }
    }

    private void loadCustomConfig(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        File file = new File(plugin.getDataFolder(), fileName);
        if (!file.exists()) {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            if (plugin.getResource(fileName) != null) {
                plugin.saveResource(fileName, false);
            } else {
                try {
                    file.createNewFile();
                } catch (IOException e) {
                    plugin.getLogger().log(Level.SEVERE, "Could not create " + fileName, e);
                }
            }
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        InputStream defStream = plugin.getResource(fileName);
        if (defStream != null) {
            try (InputStreamReader reader = new InputStreamReader(defStream, StandardCharsets.UTF_8)) {
                YamlConfiguration defConfig = YamlConfiguration.loadConfiguration(reader);
                config.setDefaults(defConfig);
                // Add new keys to the server copy so every message and option stays editable.
                boolean changed = false;
                for (String key : defConfig.getKeys(true)) {
                    if (defConfig.isConfigurationSection(key) || config.isSet(key)) {
                        continue;
                    }
                    config.set(key, defConfig.get(key));
                    changed = true;
                }
                if (changed) {
                    config.save(file);
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Could not load defaults for " + fileName, e);
            }
        }

        files.put(fileName, file);
        configs.put(fileName, config);
    }

    public FileConfiguration getConfig(String fileName) {
        if (fileName == null) {
            return plugin.getConfig();
        }
        FileConfiguration cfg = configs.get(fileName);
        if (cfg == null) {
            loadCustomConfig(fileName);
            cfg = configs.get(fileName);
        }
        return cfg;
    }

    public void saveConfig(String fileName) {
        if (fileName == null) {
            return;
        }
        File file = files.get(fileName);
        FileConfiguration cfg = configs.get(fileName);
        if (file == null || cfg == null) {
            return;
        }
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save " + fileName, e);
        }
    }

    public String getMessage(String path, String fallback) {
        FileConfiguration msgCfg = getConfig("messages.yml");
        String raw = msgCfg != null ? msgCfg.getString(path, fallback) : fallback;
        if (raw == null) {
            raw = fallback != null ? fallback : "";
        }
        String prefix = msgCfg != null ? msgCfg.getString("prefix", "&6&lBLAZECORE &8» &r") : "&6&lBLAZECORE &8» &r";
        raw = raw.replace("%prefix%", prefix != null ? prefix : "");
        return color(raw);
    }

    private static final Pattern HEX_PATTERN = Pattern.compile("&#([A-Fa-f0-9]{6})");

    public static String color(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        Matcher matcher = HEX_PATTERN.matcher(text);
        StringBuilder builder = new StringBuilder();
        while (matcher.find()) {
            matcher.appendReplacement(builder,
                    Matcher.quoteReplacement(
                            net.md_5.bungee.api.ChatColor.of("#" + matcher.group(1)).toString()));
        }
        matcher.appendTail(builder);
        return ChatColor.translateAlternateColorCodes('&', builder.toString());
    }
      }
                
