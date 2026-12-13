package com.ayush.blazecore.duels;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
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
            acceptDuel(player);
            return true;
        }
        if ("deny".equals(first)) {
            DuelInvite inv = pendingInvites.remove(player.getUniqueId());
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
            player.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found or offline.")
                    .replace("%player%", args[0]));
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

        long expireSec = Math.max(10L, plugin.getConfig().getLong("duels.request-expire-seconds", 60L));
        pendingInvites.put(target.getUniqueId(), new DuelInvite(player.getUniqueId(), target.getUniqueId(), bet, System.currentTimeMillis() + (expireSec * 1000L)));

        player.sendMessage(configManager.getMessage("duels.sent", "%prefix%&aDuel request sent to &e%target% &7(Bet: &6$%bet%&7)&a.")
                .replace("%target%", target.getName())
                .replace("%bet%", String.valueOf(bet)));
        target.sendMessage(configManager.getMessage("duels.received", "%prefix%&e%sender% &achallenged you to a 1v1 duel! Bet: &6$%bet%&a.")
                .replace("%sender%", player.getName())
                .replace("%bet%", String.valueOf(bet)));
        return true;
    }

    private void acceptDuel(Player target) {
        DuelInvite inv = pendingInvites.remove(target.getUniqueId());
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
            econ.withdrawPlayer(challenger, inv.bet());
            econ.withdrawPlayer(target, inv.bet());
        }

        ActiveDuel duel = new ActiveDuel(challenger.getUniqueId(), target.getUniqueId(), inv.bet());
        activeDuels.put(challenger.getUniqueId(), duel);
        activeDuels.put(target.getUniqueId(), duel);

        String startedMsg = configManager.getMessage("duels.accepted", "%prefix%&aDuel started between &e%p1% &aand &e%p2%&a!")
                .replace("%p1%", challenger.getName())
                .replace("%p2%", target.getName());
        challenger.sendMessage(startedMsg);
        target.sendMessage(startedMsg);
    }

    @EventHandler
    public void onDuelDeath(PlayerDeathEvent event) {
        Player loser = event.getEntity();
        ActiveDuel duel = activeDuels.remove(loser.getUniqueId());
        if (duel == null) {
            return;
        }
        UUID winnerId = duel.opponentOf(loser.getUniqueId());
        activeDuels.remove(winnerId);

        String winnerName = Bukkit.getOfflinePlayer(winnerId).getName();
        if (winnerName == null) {
            winnerName = "Winner";
        }
        double totalPrize = duel.bet() * 2.0;
        if (totalPrize > 0 && plugin.getEconomy() != null) {
            plugin.getEconomy().depositPlayer(Bukkit.getOfflinePlayer(winnerId), totalPrize);
        }

        String winMsg = configManager.getMessage("duels.won", "&6&lDUEL &8» &e%winner% &adefeated &c%loser% &aand won &6$%winnings%&a!")
                .replace("%winner%", winnerName)
                .replace("%loser%", loser.getName())
                .replace("%winnings%", String.valueOf(totalPrize));
        Bukkit.broadcastMessage(winMsg);
    }
}
