package com.ayush.blazecore.coinflip;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.List;
import java.util.UUID;

public final class CoinflipGui implements Listener {

    private final BlazeCorePlugin plugin;
    private final CoinflipManager coinflipManager;
    private final NamespacedKey betIdKey;

    public CoinflipGui(BlazeCorePlugin plugin, CoinflipManager coinflipManager) {
        this.plugin = plugin;
        this.coinflipManager = coinflipManager;
        this.betIdKey = new NamespacedKey(plugin, "coinflip_bet_id");
    }

    public void openMainGui(Player player) {
        if (player == null) {
            return;
        }
        String title = ConfigManager.color(plugin.getConfig().getString("coinflip.gui-title", "&8&lCOINFLIP ARENA"));
        Inventory inv = Bukkit.createInventory(null, 54, title);

        List<CoinflipManager.CoinflipBet> bets = coinflipManager.getActiveBets();
        int maxSlots = 45;
        for (int i = 0; i < Math.min(bets.size(), maxSlots); i++) {
            CoinflipManager.CoinflipBet bet = bets.get(i);
            ItemStack diamond = new ItemStack(Material.DIAMOND);
            ItemMeta meta = diamond.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ConfigManager.color("&b&l" + bet.creatorName() + "'s Coinflip"));
                String description = plugin.getConfig().getString("coinflip.gui-description", "&7Click to accept this coinflip!");
                meta.setLore(List.of(
                        ConfigManager.color("&7Bet Amount: &6$" + bet.amount()),
                        ConfigManager.color("&7Created by: &e" + bet.creatorName()),
                        ConfigManager.color(description)
                ));
                meta.getPersistentDataContainer().set(betIdKey, PersistentDataType.STRING, bet.id().toString());
                diamond.setItemMeta(meta);
            }
            inv.setItem(i, diamond);
        }

        ItemStack refresh = new ItemStack(Material.SUNFLOWER);
        ItemMeta rMeta = refresh.getItemMeta();
        if (rMeta != null) {
            rMeta.setDisplayName(ConfigManager.color("&e&lRefresh Coinflips"));
            refresh.setItemMeta(rMeta);
        }
        inv.setItem(49, refresh);

        player.openInventory(inv);
    }

    public void startRollingAnimation(Player challenger, CoinflipManager.CoinflipBet bet) {
        if (challenger == null || bet == null) {
            return;
        }
        String rollTitle = ConfigManager.color(plugin.getConfig().getString("coinflip.rolling-gui-title", "&6&lFLIPPING COIN..."));
        Inventory rollInv = Bukkit.createInventory(null, 27, rollTitle);
        challenger.openInventory(rollInv);

        int totalTicks = Math.max(20, plugin.getConfig().getInt("coinflip.roll-duration-ticks", 60));
        final int[] elapsed = {0};

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!challenger.isOnline()) {
                    cancel();
                    return;
                }
                boolean toggle = (elapsed[0] / 5) % 2 == 0;
                ItemStack indicator = new ItemStack(toggle ? Material.GOLD_BLOCK : Material.EMERALD_BLOCK);
                ItemMeta meta = indicator.getItemMeta();
                if (meta != null) {
                    meta.setDisplayName(ConfigManager.color(toggle ? "&6&l" + bet.creatorName() : "&a&l" + challenger.getName()));
                    indicator.setItemMeta(meta);
                }
                rollInv.setItem(13, indicator);

                elapsed[0] += 5;
                if (elapsed[0] >= totalTicks) {
                    cancel();
                    challenger.closeInventory();
                    coinflipManager.resolveMatch(bet, challenger);
                }
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String mainTitle = ConfigManager.color(plugin.getConfig().getString("coinflip.gui-title", "&8&lCOINFLIP ARENA"));
        String rollTitle = ConfigManager.color(plugin.getConfig().getString("coinflip.rolling-gui-title", "&6&lFLIPPING COIN..."));
        String title = event.getView().getTitle();

        if (title.equals(rollTitle)) {
            event.setCancelled(true);
            return;
        }

        if (title.equals(mainTitle)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) {
                return;
            }
            if (slot == 49) {
                openMainGui(player);
                return;
            }
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta() && clicked.getItemMeta() != null) {
                String betIdValue = clicked.getItemMeta().getPersistentDataContainer().get(betIdKey, PersistentDataType.STRING);
                UUID betId = null;
                if (betIdValue != null) {
                    try {
                        betId = UUID.fromString(betIdValue);
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                if (betId == null) {
                    return;
                }
                CoinflipManager.CoinflipBet claimed = coinflipManager.claimBetForMatch(betId, player);
                if (claimed != null) {
                    startRollingAnimation(player, claimed);
                } else {
                    openMainGui(player);
                }
            }
        }
    }
              }
                                                             
