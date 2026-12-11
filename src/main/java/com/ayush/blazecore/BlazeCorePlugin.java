package com.ayush.blazecore;

import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public final class BlazeCorePlugin extends JavaPlugin {

    private static BlazeCorePlugin instance;
    private ConfigManager configManager;
    private Economy economy;
    private boolean placeholderApiEnabled;
    private boolean pvpManagerEnabled;

    @Override
    public void onEnable() {
        instance = this;
        try {
            this.configManager = new ConfigManager(this);
            setupHooks();

            getLogger().info("========================================");
            getLogger().info(" BLAZECORE v" + getPluginMeta().getVersion() + " enabled!");
            getLogger().info(" Paper 1.21.11 | Java 25 | Null-Safe");
            getLogger().info(" Vault: " + (economy != null ? "Hooked" : "Missing"));
            getLogger().info(" PlaceholderAPI: " + placeholderApiEnabled);
            getLogger().info(" PvPManager: " + pvpManagerEnabled);
            getLogger().info("========================================");
        } catch (Exception ex) {
            getLogger().log(Level.SEVERE, "Critical error during BLAZECORE startup!", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        getLogger().info("BLAZECORE safely disabled.");
        instance = null;
    }

    private void setupHooks() {
        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp != null) {
                economy = rsp.getProvider();
            }
        }
        placeholderApiEnabled = getServer().getPluginManager().isPluginEnabled("PlaceholderAPI");
        pvpManagerEnabled = getServer().getPluginManager().isPluginEnabled("PvPManager");
    }

    public void registerSafeCommand(String name, CommandExecutor executor, TabCompleter completer) {
        if (name == null || executor == null) {
            return;
        }
        PluginCommand cmd = getCommand(name);
        if (cmd == null) {
            getLogger().warning("Command '" + name + "' not found in plugin.yml!");
            return;
        }
        cmd.setExecutor((sender, command, label, args) -> {
            try {
                return executor.onCommand(sender, command, label, args);
            } catch (Exception ex) {
                getLogger().log(Level.SEVERE, "Unhandled error executing /" + label, ex);
                sender.sendMessage("§cAn error occurred while executing that command. Details logged to console.");
                return true;
            }
        });
        if (completer != null) {
            cmd.setTabCompleter(completer);
        }
    }

    public void registerSafeListener(Listener listener) {
        if (listener == null) {
            return;
        }
        getServer().getPluginManager().registerEvents(listener, this);
    }

    public static BlazeCorePlugin getInstance() {
        return instance;
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public Economy getEconomy() {
        return economy;
    }

    public boolean isPlaceholderApiEnabled() {
        return placeholderApiEnabled;
    }

    public boolean isPvpManagerEnabled() {
        return pvpManagerEnabled;
    }
                            }
              
