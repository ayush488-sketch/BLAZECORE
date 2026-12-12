package com.ayush.blazecore.chat;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Handles /tags, /tag, /chatcolour, /namecolour and /ignore. */
public final class ChatCommand implements CommandExecutor, TabCompleter {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final ChatProfileManager profiles;
    private final ChatProfileGui gui;

    public ChatCommand(BlazeCorePlugin plugin, ConfigManager configManager, ChatProfileManager profiles,
                       ChatProfileGui gui) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.profiles = profiles;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("ignore")) {
            return ignore(sender, args);
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
            return true;
        }
        switch (name) {
            case "tags" -> gui.openTags(player);
            case "tag" -> {
                if (args.length == 0) {
                    gui.openTags(player);
                    return true;
                }
                return tagAdmin(player, args);
            }
            case "chatcolour", "chatcolor" -> {
                if (args.length == 0) {
                    gui.openChatColours(player);
                    return true;
                }
                return colourAdmin(player, args, true);
            }
            case "namecolour", "namecolor", "namecolours" -> {
                if (args.length == 0) {
                    gui.openNameColours(player);
                    return true;
                }
                return colourAdmin(player, args, false);
            }
            default -> {
                return true;
            }
        }
        return true;
    }

    private boolean tagAdmin(Player player, String[] args) {
        if (!isAdmin(player)) {
            player.sendMessage(configManager.getMessage("no-permission", "&cYou do not have permission."));
            return true;
        }
        if (args[0].equalsIgnoreCase("create")) {
            if (args.length < 3) {
                player.sendMessage(configManager.getMessage("chat.usage.tag",
                        "&eUsage: /tag create <tagname> <description>"));
                return true;
            }
            String display = args[1];
            String description = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length));
            if (!profiles.createTag(display, description)) {
                player.sendMessage(configManager.getMessage("chat.tag-exists", "&cThat tag already exists."));
                return true;
            }
            player.sendMessage(configManager.getMessage("chat.tag-created", "&aCreated tag &f%tag%&a.")
                    .replace("%tag%", ChatColors.parse(display)));
            return true;
        }
        if (args[0].equalsIgnoreCase("delete")) {
            if (args.length < 2) {
                player.sendMessage(configManager.getMessage("chat.usage.tag-delete",
                        "&eUsage: /tag delete <tagname>"));
                return true;
            }
            if (!profiles.deleteTag(ChatColors.id(args[1]))) {
                player.sendMessage(configManager.getMessage("chat.tag-missing", "&cThat tag does not exist."));
                return true;
            }
            player.sendMessage(configManager.getMessage("chat.tag-deleted", "&aTag deleted."));
            return true;
        }
        player.sendMessage(configManager.getMessage("chat.usage.tag",
                "&eUsage: /tag create <tagname> <description> | /tag delete <tagname>"));
        return true;
    }

    private boolean colourAdmin(Player player, String[] args, boolean chat) {
        if (!isAdmin(player)) {
            player.sendMessage(configManager.getMessage("no-permission", "&cYou do not have permission."));
            return true;
        }
        String kind = chat ? "chatcolour" : "namecolour";
        if (args[0].equalsIgnoreCase("create")) {
            if (args.length < 2) {
                player.sendMessage(configManager.getMessage("chat.usage." + kind,
                        "&eUsage: /" + kind + " create <colour code>"));
                return true;
            }
            String value = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
            int slot = chat ? profiles.createChatColour(value) : profiles.createNameColour(value);
            if (slot < 0) {
                player.sendMessage(configManager.getMessage("chat.colour-full", "&cNo free colour slots."));
                return true;
            }
            player.sendMessage(configManager.getMessage("chat.colour-created",
                    "&aCreated colour in slot &f%slot%&a.").replace("%slot%", String.valueOf(slot)));
            return true;
        }
        if (args[0].equalsIgnoreCase("delete")) {
            if (args.length < 2) {
                player.sendMessage(configManager.getMessage("chat.usage.delete-" + kind,
                        "&eUsage: /" + kind + " delete <slot>"));
                return true;
            }
            int slot;
            try {
                slot = Integer.parseInt(args[1]);
            } catch (NumberFormatException exception) {
                player.sendMessage(configManager.getMessage("invalid-number", "&cEnter a valid number."));
                return true;
            }
            boolean removed = chat ? profiles.deleteChatColour(slot) : profiles.deleteNameColour(slot);
            if (!removed) {
                player.sendMessage(configManager.getMessage("chat.colour-missing", "&cThat slot is empty."));
                return true;
            }
            player.sendMessage(configManager.getMessage("chat.colour-deleted", "&aColour deleted."));
            return true;
        }
        player.sendMessage(configManager.getMessage("chat.usage." + kind,
                "&eUsage: /" + kind + " create <colour code> | /" + kind + " delete <slot>"));
        return true;
    }

    private boolean ignore(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(configManager.getMessage("player-only", "&cOnly players can use this command."));
            return true;
        }
        if (args.length == 0) {
            if (profiles.getIgnored(player.getUniqueId()).isEmpty()) {
                player.sendMessage(configManager.getMessage("chat.ignore-empty", "&7You are not ignoring anyone."));
                return true;
            }
            List<String> names = new ArrayList<>();
            for (java.util.UUID id : profiles.getIgnored(player.getUniqueId())) {
                names.add(Bukkit.getOfflinePlayer(id).getName());
            }
            player.sendMessage(configManager.getMessage("chat.ignore-list", "&eIgnored: &f%players%")
                    .replace("%players%", String.join(", ", names)));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            player.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found.")
                    .replace("%player%", args[0]));
            return true;
        }
        if (target.getUniqueId().equals(player.getUniqueId())) {
            player.sendMessage(configManager.getMessage("chat.ignore-self", "&cYou cannot ignore yourself."));
            return true;
        }
        boolean now = profiles.toggleIgnore(player.getUniqueId(), target.getUniqueId());
        player.sendMessage(configManager.getMessage(now ? "chat.ignored" : "chat.unignored",
                        now ? "&aYou now ignore &f%player%&a." : "&aYou no longer ignore &f%player%&a.")
                .replace("%player%", target.getName()));
        return true;
    }

    private boolean isAdmin(Player player) {
        return player.isOp() || player.hasPermission("blazecore.chat.admin");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if (name.equals("ignore")) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                out.add(player.getName());
            }
        } else if (name.equals("tag")) {
            if (args.length == 1) {
                out.add("create");
                out.add("delete");
            } else if (args.length == 2 && args[0].equalsIgnoreCase("delete")) {
                for (ChatProfileManager.Tag tag : profiles.getTags()) {
                    out.add(tag.id());
                }
            }
        } else if (name.startsWith("chatcolour") || name.startsWith("chatcolor")
                || name.startsWith("namecolour") || name.startsWith("namecolor")) {
            if (args.length == 1) {
                out.add("create");
                out.add("delete");
            }
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(value -> !value.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
