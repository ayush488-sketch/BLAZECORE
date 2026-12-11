package com.ayush.blazecore.coinflip;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class CoinflipManager {

    public record CoinflipBet(UUID id, UUID creatorId, String creatorName, double amount, long createdAt) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final Map<UUID, CoinflipBet> activeBets = new ConcurrentHashMap<>();

    public CoinflipManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public synchronized boolean createBet(Player player, double amount) {
        if (player == null) {
            return false;
        }
        double minBet = plugin.getConfig().getDouble("coinflip.min-bet", 100.0);
        double maxBet = plugin.getConfig().getDouble("coinflip.max-bet", 1000000000.0);
        if (amount < minBet || amount > maxBet) {
            player.sendMessage(ConfigManager.color("&cBet amount must be between &6$" + minBet + " &cand &6$" + maxBet + "&c."));
            return false;
        }

        Economy econ = plugin.getEconomy();
        if (econ == null) {
            player.sendMessage(ConfigManager.color("&cVault economy is not hooked!"));
            return false;
        }
        if (!econ.has(player, amount)) {
            player.sendMessage(configManager.getMessage("coinflip.insufficient-funds", "%prefix%&cYou need at least &6$%amount% &cfor this coinflip.")
                    .replace("%amount%", String.valueOf(amount)));
            return false;
        }

        var withdrawal = econ.withdrawPlayer(player, amount);
        if (!withdrawal.transactionSuccess()) {
            player.sendMessage(ConfigManager.color("&cThe economy could not withdraw your coinflip bet: " + withdrawal.errorMessage));
            return false;
        }
        UUID betId = UUID.randomUUID();
        CoinflipBet bet = new CoinflipBet(betId, player.getUniqueId(), player.getName(), amount, System.currentTimeMillis());
        activeBets.put(betId, bet);

        player.sendMessage(configManager.getMessage("coinflip.created", "%prefix%&aCreated a Coinflip bet of &6$%amount%&a!")
                .replace("%amount%", String.valueOf(amount)));
        return true;
    }

    public synchronized void removeAllBets(boolean refundCreators) {
        Economy econ = plugin.getEconomy();
        for (CoinflipBet bet : activeBets.values()) {
            if (refundCreators && econ != null && bet.creatorId() != null) {
                econ.depositPlayer(Bukkit.getOfflinePlayer(bet.creatorId()), bet.amount());
                Player creator = Bukkit.getPlayer(bet.creatorId());
                if (creator != null) {
                    creator.sendMessage(configManager.getMessage("coinflip.cancelled", "%prefix%&eYour coinflip bet of &6$%amount% &ewas cancelled and refunded.")
                            .replace("%amount%", String.valueOf(bet.amount())));
                }
            }
        }
        activeBets.clear();
    }

    public synchronized CoinflipBet claimBetForMatch(UUID betId, Player challenger) {
        if (betId == null || challenger == null) {
            return null;
        }
        CoinflipBet bet = activeBets.get(betId);
        if (bet == null) {
            return null;
        }
        if (bet.creatorId().equals(challenger.getUniqueId())) {
            challenger.sendMessage(configManager.getMessage("coinflip.cannot-join-own", "%prefix%&cYou cannot accept your own coinflip bet."));
            return null;
        }

        Economy econ = plugin.getEconomy();
        if (econ == null || !econ.has(challenger, bet.amount())) {
            challenger.sendMessage(configManager.getMessage("coinflip.insufficient-funds", "%prefix%&cYou need at least &6$%amount% &cfor this coinflip.")
                    .replace("%amount%", String.valueOf(bet.amount())));
            return null;
        }

        CoinflipBet removed = activeBets.remove(betId);
        if (removed == null) {
            return null;
        }
        var withdrawal = econ.withdrawPlayer(challenger, removed.amount());
        if (!withdrawal.transactionSuccess()) {
            activeBets.putIfAbsent(removed.id(), removed);
            challenger.sendMessage(ConfigManager.color("&cThe economy could not withdraw your coinflip bet: " + withdrawal.errorMessage));
            return null;
        }
        return removed;
    }

    public void resolveMatch(CoinflipBet bet, Player challenger) {
        if (bet == null || challenger == null) {
            return;
        }
        double winChance = Math.max(1.0, Math.min(99.0, plugin.getConfig().getDouble("coinflip.win-chance", 50.0)));
        double taxPercent = Math.max(0.0, Math.min(50.0, plugin.getConfig().getDouble("coinflip.tax-percent", 0.0)));

        boolean challengerWins = ThreadLocalRandom.current().nextDouble(100.0) < winChance;
        UUID winnerId = challengerWins ? challenger.getUniqueId() : bet.creatorId();
        UUID loserId = challengerWins ? bet.creatorId() : challenger.getUniqueId();
        String winnerName = challengerWins ? challenger.getName() : bet.creatorName();
        String loserName = challengerWins ? bet.creatorName() : challenger.getName();

        double totalPot = bet.amount() * 2.0;
        double payout = totalPot * ((100.0 - taxPercent) / 100.0);

        Economy econ = plugin.getEconomy();
        if (econ != null) {
            var deposit = econ.depositPlayer(Bukkit.getOfflinePlayer(winnerId), payout);
            if (!deposit.transactionSuccess()) {
                plugin.getLogger().severe("Could not pay coinflip winnings to " + winnerName + ": " + deposit.errorMessage);
                Player winner = Bukkit.getPlayer(winnerId);
                if (winner != null) {
                    winner.sendMessage(ConfigManager.color("&cYour coinflip payout failed. Please contact an administrator."));
                }
                return;
            }
        }

        String broadcast = configManager.getMessage(
                        "coinflip.broadcast-win",
                        "&6&lCOINFLIP &8» &e%winner% &awon &6$%amount% &afrom &c%loser%&a!")
                .replace("%winner%", winnerName)
                .replace("%loser%", loserName)
                .replace("%amount%", String.format(Locale.US, "%.2f", payout));
        Bukkit.broadcastMessage(broadcast);

        Player winnerOnline = Bukkit.getPlayer(winnerId);
        if (winnerOnline != null) {
            winnerOnline.sendMessage(ConfigManager.color("&aYou won the coinflip and received &6$" + String.format(Locale.US, "%.2f", payout) + "&a!"));
        }
        Player loserOnline = Bukkit.getPlayer(loserId);
        if (loserOnline != null) {
            loserOnline.sendMessage(ConfigManager.color("&cYou lost the coinflip against &e" + winnerName + "&c."));
        }
    }

    public List<CoinflipBet> getActiveBets() {
        return new ArrayList<>(activeBets.values());
    }
                                                        }
            
