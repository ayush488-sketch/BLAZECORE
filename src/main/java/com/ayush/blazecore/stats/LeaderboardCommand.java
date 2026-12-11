package com.ayush.blazecore.stats;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public final class LeaderboardCommand implements CommandExecutor, TabCompleter, Listener {

    private enum BoardType {
        MONEY, SHARDS, BOUNTY_CLAIMS, BOUNTY_DEATHS
    }

    private record Entry(UUID id, String name, double value) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager playerDataManager;

    public LeaderboardCommand(BlazeCorePlugin plugin, ConfigManager configManager,
                             PlayerDataManager playerDataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.playerDataManager = playerDataManager;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("bal") || name.equals("balance")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                return true;
            }
            Economy economy = plugin.getEconomy();
            if (economy == null) {
                player.sendMessage(message("leaderboards.no-economy", "%prefix%&cAn economy provider is not available."));
                return true;
            }
            player.sendMessage(message("leaderboards.balance", "&e%player%, you currently have &6$%amount%&e.")
                    .replace("%player%", player.getName())
                    .replace("%amount%", money(economy.getBalance(player))));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
            return true;
        }
        switch (name) {
            case "baltop" -> open(player, BoardType.MONEY, 0);
            case "shardstop" -> open(player, BoardType.SHARDS, 0);
            case "bounties" -> {
                if (args.length == 0 || !args[0].equalsIgnoreCase("leaderboard")) {
                    player.sendMessage(message("leaderboards.bounty-usage", "%prefix%&eUsage: /bounties leaderboard"));
                } else {
                    open(player, args.length > 1 && args[1].equalsIgnoreCase("deaths")
                            ? BoardType.BOUNTY_DEATHS : BoardType.BOUNTY_CLAIMS, 0);
                }
            }
            default -> player.sendMessage(configManager.getMessage("no-permission", "%prefix%&cYou do not have permission."));
        }
        return true;
    }

    private void open(Player viewer, BoardType type, int requestedPage) {
        if (type == BoardType.MONEY && plugin.getEconomy() == null) {
            viewer.sendMessage(message("leaderboards.no-economy", "%prefix%&cAn economy provider is not available."));
            return;
        }
        List<Entry> entries = sortedEntries(type);
        int pages = Math.max(1, (int) Math.ceil(entries.size() / 10.0));
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        BoardHolder holder = new BoardHolder(type, page);
        Inventory inventory = Bukkit.createInventory(holder, 54, title(type));
        holder.setInventory(inventory);
        for (int slot = 45; slot < 54; slot++) {
            inventory.setItem(slot, namedItem(Material.GRAY_STAINED_GLASS_PANE, " "));
        }

        int[] displaySlots = {10, 11, 12, 13, 14, 15, 16, 20, 21, 22};
        int start = page * 10;
        int end = Math.min(entries.size(), start + 10);
        for (int index = start; index < end; index++) {
            Entry entry = entries.get(index);
            int rank = index + 1;
            Material icon = rank == 1 ? Material.NETHER_STAR : rank == 2 ? Material.DIAMOND
                    : rank == 3 ? Material.EMERALD : Material.PLAYER_HEAD;
            ItemStack item = namedItem(icon, rankColor(rank) + "#" + rank + " &f" + entry.name());
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7" + valueLabel(type) + ": &e" + valueText(type, entry.value())));
                if (type == BoardType.BOUNTY_CLAIMS || type == BoardType.BOUNTY_DEATHS) {
                    lore.add(ConfigManager.color("&7Claims: &a" + playerDataManager.getBountyClaims(entry.id())));
                    lore.add(ConfigManager.color("&7Bounty deaths: &c" + playerDataManager.getBountyDeaths(entry.id())));
                    lore.add(ConfigManager.color("&7Money won: &6$" + money(playerDataManager.getBountyMoneyWon(entry.id()))));
                    lore.add(ConfigManager.color("&7Money lost: &c$" + money(playerDataManager.getBountyMoneyLost(entry.id()))));
                }
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inventory.setItem(displaySlots[index - start], item);
        }
        if (entries.isEmpty()) {
            inventory.setItem(22, namedItem(Material.BARRIER,
                    message("leaderboards.no-entries", "&7No leaderboard data yet.")));
        }

        int ownPosition = findPosition(entries, viewer.getUniqueId());
        inventory.setItem(4, namedItem(Material.BEACON, "&6&l" + boardName(type)));
        List<String> selfLore = new ArrayList<>();
        selfLore.add(ConfigManager.color("&7Position: &e" + (ownPosition == 0 ? "Unranked" : "#" + ownPosition)));
        if (type == BoardType.MONEY) {
            selfLore.add(ConfigManager.color("&7Your balance: &6$" + money(plugin.getEconomy().getBalance(viewer))));
        } else if (type == BoardType.SHARDS) {
            selfLore.add(ConfigManager.color("&7Your shards: &b" + playerDataManager.getShards(viewer.getUniqueId())));
        } else {
            selfLore.add(ConfigManager.color("&7Claims: &a" + playerDataManager.getBountyClaims(viewer.getUniqueId())));
            selfLore.add(ConfigManager.color("&7Bounty deaths: &c" + playerDataManager.getBountyDeaths(viewer.getUniqueId())));
            selfLore.add(ConfigManager.color("&7Money won: &6$" + money(playerDataManager.getBountyMoneyWon(viewer.getUniqueId()))));
            selfLore.add(ConfigManager.color("&7Money lost: &c$" + money(playerDataManager.getBountyMoneyLost(viewer.getUniqueId()))));
        }
        selfLore.add(ConfigManager.color("&7Page: &e" + (page + 1) + "&7/&e" + pages));
        ItemStack self = namedItem(Material.PLAYER_HEAD, "&e&lYour position");
        ItemMeta selfMeta = self.getItemMeta();
        if (selfMeta != null) {
            selfMeta.setLore(selfLore);
            self.setItemMeta(selfMeta);
        }
        inventory.setItem(49, self);
        if (page > 0) {
            inventory.setItem(45, namedItem(Material.ARROW, "&aPrevious page"));
        }
        if (page + 1 < pages) {
            inventory.setItem(53, namedItem(Material.ARROW, "&aNext page"));
        }
        if (type == BoardType.BOUNTY_CLAIMS || type == BoardType.BOUNTY_DEATHS) {
            inventory.setItem(47, namedItem(Material.GOLD_INGOT, "&6Top bounty claimed"));
            inventory.setItem(51, namedItem(Material.SKELETON_SKULL, "&cTop bounty deaths"));
        }
        viewer.openInventory(inventory);
    }

    private List<Entry> sortedEntries(BoardType type) {
        Set<UUID> ids = new HashSet<>(playerDataManager.getKnownPlayerIds());
        for (OfflinePlayer player : Bukkit.getOfflinePlayers()) {
            ids.add(player.getUniqueId());
        }
        List<Entry> entries = new ArrayList<>(ids.size());
        for (UUID id : ids) {
            String name = playerDataManager.getPlayerName(id);
            double value = switch (type) {
                case MONEY -> plugin.getEconomy().getBalance(Bukkit.getOfflinePlayer(id));
                case SHARDS -> playerDataManager.getShards(id);
                case BOUNTY_CLAIMS -> playerDataManager.getBountyClaims(id);
                case BOUNTY_DEATHS -> playerDataManager.getBountyDeaths(id);
            };
            if (Double.isFinite(value)) {
                entries.add(new Entry(id, name, value));
            }
        }
        entries.sort(Comparator.comparingDouble(Entry::value).reversed().thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
        return entries;
    }

    @EventHandler
    public void onBoardClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder() instanceof BoardHolder holder)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) {
            return;
        }
        if (slot == 45 && holder.page > 0) {
            open(player, holder.type, holder.page - 1);
        } else if (slot == 53) {
            open(player, holder.type, holder.page + 1);
        } else if (slot == 47 && holder.type == BoardType.BOUNTY_CLAIMS) {
            open(player, BoardType.BOUNTY_DEATHS, 0);
        } else if (slot == 51 && holder.type == BoardType.BOUNTY_DEATHS) {
            open(player, BoardType.BOUNTY_CLAIMS, 0);
        }
    }

    private int findPosition(List<Entry> entries, UUID id) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).id().equals(id)) {
                return i + 1;
            }
        }
        return 0;
    }

    private String title(BoardType type) {
        return ConfigManager.color("&8&lBLAZE &6&l" + boardName(type));
    }

    private String boardName(BoardType type) {
        return switch (type) {
            case MONEY -> "BALTOP";
            case SHARDS -> "SHARDS TOP";
            case BOUNTY_CLAIMS -> "TOP BOUNTY CLAIMS";
            case BOUNTY_DEATHS -> "TOP BOUNTY DEATHS";
        };
    }

    private String valueLabel(BoardType type) {
        return switch (type) {
            case MONEY -> "Balance";
            case SHARDS -> "Shards";
            case BOUNTY_CLAIMS -> "Bounty claims";
            case BOUNTY_DEATHS -> "Bounty deaths";
        };
    }

    private String valueText(BoardType type, double value) {
        return switch (type) {
            case MONEY -> "$" + money(value);
            case SHARDS -> NumberFormat.getIntegerInstance(Locale.US).format((long) value);
            case BOUNTY_CLAIMS, BOUNTY_DEATHS -> NumberFormat.getIntegerInstance(Locale.US).format((int) value);
        };
    }

    private String rankColor(int rank) {
        return switch (rank) {
            case 1 -> "&6&l";
            case 2 -> "&f&l";
            case 3 -> "&a&l";
            default -> "&e";
        };
    }

    private String money(double value) {
        return NumberFormat.getNumberInstance(Locale.US).format(value);
    }

    private String message(String path, String fallback) {
        return configManager.getMessage(path, fallback);
    }

    private ItemStack namedItem(Material material, String displayName) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(displayName));
            item.setItemMeta(meta);
        }
        return item;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("bounties")) {
            if (args.length == 1) {
                return List.of("leaderboard");
            }
            if (args.length == 2 && args[0].equalsIgnoreCase("leaderboard")) {
                return List.of("claims", "deaths");
            }
        }
        return List.of();
    }

    private static final class BoardHolder implements InventoryHolder {
        private final BoardType type;
        private final int page;
        private Inventory inventory;

        private BoardHolder(BoardType type, int page) {
            this.type = type;
            this.page = page;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }
}
