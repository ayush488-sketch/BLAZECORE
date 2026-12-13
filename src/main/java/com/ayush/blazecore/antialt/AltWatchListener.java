package com.ayush.blazecore.antialt;

import com.ayush.blazecore.BlazeCorePlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Feeds the anti-alt system with join and kill events.
 * Repeated kills on the same victim look like alt farming, so they add
 * suspicion points that staff can see in /sus.
 */
public final class AltWatchListener implements Listener {

    private final BlazeCorePlugin plugin;
    private final SuspicionManager suspicion;
    private final Map<UUID, Map<UUID, Integer>> kills = new ConcurrentHashMap<>();

    public AltWatchListener(BlazeCorePlugin plugin, SuspicionManager suspicion) {
        this.plugin = plugin;
        this.suspicion = suspicion;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        suspicion.watchJoin(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.getUniqueId().equals(victim.getUniqueId())) {
            return;
        }
        Map<UUID, Integer> victims = kills.computeIfAbsent(killer.getUniqueId(),
                key -> new ConcurrentHashMap<>());
        int count = victims.merge(victim.getUniqueId(), 1, Integer::sum);
        if (count == 3) {
            suspicion.flag(killer, "killed " + victim.getName() + " " + count + " times");
        }
    }
}
