package com.ayush.blazecore.social;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.io.File;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Stores nicknames and shows them in chat and in the tab list. */
public final class NicknameManager implements Listener, CommandExecutor {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private final BlazeCorePlugin plugin;
    private final File file;
    private final Map<UUID, String> nicknames = new ConcurrentHashMap<>();
    private final FileConfiguration config;

    public NicknameManager(BlazeCorePlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "nicknames.yml");
        this.config = YamlConfiguration.loadConfiguration(file);
        for (String key : config.getKeys(false)) {
            try {
                nicknames.put(UUID.fromString(key), config.getString(key, ""));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    public String getNick(UUID uuid) {
        if (uuid == null) {
            return null;
        }
        String nick = nicknames.get(uuid);
        return nick == null || nick.isBlank() ? null : nick;
    }

    public String getDisplayName(Player player) {
        String nick = getNick(player.getUniqueId());
        return nick == null ? player.getName() : nick;
    }

    public void apply(Player player) {
        String nick = getNick(player.getUniqueId());
        if (nick == null) {
            player.displayName(Component.text(player.getName()));
            player.playerListName(Component.text(player.getName()));
            return;
        }
        Component name = LEGACY.deserialize(ConfigManager.color(nick));
        player.displayName(name);
        player.playerListName(name);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // Apply after other plugins have set their own names.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (event.getPlayer().isOnline()) {
                apply(event.getPlayer());
            }
        }, 40L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ConfigManager.color("&cOnly players can use this command."));
            return true;
        }
        if (!player.hasPermission("blazecore.nickname")) {
            player.sendMessage(ConfigManager.color("&cYou do not have permission to set a nickname."));
            return true;
        }
        if (args.length == 0) {
            String current = getNick(player.getUniqueId());
            player.sendMessage(ConfigManager.color("&eYour nickname: &f"
                    + (current == null ? "none" : current)));
            player.sendMessage(ConfigManager.color("&eUsage: /nickname <name> or /nickname reset"));
            return true;
        }
        if (args[0].equalsIgnoreCase("reset") || args[0].equalsIgnoreCase("off")) {
            nicknames.remove(player.getUniqueId());
            config.set(player.getUniqueId().toString(), null);
            save();
            apply(player);
            player.sendMessage(ConfigManager.color("&aNickname reset. You now show as &f"
                    + player.getName() + "&a."));
            return true;
        }
        String nick = String.join(" ", args).trim();
        if (nick.length() < 2 || nick.length() > 32) {
            player.sendMessage(ConfigManager.color("&cA nickname must be 2 to 32 characters long."));
            return true;
        }
        if (nick.replaceAll("[A-Za-z0-9_&.#]", "").length() > 0) {
            player.sendMessage(ConfigManager.color(
                    "&cUse only letters, numbers, _ and colour codes in a nickname."));
            return true;
        }
        nicknames.put(player.getUniqueId(), nick);
        config.set(player.getUniqueId().toString(), nick);
        save();
        apply(player);
        player.sendMessage(ConfigManager.color("&aYour nickname is now &f" + nick + "&a."));
        return true;
    }

    private void save() {
        try {
            config.save(file);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save nicknames.yml: " + exception.getMessage());
        }
    }
}
