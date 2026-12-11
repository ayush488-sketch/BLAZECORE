package com.ayush.blazecore.coinflip;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class CoinflipGui implements Listener {

    private static final int PAGE_SIZE = 45;
    private final BlazeCorePlugin plugin;
    private final CoinflipManager coinflipManager;
    private final Map<UUID, Map<Integer, UUID>> slotToBetId = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> currentPages = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> pendingBets = new ConcurrentHashMap<>();
    private final java.util.Set<UUID> awaitingAmount = ConcurrentHashMap.newKeySet();

    public CoinflipGui(BlazeCorePlugin plugin, CoinflipManager coinflipManager) {
        this.plugin = plugin;
        this.coinflipManager = coinflipManager;
    }

    private String mainTitle() {
        return ConfigManager.color(plugin.getConfig().getString("coinflip.gui-title", "&8&lCOINFLIP ARENA"));
    }

    private String confirmTitle() {
        return ConfigManager.color("&8&lCONFIRM COINFLIP");
    }

    private String rollingTitle() {
        return ConfigManager.color(plugin.getConfig().getString("coinflip.rolling-gui-title", "&6&lFLIPPING COIN..."));
    }

    public void openMainGui(Player player) {
        if (player == null) return;
        openMainGui(player, currentPages.getOrDefault(player.getUniqueId(), 0));
    }

    private void openMainGui(Player player, int requestedPage) {
        if (player == null) return;
        List<CoinflipManager.CoinflipBet> bets = coinflipManager.getActiveBets();
        int maxPage = Math.max(0, (bets.size() - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, maxPage));
        Inventory inv = Bukkit.createInventory(null, 54, mainTitle() + " &7(" + (page + 1) + "/" + (maxPage + 1) + ")");
        Map<Integer, UUID> pageSlots = new HashMap<>();
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, bets.size());

        for (int i = start; i < end; i++) {
            CoinflipManager.CoinflipBet bet = bets.get(i);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta rawMeta = head.getItemMeta();
            if (rawMeta instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(bet.creatorId()));
                meta.setDisplayName(ConfigManager.color("&e&l" + bet.creatorName()));
                meta.setLore(List.of(
                        ConfigManager.color("&7Bet: &6$" + bet.amount()),
                        ConfigManager.color("&7Win chance: &a50.0%"),
                        ConfigManager.color("&7Lose chance: &c50.0%"),
                        ConfigManager.color(bet.creatorId().equals(player.getUniqueId())
                                ? "&eClick to remove and refund your bet"
                                : "&aClick to accept this coinflip")));
                head.setItemMeta(meta);
            }
            int slot = i - start;
            inv.setItem(slot, head);
            pageSlots.put(slot, bet.id());
        }

        inv.setItem(45, button(Material.ARROW, "&ePrevious page"));
        inv.setItem(49, button(Material.EMERALD, "&a&lCreate coinflip", "&7Click, then type the bet amount in chat."));
        inv.setItem(53, button(Material.ARROW, "&aNext page"));
        slotToBetId.put(player.getUniqueId(), pageSlots);
        currentPages.put(player.getUniqueId(), page);
        player.openInventory(inv);
    }

    private ItemStack button(Material material, String name, String... loreLines) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            if (loreLines.length > 0) {
                List<String> lore = new ArrayList<>();
                for (String line : loreLines) lore.add(ConfigManager.color(line));
                meta.setLore(lore);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private void openConfirmation(Player player, CoinflipManager.CoinflipBet bet) {
        Inventory inv = Bukkit.createInventory(null, 27, confirmTitle());
        inv.setItem(11, button(Material.LIME_CONCRETE, "&a&lAccept", "&7Bet: &6$" + bet.amount()));
        inv.setItem(13, button(Material.PLAYER_HEAD, "&e" + bet.creatorName(), "&7Bet: &6$" + bet.amount(), "&7Win/Lose: &a50.0% &7/ &c50.0%"));
        inv.setItem(15, button(Material.RED_CONCRETE, "&c&lDeny", "&7Return to the coinflip list."));
        pendingBets.put(player.getUniqueId(), bet.id());
        player.openInventory(inv);
    }

    public void startRollingAnimation(Player challenger, CoinflipManager.CoinflipBet bet) {
        if (challenger == null || bet == null) return;
        Inventory rollInv = Bukkit.createInventory(null, 27, rollingTitle());
        challenger.openInventory(rollInv);
        int totalTicks = Math.max(20, plugin.getConfig().getInt("coinflip.roll-duration-ticks", 60));
        final int[] elapsed = {0};

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!challenger.isOnline()) {
                    cancel();
                    coinflipManager.refundMatch(bet, challenger);
                    return;
                }
                boolean toggle = (elapsed[0] / 5) % 2 == 0;
                rollInv.setItem(13, button(toggle ? Material.GOLD_BLOCK : Material.EMERALD_BLOCK,
                        toggle ? "&6&l" + bet.creatorName() : "&a&l" + challenger.getName()));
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
        if (!(event.getWhoClicked() instanceof Player player)) return;
        String title = event.getView().getTitle();
        if (title.startsWith(rollingTitle())) {
            event.setCancelled(true);
            return;
        }
        if (title.startsWith(mainTitle())) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot < 0 || slot >= 54) return;
            int page = currentPages.getOrDefault(player.getUniqueId(), 0);
            if (slot == 45) {
                openMainGui(player, page - 1);
            } else if (slot == 49) {
                awaitingAmount.add(player.getUniqueId());
                player.closeInventory();
                player.sendMessage(ConfigManager.color("&eType the coinflip bet amount in chat, or type &ccancel&e."));
            } else if (slot == 53) {
                openMainGui(player, page + 1);
            } else {
                UUID betId = slotToBetId.getOrDefault(player.getUniqueId(), Map.of()).get(slot);
                if (betId == null) return;
                CoinflipManager.CoinflipBet bet = coinflipManager.getActiveBets().stream()
                        .filter(candidate -> candidate.id().equals(betId)).findFirst().orElse(null);
                if (bet == null) {
                    openMainGui(player, page);
                } else if (bet.creatorId().equals(player.getUniqueId())) {
                    coinflipManager.removeBet(betId, player);
                    openMainGui(player, page);
                } else {
                    openConfirmation(player, bet);
                }
            }
            return;
        }
        if (title.equals(confirmTitle())) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot < 0 || slot >= 27) return;
            UUID betId = pendingBets.remove(player.getUniqueId());
            if (slot == 11 && betId != null) {
                CoinflipManager.CoinflipBet bet = coinflipManager.claimBetForMatch(betId, player);
                if (bet != null) startRollingAnimation(player, bet);
                else openMainGui(player);
            } else if (slot == 15) {
                openMainGui(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAmountChat(AsyncPlayerChatEvent event) {
        UUID playerId = event.getPlayer().getUniqueId();
        if (!awaitingAmount.remove(playerId)) return;
        event.setCancelled(true);
        String message = event.getMessage().trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayer(playerId);
            if (player == null) return;
            if (message.equalsIgnoreCase("cancel")) {
                player.sendMessage(ConfigManager.color("&eCoinflip creation cancelled."));
                return;
            }
            try {
                double amount = Double.parseDouble(message);
                if (!Double.isFinite(amount) || amount <= 0.0) throw new NumberFormatException();
                coinflipManager.createBet(player, amount);
            } catch (NumberFormatException ex) {
                player.sendMessage(ConfigManager.color("&cPlease enter a valid positive bet."));
            }
        });
    }
}
