package com.ayush.blazecore.shop;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public final class ExpiringToolListener implements Listener {

    private final BlazeCorePlugin plugin;
    private final NamespacedKey expiryKey;

    public ExpiringToolListener(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.expiryKey = new NamespacedKey(plugin, "expiring_tool_until");
    }

    private void scrubExpiredItems(Player player) {
        if (player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        ItemStack[] contents = player.getInventory().getContents();
        boolean changed = false;

        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
                continue;
            }
            ItemMeta meta = item.getItemMeta();
            if (meta == null) {
                continue;
            }
            Long expireAt = meta.getPersistentDataContainer().get(expiryKey, PersistentDataType.LONG);
            if (expireAt != null && now >= expireAt) {
                contents[i] = null;
                changed = true;
                player.sendMessage(ConfigManager.color("&cYour expiring Shard tool (&f" + item.getType().name() + "&c) has expired!"));
            }
        }

        if (changed) {
            player.getInventory().setContents(contents);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        scrubExpiredItems(event.getPlayer());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        scrubExpiredItems(event.getPlayer());
    }
        }
      
