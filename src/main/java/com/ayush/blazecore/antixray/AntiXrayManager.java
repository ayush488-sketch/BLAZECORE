package com.ayush.blazecore.antixray;

import com.ayush.blazecore.BlazeCorePlugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns on Paper anti-xray. Paper replaces hidden ores with fake ores
 * (engine mode 2), so an xray client sees only fake blocks.
 * The setting lives in config/paper-world-defaults.yml and needs a restart.
 *
 * All checks run once at startup, so the plugin adds no tick work and no
 * TPS cost. Paper itself does the hiding inside the chunk send code.
 */
public class AntiXrayManager {

    private final BlazeCorePlugin plugin;

    public AntiXrayManager(BlazeCorePlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isEnabled() {
        return plugin.getConfig().getBoolean("anti-xray.enabled", true);
    }

    public void apply() {
        if (!isEnabled()) {
            plugin.getLogger().info("Anti-Xray is disabled in config.yml.");
            return;
        }
        File configFile = configFile();
        if (configFile == null) {
            plugin.getLogger().warning("Anti-Xray: could not resolve the server folder.");
            return;
        }
        if (!configFile.exists()) {
            // Paper writes this file a moment after plugins enable, so try again.
            plugin.getServer().getScheduler().runTaskLater(plugin, this::writeConfig, 100L);
            return;
        }
        writeConfig();
    }

    private File configFile() {
        // The world container is the server root and is always an absolute path,
        // even when the server was started with a relative jar path.
        File serverRoot = plugin.getServer().getWorldContainer().getAbsoluteFile();
        return new File(new File(serverRoot, "config"), "paper-world-defaults.yml");
    }

    private void writeConfig() {
        File configFile = configFile();
        if (configFile == null) {
            plugin.getLogger().warning("Anti-Xray: could not resolve the server folder.");
            return;
        }
        plugin.getLogger().info("Anti-Xray: writing " + configFile.getAbsolutePath());
        if (!configFile.exists()) {
            File parent = configFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                plugin.getLogger().warning("Could not create the config folder for anti-xray.");
                return;
            }
        }
        FileConfiguration config = configFile.exists()
                ? YamlConfiguration.loadConfiguration(configFile)
                : new YamlConfiguration();

        if (plugin.getConfig().getBoolean("anti-xray.keep-paper-settings", false)
                && config.getBoolean("anticheat.anti-xray.enabled", false)
                && config.getInt("anticheat.anti-xray.engine-mode", 0) >= 1) {
            plugin.getLogger().info("Anti-Xray is already configured by Paper.");
            return;
        }

        config.set("anticheat.anti-xray.enabled", true);
        config.set("anticheat.anti-xray.engine-mode", plugin.getConfig().getInt("anti-xray.engine-mode", 2));
        config.set("anticheat.anti-xray.lava-obscures", plugin.getConfig().getBoolean("anti-xray.lava-obscures", false));
        // 64 is the Paper default: ores sit below it, so hiding the air above
        // only costs CPU. update-radius 1 is the cheapest safe value.
        config.set("anticheat.anti-xray.max-block-height", plugin.getConfig().getInt("anti-xray.max-block-height", 64));
        config.set("anticheat.anti-xray.update-radius", plugin.getConfig().getInt("anti-xray.update-radius", 1));

        List<String> hidden = plugin.getConfig().getStringList("anti-xray.hidden-blocks");
        if (hidden.isEmpty()) {
            hidden = List.of("copper_ore", "deepslate_copper_ore", "raw_copper_block",
                    "coal_ore", "deepslate_coal_ore", "iron_ore", "deepslate_iron_ore",
                    "gold_ore", "deepslate_gold_ore", "redstone_ore", "deepslate_redstone_ore",
                    "lapis_ore", "deepslate_lapis_ore", "diamond_ore", "deepslate_diamond_ore",
                    "emerald_ore", "deepslate_emerald_ore", "nether_gold_ore", "nether_quartz_ore",
                    "ancient_debris", "raw_iron_block", "raw_gold_block", "chest", "spawner",
                    "amethyst_cluster", "budding_amethyst", "diamond_block", "gold_block",
                    "iron_block", "emerald_block", "lapis_block", "redstone_block");
        }
        config.set("anticheat.anti-xray.hidden-blocks", hidden);

        List<String> replacement = new ArrayList<>(plugin.getConfig()
                .getStringList("anti-xray.replacement-blocks"));
        if (replacement.isEmpty()) {
            replacement = new ArrayList<>(List.of("stone", "deepslate", "granite", "diorite", "andesite",
                    "dirt", "gravel", "cobblestone", "coal_ore", "iron_ore", "gold_ore",
                    "diamond_ore", "redstone_ore", "lapis_ore", "emerald_ore",
                    "oak_planks", "stone_bricks", "netherrack", "basalt", "end_stone"));
        }
        config.set("anticheat.anti-xray.replacement-blocks", replacement);

        try {
            config.save(configFile);
            plugin.getLogger().info("Anti-Xray enabled in config/paper-world-defaults.yml (engine mode "
                    + config.getInt("anticheat.anti-xray.engine-mode") + "). Restart the server to apply.");
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save anti-xray settings: " + exception.getMessage());
        }
    }
}
