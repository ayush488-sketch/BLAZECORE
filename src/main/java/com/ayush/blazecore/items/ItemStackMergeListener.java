package com.ayush.blazecore.items;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class ItemStackMergeListener implements Listener {

    private record ChunkKey(UUID worldId, int x, int z) {
        private static ChunkKey of(Chunk chunk) {
            return new ChunkKey(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
        }
    }

    private record ItemKey(Material material, ItemMeta meta) {
        private static ItemKey of(ItemStack stack) {
            return new ItemKey(stack.getType(), stack.hasItemMeta() ? stack.getItemMeta() : null);
        }
    }

    private final BlazeCorePlugin plugin;
    private final NamespacedKey displayKey;
    private final Map<ChunkKey, Map<ItemKey, LinkedHashSet<Item>>> itemsByChunk = new HashMap<>();
    private final Map<ChunkKey, Set<Item>> pendingByChunk = new HashMap<>();
    private BukkitTask pendingMergeTask;

    public ItemStackMergeListener(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.displayKey = new NamespacedKey(plugin, "item_stack_display");
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        if (enabled()) {
            indexChunk(event.getChunk());
        }
    }

    @EventHandler
    public void onChunkUnload(ChunkUnloadEvent event) {
        ChunkKey key = ChunkKey.of(event.getChunk());
        Map<ItemKey, LinkedHashSet<Item>> removed = itemsByChunk.remove(key);
        pendingByChunk.remove(key);
        if (removed != null) {
            for (Set<Item> group : removed.values()) {
                for (Item item : group) {
                    clearDisplay(item);
                }
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (!enabled()) {
            return;
        }
        Item item = event.getEntity();
        ChunkKey key = ChunkKey.of(item.getLocation().getChunk());
        Map<ItemKey, LinkedHashSet<Item>> index = indexChunk(item.getLocation().getChunk());
        addToIndex(index, item);
        pendingByChunk.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(item);
        if (pendingMergeTask == null) {
            pendingMergeTask = Bukkit.getScheduler().runTask(
                    plugin,
                    this::mergePendingItems);
        }
    }

    private void reindexAfterPickup(Item item) {
        removeFromIndex(item);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (item.isValid() && !item.isDead()) {
                addToIndex(indexChunk(item.getLocation().getChunk()), item);
                updateDisplay(item);
            }
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onItemDespawn(ItemDespawnEvent event) {
        removeFromIndex(event.getEntity());
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryPickup(InventoryPickupItemEvent event) {
        reindexAfterPickup(event.getItem());
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityPickup(EntityPickupItemEvent event) {
        reindexAfterPickup(event.getItem());
    }

    @EventHandler(ignoreCancelled = true)
    public void onNativeMerge(ItemMergeEvent event) {
        Item source = event.getEntity();
        Item target = event.getTarget();
        ChunkKey sourceKey = ChunkKey.of(source.getLocation().getChunk());
        ChunkKey targetKey = ChunkKey.of(target.getLocation().getChunk());
        if (!sourceKey.equals(targetKey)) {
            removeFromIndex(source);
            return;
        }
        Bukkit.getScheduler().runTask(
                plugin,
                () -> {
                    if (source.isValid() && !source.isDead()) {
                        addToIndex(indexChunk(source.getLocation().getChunk()), source);
                    } else {
                        removeFromIndex(source);
                    }
                    Map<ItemKey, LinkedHashSet<Item>> index = indexChunk(target.getLocation().getChunk());
                    addToIndex(index, target);
                    updateDisplay(target);
                });
    }

    private Map<ItemKey, LinkedHashSet<Item>> indexChunk(Chunk chunk) {
        ChunkKey key = ChunkKey.of(chunk);
        Map<ItemKey, LinkedHashSet<Item>> existing = itemsByChunk.get(key);
        if (existing != null) {
            return existing;
        }
        Map<ItemKey, LinkedHashSet<Item>> index = new HashMap<>();
        itemsByChunk.put(key, index);
        for (org.bukkit.entity.Entity entity : chunk.getEntities()) {
            if (entity instanceof Item item) {
                addToIndex(index, item);
                updateDisplay(item);
            }
        }
        return index;
    }

    private void addToIndex(Map<ItemKey, LinkedHashSet<Item>> index, Item item) {
        if (item.isValid() && !item.isDead()) {
            index.computeIfAbsent(ItemKey.of(item.getItemStack()), ignored -> new LinkedHashSet<>()).add(item);
        }
    }

    private void removeFromIndex(Item item) {
        ChunkKey key = ChunkKey.of(item.getLocation().getChunk());
        Map<ItemKey, LinkedHashSet<Item>> index = itemsByChunk.get(key);
        if (index == null) {
            clearDisplay(item);
            return;
        }
        Iterator<Map.Entry<ItemKey, LinkedHashSet<Item>>> groups = index.entrySet().iterator();
        while (groups.hasNext()) {
            Map.Entry<ItemKey, LinkedHashSet<Item>> entry = groups.next();
            entry.getValue().remove(item);
            if (entry.getValue().isEmpty()) {
                groups.remove();
            }
        }
        clearDisplay(item);
    }

    private void mergePendingItems() {
        pendingMergeTask = null;
        Map<ChunkKey, Set<Item>> pending = new HashMap<>(pendingByChunk);
        pendingByChunk.clear();
        for (Map.Entry<ChunkKey, Set<Item>> chunkEntry : pending.entrySet()) {
            Map<ItemKey, LinkedHashSet<Item>> index = itemsByChunk.get(chunkEntry.getKey());
            if (index == null) {
                continue;
            }
            for (Item source : chunkEntry.getValue()) {
                if (!source.isValid() || source.isDead()) {
                    removeFromIndex(source);
                    continue;
                }
                mergeIntoChunk(index, source);
            }
        }
    }

    private void mergeIntoChunk(Map<ItemKey, LinkedHashSet<Item>> index, Item source) {
        ItemKey key = ItemKey.of(source.getItemStack());
        LinkedHashSet<Item> group = index.get(key);
        if (group == null) {
            addToIndex(index, source);
            updateDisplay(source);
            return;
        }

        for (Item target : new ArrayList<>(group)) {
            if (target.equals(source) || !target.isValid() || target.isDead()) {
                continue;
            }
            ItemStack targetStack = target.getItemStack();
            ItemStack sourceStack = source.getItemStack();
            if (!targetStack.isSimilar(sourceStack)) {
                continue;
            }
            int space = targetStack.getMaxStackSize() - targetStack.getAmount();
            if (space <= 0) {
                continue;
            }
            int moved = Math.min(space, sourceStack.getAmount());
            targetStack.setAmount(targetStack.getAmount() + moved);
            target.setItemStack(targetStack);
            sourceStack.setAmount(sourceStack.getAmount() - moved);
            updateDisplay(target);
            if (sourceStack.getAmount() <= 0) {
                removeFromIndex(source);
                source.remove();
                return;
            }
            source.setItemStack(sourceStack);
        }
        updateDisplay(source);
    }

    private void updateDisplay(Item item) {
        if (!item.isValid() || item.isDead()) {
            return;
        }
        int amount = item.getItemStack().getAmount();
        if (amount <= 1) {
            clearDisplay(item);
            return;
        }
        if (item.getCustomName() != null
                && !item.getPersistentDataContainer().has(displayKey, PersistentDataType.BYTE)) {
            return;
        }
        String materialName = item.getItemStack().getType().name().toLowerCase(java.util.Locale.ROOT).replace('_', ' ');
        item.setCustomName(ConfigManager.color("&e" + amount + "x &f" + materialName));
        item.setCustomNameVisible(true);
        item.getPersistentDataContainer().set(displayKey, PersistentDataType.BYTE, (byte) 1);
    }

    private boolean enabled() {
        return plugin.getConfig().getBoolean("item-stacking.enabled", true);
    }

    private void clearDisplay(Item item) {
        if (item.getPersistentDataContainer().has(displayKey, PersistentDataType.BYTE)) {
            item.setCustomName(null);
            item.setCustomNameVisible(false);
            item.getPersistentDataContainer().remove(displayKey);
        }
    }
}
