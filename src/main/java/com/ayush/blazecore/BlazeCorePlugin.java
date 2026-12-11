package com.ayush.blazecore;

import com.ayush.blazecore.afk.AfkZoneCommand;
import com.ayush.blazecore.afk.AfkZoneManager;
import com.ayush.blazecore.coinflip.CoinflipCommand;
import com.ayush.blazecore.coinflip.CoinflipGui;
import com.ayush.blazecore.coinflip.CoinflipManager;
import com.ayush.blazecore.commands.BlazeCoreCommand;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import com.ayush.blazecore.duels.DuelManager;
import com.ayush.blazecore.enderchest.EnderChestManager;
import com.ayush.blazecore.items.SellwandCommandCompleter;
import com.ayush.blazecore.items.SpecialWeaponsAndSellwand;
import com.ayush.blazecore.lands.*;
import com.ayush.blazecore.listeners.PlayerSessionListener;
import com.ayush.blazecore.placeholder.BlazePlaceholders;
import com.ayush.blazecore.quests.QuestCommand;
import com.ayush.blazecore.quests.QuestGui;
import com.ayush.blazecore.quests.QuestListener;
import com.ayush.blazecore.quests.QuestManager;
import com.ayush.blazecore.rewards.RewardsManager;
import com.ayush.blazecore.shop.ExpiringToolListener;
import com.ayush.blazecore.shop.ShardShopGui;
import com.ayush.blazecore.spawners.VirtualSpawnerGui;
import com.ayush.blazecore.spawners.VirtualSpawnerManager;
import com.ayush.blazecore.stats.LeaderboardManager;
import com.ayush.blazecore.stats.StatsModule;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.logging.Level;

public final class BlazeCorePlugin extends JavaPlugin {

    private static BlazeCorePlugin instance;
    private ConfigManager configManager;
    private PlayerDataManager playerDataManager;
    private QuestManager questManager;
    private CoinflipManager coinflipManager;
    private EnderChestManager enderChestManager;
    private AfkZoneManager afkZoneManager;
    private VirtualSpawnerManager virtualSpawnerManager;
    private ShardShopGui shardShopGui;
    private RewardsManager rewardsManager;
    private StatsModule statsModule;
    private LeaderboardManager leaderboardManager;
    private DuelManager duelManager;
    private SpecialWeaponsAndSellwand specialWeaponsAndSellwand;
    private LandsManager landsManager;

    private Economy economy;
    private boolean placeholderApiEnabled;
    private boolean pvpManagerEnabled;

    @Override
    public void onEnable() {
        instance = this;
        try {
            this.configManager = new ConfigManager(this);
            setupHooks();

            this.playerDataManager = new PlayerDataManager(this);
            this.questManager = new QuestManager(this, configManager, playerDataManager);
            this.coinflipManager = new CoinflipManager(this, configManager);
            this.enderChestManager = new EnderChestManager(this);
            this.afkZoneManager = new AfkZoneManager(this, configManager, playerDataManager);
            this.virtualSpawnerManager = new VirtualSpawnerManager(this, configManager);
            this.shardShopGui = new ShardShopGui(this, configManager, playerDataManager, virtualSpawnerManager);
            this.rewardsManager = new RewardsManager(this, configManager, playerDataManager);
            this.statsModule = new StatsModule(this, configManager, playerDataManager, virtualSpawnerManager);
            this.leaderboardManager = new LeaderboardManager(configManager, playerDataManager);
            this.duelManager = new DuelManager(this, configManager);
            this.specialWeaponsAndSellwand = new SpecialWeaponsAndSellwand(this, configManager);
            this.landsManager = new LandsManager(this, configManager);
            new LandsUpkeepTask(this, configManager, landsManager);

            LandsRentSellSubareaExtension landsExt = new LandsRentSellSubareaExtension(this, configManager, landsManager);
            QuestGui questGui = new QuestGui(this, questManager, playerDataManager);
            CoinflipGui coinflipGui = new CoinflipGui(this, coinflipManager);
            VirtualSpawnerGui spawnerGui = new VirtualSpawnerGui(this, playerDataManager, virtualSpawnerManager);
            LandsGui landsGui = new LandsGui(this, configManager, landsManager, playerDataManager);
            LandsSubareaGui subareaGui = new LandsSubareaGui(configManager, landsManager);
            LandsBankRentSellGui bankGui = new LandsBankRentSellGui(this, configManager, landsManager, landsExt);

            registerSafeListener(questGui);
            registerSafeListener(new QuestListener(questManager));
            registerSafeListener(coinflipGui);
            registerSafeListener(enderChestManager);
            registerSafeListener(afkZoneManager);
            registerSafeListener(spawnerGui);
            registerSafeListener(shardShopGui);
            registerSafeListener(new ExpiringToolListener(this));
            registerSafeListener(rewardsManager);
            registerSafeListener(statsModule);
            registerSafeListener(duelManager);
            registerSafeListener(specialWeaponsAndSellwand);
            registerSafeListener(landsGui);
            registerSafeListener(subareaGui);
            registerSafeListener(bankGui);
            registerSafeListener(new LandsListener(this, configManager, landsManager));
            registerSafeListener(new PlayerSessionListener(this));

            BlazeCoreCommand adminCmd = new BlazeCoreCommand(this, configManager, this::reloadAllSystems);
            registerSafeCommand("blazecore", adminCmd, adminCmd);

            QuestCommand questCmd = new QuestCommand(this, configManager, questGui);
            registerSafeCommand("quests", questCmd, questCmd);

            CoinflipCommand cfCmd = new CoinflipCommand(this, configManager, coinflipManager, coinflipGui);
            registerSafeCommand("coinflip", cfCmd, cfCmd);

            AfkZoneCommand afkCmd = new AfkZoneCommand(this, configManager, afkZoneManager);
            registerSafeCommand("afkzone", afkCmd, afkCmd);

            registerSafeCommand("shardshop", (sender, cmd, label, args) -> {
                if (!(sender instanceof Player p)) {
                    sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
                    return true;
                }
                shardShopGui.openShop(p);
                return true;
            }, null);

            registerSafeCommand("daily", rewardsManager.dailyCommand(), null);
            registerSafeCommand("dailyrewards", rewardsManager.dailyRewardsCommand(), null);
            registerSafeCommand("playtimerewards", rewardsManager.playtimeRewardsCommand(), null);

            registerSafeCommand("stats", statsModule.statsCommand(), null);
            registerSafeCommand("level", leaderboardManager.levelLeaderboardCommand(), null);
            registerSafeCommand("playtime", leaderboardManager.playtimeLeaderboardCommand(), null);
            registerSafeCommand("killstreak", leaderboardManager.killstreakLeaderboardCommand(), null);
            registerSafeCommand("settings", statsModule.settingsCommand(), null);
            registerSafeCommand("store", statsModule.infoCommand("store"), null);
            registerSafeCommand("youtube", statsModule.infoCommand("youtube"), null);
            registerSafeCommand("media", statsModule.infoCommand("media"), null);
            registerSafeCommand("medel", statsModule.medelCommand(), null);
            registerSafeCommand("announcement", statsModule.announcementCommand(), null);

            registerSafeCommand("duel", duelManager, null);
            registerSafeCommand("specialweapons", specialWeaponsAndSellwand.specialWeaponsCommand(), new SellwandCommandCompleter(false));
            registerSafeCommand("sellwand", specialWeaponsAndSellwand.sellwandCommand(), new SellwandCommandCompleter(true));

            LandsCommand landsCmd = new LandsCommand(this, configManager, landsManager, landsGui);
            registerSafeCommand("lands", landsCmd, landsCmd);

            if (placeholderApiEnabled) {
                new BlazePlaceholders(this, playerDataManager).register();
            }

            startAutoSaveTask();

            getLogger().info("========================================");
            getLogger().info(" BLAZECORE v" + getPluginMeta().getVersion() + " enabled!");
            getLogger().info(" All 10 Modules + Full Lands System Ready");
            getLogger().info("========================================");
        } catch (Exception ex) {
            getLogger().log(Level.SEVERE, "Critical error during BLAZECORE startup!", ex);
            getServer().getPluginManager().disablePlugin(this);
        }
    }

    @Override
    public void onDisable() {
        try {
            saveAllData();
            if (coinflipManager != null) {
                coinflipManager.removeAllBets(true);
            }
        } catch (Exception ex) {
            getLogger().log(Level.WARNING, "Error while saving BLAZECORE data on shutdown", ex);
        }
        getLogger().info("BLAZECORE safely disabled.");
        instance = null;
    }

    public void reloadAllSystems() {
        if (questManager != null) questManager.generateQuests();
        if (afkZoneManager != null) afkZoneManager.loadZones();
        if (virtualSpawnerManager != null) virtualSpawnerManager.reloadTypes();
        if (landsManager != null) landsManager.loadAll();
    }

    public void saveAllData() {
        if (playerDataManager != null) playerDataManager.saveAll();
        if (enderChestManager != null) enderChestManager.saveAll();
        if (virtualSpawnerManager != null) virtualSpawnerManager.savePlayerSpawners();
        if (landsManager != null) landsManager.saveAll();
    }

    private void startAutoSaveTask() {
        long intervalSec = Math.max(30L, getConfig().getLong("general.auto-save-interval-seconds", 300L));
        long ticks = intervalSec * 20L;
        new BukkitRunnable() {
            @Override
            public void run() {
                saveAllData();
            }
        }.runTaskTimer(this, ticks, ticks);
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
