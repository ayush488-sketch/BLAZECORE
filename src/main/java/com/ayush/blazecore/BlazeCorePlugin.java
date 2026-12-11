package com.ayush.blazecore;

import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import com.ayush.blazecore.afk.AfkZoneCommand;
import com.ayush.blazecore.afk.AfkZoneManager;
import com.ayush.blazecore.coinflip.CoinflipCommand;
import com.ayush.blazecore.coinflip.CoinflipGui;
import com.ayush.blazecore.coinflip.CoinflipManager;
import com.ayush.blazecore.commands.BlazeCoreCommand;
import com.ayush.blazecore.duels.DuelManager;
import com.ayush.blazecore.enderchest.EnderChestManager;
import com.ayush.blazecore.items.SpecialWeaponsAndSellwand;
import com.ayush.blazecore.lands.LandsCommand;
import com.ayush.blazecore.lands.LandsGui;
import com.ayush.blazecore.lands.LandsListener;
import com.ayush.blazecore.lands.LandsManager;
import com.ayush.blazecore.lands.LandsUpkeepTask;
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
import org.bukkit.command.PluginCommand;
import org.bukkit.Bukkit;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

public final class BlazeCorePlugin extends JavaPlugin {

    private ConfigManager configManager;
    private PlayerDataManager playerDataManager;
    private QuestManager questManager;
    private CoinflipManager coinflipManager;
    private AfkZoneManager afkZoneManager;
    private VirtualSpawnerManager spawnerManager;
    private EnderChestManager enderChestManager;
    private RewardsManager rewardsManager;
    private StatsModule statsModule;
    private LeaderboardManager leaderboardManager;
    private DuelManager duelManager;
    private SpecialWeaponsAndSellwand specialItems;
    private LandsManager landsManager;
    private LandsGui landsGui;
    private LandsCommand landsCommand;
    private LandsUpkeepTask landsUpkeepTask;
    private BukkitTask autoSaveTask;
    private Economy economy;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        if (getConfig().getBoolean("general.prevent-afk-kick", true)) {
            Bukkit.getServer().setIdleTimeout(0);
        }
        this.configManager = new ConfigManager(this);
        setupEconomy();
        this.playerDataManager = new PlayerDataManager(this);

        this.questManager = new QuestManager(this, configManager, playerDataManager);
        QuestGui questGui = new QuestGui(this, questManager, playerDataManager);
        register("quests", new QuestCommand(this, configManager, questGui));
        getServer().getPluginManager().registerEvents(questGui, this);
        getServer().getPluginManager().registerEvents(new QuestListener(questManager), this);

        this.coinflipManager = new CoinflipManager(this, configManager);
        CoinflipGui coinflipGui = new CoinflipGui(this, coinflipManager);
        register("coinflip", new CoinflipCommand(this, configManager, coinflipManager, coinflipGui));
        getServer().getPluginManager().registerEvents(coinflipGui, this);

        this.afkZoneManager = new AfkZoneManager(this, configManager, playerDataManager);
        register("afkzone", new AfkZoneCommand(this, configManager, afkZoneManager));
        getServer().getPluginManager().registerEvents(afkZoneManager, this);

        this.spawnerManager = new VirtualSpawnerManager(this, configManager);
        VirtualSpawnerGui spawnerGui = new VirtualSpawnerGui(this, playerDataManager, spawnerManager);
        getServer().getPluginManager().registerEvents(spawnerGui, this);
        ShardShopGui shardShopGui = new ShardShopGui(this, configManager, playerDataManager, spawnerManager);
        getServer().getPluginManager().registerEvents(shardShopGui, this);
        register("shardshop", (sender, command, label, args) -> {
            if (sender instanceof org.bukkit.entity.Player player) {
                shardShopGui.openShop(player);
            } else {
                sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can execute this command."));
            }
            return true;
        });
        getServer().getPluginManager().registerEvents(new ExpiringToolListener(this), this);

        this.enderChestManager = new EnderChestManager(this);
        getServer().getPluginManager().registerEvents(enderChestManager, this);

        this.rewardsManager = new RewardsManager(this, configManager, playerDataManager);
        getServer().getPluginManager().registerEvents(rewardsManager, this);
        register("daily", rewardsManager.dailyCommand());
        register("dailyrewards", rewardsManager.dailyRewardsCommand());
        register("playtimerewards", rewardsManager.playtimeRewardsCommand());

        this.statsModule = new StatsModule(this, configManager, playerDataManager, spawnerManager);
        this.leaderboardManager = new LeaderboardManager(configManager, playerDataManager);
        getServer().getPluginManager().registerEvents(statsModule, this);
        register("stats", statsModule.statsCommand());
        register("level", leaderboardManager.levelLeaderboardCommand());
        register("playtime", leaderboardManager.playtimeLeaderboardCommand());
        register("killstreak", leaderboardManager.killstreakLeaderboardCommand());
        register("settings", statsModule.settingsCommand());
        register("store", statsModule.infoCommand("store"));
        register("youtube", statsModule.infoCommand("youtube"));
        register("media", statsModule.infoCommand("media"));
        register("medel", statsModule.medelCommand());
        register("announcement", statsModule.announcementCommand());

        this.duelManager = new DuelManager(this, configManager);
        register("duel", duelManager);
        getServer().getPluginManager().registerEvents(duelManager, this);

        this.specialItems = new SpecialWeaponsAndSellwand(this, configManager);
        register("specialweapons", specialItems.specialWeaponsCommand());
        register("sellwand", specialItems.sellwandCommand());
        getServer().getPluginManager().registerEvents(specialItems, this);

        this.landsManager = new LandsManager(this, configManager);
        this.landsGui = new LandsGui(this, configManager, landsManager, playerDataManager);
        this.landsCommand = new LandsCommand(this, configManager, landsManager, landsGui);
        this.landsUpkeepTask = new LandsUpkeepTask(this, configManager, landsManager);
        getServer().getPluginManager().registerEvents(new LandsListener(this, configManager, landsManager), this);
        register("lands", landsCommand);
        register("blazecore", new BlazeCoreCommand(this, configManager, this::reloadModules));
        getServer().getPluginManager().registerEvents(new PlayerSessionListener(this), this);

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            new BlazePlaceholders(this, playerDataManager).register();
        }

        long saveInterval = Math.max(30L, getConfig().getLong("general.auto-save-interval-seconds", 300L));
        autoSaveTask = getServer().getScheduler().runTaskTimer(this, this::saveAllData, saveInterval * 20L, saveInterval * 20L);
    }

    @Override
    public void onDisable() {
        if (autoSaveTask != null) {
            autoSaveTask.cancel();
        }
        saveAllData();
    }

    public void saveAllData() {
        if (landsManager != null) landsManager.saveAll();
        if (playerDataManager != null) playerDataManager.saveAll();
        if (spawnerManager != null) spawnerManager.savePlayerSpawners();
        if (enderChestManager != null) enderChestManager.saveAll();
    }

    private void reloadModules() {
        if (questManager != null) questManager.generateQuests();
        if (afkZoneManager != null) afkZoneManager.loadZones();
        if (spawnerManager != null) spawnerManager.reloadTypes();
    }

    private void register(String name, org.bukkit.command.CommandExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().severe("Command '" + name + "' is missing from plugin.yml.");
            return;
        }
        command.setExecutor(executor);
        if (executor instanceof org.bukkit.command.TabCompleter completer) {
            command.setTabCompleter(completer);
        }
    }

    private void setupEconomy() {
        if (getServer().getPluginManager().getPlugin("Vault") == null) {
            getLogger().warning("Vault was not found. Economy features are disabled until Vault and an economy provider are installed.");
            return;
        }
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp != null) {
            this.economy = rsp.getProvider();
        } else {
            getLogger().warning("Vault is installed, but no economy provider is registered.");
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

    public VirtualSpawnerManager getSpawnerManager() {
        return spawnerManager;
    }

    public EnderChestManager getEnderChestManager() {
        return enderChestManager;
    }
}
