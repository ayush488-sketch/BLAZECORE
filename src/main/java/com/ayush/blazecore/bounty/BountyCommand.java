package com.ayush.blazecore.bounty;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class BountyCommand implements CommandExecutor, TabCompleter, Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final BountyManager bountyManager;
    private final NamespacedKey selfKillKey;

    public BountyCommand(BlazeCorePlugin plugin, ConfigManager configManager, BountyManager bountyManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.bountyManager = bountyManager;
        this.selfKillKey = new NamespacedKey(plugin, "confirmed_self_kill");
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!plugin.getConfig().getBoolean("bounty.enabled", true)
                && (args.length == 0 || "add".equalsIgnoreCase(args[0]) || "remove".equalsIgnoreCase(args[0]))) {
            sender.sendMessage(ConfigManager.color("&cThe bounty system is disabled."));
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                return true;
            }
            openGui(player, 0);
            return true;
        }

        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "add" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                    return true;
                }
                if (args.length != 3) {
                    sender.sendMessage(configManager.getMessage("bounty.usage", "%prefix%&eUsage: /bounty [add <player> <amount>|remove <player>|reload|version]"));
                    return true;
                }
                Player target = Bukkit.getPlayerExact(args[1]);
                if (target == null) {
                    player.sendMessage(configManager.getMessage("player-not-found", "%prefix%&cPlayer '&f%player%&c' was not found or is offline.")
                            .replace("%player%", args[1]));
                    return true;
                }
                try {
                    double amount = Double.parseDouble(args[2]);
                    bountyManager.createBounty(player, target, amount);
                } catch (NumberFormatException exception) {
                    player.sendMessage(configManager.getMessage("invalid-number", "%prefix%&cPlease enter a valid positive number."));
                }
            }
            case "remove" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                    return true;
                }
                if (args.length != 2) {
                    sender.sendMessage(configManager.getMessage("bounty.usage", "%prefix%&eUsage: /bounty [add <player> <amount>|remove <player>|reload|version]"));
                    return true;
                }
                bountyManager.removeBounties(player, args[1]);
            }
            case "reload" -> {
                if (!requireAdmin(sender)) {
                    return true;
                }
                configManager.loadAll();
                bountyManager.reload();
                sender.sendMessage(configManager.getMessage("bounty.reload", "%prefix%&aBounty settings and data reloaded."));
            }
            case "version", "ver" -> {
                if (requireAdmin(sender)) {
                    sender.sendMessage(ConfigManager.color("&6BLAZECORE &ev" + plugin.getPluginMeta().getVersion()));
                }
            }
            default -> sender.sendMessage(configManager.getMessage("bounty.usage", "%prefix%&eUsage: /bounty [add <player> <amount>|remove <player>|reload|version]"));
        }
        return true;
    }

    private boolean requireAdmin(CommandSender sender) {
        if (sender.hasPermission("blazecore.bounty.admin") || sender.hasPermission("blazecore.admin")) {
            return true;
        }
        sender.sendMessage(configManager.getMessage("no-permission", "%prefix%&cYou do not have permission to use this command."));
        return false;
    }

    private void openGui(Player player, int requestedPage) {
        List<BountyManager.Bounty> bounties = bountyManager.getActiveBounties();
        int perPage = Math.max(1, Math.min(45, plugin.getConfig().getInt("bounty.gui-items-per-page", 45)));
        int pages = Math.max(1, (int) Math.ceil(bounties.size() / (double) perPage));
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        String title = ConfigManager.color(plugin.getConfig().getString("bounty.gui-title", "&8&lPLAYER BOUNTIES"));

        BountyHolder holder = new BountyHolder(page);
        Inventory inventory = Bukkit.createInventory(holder, 54, title);
        holder.setInventory(inventory);
        for (int slot = 45; slot < 54; slot++) {
            inventory.setItem(slot, namedItem(Material.GRAY_STAINED_GLASS_PANE, " "));
        }

        int start = page * perPage;
        int end = Math.min(bounties.size(), start + perPage);
        for (int index = start; index < end; index++) {
            BountyManager.Bounty bounty = bounties.get(index);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta rawMeta = head.getItemMeta();
            if (rawMeta instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(bounty.targetId()));
                meta.setDisplayName(ConfigManager.color("&c&l" + bounty.targetName()));
                String description = plugin.getConfig().getString("bounty.gui-description", "&7Defeat this player to claim their bounty.");
                meta.setLore(List.of(
                        ConfigManager.color("&7Bounty: &6$" + String.format(Locale.US, "%.2f", bounty.amount())),
                        ConfigManager.color("&7Placed by: &e" + bounty.creatorName()),
                        ConfigManager.color(description)
                ));
                head.setItemMeta(meta);
            }
            inventory.setItem(index - start, head);
        }
        if (bounties.isEmpty()) {
            inventory.setItem(22, namedItem(Material.BARRIER,
                    configManager.getMessage("bounty.gui-empty", "&7There are no active bounties.")));
        }
        if (page > 0) {
            inventory.setItem(45, namedItem(Material.ARROW, "&aPrevious page"));
        }
        if (page + 1 < pages) {
            inventory.setItem(53, namedItem(Material.ARROW, "&aNext page"));
        }
        inventory.setItem(49, namedItem(Material.PAPER,
                configManager.getMessage("bounty.gui-page", "&7Page &e%page%&7/&e%pages%")
                        .replace("%page%", String.valueOf(page + 1))
                        .replace("%pages%", String.valueOf(pages))));
        player.openInventory(inventory);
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

    @EventHandler
    public void onBountyGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder() instanceof BountyHolder holder)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot == 45 && holder.page > 0) {
            openGui(player, holder.page - 1);
        } else if (slot == 53) {
            openGui(player, holder.page + 1);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        if (event.getEntity().getPersistentDataContainer().has(selfKillKey, PersistentDataType.BYTE)) {
            event.getEntity().getPersistentDataContainer().remove(selfKillKey);
            return;
        }
        Player killer = event.getEntity().getKiller();
        if (killer != null) {
            bountyManager.claimForKill(event.getEntity(), killer);
        }
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("add", "remove", "reload", "version");
        }
        if (args.length == 2 && ("add".equalsIgnoreCase(args[0]) || "remove".equalsIgnoreCase(args[0]))) {
            List<String> names = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                names.add(player.getName());
            }
            return names;
        }
        return List.of();
    }

    private static final class BountyHolder implements InventoryHolder {
        private final int page;
        private Inventory inventory;

        private BountyHolder(int page) {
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
