package com.ayush.blazecore.quests;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.inventory.ItemStack;

public final class QuestListener implements Listener {

    private final QuestManager questManager;

    public QuestListener(QuestManager questManager) {
        this.questManager = questManager;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player == null || event.getBlock() == null) {
            return;
        }
        questManager.handleProgress(player, QuestManager.QuestType.BLOCK_BREAK, event.getBlock().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        if (event.getEntity() == null) {
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer == null) {
            return;
        }
        if (event.getEntity() instanceof Player) {
            questManager.handleProgress(killer, QuestManager.QuestType.PLAYER_KILL, "ANY_PLAYER", 1);
        } else {
            questManager.handleProgress(killer, QuestManager.QuestType.MOB_KILL, event.getEntity().getType().name(), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        ItemStack result = event.getRecipe() != null ? event.getRecipe().getResult() : null;
        if (result == null || result.getType().isAir()) {
            return;
        }
        int amount = Math.max(1, result.getAmount());
        questManager.handleProgress(player, QuestManager.QuestType.CRAFT_ITEM, result.getType().name(), amount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH || event.getPlayer() == null) {
            return;
        }
        if (event.getCaught() instanceof org.bukkit.entity.Item itemEntity) {
            ItemStack stack = itemEntity.getItemStack();
            if (!stack.getType().isAir()) {
                questManager.handleProgress(event.getPlayer(), QuestManager.QuestType.FISH_ITEM, stack.getType().name(), Math.max(1, stack.getAmount()));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player) || event.getItem() == null) {
            return;
        }
        ItemStack stack = event.getItem().getItemStack();
        if (stack != null && !stack.getType().isAir()) {
            questManager.handleProgress(player, QuestManager.QuestType.ITEM_PICKUP, stack.getType().name(), stack.getAmount());
        }
    }
}
