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

    public boolean createBet(Player player, double amount) {
        if (player == null || !Double.isFinite(amount) || amount <= 0.0) {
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

        if (!econ.withdrawPlayer(player, amount).transactionSuccess()) {
            player.sendMessage(configManager.getMessage("coinflip.withdraw-failed", "%prefix%&cYour bet could not be withdrawn."));
            return false;
        }
        UUID betId = UUID.randomUUID();
        CoinflipBet bet = new CoinflipBet(betId, player.getUniqueId(), player.getName(), amount, System.currentTimeMillis());
        activeBets.put(betId, bet);

        player.sendMessage(configManager.getMessage("coinflip.created", "%prefix%&aCreated a Coinflip bet of &6$%amount%&a!")
                .replace("%amount%", String.valueOf(amount)));
        Bukkit.broadcastMessage(configManager.getMessage("coinflip.broadcast-created",
                        "&e%player% &ahas created a coinflip of &6$%amount%&a.")
                .replace("%player%", player.getName())
                .replace("%amount%", String.format(Locale.US, "%.2f", amount)));
        return true;
    }

    public void removeAllBets(boolean refundCreators) {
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

    public int removePlayerBets(Player player) {
        if (player == null) return 0;
        Economy econ = plugin.getEconomy();
        if (econ == null) {
            player.sendMessage(ConfigManager.color("&cCoinflips are unavailable because Vault economy is not hooked."));
            return 0;
        }
        int removed = 0;
        for (CoinflipBet bet : activeBets.values()) {
            if (!bet.creatorId().equals(player.getUniqueId()) || !activeBets.remove(bet.id(), bet)) {
                continue;
            }
            if (econ.depositPlayer(player, bet.amount()).transactionSuccess()) {
                removed++;
            } else {
                activeBets.putIfAbsent(bet.id(), bet);
                plugin.getLogger().severe("Could not refund coinflip bet " + bet.id() + " to " + player.getName() + ".");
            }
        }
        return removed;
    }

    public boolean removeBet(UUID betId, Player creator) {
        if (betId == null || creator == null) return false;
        CoinflipBet bet = activeBets.get(betId);
        if (bet == null || !bet.creatorId().equals(creator.getUniqueId()) || !activeBets.remove(betId, bet)) {
            return false;
        }
        Economy econ = plugin.getEconomy();
        if (econ == null) {
            activeBets.putIfAbsent(bet.id(), bet);
            creator.sendMessage(ConfigManager.color("&cCoinflips are unavailable because Vault economy is not hooked."));
            return false;
        }
        if (!econ.depositPlayer(creator, bet.amount()).transactionSuccess()) {
            activeBets.putIfAbsent(bet.id(), bet);
            creator.sendMessage(ConfigManager.color("&cYour coinflip bet could not be refunded; it remains active."));
            plugin.getLogger().severe("Could not refund coinflip bet " + bet.id() + " to " + creator.getName() + ".");
            return false;
        }
        creator.sendMessage(configManager.getMessage("coinflip.cancelled", "%prefix%&eYour coinflip bet of &6$%amount% &ewas cancelled and refunded.")
                .replace("%amount%", String.format(Locale.US, "%.2f", bet.amount())));
        return true;
    }

    public CoinflipBet claimBetForMatch(UUID betId, Player challenger) {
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
        if (!econ.withdrawPlayer(challenger, removed.amount()).transactionSuccess()) {
            activeBets.putIfAbsent(removed.id(), removed);
            challenger.sendMessage(configManager.getMessage("coinflip.withdraw-failed", "%prefix%&cYour bet could not be withdrawn."));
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
        if (econ == null) {
            refundMatch(bet, challenger);
            return;
        }
        if (!econ.depositPlayer(Bukkit.getOfflinePlayer(winnerId), payout).transactionSuccess()) {
            refundMatch(bet, challenger);
            plugin.getLogger().severe("Could not pay out coinflip " + bet.id() + "; both stakes were refunded.");
            return;
        }

        String broadcast = configManager.getMessage(
                        "coinflip.broadcast-win",
                        "&6&lCOINFLIP &8» &e%winner% &awon the coinflip of &6$%bet%&a. Bet: &6$%bet% &7| &aWin: &6$%amount%")
                .replace("%winner%", winnerName)
                .replace("%loser%", loserName)
                .replace("%bet%", String.format(Locale.US, "%.2f", bet.amount()))
                .replace("%win%", String.format(Locale.US, "%.2f", payout))
                .replace("%amount%", String.format(Locale.US, "%.2f", payout));
        Bukkit.broadcastMessage(broadcast);
        Bukkit.broadcastMessage(configManager.getMessage("coinflip.broadcast-loss",
                        "&e%loser% &chas lost the coinflip of &6$%bet%&c. Bet: &6$%bet% &7| &cLost: &6$%bet%")
                .replace("%winner%", winnerName)
                .replace("%loser%", loserName)
                .replace("%bet%", String.format(Locale.US, "%.2f", bet.amount())));

        Player winnerOnline = Bukkit.getPlayer(winnerId);
        if (winnerOnline != null) {
            winnerOnline.sendMessage(configManager.getMessage("coinflip.winner", "%prefix%&aYou won! Congratulations for winning &6$%amount%&a.")
                    .replace("%amount%", String.format(Locale.US, "%.2f", payout)));
        }
        Player loserOnline = Bukkit.getPlayer(loserId);
        if (loserOnline != null) {
            loserOnline.sendMessage(configManager.getMessage("coinflip.loser", "%prefix%&cYou lost the bet of &6$%amount%&c. Good luck next time!")
                    .replace("%amount%", String.format(Locale.US, "%.2f", bet.amount())));
        }
    }

    public void refundMatch(CoinflipBet bet, Player challenger) {
        if (bet == null || challenger == null) return;
        Economy econ = plugin.getEconomy();
        if (econ == null) {
            plugin.getLogger().severe("Could not refund coinflip " + bet.id() + " because Vault economy is unavailable.");
            return;
        }
        boolean creatorRefunded = econ.depositPlayer(Bukkit.getOfflinePlayer(bet.creatorId()), bet.amount()).transactionSuccess();
        boolean challengerRefunded = econ.depositPlayer(Bukkit.getOfflinePlayer(challenger.getUniqueId()), bet.amount()).transactionSuccess();
        if (!creatorRefunded || !challengerRefunded) {
            plugin.getLogger().severe("A coinflip refund failed for bet " + bet.id() + ". Check the Vault economy provider.");
        }
        challenger.sendMessage(configManager.getMessage("coinflip.refunded", "%prefix%&eCoinflip cancelled; both bets were refunded."));
    }

    public List<CoinflipBet> getActiveBets() {
        List<CoinflipBet> bets = new ArrayList<>(activeBets.values());
        bets.sort(Comparator.comparingLong(CoinflipBet::createdAt));
        return bets;
    }
}
