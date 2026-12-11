package com.ayush.blazecore.listeners;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.projectiles.ProjectileSource;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CombatShardToolListener implements Listener {

    private final BlazeCorePlugin plugin;
    private final NamespacedKey expiryKey;
    private final Map<UUID, Long> combatExpiry = new ConcurrentHashMap<>();

    public CombatShardToolListener(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.expiryKey = new NamespacedKey(plugin, "expiring_tool_until");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        Player attacker = getPlayerAttacker(event.getDamager());
        if (attacker == null || !(event.getEntity() instanceof Player victim)) {
            return;
        }

        if (isCombatActive(attacker) || isCombatActive(victim)) {
            if (plugin.getConfig().getBoolean("combat.shard-tools-disabled", true)
                    && isShardTool(attacker.getInventory().getItemInMainHand())) {
                event.setCancelled(true);
                sendBlockedMessage(attacker);
                return;
            }
        }

        long expiry = System.currentTimeMillis() + Math.max(1L,
                plugin.getConfig().getLong("combat.combat-duration-seconds", 10L)) * 1000L;
        combatExpiry.put(attacker.getUniqueId(), expiry);
        combatExpiry.put(victim.getUniqueId(), expiry);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShardToolInteract(PlayerInteractEvent event) {
        if (!plugin.getConfig().getBoolean("combat.shard-tools-disabled", true)) {
            return;
        }
        if (event.getAction() == Action.PHYSICAL || !isCombatActive(event.getPlayer())) {
            return;
        }
        ItemStack item = event.getItem();
        if (isShardTool(item)) {
            event.setCancelled(true);
            sendBlockedMessage(event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShardToolBlockBreak(BlockBreakEvent event) {
        if (plugin.getConfig().getBoolean("combat.shard-tools-disabled", true)
                && isCombatActive(event.getPlayer())
                && isShardTool(event.getPlayer().getInventory().getItemInMainHand())) {
            event.setCancelled(true);
            sendBlockedMessage(event.getPlayer());
        }
    }

    private Player getPlayerAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) {
                return player;
            }
        }
        return null;
    }

    private boolean isCombatActive(Player player) {
        Long expiry = combatExpiry.get(player.getUniqueId());
        if (expiry == null) {
            return false;
        }
        if (System.currentTimeMillis() < expiry) {
            return true;
        }
        combatExpiry.remove(player.getUniqueId(), expiry);
        return false;
    }

    private boolean isShardTool(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(expiryKey, PersistentDataType.LONG);
    }

    private void sendBlockedMessage(Player player) {
        String message = plugin.getConfig().getString("combat.shard-tool-blocked-message",
                "%prefix%&cShard tools are disabled while you are in combat.");
        if (message != null && message.contains("%prefix%")) {
            ConfigManager manager = plugin.getConfigManager();
            player.sendMessage(manager != null
                    ? manager.getMessage("combat.shard-tool-blocked-message", message)
                    : ConfigManager.color(message.replace("%prefix%", "")));
        } else {
            player.sendMessage(ConfigManager.color(message));
        }
    }
}
