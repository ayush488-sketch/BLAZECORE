package com.ayush.blazecore.enderchest;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class EnderChestManager implements Listener {

    private final BlazeCorePlugin plugin;
    private final File storageFile;
    private final FileConfiguration storageConfig;
    private final Map<UUID, Inventory> chests = new ConcurrentHashMap<>();

    public EnderChestManager(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.storageFile = new File(plugin.getDataFolder(), "enderchests.yml");
        if (!this.storageFile.exists()) {
            File parent = this.storageFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            try {
                this.storageFile.createNewFile();
            } catch (IOException ex) {
                plugin.getLogger().log(Level.SEVERE, "Could not create enderchests.yml", ex);
            }
        }
        this.storageConfig = YamlConfiguration.loadConfiguration(this.storageFile);
        loadAll();
    }

    public int getConfiguredSize() {
        int raw = plugin.getConfig().getInt("enderchest.slots", 54);
        if (raw == 9 || raw == 18 || raw == 27 || raw == 36 || raw == 45 || raw == 54) {
            return raw;
        }
        return 54;
    }

    public String getTitle() {
        return ConfigManager.color(plugin.getConfig().getString("enderchest.title", "&8&lEXPANDED ENDER CHEST"));
    }

    public Inventory getOrCreateEnderChest(Player player) {
        if (player == null) {
            return null;
        }
        int targetSize = getConfiguredSize();
        String title = getTitle();

        Inventory existing = chests.get(player.getUniqueId());
        if (existing != null && existing.getSize() == targetSize) {
            return existing;
        }

        Inventory newInv = Bukkit.createInventory(player, targetSize, title);
        if (existing != null) {
            ItemStack[] oldContents = existing.getContents();
            for (int i = 0; i < Math.min(oldContents.length, targetSize); i++) {
                newInv.setItem(i, oldContents[i]);
            }
        }
        chests.put(player.getUniqueId(), newInv);
        return newInv;
    }

    public void openEnderChest(Player player) {
        if (player == null) {
            return;
        }
        Inventory inv = getOrCreateEnderChest(player);
        if (inv != null) {
            player.openInventory(inv);
        }
    }

    public void loadAll() {
        if (storageConfig == null) {
            return;
        }
        for (String key : storageConfig.getKeys(false)) {
            try {
                UUID uuid = UUID.fromString(key);
                String encoded = storageConfig.getString(key);
                if (encoded == null || encoded.isBlank()) {
                    continue;
                }
                ItemStack[] items = decodeItems(encoded);
                if (items != null) {
                    int size = getConfiguredSize();
                    Inventory inv = Bukkit.createInventory(null, size, getTitle());
                    for (int i = 0; i < Math.min(items.length, size); i++) {
                        inv.setItem(i, items[i]);
                    }
                    chests.put(uuid, inv);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public void saveAll() {
        if (storageConfig == null || storageFile == null) {
            return;
        }
        for (Map.Entry<UUID, Inventory> entry : chests.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            String encoded = encodeItems(entry.getValue().getContents());
            if (encoded != null) {
                storageConfig.set(entry.getKey().toString(), encoded);
            }
        }
        try {
            storageConfig.save(storageFile);
        } catch (IOException ex) {
            plugin.getLogger().log(Level.SEVERE, "Could not save enderchests.yml", ex);
        }
    }

    private String encodeItems(ItemStack[] items) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             BukkitObjectOutputStream oos = new BukkitObjectOutputStream(baos)) {
            oos.writeInt(items.length);
            for (ItemStack item : items) {
                oos.writeObject(item);
            }
            oos.flush();
            return Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (IOException ex) {
            plugin.getLogger().log(Level.WARNING, "Failed encoding EnderChest contents", ex);
            return null;
        }
    }

    private ItemStack[] decodeItems(String base64) {
        try {
            byte[] data = Base64.getDecoder().decode(base64);
            try (ByteArrayInputStream bais = new ByteArrayInputStream(data);
                 BukkitObjectInputStream ois = new BukkitObjectInputStream(bais)) {
                int len = ois.readInt();
                ItemStack[] items = new ItemStack[Math.max(0, len)];
                for (int i = 0; i < items.length; i++) {
                    Object obj = ois.readObject();
                    if (obj instanceof ItemStack stack) {
                        items[i] = stack;
                    }
                }
                return items;
            }
        } catch (IOException | ClassNotFoundException ex) {
            plugin.getLogger().log(Level.WARNING, "Failed decoding EnderChest contents", ex);
            return null;
        }
    }

    @EventHandler
    public void onEnderChestClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (!plugin.getConfig().getBoolean("enderchest.enabled", true)) {
            return;
        }
        if (event.getClickedBlock() != null && event.getClickedBlock().getType() == org.bukkit.Material.ENDER_CHEST) {
            event.setCancelled(true);
            openEnderChest(event.getPlayer());
        }
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        Inventory inv = chests.get(player.getUniqueId());
        if (inv != null && event.getInventory().equals(inv)) {
            saveAll();
        }
    }
            }
              
