package com.ayush.blazecore.antialt;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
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
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public class SusCommand implements CommandExecutor, Listener {

    private final BlazeCorePlugin plugin;
    private final SuspicionManager suspicion;
    private final Map<UUID, Location> spectateReturn = new HashMap<>();
    private final Map<UUID, UUID> viewing = new HashMap<>();

    public SusCommand(BlazeCorePlugin plugin, SuspicionManager suspicion) {
        this.plugin = plugin;
        this.suspicion = suspicion;
    }

    private static final class SusHolder implements InventoryHolder {
        Inventory inventory;
        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private boolean isStaff(CommandSender sender) {
        return sender.hasPermission("blazecore.sus") || sender.isOp() || !(sender instanceof Player);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!isStaff(sender)) {
            sender.sendMessage(plugin.getConfigManager().getMessage("no-permission", "&cYou do not have permission."));
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Players only.");
            return true;
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("stop")) {
            stopSpectating(player);
            return true;
        }
        openMain(player);
        return true;
    }

    private void openMain(Player player) {
        SusHolder holder = new SusHolder();
        Inventory inventory = Bukkit.createInventory(holder, 54,
                ConfigManager.color("&8&lSUSPICIOUS PLAYERS"));
        holder.inventory = inventory;

        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < 54; slot++) {
            inventory.setItem(slot, filler);
        }

        List<SuspicionManager.Suspect> suspects = suspicion.topSuspects();
        int slot = 0;
        for (SuspicionManager.Suspect suspect : suspects) {
            if (slot >= 45) {
                break;
            }
            OfflinePlayer offline = Bukkit.getOfflinePlayer(suspect.uuid);
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            ItemMeta meta = head.getItemMeta();
            if (meta instanceof SkullMeta skullMeta) {
                skullMeta.setOwningPlayer(offline);
                skullMeta.setDisplayName(ConfigManager.color("&e" + suspect.name));
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7Suspicion score: &c" + suspect.score));
                lore.add(ConfigManager.color("&7Online: " + (offline.isOnline() ? "&aYes" : "&cNo")));
                lore.add(ConfigManager.color("&7Reasons:"));
                for (String reason : suspect.reasons) {
                    lore.add(ConfigManager.color("&8- &f" + reason));
                }
                lore.add("");
                lore.add(ConfigManager.color("&aClick to open actions."));
                skullMeta.setLore(lore);
                head.setItemMeta(skullMeta);
            }
            inventory.setItem(slot++, head);
        }

        inventory.setItem(49, item(Material.BOOK, "&e&lINFO", List.of(
                ConfigManager.color("&7Total suspicious players: &f" + suspects.size()),
                ConfigManager.color("&7Anti-alt links each UUID to its IP."),
                ConfigManager.color("&7A new account is flagged only when the"),
                ConfigManager.color("&7same IP has an old, used account."),
                ConfigManager.color("&7Click a head to act."))));

        player.openInventory(inventory);
    }

    private void openActions(Player staff, UUID targetUuid) {
        String name = Bukkit.getOfflinePlayer(targetUuid).getName();
        SusHolder holder = new SusHolder();
        Inventory inventory = Bukkit.createInventory(holder, 27,
                ConfigManager.color("&8SUS: " + (name == null ? "player" : name)));
        holder.inventory = inventory;
        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < 27; slot++) {
            inventory.setItem(slot, filler);
        }
        inventory.setItem(10, item(Material.ENDER_EYE, "&b&lSPECTATE", List.of(
                ConfigManager.color("&7Watch this player in spectator mode."))));
        inventory.setItem(11, item(Material.COMPASS, "&a&lTELEPORT", List.of(
                ConfigManager.color("&7Teleport to this player."))));
        inventory.setItem(12, item(Material.PAPER, "&e&lINFO", List.of(
                ConfigManager.color("&7Show the reasons in chat."))));
        inventory.setItem(14, item(Material.LIME_DYE, "&a&lCLEAR FLAGS", List.of(
                ConfigManager.color("&7Remove this player from the list."))));
        inventory.setItem(15, item(Material.ORANGE_DYE, "&6&lKICK", List.of(
                ConfigManager.color("&7Kick this player."))));
        inventory.setItem(16, item(Material.RED_DYE, "&c&lBAN 7 DAYS", List.of(
                ConfigManager.color("&7Ban this player for 7 days."))));
        inventory.setItem(22, item(Material.BARRIER, "&cBACK", List.of()));
        viewing.put(staff.getUniqueId(), targetUuid);
        staff.openInventory(inventory);
    }

    private ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            meta.setLore(lore);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof SusHolder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player staff)) {
            return;
        }
        String title = ChatColor.stripColor(event.getView().getTitle());
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) {
            return;
        }

        if (title.equals("SUSPICIOUS PLAYERS")) {
            if (clicked.getType() == Material.PLAYER_HEAD
                    && clicked.getItemMeta() instanceof SkullMeta skullMeta
                    && skullMeta.getOwningPlayer() != null) {
                openActions(staff, skullMeta.getOwningPlayer().getUniqueId());
            }
            return;
        }

        UUID targetUuid = viewing.get(staff.getUniqueId());
        if (targetUuid == null) {
            return;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayer(targetUuid);
        switch (clicked.getType()) {
            case ENDER_EYE -> {
                Player online = target.getPlayer();
                if (online == null) {
                    staff.sendMessage(ConfigManager.color("&cThat player is offline."));
                    return;
                }
                spectateReturn.put(staff.getUniqueId(), staff.getLocation());
                staff.setGameMode(GameMode.SPECTATOR);
                staff.teleport(online.getLocation());
                staff.sendMessage(ConfigManager.color("&aSpectating &e" + online.getName()
                        + "&a. Use &e/sus stop &ato leave."));
                staff.closeInventory();
            }
            case COMPASS -> {
                Player online = target.getPlayer();
                if (online == null) {
                    staff.sendMessage(ConfigManager.color("&cThat player is offline."));
                    return;
                }
                staff.teleport(online.getLocation());
                staff.closeInventory();
            }
            case PAPER -> {
                SuspicionManager.Suspect suspect = suspicion.get(targetUuid);
                if (suspect == null) {
                    staff.sendMessage(ConfigManager.color("&7No flags for this player."));
                    return;
                }
                staff.sendMessage(ConfigManager.color("&e" + suspect.name + " &7score &c" + suspect.score));
                for (String reason : suspect.reasons) {
                    staff.sendMessage(ConfigManager.color("&8- &f" + reason));
                }
            }
            case LIME_DYE -> {
                suspicion.clear(targetUuid);
                staff.sendMessage(ConfigManager.color("&aCleared flags for " + target.getName() + "."));
                openMain(staff);
            }
            case ORANGE_DYE -> {
                Player online = target.getPlayer();
                if (online != null) {
                    online.kick(net.kyori.adventure.text.Component.text(
                            ConfigManager.color("&cKicked by staff (suspicious activity).")));
                }
                staff.closeInventory();
            }
            case RED_DYE -> {
                if (target.getName() != null) {
                    Bukkit.getBanList(BanList.Type.NAME).addBan(target.getName(),
                            "Suspicious activity (anti-alt)", new Date(System.currentTimeMillis() + 7L * 86_400_000L),
                            "BLAZELIFESTEAL");
                    Player online = target.getPlayer();
                    if (online != null) {
                        online.kick(net.kyori.adventure.text.Component.text("Banned: suspicious activity"));
                    }
                }
                staff.sendMessage(ConfigManager.color("&cBanned " + target.getName() + " for 7 days."));
                staff.closeInventory();
            }
            case BARRIER -> openMain(staff);
            default -> {
            }
        }
    }

    private void stopSpectating(Player player) {
        Location back = spectateReturn.remove(player.getUniqueId());
        player.setGameMode(GameMode.SURVIVAL);
        if (back != null) {
            player.teleport(back);
        }
        player.sendMessage(ConfigManager.color("&aYou stopped spectating."));
    }
}
