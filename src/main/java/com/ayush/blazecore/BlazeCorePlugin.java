package com.ayush.blazecore;

import com.ayush.blazecore.bounty.BountyCommand;
import com.ayush.blazecore.bounty.BountyManager;
import com.ayush.blazecore.coinflip.CoinflipCommand;
import com.ayush.blazecore.coinflip.CoinflipGui;
import com.ayush.blazecore.coinflip.CoinflipManager;
import com.ayush.blazecore.commands.KillCommand;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import com.ayush.blazecore.enchantments.CustomEnchantmentManager;
import com.ayush.blazecore.items.ItemStackMergeListener;
import com.ayush.blazecore.lands.LandsCommand;
import com.ayush.blazecore.lands.LandsGui;
import com.ayush.blazecore.lands.LandsListener;
import com.ayush.blazecore.lands.LandsManager;
import com.ayush.blazecore.lands.LandsUpkeepTask;
import com.ayush.blazecore.listeners.CombatShardToolListener;
import com.ayush.blazecore.mail.MailManager;
import com.ayush.blazecore.ores.CustomOreManager;
import com.ayush.blazecore.shop.ExpiringToolListener;
import com.ayush.blazecore.shop.ShardShopGui;
import com.ayush.blazecore.stats.LeaderboardCommand;
import com.ayush.blazecore.spawners.VirtualSpawnerManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

public final class BlazeCorePlugin extends JavaPlugin {

    private ConfigManager configManager;
    private PlayerDataManager playerDataManager;
    private LandsManager landsManager;
    private LandsGui landsGui;
    private LandsCommand landsCommand;
    private LandsUpkeepTask landsUpkeepTask;
    private VirtualSpawnerManager virtualSpawnerManager;
    private CustomOreManager customOreManager;
    private Economy economy;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupEconomy();

        this.configManager = new ConfigManager(this);
        this.playerDataManager = new PlayerDataManager(this);

        BountyManager bountyManager = new BountyManager(this, configManager, playerDataManager);
        BountyCommand bountyCommand = new BountyCommand(this, configManager, bountyManager);
        getServer().getPluginManager().registerEvents(bountyCommand, this);
        registerCommand("bounty", bountyCommand, bountyCommand);

        LeaderboardCommand leaderboardCommand = new LeaderboardCommand(this, configManager, playerDataManager);
        getServer().getPluginManager().registerEvents(leaderboardCommand, this);
        registerCommand("bal", leaderboardCommand, null);
        registerCommand("baltop", leaderboardCommand, null);
        registerCommand("shardstop", leaderboardCommand, null);
        registerCommand("bounties", leaderboardCommand, leaderboardCommand);

        this.customOreManager = new CustomOreManager(this, configManager);
        getServer().getPluginManager().registerEvents(customOreManager, this);

        CoinflipManager coinflipManager = new CoinflipManager(this, configManager);
        CoinflipGui coinflipGui = new CoinflipGui(this, coinflipManager);
        CoinflipCommand coinflipCommand = new CoinflipCommand(this, configManager, coinflipManager, coinflipGui);
        getServer().getPluginManager().registerEvents(coinflipGui, this);
        registerCommand("coinflip", coinflipCommand, coinflipCommand);

        KillCommand killCommand = new KillCommand(this, configManager);
        getServer().getPluginManager().registerEvents(killCommand, this);
        registerCommand("kill", killCommand, null);

        CustomEnchantmentManager customEnchantmentManager = new CustomEnchantmentManager(this, configManager);
        getServer().getPluginManager().registerEvents(customEnchantmentManager, this);
        registerCommand("customenchantment", customEnchantmentManager, customEnchantmentManager);
        getServer().getPluginManager().registerEvents(new ItemStackMergeListener(this), this);

        MailManager mailManager = new MailManager(this, configManager);
        getServer().getPluginManager().registerEvents(mailManager, this);
        registerCommand("mail", mailManager, mailManager);
        registerCommand("mails", mailManager, null);

        this.virtualSpawnerManager = new VirtualSpawnerManager(this, configManager);
        ShardShopGui shardShopGui = new ShardShopGui(this, configManager, playerDataManager, virtualSpawnerManager);
        getServer().getPluginManager().registerEvents(shardShopGui, this);
        getServer().getPluginManager().registerEvents(new ExpiringToolListener(this), this);
        getServer().getPluginManager().registerEvents(new CombatShardToolListener(this), this);
        registerCommand("shardshop", (sender, command, label, args) -> {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                return true;
            }
            shardShopGui.openShop(player);
            return true;
        }, null);

        this.landsManager = new LandsManager(this, configManager);
        this.landsGui = new LandsGui(this, configManager, landsManager, playerDataManager);
        this.landsCommand = new LandsCommand(this, configManager, landsManager, landsGui);
        this.landsUpkeepTask = new LandsUpkeepTask(this, configManager, landsManager);

        getServer().getPluginManager().registerEvents(new LandsListener(this, configManager, landsManager), this);

        registerCommand("lands", landsCommand, landsCommand);
    }

    private void registerCommand(String name, org.bukkit.command.CommandExecutor executor,
                                 org.bukkit.command.TabCompleter tabCompleter) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().severe("Command '" + name + "' is missing from plugin.yml.");
            return;
        }
        command.setExecutor(executor);
        if (tabCompleter != null) {
            command.setTabCompleter(tabCompleter);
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
        if (virtualSpawnerManager != null) {
            virtualSpawnerManager.savePlayerSpawners();
        }
        if (customOreManager != null) {
            customOreManager.saveGenerationData();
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
