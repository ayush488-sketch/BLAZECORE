package com.ayush.blazecore.guide;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.List;

/** Shows the server command guide. The lines are editable in messages.yml. */
public final class GuideCommand implements CommandExecutor {

    private final ConfigManager configManager;

    public GuideCommand(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.configManager = configManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        FileConfiguration messages = configManager.getConfig("messages.yml");
        String header = messages.getString("guide.header", "&6&lBLAZESMP SERVER COMMANDS GUIDE");
        sender.sendMessage(ConfigManager.color(header));
        List<String> lines = messages.getStringList("guide.lines");
        for (String line : lines) {
            sender.sendMessage(ConfigManager.color(line));
        }
        return true;
    }
}
