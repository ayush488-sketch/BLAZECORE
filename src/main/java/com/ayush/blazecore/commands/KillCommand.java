package com.ayush.blazecore.commands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class KillCommand implements CommandExecutor, Listener {

    private final NamespacedKey selfKillKey;
    private final ConfigManager configManager;

    public KillCommand(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.selfKillKey = new NamespacedKey(plugin, "confirmed_self_kill");
        this.configManager = configManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
            return true;
        }
        String title = configManager.getMessage("kill.prompt", "&c&lDo you want to kill yourself?");
        KillHolder holder = new KillHolder();
        Inventory inventory = Bukkit.createInventory(holder, 27, title);
        holder.setInventory(inventory);
        ItemStack pane = namedItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, pane);
        }
        inventory.setItem(11, namedItem(Material.LIME_WOOL,
                configManager.getMessage("kill.yes", "&a&lYES")));
        inventory.setItem(15, namedItem(Material.RED_WOOL,
                configManager.getMessage("kill.no", "&c&lNO")));
        player.openInventory(inventory);
        return true;
    }

    private ItemStack namedItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onConfirmationClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder() instanceof KillHolder)) {
            return;
        }
        event.setCancelled(true);
        if (event.getRawSlot() == 11) {
            player.closeInventory();
            player.getPersistentDataContainer().set(selfKillKey, PersistentDataType.BYTE, (byte) 1);
            player.setHealth(0.0);
        } else if (event.getRawSlot() == 15) {
            player.closeInventory();
            player.sendMessage(configManager.getMessage("kill.cancelled", "%prefix%&aSelf-kill cancelled."));
        }
    }

    private static final class KillHolder implements InventoryHolder {
        private Inventory inventory;

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }
}
