package com.ayush.blazecore.warps;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitRunnable;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Warp menu, warp teleports and operator warp setting. */
public final class WarpsManager implements Listener, CommandExecutor {

    private record Warp(String id, int slot, Material material, String name,
                        List<String> description, Location location) {
    }

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final File file;
    private final Map<String, Warp> warps = new LinkedHashMap<>();
    private FileConfiguration config;

    public WarpsManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.file = new File(plugin.getDataFolder(), "warps.yml");
        load();
    }

    public void reload() {
        load();
    }

    private void load() {
        if (!file.exists()) {
            plugin.saveResource("warps.yml", false);
        }
        config = YamlConfiguration.loadConfiguration(file);
        warps.clear();
        ConfigurationSection section = config.getConfigurationSection("warps");
        if (section == null) {
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection warpSection = section.getConfigurationSection(id);
            if (warpSection == null) {
                continue;
            }
            Material material = Material.matchMaterial(
                    warpSection.getString("material", "CHEST").toUpperCase(Locale.ROOT));
            if (material == null || material.isAir()) {
                material = Material.CHEST;
            }
            warps.put(id.toLowerCase(Locale.ROOT), new Warp(
                    id.toLowerCase(Locale.ROOT),
                    Math.max(0, warpSection.getInt("slot", 13)),
                    material,
                    warpSection.getString("name", id.toUpperCase(Locale.ROOT)),
                    warpSection.getStringList("description"),
                    readLocation(warpSection.getString("location", ""))));
        }
    }

    private Location readLocation(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String[] parts = value.split(",");
        if (parts.length < 4) {
            return null;
        }
        try {
            World world = Bukkit.getWorld(parts[0].trim());
            if (world == null) {
                return null;
            }
            double x = Double.parseDouble(parts[1].trim());
            double y = Double.parseDouble(parts[2].trim());
            double z = Double.parseDouble(parts[3].trim());
            float yaw = parts.length > 4 ? Float.parseFloat(parts[4].trim()) : 0f;
            float pitch = parts.length > 5 ? Float.parseFloat(parts[5].trim()) : 0f;
            return new Location(world, x, y, z, yaw, pitch);
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String writeLocation(Location location) {
        return location.getWorld().getName() + "," + location.getX() + "," + location.getY()
                + "," + location.getZ() + "," + location.getYaw() + "," + location.getPitch();
    }

    private void saveAll() {
        for (Warp warp : warps.values()) {
            String base = "warps." + warp.id() + ".";
            config.set(base + "slot", warp.slot());
            config.set(base + "material", warp.material().name());
            config.set(base + "name", warp.name());
            config.set(base + "description", warp.description());
            config.set(base + "location", warp.location() == null ? "" : writeLocation(warp.location()));
        }
        try {
            config.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save warps.yml: " + exception.getMessage());
        }
    }

    private int rows() {
        return Math.min(6, Math.max(1, config.getInt("gui.rows", 3)));
    }

    private String guiTitle() {
        return ConfigManager.color(config.getString("gui.title", "&8&lWARPS"));
    }

    public void openGui(Player player) {
        int size = rows() * 9;
        WarpHolder holder = new WarpHolder();
        Inventory inventory = Bukkit.createInventory(holder, size, guiTitle());
        holder.inventory = inventory;

        Material fillerMaterial = Material.matchMaterial(
                config.getString("gui.filler.material", "GRAY_STAINED_GLASS_PANE"));
        if (fillerMaterial == null) {
            fillerMaterial = Material.GRAY_STAINED_GLASS_PANE;
        }
        ItemStack filler = namedItem(fillerMaterial, config.getString("gui.filler.name", "&8"),
                new ArrayList<>());
        for (int slot = 0; slot < size; slot++) {
            inventory.setItem(slot, filler);
        }

        ConfigurationSection decorations = config.getConfigurationSection("gui.decorations");
        if (decorations != null) {
            for (String key : decorations.getKeys(false)) {
                try {
                    int slot = Integer.parseInt(key);
                    Material material = Material.matchMaterial(
                            String.valueOf(decorations.getString(key)).toUpperCase(Locale.ROOT));
                    if (material != null && slot >= 0 && slot < size) {
                        inventory.setItem(slot, namedItem(material, "&8", new ArrayList<>()));
                    }
                } catch (NumberFormatException ignored) {
                }
            }
        }

        String teleportLore = config.getString("gui.teleport-lore", "&eClick to teleport!");
        String setLore = config.getString("gui.set-lore", "&aLeft click to set this warp here");
        String opTeleportLore = config.getString("gui.op-teleport-lore", "&eRight click to teleport");
        for (Warp warp : warps.values()) {
            if (warp.slot() >= size) {
                continue;
            }
            List<String> lore = new ArrayList<>(warp.description());
            lore.add("");
            lore.add(teleportLore);
            if (player.isOp()) {
                lore.add(setLore);
                lore.add(opTeleportLore);
            }
            inventory.setItem(warp.slot(), namedItem(warp.material(), warp.name(), lore));
            holder.slots.put(warp.slot(), warp.id());
        }
        player.openInventory(inventory);
    }

    private ItemStack namedItem(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            List<String> coloured = new ArrayList<>();
            for (String line : lore) {
                coloured.add(ConfigManager.color(line));
            }
            meta.setLore(coloured);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof WarpHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getInventory().getSize()) {
            return;
        }
        String id = holder.slots.get(slot);
        if (id == null) {
            return;
        }
        Warp warp = warps.get(id);
        if (warp == null) {
            return;
        }
        if (player.isOp() && event.getClick() == ClickType.LEFT) {
            setLocation(player, warp);
        } else {
            teleport(player, warp);
        }
    }

    private void setLocation(Player player, Warp warp) {
        Location standing = player.getLocation();
        Location target = new Location(standing.getWorld(),
                standing.getBlockX() + 0.5,
                standing.getBlockY(),
                standing.getBlockZ() + 0.5,
                standing.getYaw(), standing.getPitch());
        Warp updated = new Warp(warp.id(), warp.slot(), warp.material(), warp.name(),
                warp.description(), target);
        warps.put(warp.id(), updated);
        saveAll();
        player.closeInventory();
        player.sendMessage(configManager.getMessage("warps.set",
                        "%prefix%&a&lWARP %warp% HAS BEEN SUCCESSFULLY SET IN YOUR POSITION!")
                .replace("%warp%", warp.id().toUpperCase(Locale.ROOT)));
    }

    private void teleport(Player player, Warp warp) {
        Location location = warp.location();
        if (location == null || location.getWorld() == null) {
            player.sendMessage(configManager.getMessage("warps.no-location",
                    "%prefix%&cThis warp has no location yet. An operator must set it."));
            return;
        }
        player.closeInventory();
        player.sendMessage(configManager.getMessage("warps.teleporting",
                        "%prefix%&eTeleporting to &6%warp% &ein 3 seconds...")
                .replace("%warp%", warp.id().toUpperCase(Locale.ROOT)));
        new BukkitRunnable() {
            private int seconds = 3;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    cancel();
                    return;
                }
                if (seconds > 0) {
                    player.sendActionBar(Component.text(ConfigManager.color(
                            "&eTeleporting in &6" + seconds + "&e...")));
                    seconds--;
                    return;
                }
                player.teleport(location);
                player.sendMessage(configManager.getMessage("warps.teleported",
                                "%prefix%&aYou arrived at &6%warp%&a.")
                        .replace("%warp%", warp.id().toUpperCase(Locale.ROOT)));
                cancel();
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only",
                    "%prefix%&cOnly players can execute this command."));
            return true;
        }
        if (command.getName().equalsIgnoreCase("warps") || args.length == 0) {
            openGui(player);
            return true;
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "create" -> createWarp(player, args);
            case "delete", "remove" -> deleteWarp(player, args);
            case "list" -> listWarps(player);
            case "set" -> {
                if (args.length < 2) {
                    player.sendMessage(configManager.getMessage("warps.usage",
                            "%prefix%&eUsage: /warp <name> | /warp create <name> <slot> <description>"));
                    return true;
                }
                Warp warp = warps.get(args[1].toLowerCase(Locale.ROOT));
                if (warp == null) {
                    player.sendMessage(notFound(args[1]));
                    return true;
                }
                if (!player.isOp()) {
                    player.sendMessage(configManager.getMessage("operator-only",
                            "%prefix%&c&lYOU MUST BE A SERVER OPERATOR TO USE THAT COMMAND!"));
                    return true;
                }
                setLocation(player, warp);
            }
            default -> {
                Warp warp = warps.get(action);
                if (warp == null) {
                    player.sendMessage(notFound(args[0]));
                    return true;
                }
                teleport(player, warp);
            }
        }
        return true;
    }

    private void createWarp(Player player, String[] args) {
        if (!player.isOp()) {
            player.sendMessage(configManager.getMessage("operator-only",
                    "%prefix%&c&lYOU MUST BE A SERVER OPERATOR TO USE THAT COMMAND!"));
            return;
        }
        if (args.length < 3) {
            player.sendMessage(configManager.getMessage("warps.create-usage",
                    "%prefix%&eUsage: /warp create <name> <slot> <description>"));
            return;
        }
        String id = args[1].toLowerCase(Locale.ROOT);
        if (!id.matches("[a-z0-9_-]{1,24}")) {
            player.sendMessage(configManager.getMessage("warps.invalid-name",
                    "%prefix%&cUse only letters, numbers, _ and - in a warp name."));
            return;
        }
        if (warps.containsKey(id)) {
            player.sendMessage(configManager.getMessage("warps.exists",
                    "%prefix%&cThat warp already exists."));
            return;
        }
        int slot;
        try {
            slot = Integer.parseInt(args[2]);
        } catch (NumberFormatException exception) {
            player.sendMessage(configManager.getMessage("warps.invalid-slot",
                    "%prefix%&cEnter a valid slot number."));
            return;
        }
        int maxSlot = rows() * 9 - 1;
        if (slot < 0 || slot > maxSlot) {
            player.sendMessage(configManager.getMessage("warps.invalid-slot",
                            "%prefix%&cThe slot must be between 0 and %max%.")
                    .replace("%max%", String.valueOf(maxSlot)));
            return;
        }
        StringBuilder description = new StringBuilder();
        for (int i = 3; i < args.length; i++) {
            if (i > 3) {
                description.append(' ');
            }
            description.append(args[i]);
        }
        List<String> lore = new ArrayList<>();
        lore.add("&7" + description);
        Warp warp = new Warp(id, slot, Material.CHEST, "&6&l" + id.toUpperCase(Locale.ROOT),
                lore, null);
        warps.put(id, warp);
        saveAll();
        player.sendMessage(configManager.getMessage("warps.created",
                        "%prefix%&aCreated warp &6%warp%&a. Stand where you want it and left click it to set it.")
                .replace("%warp%", id.toUpperCase(Locale.ROOT)));
    }

    private void deleteWarp(Player player, String[] args) {
        if (!player.isOp()) {
            player.sendMessage(configManager.getMessage("operator-only",
                    "%prefix%&c&lYOU MUST BE A SERVER OPERATOR TO USE THAT COMMAND!"));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(configManager.getMessage("warps.delete-usage",
                    "%prefix%&eUsage: /warp delete <name>"));
            return;
        }
        String id = args[1].toLowerCase(Locale.ROOT);
        if (!warps.containsKey(id)) {
            player.sendMessage(notFound(args[1]));
            return;
        }
        warps.remove(id);
        config.set("warps." + id, null);
        saveAll();
        player.sendMessage(configManager.getMessage("warps.deleted",
                        "%prefix%&cDeleted warp &f%warp%&c.")
                .replace("%warp%", id.toUpperCase(Locale.ROOT)));
    }

    private void listWarps(Player player) {
        StringBuilder names = new StringBuilder();
        for (Warp warp : warps.values()) {
            if (names.length() > 0) {
                names.append(ConfigManager.color("&7, &e"));
            }
            names.append(warp.id());
        }
        player.sendMessage(configManager.getMessage("warps.list", "%prefix%&eWarps: &f%warps%")
                .replace("%warps%", names.length() == 0 ? "none" : names.toString()));
    }

    private String notFound(String name) {
        return configManager.getMessage("warps.not-found", "%prefix%&cWarp &f%warp% &cnot found.")
                .replace("%warp%", name);
    }

    private static final class WarpHolder implements InventoryHolder {
        private Inventory inventory;
        private final Map<Integer, String> slots = new LinkedHashMap<>();

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
