package com.ayush.blazecore.coinflip;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public final class CoinflipGui implements Listener {

    private final BlazeCorePlugin plugin;
    private final CoinflipManager coinflipManager;
    private final Map<Integer, UUID> slotToBetId = new HashMap<>();

    public CoinflipGui(BlazeCorePlugin plugin, CoinflipManager coinflipManager) {
        this.plugin = plugin;
        this.coinflipManager = coinflipManager;
    }

    public void openMainGui(Player player) {
        if (player == null) {
            return;
        }
        String title = ConfigManager.color(plugin.getConfig().getString("coinflip.gui-title", "&8&lCOINFLIP ARENA"));
        Inventory inv = Bukkit.createInventory(null, 54, title);
        slotToBetId.clear();

        List<CoinflipManager.CoinflipBet> bets = coinflipManager.getActiveBets();
        int maxSlots = 45;
        for (int i = 0; i < Math.min(bets.size(), maxSlots); i++) {
            CoinflipManager.CoinflipBet bet = bets.get(i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta rawMeta = head.getItemMeta();
            if (rawMeta instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(bet.creatorId()));
                meta.setDisplayName(ConfigManager.color("&e&l" + bet.creatorName()));
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7Bet Amount: &6$" + bet.amount()));
                lore.add(ConfigManager.color("&aClick to accept this coinflip!"));
                meta.setLore(lore);
                head.setItemMeta(meta);
            }
            inv.setItem(i, head);
            slotToBetId.put(i, bet.id());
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
            if (slot == 49) {
                openMainGui(player);
                return;
            }
            UUID betId = slotToBetId.get(slot);
            if (betId != null) {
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
                                                             
