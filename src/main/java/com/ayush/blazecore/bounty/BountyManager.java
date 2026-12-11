package com.ayush.blazecore.bounty;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class BountyManager {

    public record Bounty(UUID id, UUID targetId, String targetName, UUID creatorId, String creatorName, double amount) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager playerDataManager;
    private final File dataFile;
    private final List<Bounty> bounties = new ArrayList<>();

    public BountyManager(BlazeCorePlugin plugin, ConfigManager configManager, PlayerDataManager playerDataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.playerDataManager = playerDataManager;
        this.dataFile = new File(plugin.getDataFolder(), "bounties.yml");
        reload();
    }

    public synchronized void reload() {
        bounties.clear();
        if (!dataFile.exists()) {
            File parent = dataFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                plugin.getLogger().severe("Could not create plugin data directory for bounties.");
                return;
            }
            try {
                if (!dataFile.createNewFile()) {
                    plugin.getLogger().severe("Could not create bounties.yml.");
                }
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not create bounties.yml.", exception);
                return;
            }
        }

        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        for (Map<?, ?> row : data.getMapList("bounties")) {
            try {
                UUID id = UUID.fromString(String.valueOf(row.get("id")));
                UUID targetId = UUID.fromString(String.valueOf(row.get("target-id")));
                UUID creatorId = UUID.fromString(String.valueOf(row.get("creator-id")));
                String targetName = String.valueOf(row.get("target-name"));
                String creatorName = String.valueOf(row.get("creator-name"));
                Object amountValue = row.get("amount");
                double amount = amountValue instanceof Number number
                        ? number.doubleValue()
                        : Double.parseDouble(String.valueOf(amountValue));
                if (Double.isFinite(amount) && amount > 0) {
                    bounties.add(new Bounty(id, targetId, targetName, creatorId, creatorName, amount));
                }
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Skipping an invalid bounty entry in bounties.yml.");
            }
        }
    }

    public synchronized List<Bounty> getActiveBounties() {
        return List.copyOf(bounties);
    }

    public synchronized boolean createBounty(Player creator, Player target, double amount) {
        double minimum = Math.max(0.01, plugin.getConfig().getDouble("bounty.min-amount", 1.0));
        if (!Double.isFinite(amount) || amount < minimum) {
            creator.sendMessage(configManager.getMessage("bounty.invalid-amount", "%prefix%&cEnter a valid bounty amount of at least &6$%amount%&c.")
                    .replace("%amount%", format(minimum)));
            return false;
        }
        if (creator.getUniqueId().equals(target.getUniqueId())) {
            creator.sendMessage(configManager.getMessage("bounty.cannot-target-self", "%prefix%&cYou cannot place a bounty on yourself."));
            return false;
        }

        Economy economy = plugin.getEconomy();
        if (economy == null) {
            creator.sendMessage(ConfigManager.color("&cVault economy is not hooked."));
            return false;
        }
        if (!economy.has(creator, amount)) {
            creator.sendMessage(configManager.getMessage("bounty.insufficient-funds", "%prefix%&cYou need &6$%amount% &cto place that bounty.")
                    .replace("%amount%", format(amount)));
            return false;
        }

        EconomyResponse withdrawal = economy.withdrawPlayer(creator, amount);
        if (!withdrawal.transactionSuccess()) {
            creator.sendMessage(ConfigManager.color("&cThe economy could not withdraw your bounty funds: " + withdrawal.errorMessage));
            return false;
        }

        Bounty bounty = new Bounty(UUID.randomUUID(), target.getUniqueId(), target.getName(),
                creator.getUniqueId(), creator.getName(), amount);
        List<Bounty> updated = new ArrayList<>(bounties);
        updated.add(bounty);
        if (!save(updated)) {
            EconomyResponse refund = economy.depositPlayer(creator, amount);
            if (!refund.transactionSuccess()) {
                plugin.getLogger().severe("Could not refund failed bounty creation to " + creator.getName() + ": " + refund.errorMessage);
                creator.sendMessage(ConfigManager.color("&cYour bounty could not be saved and the refund failed. Contact an administrator."));
                return false;
            }
            creator.sendMessage(ConfigManager.color("&cYour bounty could not be saved; your money was refunded."));
            return false;
        }
        bounties.add(bounty);
        playerDataManager.addBountyPlaced(creator.getUniqueId(), amount);

        creator.sendMessage(configManager.getMessage("bounty.created", "%prefix%&aYou placed a bounty of &6$%amount% &aon &e%target%&a.")
                .replace("%amount%", format(amount))
                .replace("%target%", target.getName()));
        Bukkit.broadcastMessage(configManager.getMessage("bounty.broadcast-created",
                        "&6&lBOUNTY &8» &e%creator% &ahas placed a bounty of &6$%amount% &aon &c%target%&a!")
                .replace("%creator%", creator.getName())
                .replace("%amount%", format(amount))
                .replace("%target%", target.getName()));
        return true;
    }

    public synchronized boolean removeBounties(Player creator, String targetName) {
        Player onlineTarget = Bukkit.getPlayerExact(targetName);
        List<Bounty> removed = bounties.stream()
                .filter(bounty -> bounty.creatorId().equals(creator.getUniqueId())
                        && (bounty.targetName().equalsIgnoreCase(targetName)
                        || onlineTarget != null && bounty.targetId().equals(onlineTarget.getUniqueId())))
                .toList();
        if (removed.isEmpty()) {
            creator.sendMessage(configManager.getMessage("bounty.no-bounty-to-remove", "%prefix%&cYou do not have a bounty on &e%target%&c.")
                    .replace("%target%", targetName));
            return false;
        }
        Economy economy = plugin.getEconomy();
        if (economy == null) {
            creator.sendMessage(ConfigManager.color("&cVault economy is not hooked."));
            return false;
        }

        List<Bounty> updated = new ArrayList<>(bounties);
        updated.removeAll(removed);
        if (!save(updated)) {
            creator.sendMessage(ConfigManager.color("&cYour bounty could not be removed from storage."));
            return false;
        }
        bounties.removeAll(removed);
        double refund = removed.stream().mapToDouble(Bounty::amount).sum();
        EconomyResponse response = economy.depositPlayer(creator, refund);
        if (!response.transactionSuccess()) {
            bounties.addAll(removed);
            if (!save(bounties)) {
                plugin.getLogger().severe("Could not restore removed bounties after a failed refund.");
            }
            plugin.getLogger().severe("Could not refund removed bounties to " + creator.getName() + ": " + response.errorMessage);
            creator.sendMessage(ConfigManager.color("&cThe refund failed and the bounty was restored. Please contact an administrator."));
            return false;
        }
        for (Bounty bounty : removed) {
            playerDataManager.refundBounty(bounty.creatorId(), bounty.amount());
        }
        creator.sendMessage(configManager.getMessage("bounty.removed", "%prefix%&aRemoved your bounty on &e%target% &aand refunded &6$%amount%&a.")
                .replace("%target%", removed.getFirst().targetName())
                .replace("%amount%", format(refund)));
        return true;
    }

    public synchronized void claimForKill(Player target, Player killer) {
        if (killer.getUniqueId().equals(target.getUniqueId())) {
            return;
        }
        Economy economy = plugin.getEconomy();
        if (economy == null) {
            plugin.getLogger().warning("Cannot pay a bounty because Vault economy is not hooked.");
            return;
        }

        List<Bounty> claimed = bounties.stream()
                .filter(bounty -> bounty.targetId().equals(target.getUniqueId()))
                .toList();
        if (claimed.isEmpty()) {
            return;
        }
        List<Bounty> updated = new ArrayList<>(bounties);
        updated.removeAll(claimed);
        if (!save(updated)) {
            plugin.getLogger().severe("Could not save bounty claims for " + target.getName() + "; no payout was made.");
            return;
        }
        bounties.removeAll(claimed);

        double payout = claimed.stream().mapToDouble(Bounty::amount).sum();
        if (!Double.isFinite(payout)) {
            bounties.addAll(claimed);
            save(bounties);
            plugin.getLogger().severe("Bounty payout overflowed for target " + target.getName() + ".");
            return;
        }
        EconomyResponse response = economy.depositPlayer(killer, payout);
        if (!response.transactionSuccess()) {
            bounties.addAll(claimed);
            if (!save(bounties)) {
                plugin.getLogger().severe("Could not restore failed bounty payout data for " + target.getName() + ".");
            }
            plugin.getLogger().severe("Could not pay bounty to " + killer.getName() + ": " + response.errorMessage);
            killer.sendMessage(ConfigManager.color("&cYour bounty payout failed. Please contact an administrator."));
            return;
        }
        playerDataManager.recordBountyClaim(killer.getUniqueId(), target.getUniqueId(), payout);
        Bukkit.broadcastMessage(configManager.getMessage("bounty.claimed",
                        "&6&lBOUNTY &8» &e%killer% &aclaimed &6$%amount% &afor defeating &c%target%&a!")
                .replace("%killer%", killer.getName())
                .replace("%amount%", format(payout))
                .replace("%target%", target.getName()));
    }

    private boolean save(List<Bounty> entries) {
        YamlConfiguration data = new YamlConfiguration();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Bounty bounty : entries) {
            Map<String, Object> row = new HashMap<>();
            row.put("id", bounty.id().toString());
            row.put("target-id", bounty.targetId().toString());
            row.put("target-name", bounty.targetName());
            row.put("creator-id", bounty.creatorId().toString());
            row.put("creator-name", bounty.creatorName());
            row.put("amount", bounty.amount());
            rows.add(row);
        }
        data.set("bounties", rows);

        File temporary = new File(dataFile.getParentFile(), "bounties.yml.tmp");
        try {
            data.save(temporary);
            try {
                Files.move(temporary.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveException) {
                Files.move(temporary.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not save bounties.yml.", exception);
            if (temporary.exists() && !temporary.delete()) {
                plugin.getLogger().warning("Could not remove temporary bounty data file.");
            }
            return false;
        }
    }

    private String format(double amount) {
        return String.format(Locale.US, "%.2f", amount);
    }
}
