package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public final class LandsGui implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final LandsManager landsManager;
    private final PlayerDataManager dataManager;
    private final Map<UUID, String> selectedLand = new HashMap<>();
    private final Map<UUID, String> selectedRole = new HashMap<>();
    private LandsSubareaGui subareaGui;
    private LandsBankRentSellGui bankGui;

    public LandsGui(BlazeCorePlugin plugin, ConfigManager configManager, LandsManager landsManager, PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsManager = landsManager;
        this.dataManager = dataManager;
    }

    public void setExtraGuis(LandsSubareaGui subareaGui, LandsBankRentSellGui bankGui) {
        this.subareaGui = subareaGui;
        this.bankGui = bankGui;
    }

    public void openMainLandMenu(Player player, LandsManager.LandData land) {
        if (player == null || land == null) {
            return;
        }
        String rawTitle = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString("gui.main-title", "&8&lLAND &8» &6%land%")
                : "&8&lLAND &8» &6%land%";
        Inventory inv = Bukkit.createInventory(null, 27, ConfigManager.color(rawTitle.replace("%land%", land.getName())));

        inv.setItem(10, card(Material.OAK_SAPLING, "&a&lClaim Current Chunk", List.of("&7Claimed Chunks: &f" + land.getChunks().size(), "&eClick to claim chunk")));
        inv.setItem(11, card(Material.NAME_TAG, "&e&lRoles & Permissions", List.of("&7Configure OWNER, ADMIN, MEMBER, VISITOR flags", "&eClick to manage roles")));
        inv.setItem(12, card(Material.REDSTONE_TORCH, "&c&lNatural Flags", List.of("&7TNT, Fire, Mob Spawn, PVP & Enter/Leave", "&eClick to toggle natural flags")));
        inv.setItem(13, card(Material.PLAYER_HEAD, "&b&lTrusted Members", List.of("&7Members: &f" + land.getMemberRoles().size(), "&eClick to view members")));
        inv.setItem(14, card(Material.GOLD_INGOT, "&6&lLand Bank", List.of("&7Balance: &6$" + land.getBankBalance(), "&7Tax Rate: &e" + land.getTaxRate() + "%", "&eClick to deposit $1,000")));
        inv.setItem(15, card(Material.STRUCTURE_VOID, "&d&lSubareas", List.of("&7Subareas: &f" + land.getSubAreas().size(), "&eClick to view subareas")));
        inv.setItem(16, card(Material.NETHER_STAR, "&5&lTop Lands", List.of("&7View biggest & richest Lands", "&eClick to open Top Lands")));

        selectedLand.put(player.getUniqueId(), land.getName());
        player.openInventory(inv);
    }

    public void openRolesMenu(Player player, LandsManager.LandData land) {
        if (player == null || land == null) {
            return;
        }
        String rolesRaw = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString("gui.roles-title", "&8&lLAND ROLES &8» &6%land%")
                : "&8&lLAND ROLES &8» &6%land%";
        Inventory inv = Bukkit.createInventory(null, 27, ConfigManager.color(rolesRaw.replace("%land%", land.getName())));
        inv.setItem(10, card(Material.REDSTONE_BLOCK, "&c&lADMIN Role", List.of("&eClick to edit ADMIN flags")));
        inv.setItem(12, card(Material.EMERALD_BLOCK, "&a&lMEMBER Role", List.of("&eClick to edit MEMBER flags")));
        inv.setItem(14, card(Material.IRON_BLOCK, "&7&lVISITOR Role", List.of("&eClick to edit VISITOR flags")));
        inv.setItem(22, card(Material.BARRIER, "&cBack", List.of("&7Return to Land menu")));
        selectedLand.put(player.getUniqueId(), land.getName());
        player.openInventory(inv);
    }

    public void openRoleFlagsMenu(Player player, LandsManager.LandData land, String role) {
        if (player == null || land == null || role == null) {
            return;
        }
        String flagsRaw = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString("gui.role-flags-title", "&8&lROLE FLAGS &8» &e%role%")
                : "&8&lROLE FLAGS &8» &e%role%";
        Inventory inv = Bukkit.createInventory(null, 27, ConfigManager.color(flagsRaw.replace("%role%", role)));
        String[] flags = {"BLOCK_BREAK", "BLOCK_PLACE", "CONTAINER_OPEN", "INTERACT_DOOR", "ATTACK_MONSTER", "ATTACK_ANIMAL", "MANAGE_TRUST", "MANAGE_FLAGS", "MANAGE_BANK"};
        Map<String, Boolean> map = land.getRoleFlags().computeIfAbsent(role.toUpperCase(Locale.ROOT), k -> new HashMap<>());

        for (int i = 0; i < Math.min(flags.length, 18); i++) {
            String f = flags[i];
            boolean enabled = map.getOrDefault(f, false);
            inv.setItem(i, card(enabled ? Material.LIME_DYE : Material.GRAY_DYE, (enabled ? "&a" : "&c") + f,
                    List.of("&7Role: &e" + role, "&7Status: " + (enabled ? "&aALLOWED" : "&cDENIED"), "&eClick to toggle")));
        }
        inv.setItem(22, card(Material.BARRIER, "&cBack to Roles", List.of()));
        selectedLand.put(player.getUniqueId(), land.getName());
        selectedRole.put(player.getUniqueId(), role.toUpperCase(Locale.ROOT));
        player.openInventory(inv);
    }

    public void openNaturalFlagsMenu(Player player, LandsManager.LandData land) {
        if (player == null || land == null) {
            return;
        }
        String naturalRaw = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString("gui.natural-flags-title", "&8&lNATURAL FLAGS &8» &6%land%")
                : "&8&lNATURAL FLAGS &8» &6%land%";
        Inventory inv = Bukkit.createInventory(null, 27, ConfigManager.color(naturalRaw.replace("%land%", land.getName())));
        String[] flags = {"TNT_DAMAGE", "FIRE_SPREAD", "MONSTER_SPAWN", "ANIMAL_SPAWN", "ENTITY_GRIEF", "PISTON_FLOW", "WATER_FLOW", "ENTER_LEAVE_MESSAGES", "PVP"};
        for (int i = 0; i < Math.min(flags.length, 18); i++) {
            String f = flags[i];
            boolean enabled = land.getNaturalFlag(f, false);
            inv.setItem(i, card(enabled ? Material.LIME_CONCRETE : Material.RED_CONCRETE, (enabled ? "&a" : "&c") + f,
                    List.of("&7Status: " + (enabled ? "&aENABLED" : "&cDISABLED"), "&eClick to toggle")));
        }
        inv.setItem(22, card(Material.BARRIER, "&cBack", List.of()));
        selectedLand.put(player.getUniqueId(), land.getName());
        player.openInventory(inv);
    }

    public void openTopLandsMenu(Player player) {
        if (player == null) {
            return;
        }
        String topRaw = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString("gui.top-title", "&8&lTOP LANDS LEADERBOARD")
                : "&8&lTOP LANDS LEADERBOARD";
        Inventory inv = Bukkit.createInventory(null, 27, ConfigManager.color(topRaw));
        List<LandsManager.LandData> sorted = new ArrayList<>(landsManager.getAllLands());
        sorted.sort((a, b) -> Integer.compare(b.getChunks().size(), a.getChunks().size()));

        for (int i = 0; i < Math.min(sorted.size(), 18); i++) {
            LandsManager.LandData l = sorted.get(i);
            inv.setItem(i, card(Material.EMERALD, "&6#" + (i + 1) + " &e" + l.getName(), List.of(
                    "&7Owner: &f" + dataManager.getPlayerName(l.getOwnerId()),
                    "&7Chunks: &a" + l.getChunks().size(),
                    "&7Bank: &6$" + l.getBankBalance()
            )));
        }
        player.openInventory(inv);
    }

    private ItemStack card(Material mat, String name, List<String> lore) {
        ItemStack stack = new ItemStack(mat, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            List<String> colored = new ArrayList<>();
            for (String s : lore) {
                colored.add(ConfigManager.color(s));
            }
            meta.setLore(colored);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private String configuredTitle(String key, String fallback, String placeholder, String value) {
        String raw = configManager.getConfig("lands.yml") != null
                ? configManager.getConfig("lands.yml").getString(key, fallback)
                : fallback;
        if (placeholder != null && raw.contains(placeholder)) {
            raw = raw.replace(placeholder, value == null ? "" : value);
        }
        return ConfigManager.color(raw);
    }

    @EventHandler
    public void onLandsGuiClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String title = event.getView().getTitle();
        String landName = selectedLand.get(player.getUniqueId());
        LandsManager.LandData land = landName != null ? landsManager.getLandByName(landName) : null;

        if (title.startsWith(configuredTitle("gui.main-title", "&8&lLAND &8» &6%land%", "%land%", ""))) {
            event.setCancelled(true);
            if (land == null) {
                return;
            }
            int slot = event.getRawSlot();
            if (slot == 10) {
                landsManager.claimChunk(player, player.getLocation().getChunk(), land);
                openMainLandMenu(player, land);
            } else if (slot == 11) {
                openRolesMenu(player, land);
            } else if (slot == 12) {
                openNaturalFlagsMenu(player, land);
            } else if (slot == 13) {
                player.closeInventory();
                StringBuilder members = new StringBuilder();
                for (UUID memberId : land.getMemberRoles().keySet()) {
                    if (members.length() > 0) members.append("&7, &f");
                    members.append(dataManager.getPlayerName(memberId));
                }
                player.sendMessage(ConfigManager.color("&6Trusted Members in &e" + land.getName() + "&6: &f"
                        + (members.length() == 0 ? "none" : members.toString())));
            } else if (slot == 14) {
                if (bankGui != null) {
                    bankGui.openBankMenu(player, land);
                } else {
                    player.sendMessage(ConfigManager.color("&cLand bank is not available."));
                }
            } else if (slot == 15) {
                if (subareaGui != null) {
                    subareaGui.openSubareasMenu(player, land);
                } else {
                    player.closeInventory();
                    player.sendMessage(ConfigManager.color("&6Subareas in &e" + land.getName() + "&6: &f" + String.join(", ", land.getSubAreas().keySet())));
                }
            } else if (slot == 16) {
                openTopLandsMenu(player);
            }
            return;
        }

        if (title.startsWith(configuredTitle("gui.roles-title", "&8&lLAND ROLES &8» &6%land%", "%land%", "")) && land != null) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 10) openRoleFlagsMenu(player, land, "ADMIN");
            else if (slot == 12) openRoleFlagsMenu(player, land, "MEMBER");
            else if (slot == 14) openRoleFlagsMenu(player, land, "VISITOR");
            else if (slot == 22) openMainLandMenu(player, land);
            return;
        }

        String role = selectedRole.get(player.getUniqueId());
        if (title.startsWith(configuredTitle("gui.role-flags-title", "&8&lROLE FLAGS &8» &e%role%", "%role%", "")) && land != null && role != null) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 22) {
                openRolesMenu(player, land);
                return;
            }
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta() && clicked.getItemMeta() != null) {
                String cleanFlag = org.bukkit.ChatColor.stripColor(clicked.getItemMeta().getDisplayName());
                if (cleanFlag != null && !cleanFlag.isBlank()) {
                    Map<String, Boolean> map = land.getRoleFlags().computeIfAbsent(role, k -> new HashMap<>());
                    boolean next = !map.getOrDefault(cleanFlag, false);
                    map.put(cleanFlag, next);
                    landsManager.saveAll();
                    openRoleFlagsMenu(player, land, role);
                }
            }
            return;
        }

        if (title.startsWith(configuredTitle("gui.natural-flags-title", "&8&lNATURAL FLAGS &8» &6%land%", "%land%", "")) && land != null) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            if (slot == 22) {
                openMainLandMenu(player, land);
                return;
            }
            ItemStack clicked = event.getCurrentItem();
            if (clicked != null && clicked.hasItemMeta() && clicked.getItemMeta() != null) {
                String cleanFlag = org.bukkit.ChatColor.stripColor(clicked.getItemMeta().getDisplayName());
                if (cleanFlag != null && !cleanFlag.isBlank()) {
                    boolean next = !land.getNaturalFlag(cleanFlag, false);
                    land.getNaturalFlags().put(cleanFlag, next);
                    landsManager.saveAll();
                    openNaturalFlagsMenu(player, land);
                }
            }
            return;
        }

        if (title.equals(configuredTitle("gui.top-title", "&8&lTOP LANDS LEADERBOARD", null, null))) {
            event.setCancelled(true);
        }
    }
          }
          
