package com.ayush.blazecore.reports;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Player reports that go to online staff and wait for offline staff. */
public final class ReportManager implements Listener, CommandExecutor {

    private record Report(String id, String reporter, String target, String reason,
                          long time, boolean resolved) {
    }

    private final BlazeCorePlugin plugin;
    private final File file;
    private final Map<String, Report> reports = new LinkedHashMap<>();
    private final FileConfiguration config;

    public ReportManager(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "reports.yml");
        this.config = YamlConfiguration.loadConfiguration(file);
        load();
    }

    private void load() {
        ConfigurationSection section = config.getConfigurationSection("reports");
        if (section == null) {
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection reportSection = section.getConfigurationSection(id);
            if (reportSection == null) {
                continue;
            }
            reports.put(id, new Report(id,
                    reportSection.getString("reporter", "Unknown"),
                    reportSection.getString("target", "Unknown"),
                    reportSection.getString("reason", ""),
                    reportSection.getLong("time", 0L),
                    reportSection.getBoolean("resolved", false)));
        }
    }

    private void save() {
        for (Report report : reports.values()) {
            String base = "reports." + report.id() + ".";
            config.set(base + "reporter", report.reporter());
            config.set(base + "target", report.target());
            config.set(base + "reason", report.reason());
            config.set(base + "time", report.time());
            config.set(base + "resolved", report.resolved());
        }
        try {
            config.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save reports.yml: " + exception.getMessage());
        }
    }

    private List<Report> openReports() {
        List<Report> open = new ArrayList<>();
        for (Report report : reports.values()) {
            if (!report.resolved()) {
                open.add(report);
            }
        }
        open.sort(Comparator.comparingLong(Report::time).reversed());
        return open;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length > 0 && args[0].equalsIgnoreCase("view")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManagerMessage("player-only"));
                return true;
            }
            if (!player.isOp() && !player.hasPermission("blazecore.report.view")) {
                player.sendMessage(configManagerMessage("operator-only"));
                return true;
            }
            openView(player, 0);
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManagerMessage("player-only"));
            return true;
        }
        if (args.length < 2) {
            player.sendMessage(configManagerMessage("report-usage"));
            return true;
        }
        String target = args[0];
        StringBuilder reason = new StringBuilder();
        for (int i = 1; i < args.length; i++) {
            if (i > 1) {
                reason.append(' ');
            }
            reason.append(args[i]);
        }
        String id = String.valueOf(System.currentTimeMillis());
        Report report = new Report(id, player.getName(), target, reason.toString(),
                System.currentTimeMillis(), false);
        reports.put(id, report);
        save();

        int onlineStaff = 0;
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.isOp() || online.hasPermission("blazecore.report.view")) {
                onlineStaff++;
                online.sendMessage(configManagerMessage("report-notify")
                        .replace("%reporter%", player.getName())
                        .replace("%target%", target)
                        .replace("%reason%", reason.toString()));
            }
        }
        player.sendMessage(configManagerMessage("report-sent").replace("%target%", target));
        if (onlineStaff == 0) {
            player.sendMessage(configManagerMessage("report-no-staff"));
        }
        return true;
    }

    @EventHandler
    public void onStaffJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (!player.isOp() && !player.hasPermission("blazecore.report.view")) {
            return;
        }
        int pending = openReports().size();
        if (pending <= 0) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.sendMessage(configManagerMessage("report-pending")
                        .replace("%count%", String.valueOf(pending)));
            }
        }, 60L);
    }

    private void openView(Player player, int page) {
        List<Report> open = openReports();
        int pages = Math.max(1, open.size());
        int current = Math.max(0, Math.min(page, pages - 1));
        ReportHolder holder = new ReportHolder(current);
        Inventory inventory = Bukkit.createInventory(holder, 27,
                ConfigManager.color("&8&lREPORTS &8» &6Page " + (current + 1) + "/" + pages));
        holder.inventory = inventory;

        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, "&8", List.of());
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            inventory.setItem(slot, filler);
        }

        if (!open.isEmpty()) {
            Report report = open.get(current);
            holder.reportId = report.id();
            String time = new SimpleDateFormat("dd MMM yyyy HH:mm", Locale.ENGLISH)
                    .format(new Date(report.time()));
            List<String> lore = new ArrayList<>();
            lore.add("&7Reporter: &e" + report.reporter());
            lore.add("&7Target: &c" + report.target());
            lore.add("&7Time: &f" + time);
            lore.add("");
            lore.add("&7Reason:");
            for (String line : wrap(report.reason(), 38)) {
                lore.add("&f" + line);
            }
            lore.add("");
            lore.add("&aLeft click to mark this report as done");
            inventory.setItem(13, item(Material.PAPER, "&6&lREPORT &8#&e" + report.id(), lore));
        } else {
            inventory.setItem(13, item(Material.BOOK, "&a&lNO OPEN REPORTS",
                    List.of("&7Nobody has reported a player yet.")));
        }

        if (current > 0) {
            inventory.setItem(18, item(Material.ARROW, "&e&lBACK",
                    List.of("&7Page " + current + " of " + pages)));
        }
        if (current < pages - 1) {
            inventory.setItem(26, item(Material.ARROW, "&e&lNEXT",
                    List.of("&7Page " + (current + 2) + " of " + pages)));
        }
        inventory.setItem(22, item(Material.BARRIER, "&c&lCLOSE", List.of()));
        player.openInventory(inventory);
    }

    private List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        String remaining = text == null ? "" : text;
        while (remaining.length() > width) {
            int cut = remaining.lastIndexOf(' ', width);
            if (cut <= 0) {
                cut = width;
            }
            lines.add(remaining.substring(0, cut));
            remaining = remaining.substring(cut).trim();
        }
        if (!remaining.isEmpty()) {
            lines.add(remaining);
        }
        return lines;
    }

    private ItemStack item(Material material, String name, List<String> lore) {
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
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof ReportHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        int slot = event.getRawSlot();
        if (slot == 18 && holder.page > 0) {
            openView(player, holder.page - 1);
        } else if (slot == 26) {
            openView(player, holder.page + 1);
        } else if (slot == 22) {
            player.closeInventory();
        } else if (slot == 13 && holder.reportId != null) {
            Report report = reports.get(holder.reportId);
            if (report != null) {
                reports.put(report.id(), new Report(report.id(), report.reporter(),
                        report.target(), report.reason(), report.time(), true));
                save();
                player.sendMessage(configManagerMessage("report-resolved")
                        .replace("%id%", report.id()));
                openView(player, holder.page);
            }
        }
    }

    private String configManagerMessage(String key) {
        return plugin.getConfigManager().getMessage("reports." + key,
                "%prefix%&cReport command error: " + key);
    }

    private static final class ReportHolder implements InventoryHolder {
        private Inventory inventory;
        private final int page;
        private String reportId;

        private ReportHolder(int page) {
            this.page = page;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
