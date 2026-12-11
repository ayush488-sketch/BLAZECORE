package com.ayush.blazecore.listeners;

import com.ayush.blazecore.BlazeCorePlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerSessionListener implements Listener {

    private final BlazeCorePlugin plugin;

    public PlayerSessionListener(BlazeCorePlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (plugin != null) {
            plugin.saveAllData();
        }
    }
}
