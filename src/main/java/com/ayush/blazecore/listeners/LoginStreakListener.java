package com.ayush.blazecore.listeners;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Counts logins and broadcasts the login number to everyone. */
public final class LoginStreakListener implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;

    public LoginStreakListener(BlazeCorePlugin plugin, ConfigManager configManager,
                               PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataManager = dataManager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        int logins = dataManager.incrementLoginCount(player.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            String message = configManager.getMessage("login-streak",
                            "&8[&6&lBLAZESMP&8] &aWelcome back, &e%player%&a! It is your &6%logins%&a login.")
                    .replace("%player%", player.getName())
                    .replace("%logins%", String.valueOf(logins));
            Bukkit.broadcastMessage(message);
            plugin.requestSave();
        }, 20L);
    }
}
