package com.ayush.blazecore;

import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import com.ayush.blazecore.lands.LandsCommand;
import com.ayush.blazecore.lands.LandsGui;
import com.ayush.blazecore.lands.LandsListener;
import com.ayush.blazecore.lands.LandsManager;
import com.ayush.blazecore.lands.LandsUpkeepTask;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class BlazeCorePlugin extends JavaPlugin {

    private ConfigManager configManager;
    private PlayerDataManager playerDataManager;
    private LandsManager landsManager;
    private LandsGui landsGui;
    private LandsCommand landsCommand;
    private LandsUpkeepTask landsUpkeepTask;
    private Economy economy;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();

        this.configManager = new ConfigManager(this);
        this.playerDataManager = new PlayerDataManager(this);
        this.landsManager = new LandsManager(this, configManager);

        try {
            this.landsGui = new LandsGui(this, configManager, landsManager, playerDataManager);
        } catch (NoSuchMethodError | Exception ignored) {
            this.landsGui = new LandsGui(this, configManager, landsManager);
        }

        this.landsCommand = new LandsCommand(this, configManager, landsManager, landsGui);
        this.landsUpkeepTask = new LandsUpkeepTask(this, configManager, landsManager);

        LandsListener listener;
        try {
            listener = new LandsListener(this, configManager, landsManager, landsGui);
        } catch (NoSuchMethodError | Exception ignored) {
            listener = new LandsListener(this, configManager, landsManager);
        }
        getServer().getPluginManager().registerEvents(listener, this);

        PluginCommand cmd = getCommand("lands");
        if (cmd != null) {
            cmd.setExecutor(landsCommand);
            cmd.setTabCompleter(landsCommand);
        }
    }

    @Override
    public void onDisable() {
        saveAllData();
    }

    public void saveAllData() {
        if (landsManager != null) {
            landsManager.saveAll();
        }
        if (playerDataManager != null) {
            try {
                playerDataManager.saveAll();
            } catch (Exception ignored) {
            }
        }
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            return;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            this.economy = rsp.getProvider();
        }
    }

    public Economy getEconomy() {
        return economy;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public PlayerDataManager getPlayerDataManager() {
        return playerDataManager;
    }

    public LandsManager getLandsManager() {
        return landsManager;
    }
                                         }
            
