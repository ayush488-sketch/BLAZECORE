package com.ayush.blazecore.duels;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class DuelManager implements CommandExecutor, Listener {

    private record DuelInvite(UUID challengerId, UUID targetId, double bet, long expiresAt) {}
    private record ActiveDuel(UUID player1, UUID player2, double bet) {
        UUID opponentOf(UUID id) {
            if (player1.equals(id)) return player2;
            if (player2.equals(id)) return player1;
            return null;
        }
    }

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final Map<UUID, DuelInvite> pendingInvites = new ConcurrentHashMap<>();
    private final Map<UUID, ActiveDuel> activeDuels = new ConcurrentHashMap<>();

    public DuelManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    private boolean isInsideSpawnProtection(Player player) {
        if (player == null || !plugin.getConfig().getBoolean("duels.allow-outside-spawn-only", true)) {
            return false;
        }
        String spawnWorld = plugin.getConfig().getString("duels.spawn-world", "world");
        Location loc = player.getLocation();
        if (loc.getWorld() == null || !loc.getWorld().getName().equalsIgnoreCase(spawnWorld)) {
            return false;
        }
        double radius = Math.max(0.0, plugin.getConfig().getDouble("duels.spawn-protection-radius", 50.0));
        Location spawn = loc.getWorld().getSpawnLocation();
        return loc.distanceSquared(spawn) <= (radius * radius);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
            return true;
        }
        if (args.length == 0) {
            player.sendMessage(ConfigManager.color("&eUsage: /duel <player> [bet] | /duel accept | /duel deny"));
            return true;
        }

        String first = args[0].toLowerCase(Locale.ROOT);
        if ("accept".equals(first)) {
            acceptDuel(player, args.length > 1 ? args[1] : null);
            return true;
        }
        if ("deny".equals(first)) {
            DuelInvite inv = pendingInvites.get(player.getUniqueId());
            if (inv != null && args.length > 1) {
                Player challenger = Bukkit.getPlayer(inv.challengerId());
                if (challenger == null || !challenger.getName().equalsIgnoreCase(args[1])) {
                    player.sendMessage(ConfigManager.color("&cNo pending duel request from that player."));
                    return true;
                }
            }
            if (inv != null) pendingInvites.remove(player.getUniqueId(), inv);
            if (inv != null) {
                Player challenger = Bukkit.getPlayer(inv.challengerId());
                if (challenger != null) {
                    challenger.sendMessage(configManager.getMessage("duels.denied", "%prefix%&cDuel request from &e%target% &cwas denied.")
                            .replace("%target%", player.getName()));
                }
                player.sendMessage(ConfigManager.color("&eDuel request declined."));
            } else {
                player.sendMessage(ConfigManager.color("&cYou have no pending duel request."));
            }
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null || !target.isOnline() || target.equals(player)) {
            player.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found or offline."));
            return true;
        }
        if (isInsideSpawnProtection(player) || isInsideSpawnProtection(target)) {
            player.sendMessage(configManager.getMessage("duels.inside-spawn", "%prefix%&cYou cannot start or accept duels inside spawn protection!"));
            return true;
        }

        double bet = 0.0;
        if (args.length >= 2) {
            try {
                bet = Double.parseDouble(args[1]);
                if (Double.isNaN(bet) || Double.isInfinite(bet) || bet < 0) {
                    player.sendMessage(configManager.getMessage("invalid-number", "&cInvalid number."));
                    return true;
                }
            } catch (NumberFormatException ex) {
                player.sendMessage(configManager.getMessage("invalid-number", "&cInvalid number."));
                return true;
            }
        }
        double minBet = Math.max(0.0, plugin.getConfig().getDouble("duels.min-bet", 0.0));
        double maxBet = Math.max(minBet, plugin.getConfig().getDouble("duels.max-bet", 500000000.0));
        if (bet < minBet || bet > maxBet) {
            player.sendMessage(ConfigManager.color("&cDuel bets must be between &6$" + minBet + " &cand &6$" + maxBet + "&c."));
            return true;
        }

        long expireSec = Math.max(10L, plugin.getConfig().getLong("duels.request-expire-seconds", 60L));
        pendingInvites.put(target.getUniqueId(), new DuelInvite(player.getUniqueId(), target.getUniqueId(), bet, System.currentTimeMillis() + (expireSec * 1000L)));

        player.sendMessage(configManager.getMessage("duels.sent", "%prefix%&aDuel request sent to &e%target% &7(Bet: &6$%bet%&7)&a.")
                .replace("%target%", target.getName())
                .replace("%bet%", String.valueOf(bet)));
        target.sendMessage(configManager.getMessage("duels.received", "%prefix%&e%sender% &achallenged you to a 1v1 duel! Bet: &6$%bet%&a. Type /duel accept %sender% or /duel deny %sender%.")
                .replace("%sender%", player.getName())
                .replace("%bet%", String.valueOf(bet)));
        return true;
    }

    private void acceptDuel(Player target, String challengerName) {
        DuelInvite inv = pendingInvites.get(target.getUniqueId());
        if (inv != null && challengerName != null) {
            Player challenger = Bukkit.getPlayer(inv.challengerId());
            if (challenger == null || !challenger.getName().equalsIgnoreCase(challengerName)) {
                target.sendMessage(ConfigManager.color("&cNo pending duel request from that player."));
                return;
            }
        }
        if (inv != null) pendingInvites.remove(target.getUniqueId(), inv);
        if (inv == null || System.currentTimeMillis() > inv.expiresAt()) {
            target.sendMessage(ConfigManager.color("&cNo valid pending duel invite found."));
            return;
        }
        Player challenger = Bukkit.getPlayer(inv.challengerId());
        if (challenger == null || !challenger.isOnline()) {
            target.sendMessage(ConfigManager.color("&cChallenger is no longer online."));
            return;
        }
        if (isInsideSpawnProtection(target) || isInsideSpawnProtection(challenger)) {
            target.sendMessage(configManager.getMessage("duels.inside-spawn", "%prefix%&cYou cannot start or accept duels inside spawn protection!"));
            return;
        }

        if (inv.bet() > 0) {
            Economy econ = plugin.getEconomy();
            if (econ == null || !econ.has(challenger, inv.bet()) || !econ.has(target, inv.bet())) {
                target.sendMessage(ConfigManager.color("&cOne of the players does not have enough balance for the &6$" + inv.bet() + " &cbet!"));
                return;
            }
            EconomyResponse challengerWithdrawal = econ.withdrawPlayer(challenger, inv.bet());
            if (!challengerWithdrawal.transactionSuccess()) {
                target.sendMessage(ConfigManager.color("&cThe challenger's bet could not be withdrawn."));
                challenger.sendMessage(ConfigManager.color("&cYour bet could not be withdrawn."));
                return;
            }
            EconomyResponse targetWithdrawal = econ.withdrawPlayer(target, inv.bet());
            if (!targetWithdrawal.transactionSuccess()) {
                EconomyResponse refund = econ.depositPlayer(challenger, inv.bet());
                if (!refund.transactionSuccess()) {
                    plugin.getLogger().severe("Could not refund a duel bet to " + challenger.getName() + ".");
                }
                target.sendMessage(ConfigManager.color("&cYour bet could not be withdrawn; the duel was cancelled."));
                return;
            }
        }

        ActiveDuel duel = new ActiveDuel(challenger.getUniqueId(), target.getUniqueId(), inv.bet());
        activeDuels.put(challenger.getUniqueId(), duel);
        activeDuels.put(target.getUniqueId(), duel);

        String startedMsg = configManager.getMessage("duels.accepted", "%prefix%&aDuel started between &e%p1% &aand &e%p2%&a!")
                .replace("%p1%", challenger.getName())
                .replace("%p2%", target.getName());
        challenger.sendMessage(startedMsg);
        target.sendMessage(startedMsg);
        target.teleport(challenger.getLocation());
    }

    @EventHandler
    public void onDuelDeath(PlayerDeathEvent event) {
        Player loser = event.getEntity();
        ActiveDuel duel = activeDuels.get(loser.getUniqueId());
        if (duel == null) {
            return;
        }
        finishDuel(duel, loser.getUniqueId(), loser.getName());
    }

    @EventHandler
    public void onDuelQuit(PlayerQuitEvent event) {
        Player loser = event.getPlayer();
        ActiveDuel duel = activeDuels.get(loser.getUniqueId());
        if (duel != null) {
            finishDuel(duel, loser.getUniqueId(), loser.getName());
        }
    }

    private void finishDuel(ActiveDuel duel, UUID loserId, String loserName) {
        if (!activeDuels.remove(loserId, duel)) return;
        UUID winnerId = duel.opponentOf(loserId);
        activeDuels.remove(winnerId, duel);

        String winnerName = Bukkit.getOfflinePlayer(winnerId).getName();
        if (winnerName == null) {
            winnerName = "Winner";
        }
        double totalPrize = duel.bet() * 2.0;
        if (totalPrize > 0 && plugin.getEconomy() != null) {
            EconomyResponse response = plugin.getEconomy().depositPlayer(Bukkit.getOfflinePlayer(winnerId), totalPrize);
            if (!response.transactionSuccess()) {
                plugin.getLogger().severe("Could not pay duel winnings to " + winnerName + ".");
            }
        }

        String winMsg = configManager.getMessage("duels.won", "&6&lDUEL COMPLETED! &eWinner: %winner% &cLoser: %loser% &7Bet: $%bet%")
                .replace("%winner%", winnerName)
                .replace("%loser%", loserName)
                .replace("%bet%", String.valueOf(duel.bet()))
                .replace("%winnings%", String.valueOf(totalPrize));
        Bukkit.broadcastMessage(winMsg);
    }
}
