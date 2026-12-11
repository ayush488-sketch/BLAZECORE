package com.ayush.blazecore;

import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.lands.LandsCommand;
import com.ayush.blazecore.lands.LandsGui;
import com.ayush.blazecore.lands.LandsListener;
import com.ayush.blazecore.lands.LandsManager;
import com.ayush.blazecore.lands.LandsUpkeepTask;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class BlazeCorePlugin extends JavaPlugin {

    private ConfigManager configManager;
    private LandsManager landsManager;
    private LandsGui landsGui;
    private LandsCommand landsCommand;
    private LandsUpkeepTask landsUpkeepTask;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.configManager = new ConfigManager(this);
        this.landsManager = new LandsManager(this, configManager);
        this.landsGui = new LandsGui(this, configManager, landsManager);
        this.landsCommand = new LandsCommand(this, configManager, landsManager, landsGui);
        this.landsUpkeepTask = new LandsUpkeepTask(this, configManager, landsManager);

        getServer().getPluginManager().registerEvents(new LandsListener(this, configManager, landsManager, landsGui), this);

        PluginCommand cmd = getCommand("lands");
        if (cmd != null) {
            cmd.setExecutor(landsCommand);
            cmd.setTabCompleter(landsCommand);
        }
    }

    @Override
    public void onDisable() {
        if (landsManager != null) {
            landsManager.saveAll();
        }
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public LandsManager getLandsManager() {
        return landsManager;
    }
    }
