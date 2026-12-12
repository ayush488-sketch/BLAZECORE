package com.ayush.blazecore.maintenance;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.server.ServerListPingEvent;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Maintenance mode: kick non-allowed players, custom MOTD, join gate. */
public final class MaintenanceManager implements Listener, CommandExecutor {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final File file;

    public MaintenanceManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.file = new File(plugin.getDataFolder(), "maintenance.yml");
        reload();
    }

    public void reload() {
        configManager.getConfig("maintenance.yml"); // ensures file exists
        // refresh in-memory by re-reading via config manager
    }

    private FileConfiguration cfg() {
        return configManager.getConfig("maintenance.yml");
    }

    public boolean isEnabled() {
        return cfg().getBoolean("enabled", false);
    }

    private Set<String> allowedNames() {
        Set<String> out = new HashSet<>();
        for (String name : cfg().getStringList("allowed")) {
            if (name != null && !name.isBlank()) {
                out.add(name.toLowerCase(Locale.ROOT));
            }
        }
        return out;
    }

    private void saveEnabled(boolean value) {
        cfg().set("enabled", value);
        configManager.saveConfig("maintenance.yml");
    }

    private void saveAllowed(Set<String> names) {
        cfg().set("allowed", new ArrayList<>(names));
        configManager.saveConfig("maintenance.yml");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(ConfigManager.color("&cUsage: /maintenance <add <player>|on|off>"));
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "add" -> {
                if (args.length < 2) {
                    sender.sendMessage(ConfigManager.color("&cUsage: /maintenance add <player>"));
                    return true;
                }
                String name = args[1];
                Set<String> allowed = new HashSet<>(allowedNames());
                allowed.add(name.toLowerCase(Locale.ROOT));
                saveAllowed(allowed);
                sender.sendMessage(ConfigManager.color("&aAdded &e" + name + " &ato the maintenance allow list."));
                return true;
            }
            case "on" -> {
                saveEnabled(true);
                // kick non-allowed online players
                String kick = ConfigManager.color(cfg().getString("kick-message",
                        "&cSERVER IS CURRENTLY UNDER MAINTENANCE!"));
                for (Player online : new ArrayList<>(Bukkit.getOnlinePlayers())) {
                    if (!allowedNames().contains(online.getName().toLowerCase(Locale.ROOT))) {
                        online.kickPlayer(kick);
                    }
                }
                String onMsg = ConfigManager.color(cfg().getString("on-message",
                        "&c&lSERVER IS NOW UNDER MAINTENANCE!"));
                Bukkit.broadcastMessage(onMsg);
                sender.sendMessage(ConfigManager.color("&aMaintenance mode is now &cON&a."));
                return true;
            }
            case "off" -> {
                saveEnabled(false);
                String offMsg = ConfigManager.color(cfg().getString("off-message",
                        "&a&lSERVER IS BACK ONLINE!"));
                Bukkit.broadcastMessage(offMsg);
                sender.sendMessage(ConfigManager.color("&aMaintenance mode is now &cOFF&a."));
                return true;
            }
            default -> {
                sender.sendMessage(ConfigManager.color("&cUnknown subcommand. Use add, on or off."));
                return true;
            }
        }
    }

    @EventHandler
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (!isEnabled()) {
            return;
        }
        String name = event.getName();
        if (allowedNames().contains(name.toLowerCase(Locale.ROOT))) {
            return;
        }
        String kick = cfg().getString("kick-message", "&cSERVER IS CURRENTLY UNDER MAINTENANCE!");
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER,
                ConfigManager.color(kick));
    }

    @EventHandler
    public void onPing(ServerListPingEvent event) {
        if (!isEnabled()) {
            return;
        }
        List<String> motdLines = cfg().getStringList("motd");
        if (motdLines.isEmpty()) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < motdLines.size(); i++) {
            if (i > 0) {
                sb.append("\n");
            }
            sb.append(ConfigManager.color(motdLines.get(i)));
        }
        event.setMotd(sb.toString());
    }
}
