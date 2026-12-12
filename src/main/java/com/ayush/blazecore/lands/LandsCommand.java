package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class LandsCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = List.of(
            "menu", "create", "delete", "claim", "claims", "unclaim", "autoclaim", "selection", "view", "map",
            "trust", "untrust", "accept", "deny", "ban", "unban", "role", "flag", "subarea",
            "spawn", "setspawn", "unstuck", "wild", "chat", "bank", "baltop", "banktop", "taxes", "rent", "sell",
            "top", "nation", "war", "admin", "reload", "help",
            "here", "list", "inspect", "rename", "desc", "transfer", "kick", "invite"
    );

    private static final List<String> ROLES = List.of("ADMIN", "MEMBER", "VISITOR");

    /** Aliases that use the permission node of another subcommand. */
    private static final Map<String, String> PERMISSION_ALIASES = Map.ofEntries(
            Map.entry("banktop", "baltop"),
            Map.entry("description", "desc"),
            Map.entry("pos1", "selection"),
            Map.entry("pos2", "selection"),
            Map.entry("save", "admin"),
            Map.entry("menu", "view")
    );

    private static final List<String> NATURAL_FLAGS = List.of(
            "TNT_DAMAGE", "FIRE_SPREAD", "MONSTER_SPAWN", "ANIMAL_SPAWN", "ENTITY_GRIEF",
            "PISTON_FLOW", "WATER_FLOW", "ENTER_LEAVE_MESSAGES", "PVP"
    );

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final LandsManager landsManager;
    private final LandsGui landsGui;
    private final LandsSubareaGui subareaGui;
    private final LandsBankRentSellGui bankGui;
    private final LandsRentSellSubareaExtension extension;

    public LandsCommand(BlazeCorePlugin plugin, ConfigManager configManager, LandsManager landsManager,
                        LandsGui landsGui, LandsSubareaGui subareaGui, LandsBankRentSellGui bankGui,
                        LandsRentSellSubareaExtension extension) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsManager = landsManager;
        this.landsGui = landsGui;
        this.subareaGui = subareaGui;
        this.bankGui = bankGui;
        this.extension = extension;
    }

    public void openMainMenu(Player player) {
        if (player == null) return;
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null) {
            player.sendMessage(ConfigManager.color("&cYou do not own a Land yet. Create one with &e/lands create <name>&c."));
            return;
        }
        landsGui.openMainLandMenu(player, land);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ConfigManager.color("&cOnly players can use this command."));
            return true;
        }

        if (args.length == 0) {
            openMainMenu(player);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        if (!player.hasPermission(permissionNode(sub)) && !isAdmin(player)) {
            player.sendMessage(configManager.getMessage("no-permission",
                    "%prefix%&cYou do not have permission to use this command."));
            return true;
        }
        switch (sub) {
            case "create" -> {
                if (args.length < 2) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands create <name>"));
                    return true;
                }
                landsManager.createLand(player, args[1]);
            }
            case "delete" -> handleDelete(player, args);
            case "claim" -> handleClaim(player, args);
            case "claims" -> handleClaims(player);
            case "baltop", "banktop" -> handleBaltop(player, args);
            case "unclaim" -> handleUnclaim(player, args);
            case "autoclaim" -> {
                if (landsManager.getAutoClaimPlayers().remove(player.getUniqueId())) {
                    player.sendMessage(ConfigManager.color("&eAuto-claim disabled."));
                } else {
                    landsManager.getAutoClaimPlayers().add(player.getUniqueId());
                    player.sendMessage(ConfigManager.color("&aAuto-claim enabled."));
                }
            }
            case "chat" -> {
                if (landsManager.getLandChatPlayers().remove(player.getUniqueId())) {
                    player.sendMessage(ConfigManager.color("&eLand chat disabled."));
                } else {
                    landsManager.getLandChatPlayers().add(player.getUniqueId());
                    player.sendMessage(ConfigManager.color("&aLand chat enabled."));
                }
            }
            case "pos1", "pos2" -> setSelection(player, sub);
            case "selection" -> handleSelection(player, args);
            case "save" -> {
                landsManager.saveAll();
                player.sendMessage(ConfigManager.color("&aLands data saved!"));
            }
            case "menu", "view" -> handleView(player, args);
            case "here" -> handleHere(player);
            case "list" -> handleList(player);
            case "inspect" -> {
                if (args.length < 2) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands inspect <land>"));
                    return true;
                }
                LandsManager.LandData target = landsManager.getLandByName(args[1]);
                if (target == null) {
                    player.sendMessage(ConfigManager.color("&cNo Land named '&e" + args[1] + "&c'."));
                    return true;
                }
                showLandInfo(player, target);
            }
            case "rename" -> handleRename(player, args);
            case "desc", "description" -> handleDescription(player, args);
            case "transfer" -> handleTransfer(player, args);
            case "kick" -> handleKick(player, args);
            case "invite" -> handleInvite(player, args);
            case "map" -> showMap(player);
            case "top" -> landsGui.openTopLandsMenu(player);
            case "trust" -> handleTrust(player, args);
            case "untrust" -> handleUntrust(player, args);
            case "accept" -> handleAccept(player, args);
            case "deny" -> handleDeny(player, args);
            case "ban" -> handleBan(player, args, true);
            case "unban" -> handleBan(player, args, false);
            case "role" -> handleRole(player, args);
            case "flag" -> handleFlag(player, args);
            case "subarea" -> handleSubarea(player, args);
            case "spawn" -> handleSpawn(player);
            case "setspawn" -> handleSetSpawn(player);
            case "unstuck" -> handleUnstuck(player);
            case "wild" -> handleWild(player);
            case "bank" -> handleBank(player, args);
            case "taxes" -> handleTaxes(player, args);
            case "rent" -> handleRent(player, args);
            case "sell" -> handleSell(player, args);
            case "nation" -> handleNation(player, args);
            case "war" -> handleWar(player, args);
            case "admin" -> handleAdmin(player, args);
            case "reload" -> {
                if (!isAdmin(player)) {
                    player.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                    return true;
                }
                configManager.loadAll();
                landsManager.loadAll();
                player.sendMessage(configManager.getMessage("reload-success", "&aReloaded!"));
            }
            case "help" -> sendHelp(player);
            default -> openMainMenu(player);
        }
        return true;
    }

    // ------------------------------------------------------------------
    // Basic land actions
    // ------------------------------------------------------------------

    private void handleDelete(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands delete <name> confirm"));
            return;
        }
        LandsManager.LandData land = landsManager.getLandByName(args[1]);
        if (land == null) {
            player.sendMessage(ConfigManager.color("&cNo Land named '&e" + args[1] + "&c'."));
            return;
        }
        boolean owner = land.getOwnerId() != null && land.getOwnerId().equals(player.getUniqueId());
        boolean landAdmin = "ADMIN".equals(land.getRoleOf(player.getUniqueId()));
        if (!owner && !landAdmin && !isAdmin(player)) {
            player.sendMessage(configManager.getMessage("lands.delete-no-permission",
                    "&cOnly the Land owner, a Land admin or a server admin can delete this Land."));
            return;
        }
        if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
            player.sendMessage(ConfigManager.color("&cType &e/lands delete " + land.getName() + " confirm &cto delete this Land."));
            return;
        }
        if (landsManager.removeLand(land.getName())) {
            landsManager.saveAll();
            player.sendMessage(ConfigManager.color("&aLand '&e" + land.getName() + "&a' deleted."));
        } else {
            player.sendMessage(ConfigManager.color("&cCould not delete Land '&e" + land.getName() + "&c'."));
        }
    }

    private void handleClaim(Player player, String[] args) {
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        int radius = 0;
        if (args.length >= 2) {
            try {
                radius = Math.max(0, Math.min(4, Integer.parseInt(args[1])));
            } catch (NumberFormatException ex) {
                player.sendMessage(ConfigManager.color("&cUsage: /lands claim [radius 0-4]"));
                return;
            }
        }
        org.bukkit.Chunk center = radius == 0 ? resolveClaimChunk(player) : player.getLocation().getChunk();
        int claimed = 0;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                org.bukkit.Chunk chunk = player.getWorld().getChunkAt(center.getX() + dx, center.getZ() + dz);
                LandsManager.LandData claimedBy = landsManager.getLandAt(chunk.getBlock(8, 64, 8).getLocation());
                if (claimedBy != null) {
                    if (radius == 0) {
                        player.sendMessage(configManager.getMessage("lands.already-claimed",
                                        "%prefix%&cThis chunk is already claimed!")
                                .replace("%land%", claimedBy.getName()));
                    }
                    continue;
                }
                if (landsManager.claimChunk(player, chunk, land)) claimed++;
            }
        }
        if (claimed > 0) {
            landsManager.saveAll();
            player.sendMessage(configManager.getMessage("lands.claimed-count",
                            "%prefix%&aClaimed &e%count% &achunk(s) for Land '&e%land%&a'!")
                    .replace("%count%", String.valueOf(claimed))
                    .replace("%land%", land.getName()));
            landsManager.showLandBorder(player);
            sendClaimsInfo(player, land);
        }
    }

    /**
     * Chunk to claim: the chunk the player stands in. When the player stands at the
     * edge of that chunk and faces the next chunk, the next chunk is claimed instead.
     */
    private org.bukkit.Chunk resolveClaimChunk(Player player) {
        Location loc = player.getLocation();
        org.bukkit.Chunk chunk = loc.getChunk();
        double border = Math.max(0.0, Math.min(15.0,
                plugin.getConfig().getDouble("lands.claim-border-distance", 1.5)));
        if (border <= 0.0) return chunk;
        double localX = loc.getX() - (chunk.getX() << 4);
        double localZ = loc.getZ() - (chunk.getZ() << 4);
        double yaw = Math.toRadians(loc.getYaw());
        double dirX = -Math.sin(yaw);
        double dirZ = Math.cos(yaw);
        int stepX = 0;
        int stepZ = 0;
        if (dirX > 0.35 && localX >= 16.0 - border) {
            stepX = 1;
        } else if (dirX < -0.35 && localX <= border) {
            stepX = -1;
        }
        if (dirZ > 0.35 && localZ >= 16.0 - border) {
            stepZ = 1;
        } else if (dirZ < -0.35 && localZ <= border) {
            stepZ = -1;
        }
        if (stepX == 0 && stepZ == 0) return chunk;
        return player.getWorld().getChunkAt(chunk.getX() + stepX, chunk.getZ() + stepZ);
    }

    private void handleClaims(Player player) {
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null) {
            land = landsManager.getLandAt(player.getLocation());
        }
        if (land == null) {
            player.sendMessage(configManager.getMessage("lands.no-land",
                    "%prefix%&cYou do not own a Land yet. Use &e/lands create <name>&c."));
            return;
        }
        sendClaimsInfo(player, land);
        landsManager.showLandBorder(player);
        player.sendMessage(configManager.getMessage("lands.border-shown",
                "&7The border of your chunk is shown with orange particles."));
    }

    private void sendClaimsInfo(Player player, LandsManager.LandData land) {
        int used = land.getChunks().size();
        int limit = landsManager.getClaimLimit(player);
        player.sendMessage(configManager.getMessage("lands.claims-header",
                        "&6&lLAND CLAIMS &8» &e%land%")
                .replace("%land%", land.getName()));
        player.sendMessage(configManager.getMessage("lands.claims-used",
                        "&7Used: &f%used% &7/ Limit: &f%limit%")
                .replace("%used%", String.valueOf(used))
                .replace("%limit%", limit <= 0 ? "unlimited" : String.valueOf(limit)));
        player.sendMessage(configManager.getMessage("lands.claims-left",
                        "&7Claims left: &a%left%")
                .replace("%left%", limit <= 0 ? "unlimited" : String.valueOf(Math.max(0, limit - used))));
    }

    private void handleBaltop(Player player, String[] args) {
        int amount = 10;
        if (args.length >= 2) {
            try {
                amount = Math.max(1, Math.min(50, Integer.parseInt(args[1])));
            } catch (NumberFormatException ex) {
                player.sendMessage(ConfigManager.color("&cUsage: /lands baltop [amount]"));
                return;
            }
        }
        List<LandsManager.LandData> top = landsManager.getLandsByBankBalance(amount);
        if (top.isEmpty()) {
            player.sendMessage(configManager.getMessage("lands.baltop-empty", "&7No Land banks yet."));
            return;
        }
        player.sendMessage(configManager.getMessage("lands.baltop-header", "&6&lLAND BANK TOP"));
        int rank = 1;
        for (LandsManager.LandData land : top) {
            player.sendMessage(configManager.getMessage("lands.baltop-line",
                            "&e%rank%. &f%land% &7- &6$%balance%")
                    .replace("%rank%", String.valueOf(rank++))
                    .replace("%land%", land.getName())
                    .replace("%balance%", formatMoney(land.getBankBalance())));
        }
    }

    private void handleUnclaim(Player player, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("all")) {
            LandsManager.LandData owned = ownedLand(player);
            if (owned == null) return;
            boolean owner = owned.getOwnerId() != null && owned.getOwnerId().equals(player.getUniqueId());
            boolean landAdmin = "ADMIN".equals(owned.getRoleOf(player.getUniqueId()));
            if (!owner && !landAdmin && !isAdmin(player)) {
                player.sendMessage(configManager.getMessage("lands.unclaim-all-no-permission",
                        "&cOnly the Land owner, a Land admin or a server admin can remove all chunks."));
                return;
            }
            if (args.length < 3 || !args[2].equalsIgnoreCase("confirm")) {
                player.sendMessage(ConfigManager.color("&cType &e/lands unclaim all confirm &cto remove all chunks of your Land."));
                return;
            }
            int count = owned.getChunks().size();
            owned.getChunks().clear();
            landsManager.saveAll();
            player.sendMessage(ConfigManager.color("&aUnclaimed &e" + count + " &achunk(s) from '&e" + owned.getName() + "&a'."));
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(player.getLocation());
        LandsManager.ChunkKey key = LandsManager.ChunkKey.fromChunk(player.getLocation().getChunk());
        if (land == null || !land.getChunks().contains(key)) {
            player.sendMessage(ConfigManager.color("&cThis chunk is not claimed."));
            return;
        }
        boolean owner = land.getOwnerId() != null && land.getOwnerId().equals(player.getUniqueId());
        String role = land.getRoleOf(player.getUniqueId());
        boolean trusted = "ADMIN".equals(role) || "MEMBER".equals(role);
        if (!owner && !trusted && !isAdmin(player)) {
            player.sendMessage(configManager.getMessage("lands.unclaim-no-permission",
                    "&cOnly the Land owner, a Land admin, a trusted member or a server admin can unclaim chunks."));
            return;
        }
        land.getChunks().remove(key);
        double refundPercent = Math.max(0.0, Math.min(100.0, plugin.getConfig().getDouble("lands.unclaim-refund-percent", 50.0)));
        double cost = plugin.getConfig().getDouble("lands.claim-cost-per-chunk", 0.0);
        Economy econ = plugin.getEconomy();
        double refund = cost * refundPercent / 100.0;
        if (econ != null && refund > 0.0) {
            econ.depositPlayer(player, refund);
        }
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aUnclaimed chunk (&f" + key.x() + ", " + key.z() + "&a) from '&e"
                + land.getName() + "&a'." + (refund > 0.0 ? " Refund: &6$" + refund : "")));
    }

    private void setSelection(Player player, String which) {
        if ("pos1".equals(which)) {
            landsManager.getSelPos1().put(player.getUniqueId(), player.getLocation());
        } else {
            landsManager.getSelPos2().put(player.getUniqueId(), player.getLocation());
        }
        player.sendMessage(ConfigManager.color("&aSelection " + which + " set to &f" + formatLocation(player.getLocation())));
    }

    private void handleSelection(Player player, String[] args) {
        if (args.length >= 2) {
            String target = args[1].toLowerCase(Locale.ROOT);
            if (target.equals("pos1") || target.equals("pos2")) {
                setSelection(player, target);
                return;
            }
            if (target.equals("clear")) {
                landsManager.getSelPos1().remove(player.getUniqueId());
                landsManager.getSelPos2().remove(player.getUniqueId());
                player.sendMessage(ConfigManager.color("&eSelection cleared."));
                return;
            }
        }
        Location p1 = landsManager.getSelPos1().get(player.getUniqueId());
        Location p2 = landsManager.getSelPos2().get(player.getUniqueId());
        player.sendMessage(ConfigManager.color("&6Land selection:"));
        player.sendMessage(ConfigManager.color("&ePos1: &f" + (p1 == null ? "not set" : formatLocation(p1))));
        player.sendMessage(ConfigManager.color("&ePos2: &f" + (p2 == null ? "not set" : formatLocation(p2))));
        if (p1 != null && p2 != null) {
            player.sendMessage(ConfigManager.color("&7Size: &f" + (Math.abs(p1.getBlockX() - p2.getBlockX()) + 1) + "x"
                    + (Math.abs(p1.getBlockY() - p2.getBlockY()) + 1) + "x"
                    + (Math.abs(p1.getBlockZ() - p2.getBlockZ()) + 1)));
        }
        player.sendMessage(ConfigManager.color("&7Use &e/lands selection pos1 &7and &e/lands selection pos2 &7to set corners."));
    }

    private void handleView(Player player, String[] args) {
        if (args.length >= 2) {
            LandsManager.LandData named = landsManager.getLandByName(args[1]);
            if (named == null) {
                player.sendMessage(ConfigManager.color("&cNo Land named '&e" + args[1] + "&c'."));
                return;
            }
            boolean owner = named.getOwnerId() != null && named.getOwnerId().equals(player.getUniqueId());
            if (owner || named.getMemberRoles().containsKey(player.getUniqueId())) {
                landsGui.openMainLandMenu(player, named);
                return;
            }
            showLandInfo(player, named);
            return;
        }
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null) {
            player.sendMessage(ConfigManager.color("&cYou do not own a Land yet. Create one with &e/lands create <name>&c."));
            return;
        }
        landsGui.openMainLandMenu(player, land);
    }

    private void showLandInfo(Player player, LandsManager.LandData land) {
        player.sendMessage(ConfigManager.color("&6&lLAND INFO &8» &e" + land.getName()));
        player.sendMessage(ConfigManager.color("&7Owner: &f" + nameOf(land.getOwnerId())));
        player.sendMessage(ConfigManager.color("&7Description: &f" + land.getDescription()));
        player.sendMessage(ConfigManager.color("&7Chunks: &f" + land.getChunks().size() + " &7Members: &f" + land.getMemberRoles().size()));
        player.sendMessage(ConfigManager.color("&7Bank: &6$" + land.getBankBalance() + " &7Tax: &e" + land.getTaxRate() + "%"));
        player.sendMessage(ConfigManager.color("&7Nation: &f" + (land.getNationName() == null ? "none" : land.getNationName())));
        player.sendMessage(ConfigManager.color("&7Sale: &f" + (land.getSalePrice() == null ? "not for sale" : "$" + land.getSalePrice())
                + " &7Rent: &f" + (land.getRentPrice() == null ? "not for rent" : "$" + land.getRentPrice())));
    }

    private void showMap(Player player) {
        World world = player.getWorld();
        int cx = player.getLocation().getBlockX() >> 4;
        int cz = player.getLocation().getBlockZ() >> 4;
        StringBuilder out = new StringBuilder(ConfigManager.color("&6&lLAND MAP &7(9x9 chunks, you are &f@&7)\n"));
        for (int dz = -4; dz <= 4; dz++) {
            for (int dx = -4; dx <= 4; dx++) {
                if (dx == 0 && dz == 0) {
                    out.append(ConfigManager.color("&f@"));
                    continue;
                }
                LandsManager.LandData at = landsManager.getLandAt(new Location(world, (cx + dx) * 16 + 8, 64, (cz + dz) * 16 + 8));
                if (at == null) {
                    out.append(ConfigManager.color("&7-"));
                } else if (landBelongsToPlayer(at, player)) {
                    out.append(ConfigManager.color("&a+"));
                } else {
                    out.append(ConfigManager.color("&c+"));
                }
            }
            out.append('\n');
        }
        out.append(ConfigManager.color("&a+ your Land  &c+ other Land  &7- wilderness"));
        player.sendMessage(out.toString());
    }

    private void handleHere(Player player) {
        LandsManager.LandData land = landsManager.getLandAt(player.getLocation());
        if (land == null) {
            player.sendMessage(ConfigManager.color("&7You are standing in the &fwilderness&7."));
            return;
        }
        player.sendMessage(ConfigManager.color("&6You are in Land '&e" + land.getName() + "&6'."));
        player.sendMessage(ConfigManager.color("&7Owner: &f" + nameOf(land.getOwnerId())
                + " &7Members: &f" + land.getMemberRoles().size()
                + " &7PvP: &f" + (land.getNaturalFlag("PVP", true) ? "on" : "off")));
    }

    private void handleList(Player player) {
        List<LandsManager.LandData> lands = landsManager.getLandsOf(player.getUniqueId());
        if (lands.isEmpty()) {
            player.sendMessage(ConfigManager.color("&7You are not trusted in any Land. Use &e/lands create <name>&7."));
            return;
        }
        player.sendMessage(ConfigManager.color("&6&lYOUR LANDS"));
        for (LandsManager.LandData land : lands) {
            String role = land.getRoleOf(player.getUniqueId());
            player.sendMessage(ConfigManager.color("&e" + land.getName() + " &7- role &f" + role
                    + " &7, chunks &f" + land.getChunks().size()));
        }
    }

    private void handleRename(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands rename <new-name>"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        String newName = args[1];
        if (!newName.matches("[A-Za-z0-9_-]{2,24}")) {
            player.sendMessage(ConfigManager.color("&cName must be 2-24 letters, numbers, _ or -."));
            return;
        }
        String oldName = land.getName();
        if (!landsManager.renameLand(oldName, newName)) {
            player.sendMessage(ConfigManager.color("&cThat name is already used."));
            return;
        }
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aRenamed '&e" + oldName + "&a' to '&e" + newName + "&a'."));
    }

    private void handleDescription(Player player, String[] args) {
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&7Description: &f" + land.getDescription()));
            player.sendMessage(ConfigManager.color("&cUsage: /lands desc <text>"));
            return;
        }
        String text = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
        if (text.length() > 100) text = text.substring(0, 100);
        land.setDescription(text);
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aDescription updated."));
    }

    private void handleTransfer(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands transfer <player> confirm"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (!args[2].equalsIgnoreCase("confirm")) {
            player.sendMessage(ConfigManager.color("&cType &e/lands transfer " + args[1] + " confirm &cto give your Land away."));
            return;
        }
        UUID target = resolvePlayerId(args[1]);
        if (target == null) {
            player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[1] + "&c' was not found."));
            return;
        }
        landsManager.transferLand(land.getName(), target);
        land.getMemberRoles().put(player.getUniqueId(), "ADMIN");
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aLand '&e" + land.getName() + "&a' is now owned by &e" + args[1] + "&a."));
        Player online = Bukkit.getPlayer(target);
        if (online != null) {
            online.sendMessage(ConfigManager.color("&aYou now own Land '&e" + land.getName() + "&a'."));
        }
    }

    private void handleKick(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands kick <player>"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        UUID target = resolvePlayerId(args[1]);
        if (target == null || land.getMemberRoles().remove(target) == null) {
            player.sendMessage(ConfigManager.color("&cThat player is not a member of your Land."));
            return;
        }
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aKicked &e" + args[1] + " &afrom '&e" + land.getName() + "&a'."));
    }

    private void handleInvite(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands invite <player>"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[1] + "&c' must be online."));
            return;
        }
        if (target.getUniqueId().equals(land.getOwnerId())) {
            player.sendMessage(ConfigManager.color("&cThat player already owns this Land."));
            return;
        }
        landsManager.getPendingInvites().put(target.getUniqueId(), land.getName());
        player.sendMessage(ConfigManager.color("&aInvited &e" + target.getName() + " &ato '&e" + land.getName() + "&a'."));
        target.sendMessage(ConfigManager.color("&e" + player.getName() + " &ainvited you to Land '&e" + land.getName()
                + "&a. Use &e/lands accept&a or &e/lands deny&a."));
    }

    // ------------------------------------------------------------------
    // Members, roles, flags
    // ------------------------------------------------------------------

    private void handleTrust(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands trust <player> [ADMIN|MEMBER]"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        String role = args.length >= 3 ? args[2].toUpperCase(Locale.ROOT) : "MEMBER";
        if (!role.equals("ADMIN") && !role.equals("MEMBER")) {
            player.sendMessage(ConfigManager.color("&cRole must be ADMIN or MEMBER."));
            return;
        }
        UUID target = resolvePlayerId(args[1]);
        if (target == null) {
            player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[1] + "&c' was not found."));
            return;
        }
        if (target.equals(land.getOwnerId())) {
            player.sendMessage(ConfigManager.color("&cThat player already owns this Land."));
            return;
        }
        land.getBannedPlayers().remove(target);
        land.getMemberRoles().put(target, role);
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aTrusted &e" + args[1] + " &aas &e" + role + " &ain '&e" + land.getName() + "&a'."));
    }

    private void handleUntrust(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands untrust <player>"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        UUID target = resolvePlayerId(args[1]);
        if (target == null) {
            player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[1] + "&c' was not found."));
            return;
        }
        if (land.getMemberRoles().remove(target) == null) {
            player.sendMessage(ConfigManager.color("&e" + args[1] + " &cis not trusted in this Land."));
            return;
        }
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aRemoved &e" + args[1] + " &afrom '&e" + land.getName() + "&a'."));
    }

    private void handleAccept(Player player, String[] args) {
        String landName = landsManager.getPendingInvites().get(player.getUniqueId());
        String nationName = landsManager.getPendingNationInvites().get(player.getUniqueId());
        if (landName == null && nationName == null) {
            player.sendMessage(ConfigManager.color("&cYou have no pending invites."));
            return;
        }
        if (landName != null) {
            LandsManager.LandData land = landsManager.getLandByName(landName);
            if (land != null) {
                land.getMemberRoles().put(player.getUniqueId(), "MEMBER");
                landsManager.getPendingInvites().remove(player.getUniqueId());
                landsManager.saveAll();
                player.sendMessage(ConfigManager.color("&aYou joined Land '&e" + land.getName() + "&a' as MEMBER."));
                return;
            }
            landsManager.getPendingInvites().remove(player.getUniqueId());
        }
        LandsManager.NationData nation = landsManager.getNationByName(nationName);
        LandsManager.LandData land = landsManager.getLandsOf(player.getUniqueId()).stream()
                .filter(l -> l.getOwnerId() != null && l.getOwnerId().equals(player.getUniqueId()))
                .findFirst().orElse(null);
        if (nation == null || land == null) {
            player.sendMessage(ConfigManager.color("&cThat nation invite is no longer valid."));
            landsManager.getPendingNationInvites().remove(player.getUniqueId());
            return;
        }
        nation.getMemberLands().add(land.getName());
        land.setNationName(nation.getName());
        landsManager.getPendingNationInvites().remove(player.getUniqueId());
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aLand '&e" + land.getName() + "&a' joined nation &e" + nation.getName() + "&a."));
    }

    private void handleDeny(Player player, String[] args) {
        boolean had = landsManager.getPendingInvites().remove(player.getUniqueId()) != null;
        had |= landsManager.getPendingNationInvites().remove(player.getUniqueId()) != null;
        player.sendMessage(ConfigManager.color(had ? "&eInvite declined." : "&cYou have no pending invites."));
    }

    private void handleBan(Player player, String[] args, boolean ban) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands " + (ban ? "ban" : "unban") + " <player>"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        UUID target = resolvePlayerId(args[1]);
        if (target == null) {
            player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[1] + "&c' was not found."));
            return;
        }
        if (target.equals(land.getOwnerId())) {
            player.sendMessage(ConfigManager.color("&cYou cannot " + (ban ? "ban" : "unban") + " the Land owner."));
            return;
        }
        if (ban) {
            land.getBannedPlayers().add(target);
            land.getMemberRoles().remove(target);
        } else {
            land.getBannedPlayers().remove(target);
        }
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&a" + (ban ? "Banned " : "Unbanned ") + "&e" + args[1]
                + " &a" + (ban ? "from" : "on") + " '&e" + land.getName() + "&a'."));
    }

    private void handleRole(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands role <player> <ADMIN|MEMBER|VISITOR>"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        String role = args[2].toUpperCase(Locale.ROOT);
        if (!ROLES.contains(role)) {
            player.sendMessage(ConfigManager.color("&cRole must be ADMIN, MEMBER or VISITOR."));
            return;
        }
        UUID target = resolvePlayerId(args[1]);
        if (target == null) {
            player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[1] + "&c' was not found."));
            return;
        }
        if (target.equals(land.getOwnerId())) {
            player.sendMessage(ConfigManager.color("&cThe owner always has the OWNER role."));
            return;
        }
        if ("VISITOR".equals(role)) {
            land.getMemberRoles().remove(target);
        } else {
            land.getMemberRoles().put(target, role);
        }
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aSet &e" + args[1] + "&a's role to &e" + role + " &ain '&e" + land.getName() + "&a'."));
    }

    private void handleFlag(Player player, String[] args) {
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands flag <flag> [on|off]"));
            player.sendMessage(ConfigManager.color("&7Natural flags: &f" + String.join(", ", NATURAL_FLAGS)));
            player.sendMessage(ConfigManager.color("&cUsage: /lands flag role <ROLE> <flag> [on|off]"));
            return;
        }
        if (args[1].equalsIgnoreCase("role")) {
            if (args.length < 4) {
                player.sendMessage(ConfigManager.color("&cUsage: /lands flag role <ADMIN|MEMBER|VISITOR> <flag> [on|off]"));
                return;
            }
            String role = args[2].toUpperCase(Locale.ROOT);
            if (!ROLES.contains(role)) {
                player.sendMessage(ConfigManager.color("&cRole must be ADMIN, MEMBER or VISITOR."));
                return;
            }
            String flag = args[3].toUpperCase(Locale.ROOT);
            Map<String, Boolean> flags = land.getRoleFlags().computeIfAbsent(role, k -> new java.util.concurrent.ConcurrentHashMap<>());
            boolean value = args.length >= 5 ? parseBoolean(args[4], !flags.getOrDefault(flag, false)) : !flags.getOrDefault(flag, false);
            flags.put(flag, value);
            landsManager.saveAll();
            player.sendMessage(ConfigManager.color("&aRole flag &e" + role + "." + flag + " &ais now " + (value ? "&aALLOWED" : "&cDENIED") + "&a."));
            return;
        }
        String flag = args[1].toUpperCase(Locale.ROOT);
        boolean value = args.length >= 3 ? parseBoolean(args[2], !land.getNaturalFlag(flag, false)) : !land.getNaturalFlag(flag, false);
        land.getNaturalFlags().put(flag, value);
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aNatural flag &e" + flag + " &ais now " + (value ? "&aENABLED" : "&cDISABLED") + "&a."));
    }

    // ------------------------------------------------------------------
    // Subareas
    // ------------------------------------------------------------------

    private void handleSubarea(Player player, String[] args) {
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (args.length < 2) {
            subareaGui.openSubareasMenu(player, land);
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length < 3) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands subarea create <name>"));
                    return;
                }
                if (extension.createSubArea(player, args[2])) {
                    landsManager.saveAll();
                }
            }
            case "delete", "remove" -> {
                if (args.length < 3) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands subarea delete <name>"));
                    return;
                }
                if (land.getSubAreas().remove(args[2].toLowerCase(Locale.ROOT)) != null) {
                    landsManager.saveAll();
                    player.sendMessage(ConfigManager.color("&aSubarea '&e" + args[2] + "&a' deleted."));
                } else {
                    player.sendMessage(ConfigManager.color("&cNo subarea named '&e" + args[2] + "&c'."));
                }
            }
            case "list" -> {
                if (land.getSubAreas().isEmpty()) {
                    player.sendMessage(ConfigManager.color("&7This Land has no subareas yet."));
                    return;
                }
                player.sendMessage(ConfigManager.color("&6Subareas of &e" + land.getName() + "&6:"));
                for (LandsManager.SubArea s : land.getSubAreas().values()) {
                    player.sendMessage(ConfigManager.color("&e" + s.name() + " &7- &f" + s.minX() + "," + s.minY() + "," + s.minZ()
                            + " &7to &f" + s.maxX() + "," + s.maxY() + "," + s.maxZ()
                            + " &7trusted: &a" + s.trusted().size()));
                }
            }
            case "trust" -> {
                if (args.length < 4) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands subarea trust <subarea> <player>"));
                    return;
                }
                LandsManager.SubArea sub = land.getSubAreas().get(args[2].toLowerCase(Locale.ROOT));
                if (sub == null) {
                    player.sendMessage(ConfigManager.color("&cNo subarea named '&e" + args[2] + "&c'."));
                    return;
                }
                UUID target = resolvePlayerId(args[3]);
                if (target == null) {
                    player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[3] + "&c' was not found."));
                    return;
                }
                sub.trusted().add(target);
                landsManager.saveAll();
                player.sendMessage(ConfigManager.color("&aTrusted &e" + args[3] + " &ain subarea '&e" + sub.name() + "&a'."));
            }
            default -> player.sendMessage(ConfigManager.color("&cUsage: /lands subarea <create|delete|list|trust>"));
        }
    }

    // ------------------------------------------------------------------
    // Spawn, teleport, wild
    // ------------------------------------------------------------------

    private void handleSpawn(Player player) {
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null || land.getSpawn() == null || land.getSpawn().getWorld() == null) {
            player.sendMessage(ConfigManager.color("&cYour Land has no spawn set. Use &e/lands setspawn&c."));
            return;
        }
        player.teleport(land.getSpawn());
        player.sendMessage(ConfigManager.color("&aTeleported to Land '&e" + land.getName() + "&a' spawn."));
    }

    private void handleSetSpawn(Player player) {
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        land.setSpawn(player.getLocation());
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aLand spawn set to &f" + formatLocation(player.getLocation()) + "&a."));
    }

    private void handleUnstuck(Player player) {
        if (!plugin.getConfig().getBoolean("lands.rtp-enabled", true)) {
            player.sendMessage(ConfigManager.color("&cRandom teleport is disabled."));
            return;
        }
        if (landsManager.getLandAt(player.getLocation()) == null) {
            player.sendMessage(ConfigManager.color("&aYou are already in the wilderness."));
            return;
        }
        Location safe = findWilderness(player.getWorld(), player.getLocation());
        if (safe == null) {
            safe = player.getWorld().getSpawnLocation();
        }
        player.teleport(safe);
        player.sendMessage(ConfigManager.color("&aUnstuck! Teleported to &f" + formatLocation(safe) + "&a."));
    }

    private void handleWild(Player player) {
        if (!player.hasPermission("blazecore.lands.wild")) {
            player.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
            return;
        }
        if (!plugin.getConfig().getBoolean("lands.rtp-enabled", true)) {
            player.sendMessage(ConfigManager.color("&cRandom teleport is disabled."));
            return;
        }
        Location destination = findWilderness(player.getWorld(), player.getLocation());
        if (destination == null) {
            player.sendMessage(ConfigManager.color("&cCould not find an unclaimed spot. Try again."));
            return;
        }
        player.teleport(destination);
        player.sendMessage(ConfigManager.color("&aTeleported to the wild at &f" + formatLocation(destination) + "&a."));
    }

    private Location findWilderness(World world, Location origin) {
        int min = Math.max(16, plugin.getConfig().getInt("lands.rtp-min-radius", 250));
        int max = Math.max(min + 16, plugin.getConfig().getInt("lands.rtp-max-radius", 5000));
        int baseX = origin.getBlockX() >> 4;
        int baseZ = origin.getBlockZ() >> 4;
        // Try random spots first.
        for (int i = 0; i < 20; i++) {
            int x = baseX + ThreadLocalRandom.current().nextInt(-min, min + 1);
            int z = baseZ + ThreadLocalRandom.current().nextInt(-min, min + 1);
            LandsManager.LandData at = landsManager.getLandAt(new Location(world, x * 16 + 8, 64, z * 16 + 8));
            if (at == null) {
                return safeLocation(world, x * 16 + 8, z * 16 + 8);
            }
        }
        // Then walk outwards in a spiral.
        int limit = Math.max(max, 64);
        for (int radius = 1; radius <= limit; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int x = baseX + dx;
                    int z = baseZ + dz;
                    if (landsManager.getLandAt(new Location(world, x * 16 + 8, 64, z * 16 + 8)) == null) {
                        return safeLocation(world, x * 16 + 8, z * 16 + 8);
                    }
                }
            }
        }
        return null;
    }

    private Location safeLocation(World world, int x, int z) {
        int y = world.getHighestBlockYAt(x, z);
        return new Location(world, x + 0.5, y + 1.0, z + 0.5, 0f, 0f);
    }

    // ------------------------------------------------------------------
    // Bank, taxes, rent, sell
    // ------------------------------------------------------------------

    private void handleBank(Player player, String[] args) {
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (args.length < 2) {
            bankGui.openBankMenu(player, land);
            return;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("info")) {
            player.sendMessage(ConfigManager.color("&6Land bank: &f$" + formatMoney(land.getBankBalance())
                    + " &7tax: &f" + land.getTaxRate() + "% &7rent: &f"
                    + (land.getRentPrice() == null ? "none" : "$" + formatMoney(land.getRentPrice()))));
            return;
        }
        if (action.equals("take")) {
            action = "withdraw";
        }
        if (!action.equals("deposit") && !action.equals("withdraw")) {
            player.sendMessage(configManager.getMessage("lands.bank-usage",
                    "%prefix%&eUsage: /bank <deposit|take|info> <amount>"));
            return;
        }
        if (args.length < 3) {
            player.sendMessage(configManager.getMessage("lands.bank-usage",
                    "%prefix%&eUsage: /bank <deposit|take|info> <amount>"));
            return;
        }
        double amount;
        try {
            amount = Double.parseDouble(args[2]);
        } catch (NumberFormatException ex) {
            player.sendMessage(ConfigManager.color("&cAmount must be a number."));
            return;
        }
        if (amount <= 0) {
            player.sendMessage(ConfigManager.color("&cAmount must be greater than 0."));
            return;
        }
        Economy econ = plugin.getEconomy();
        if (econ == null) {
            player.sendMessage(configManager.getMessage("lands.bank-no-economy",
                    "%prefix%&cBank commands need an economy plugin (Vault)."));
            return;
        }
        if (action.equals("deposit")) {
            if (!econ.has(player, amount)) {
                player.sendMessage(ConfigManager.color("&cYou need &6$" + formatMoney(amount) + " &cto deposit."));
                return;
            }
            econ.withdrawPlayer(player, amount);
            land.depositBank(amount);
            player.sendMessage(configManager.getMessage("lands.bank-deposited",
                            "%prefix%&aDeposited &6$%amount% &ainto Land '&e%land%&a' bank. Bank: &6$%balance%")
                    .replace("%amount%", formatMoney(amount))
                    .replace("%land%", land.getName())
                    .replace("%balance%", formatMoney(land.getBankBalance())));
        } else {
            if (!land.withdrawBank(amount)) {
                player.sendMessage(configManager.getMessage("lands.bank-empty",
                                "%prefix%&cThe Land bank does not have &6$%amount%&c.")
                        .replace("%amount%", formatMoney(amount)));
                return;
            }
            econ.depositPlayer(player, amount);
            player.sendMessage(configManager.getMessage("lands.bank-took",
                            "%prefix%&aTook &6$%amount% &afrom Land '&e%land%&a' bank. Bank: &6$%balance%")
                    .replace("%amount%", formatMoney(amount))
                    .replace("%land%", land.getName())
                    .replace("%balance%", formatMoney(land.getBankBalance())));
        }
        landsManager.saveAll();
    }

    private void handleTaxes(Player player, String[] args) {
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (args.length < 2 || args[1].equalsIgnoreCase("info")) {
            player.sendMessage(ConfigManager.color("&6Tax rate of '&e" + land.getName() + "&6': &f" + land.getTaxRate() + "%"));
            return;
        }
        if (!args[1].equalsIgnoreCase("set") || args.length < 3) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands taxes set <percent>"));
            return;
        }
        double percent;
        try {
            percent = Double.parseDouble(args[2]);
        } catch (NumberFormatException ex) {
            player.sendMessage(ConfigManager.color("&cPercent must be a number."));
            return;
        }
        if (percent < 0 || percent > 100) {
            player.sendMessage(ConfigManager.color("&cPercent must be between 0 and 100."));
            return;
        }
        land.setTaxRate(percent);
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aTax rate set to &e" + percent + "%&a."));
    }

    private void handleRent(Player player, String[] args) {
        String action = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "info";
        if (action.equals("join") || action.equals("leave")) {
            LandsManager.LandData target = args.length >= 3 ? landsManager.getLandByName(args[2]) : null;
            if (target == null) {
                target = landsManager.getLandAt(player.getLocation());
            }
            if (target == null && action.equals("leave")) {
                for (LandsManager.LandData candidate : landsManager.getAllLands()) {
                    if (player.getUniqueId().equals(candidate.getRenterId())) {
                        target = candidate;
                        break;
                    }
                }
            }
            if (target == null) {
                player.sendMessage(ConfigManager.color("&cStand in the Land you want to rent, or name it: "
                        + "&e/lands rent " + action + " <land>"));
                return;
            }
            if (action.equals("join")) {
                extension.rentLand(player, target);
            } else {
                extension.stopRenting(player, target);
            }
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (args.length < 2 || action.equals("info")) {
            player.sendMessage(ConfigManager.color("&6Rent for '&e" + land.getName() + "&6': &f"
                    + (land.getRentPrice() == null ? "disabled" : "$" + formatMoney(land.getRentPrice()) + "/cycle")
                    + " &7renter: &f" + (land.getRenterId() == null ? "none" : nameOf(land.getRenterId()))));
            return;
        }
        if (action.equals("stop")) {
            extension.setLandForRent(player, 0);
            landsManager.saveAll();
            return;
        }
        double price;
        try {
            price = Double.parseDouble(args[1]);
        } catch (NumberFormatException ex) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands rent <price|stop|info|join|leave> [land]"));
            return;
        }
        extension.setLandForRent(player, price);
        landsManager.saveAll();
    }

    private void handleSell(Player player, String[] args) {
        if (args.length >= 2 && args[1].equalsIgnoreCase("buy")) {
            if (args.length < 3) {
                player.sendMessage(ConfigManager.color("&cUsage: /lands sell buy <land>"));
                return;
            }
            LandsManager.LandData target = landsManager.getLandByName(args[2]);
            if (target == null) {
                player.sendMessage(ConfigManager.color("&cNo Land named '&e" + args[2] + "&c'."));
                return;
            }
            extension.buyLand(player, target);
            landsManager.saveAll();
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        if (args.length < 2 || args[1].equalsIgnoreCase("info")) {
            player.sendMessage(ConfigManager.color("&6Sale price of '&e" + land.getName() + "&6': &f"
                    + (land.getSalePrice() == null ? "not for sale" : "$" + land.getSalePrice())));
            return;
        }
        if (args[1].equalsIgnoreCase("stop")) {
            extension.setLandForSale(player, 0);
            landsManager.saveAll();
            return;
        }
        double price;
        try {
            price = Double.parseDouble(args[1]);
        } catch (NumberFormatException ex) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands sell <price|stop|buy <land>|info>"));
            return;
        }
        extension.setLandForSale(player, price);
        landsManager.saveAll();
    }

    // ------------------------------------------------------------------
    // Nations and wars
    // ------------------------------------------------------------------

    private void handleNation(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands nation <create|info|list|invite|accept|leave|ally|enemy>"));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "create" -> {
                if (args.length < 3) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands nation create <name>"));
                    return;
                }
                LandsManager.LandData land = ownedLand(player);
                if (land == null) return;
                if (landsManager.getNationByName(args[2]) != null) {
                    player.sendMessage(ConfigManager.color("&cA nation with that name already exists."));
                    return;
                }
                double cost = plugin.getConfig().getDouble("lands.nations.creation-cost", 25000.0);
                Economy econ = plugin.getEconomy();
                if (econ != null && cost > 0) {
                    if (!econ.has(player, cost)) {
                        player.sendMessage(ConfigManager.color("&cYou need &6$" + cost + " &cto create a nation."));
                        return;
                    }
                    econ.withdrawPlayer(player, cost);
                }
                LandsManager.NationData nation = landsManager.createNation(args[2], player.getUniqueId());
                nation.getMemberLands().add(land.getName());
                land.setNationName(nation.getName());
                landsManager.saveAll();
                player.sendMessage(ConfigManager.color("&aNation '&e" + nation.getName() + "&a' created! Land '&e" + land.getName() + "&a' joined it."));
            }
            case "info" -> {
                String name = args.length >= 3 ? args[2] : null;
                LandsManager.NationData nation = name != null ? landsManager.getNationByName(name) : null;
                if (nation == null) {
                    LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
                    nation = landsManager.getNationOfLand(land);
                }
                if (nation == null) {
                    player.sendMessage(ConfigManager.color("&cYou are not in a nation."));
                    return;
                }
                player.sendMessage(ConfigManager.color("&6&lNATION &8» &e" + nation.getName()));
                player.sendMessage(ConfigManager.color("&7Leader: &f" + nameOf(nation.getCapitalLandOwner())));
                player.sendMessage(ConfigManager.color("&7Lands: &f" + String.join(", ", nation.getMemberLands())));
                player.sendMessage(ConfigManager.color("&7Allies: &f" + (nation.getAllies().isEmpty() ? "none" : String.join(", ", nation.getAllies()))));
                player.sendMessage(ConfigManager.color("&7Enemies: &f" + (nation.getEnemies().isEmpty() ? "none" : String.join(", ", nation.getEnemies()))));
            }
            case "list" -> {
                if (landsManager.getNations().isEmpty()) {
                    player.sendMessage(ConfigManager.color("&7There are no nations yet."));
                    return;
                }
                player.sendMessage(ConfigManager.color("&6Nations: &f" + String.join(", ",
                        landsManager.getNations().values().stream().map(LandsManager.NationData::getName).sorted().toList())));
            }
            case "invite" -> {
                if (args.length < 3) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands nation invite <player>"));
                    return;
                }
                LandsManager.LandData land = ownedLand(player);
                if (land == null) return;
                LandsManager.NationData nation = landsManager.getNationOfLand(land);
                if (nation == null) {
                    player.sendMessage(ConfigManager.color("&cYour Land is not in a nation."));
                    return;
                }
                Player target = Bukkit.getPlayerExact(args[2]);
                if (target == null) {
                    player.sendMessage(ConfigManager.color("&cPlayer '&e" + args[2] + "&c' must be online."));
                    return;
                }
                landsManager.getPendingNationInvites().put(target.getUniqueId(), nation.getName());
                target.sendMessage(ConfigManager.color("&e" + player.getName() + " &ainvited your Land to nation &e" + nation.getName()
                        + "&a. Use &e/lands nation accept&a or &e/lands nation deny&a."));
                player.sendMessage(ConfigManager.color("&aInvite sent to &e" + target.getName() + "&a."));
            }
            case "accept" -> handleAccept(player, args);
            case "deny" -> handleDeny(player, args);
            case "leave" -> {
                LandsManager.LandData land = ownedLand(player);
                if (land == null) return;
                LandsManager.NationData nation = landsManager.getNationOfLand(land);
                if (nation == null) {
                    player.sendMessage(ConfigManager.color("&cYour Land is not in a nation."));
                    return;
                }
                nation.getMemberLands().remove(land.getName());
                land.setNationName(null);
                landsManager.saveAll();
                player.sendMessage(ConfigManager.color("&aYour Land left nation &e" + nation.getName() + "&a."));
            }
            case "ally" -> handleNationRelation(player, args, true);
            case "enemy" -> handleNationRelation(player, args, false);
            default -> player.sendMessage(ConfigManager.color("&cUsage: /lands nation <create|info|list|invite|accept|deny|leave|ally|enemy>"));
        }
    }

    private void handleNationRelation(Player player, String[] args, boolean ally) {
        if (args.length < 3) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands nation " + (ally ? "ally" : "enemy") + " <nation>"));
            return;
        }
        LandsManager.LandData land = ownedLand(player);
        if (land == null) return;
        LandsManager.NationData own = landsManager.getNationOfLand(land);
        if (own == null) {
            player.sendMessage(ConfigManager.color("&cYour Land is not in a nation."));
            return;
        }
        LandsManager.NationData other = landsManager.getNationByName(args[2]);
        if (other == null) {
            player.sendMessage(ConfigManager.color("&cNo nation named '&e" + args[2] + "&c'."));
            return;
        }
        if (other == own) {
            player.sendMessage(ConfigManager.color("&cYou cannot target your own nation."));
            return;
        }
        if (ally) {
            own.getEnemies().remove(other.getName());
            own.getAllies().add(other.getName());
            other.getAllies().add(own.getName());
        } else {
            own.getAllies().remove(other.getName());
            other.getAllies().remove(own.getName());
            own.getEnemies().add(other.getName());
            other.getEnemies().add(own.getName());
        }
        landsManager.saveAll();
        player.sendMessage(ConfigManager.color("&aNation &e" + other.getName() + "&a is now " + (ally ? "an ally" : "an enemy") + "."));
    }

    private void handleWar(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands war <declare|surrender|list> [land]"));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "declare" -> {
                if (!player.hasPermission("blazecore.lands.war")) {
                    player.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                    return;
                }
                if (args.length < 3) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands war declare <land>"));
                    return;
                }
                LandsManager.LandData attacker = ownedLand(player);
                if (attacker == null) return;
                if (!plugin.getConfig().getBoolean("lands.wars.enabled", true)) {
                    player.sendMessage(ConfigManager.color("&cWars are disabled."));
                    return;
                }
                LandsManager.LandData defender = landsManager.getLandByName(args[2]);
                if (defender == null) {
                    player.sendMessage(ConfigManager.color("&cNo Land named '&e" + args[2] + "&c'."));
                    return;
                }
                if (defender == attacker) {
                    player.sendMessage(ConfigManager.color("&cYou cannot declare war on your own Land."));
                    return;
                }
                String key = warKey(attacker.getName(), defender.getName());
                if (landsManager.getActiveWars().containsKey(key)) {
                    player.sendMessage(ConfigManager.color("&cThis war is already active."));
                    return;
                }
                double cost = plugin.getConfig().getDouble("lands.wars.declaration-cost", 10000.0);
                Economy econ = plugin.getEconomy();
                if (econ != null && cost > 0) {
                    if (!econ.has(player, cost)) {
                        player.sendMessage(ConfigManager.color("&cYou need &6$" + cost + " &cto declare war."));
                        return;
                    }
                    econ.withdrawPlayer(player, cost);
                }
                landsManager.getActiveWars().put(key, new LandsManager.ActiveWar(
                        attacker.getName(), defender.getName(), player.getLocation(), 0, System.currentTimeMillis()));
                Bukkit.broadcastMessage(ConfigManager.color("&4&lWAR &8» &e" + attacker.getName() + " &fdeclared war on &c"
                        + defender.getName() + "&f! Capture the flag for &e"
                        + plugin.getConfig().getInt("lands.wars.capture-flag-seconds", 120) + "s&f."));
            }
            case "surrender" -> {
                LandsManager.LandData land = ownedLand(player);
                if (land == null) return;
                List<String> keys = new ArrayList<>(landsManager.getActiveWars().keySet());
                boolean removed = false;
                for (String key : keys) {
                    LandsManager.ActiveWar war = landsManager.getActiveWars().get(key);
                    if (war == null) continue;
                    if (war.defenderLand().equalsIgnoreCase(land.getName()) || war.attackerLand().equalsIgnoreCase(land.getName())) {
                        landsManager.getActiveWars().remove(key);
                        removed = true;
                    }
                }
                player.sendMessage(ConfigManager.color(removed ? "&eWar ended for your Land." : "&cYour Land is not in a war."));
            }
            default -> {
                player.sendMessage(ConfigManager.color("&6Active wars: &f" + landsManager.getActiveWars().size()));
                for (LandsManager.ActiveWar war : landsManager.getActiveWars().values()) {
                    player.sendMessage(ConfigManager.color("&e" + war.attackerLand() + " &fvs &c" + war.defenderLand()
                            + " &7- flag at &f" + formatLocation(war.flagLocation())
                            + " &7progress: &f" + war.captureProgress() + "s"));
                }
            }
        }
    }

    private void handleAdmin(Player player, String[] args) {
        if (!isAdmin(player)) {
            player.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
            return;
        }
        if (args.length < 2) {
            player.sendMessage(ConfigManager.color("&cUsage: /lands admin <delete|unclaim|info|reload> [land]"));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "delete" -> {
                if (args.length < 3) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands admin delete <land>"));
                    return;
                }
                if (landsManager.removeLand(args[2])) {
                    landsManager.saveAll();
                    player.sendMessage(ConfigManager.color("&aLand '&e" + args[2] + "&a' deleted."));
                } else {
                    player.sendMessage(ConfigManager.color("&cNo Land named '&e" + args[2] + "&c'."));
                }
            }
            case "unclaim" -> handleUnclaim(player, args);
            case "info" -> {
                if (args.length < 3) {
                    player.sendMessage(ConfigManager.color("&cUsage: /lands admin info <land>"));
                    return;
                }
                LandsManager.LandData land = landsManager.getLandByName(args[2]);
                if (land == null) {
                    player.sendMessage(ConfigManager.color("&cNo Land named '&e" + args[2] + "&c'."));
                    return;
                }
                showLandInfo(player, land);
            }
            case "reload" -> {
                configManager.loadAll();
                landsManager.loadAll();
                player.sendMessage(configManager.getMessage("reload-success", "&aReloaded!"));
            }
            default -> player.sendMessage(ConfigManager.color("&cUsage: /lands admin <delete|unclaim|info|reload> [land]"));
        }
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private LandsManager.LandData ownedLand(Player player) {
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        if (land == null) {
            player.sendMessage(ConfigManager.color("&cYou do not own a Land yet. Create one with &e/lands create <name>&c."));
        }
        return land;
    }

    private boolean landBelongsToPlayer(LandsManager.LandData land, Player player) {
        return (land.getOwnerId() != null && land.getOwnerId().equals(player.getUniqueId()))
                || land.getMemberRoles().containsKey(player.getUniqueId());
    }

    /**
     * LuckPerms permission node of a subcommand, for example blazecore.lands.claim.
     * Operators can give or take every node in LuckPerms.
     */
    private String permissionNode(String sub) {
        String canonical;
        if (PERMISSION_ALIASES.containsKey(sub)) {
            canonical = PERMISSION_ALIASES.get(sub);
        } else if (SUBCOMMANDS.contains(sub)) {
            canonical = sub;
        } else {
            canonical = "view";
        }
        return "blazecore.lands." + canonical;
    }

    public static List<String> permissionNodes() {
        List<String> nodes = new ArrayList<>();
        for (String sub : SUBCOMMANDS) {
            String canonical = PERMISSION_ALIASES.getOrDefault(sub, sub);
            String node = "blazecore.lands." + canonical;
            if (!nodes.contains(node)) {
                nodes.add(node);
            }
        }
        return nodes;
    }

    private boolean isAdmin(Player player) {
        return player.hasPermission("blazecore.lands.admin") || player.hasPermission("blazecore.admin");
    }

    private UUID resolvePlayerId(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) return online.getUniqueId();
        if (name == null || name.isBlank()) return null;
        OfflinePlayer offline = Bukkit.getOfflinePlayer(name);
        if (offline.isOnline() || offline.hasPlayedBefore()) return offline.getUniqueId();
        return null;
    }

    private String nameOf(UUID uuid) {
        if (uuid == null) return "none";
        Player online = Bukkit.getPlayer(uuid);
        if (online != null) return online.getName();
        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        return offline.getName() != null ? offline.getName() : uuid.toString().substring(0, 8);
    }

    private boolean parseBoolean(String raw, boolean fallback) {
        if (raw == null) return fallback;
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "on", "true", "yes", "allow", "enabled" -> true;
            case "off", "false", "no", "deny", "disabled" -> false;
            default -> fallback;
        };
    }

    private String warKey(String attacker, String defender) {
        return attacker.toLowerCase(Locale.ROOT) + "|" + defender.toLowerCase(Locale.ROOT);
    }

    private String formatMoney(double amount) {
        return String.format(Locale.US, "%,.2f", amount);
    }

    private String formatLocation(Location loc) {
        if (loc == null) return "unknown";
        return (loc.getWorld() != null ? loc.getWorld().getName() + " " : "")
                + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ();
    }

    private void sendHelp(Player player) {
        player.sendMessage(ConfigManager.color("&6&lLANDS HELP"));
        player.sendMessage(ConfigManager.color("&e/lands &7- Open your Land menu"));
        player.sendMessage(ConfigManager.color("&e/lands create <name> &7- Create a Land"));
        player.sendMessage(ConfigManager.color("&e/lands delete <name> confirm &7- Delete your Land"));
        player.sendMessage(ConfigManager.color("&e/lands claim [radius] &7- Claim the chunk you stand in (or a square)"));
        player.sendMessage(ConfigManager.color("&e/lands unclaim [all confirm] &7- Unclaim chunks"));
        player.sendMessage(ConfigManager.color("&e/lands autoclaim &7- Claim chunks as you walk"));
        player.sendMessage(ConfigManager.color("&e/lands selection [pos1|pos2] &7- Land selection corners"));
        player.sendMessage(ConfigManager.color("&e/lands view [land] &7- Info or menu of a Land"));
        player.sendMessage(ConfigManager.color("&e/lands map &7- Chunk map around you"));
        player.sendMessage(ConfigManager.color("&e/lands trust/untrust <player> &7- Manage members"));
        player.sendMessage(ConfigManager.color("&e/lands role <player> <role> &7- Set member role"));
        player.sendMessage(ConfigManager.color("&e/lands accept/deny &7- Answer Land invites"));
        player.sendMessage(ConfigManager.color("&e/lands ban/unban <player> &7- Ban players from your Land"));
        player.sendMessage(ConfigManager.color("&e/lands flag <flag> [on|off] &7- Natural flags"));
        player.sendMessage(ConfigManager.color("&e/lands flag role <role> <flag> [on|off] &7- Role flags"));
        player.sendMessage(ConfigManager.color("&e/lands subarea <create|delete|list|trust> &7- Manage subareas"));
        player.sendMessage(ConfigManager.color("&e/lands spawn / setspawn &7- Land spawn"));
        player.sendMessage(ConfigManager.color("&e/lands unstuck / wild &7- Safe teleport"));
        player.sendMessage(ConfigManager.color("&e/lands chat &7- Toggle Land chat"));
        player.sendMessage(ConfigManager.color("&e/lands claims &7- Chunks used, limit and chunks left"));
        player.sendMessage(ConfigManager.color("&e/lands bank [deposit|take|info] <amount> &7- Land bank"));
        player.sendMessage(ConfigManager.color("&e/lands baltop &7- Lands with the most bank money"));
        player.sendMessage(ConfigManager.color("&e/lands taxes set <percent> &7- Land tax"));
        player.sendMessage(ConfigManager.color("&e/lands rent <price|stop|info> &7- Set Land rent"));
        player.sendMessage(ConfigManager.color("&e/lands rent join|leave [land] &7- Rent or leave a Land"));
        player.sendMessage(ConfigManager.color("&e/lands sell <price|stop|info|buy <land>> &7- Sell a Land"));
        player.sendMessage(ConfigManager.color("&e/lands top &7- Top Lands leaderboard"));
        player.sendMessage(ConfigManager.color("&e/lands nation <create|info|list|invite|accept|deny|leave|ally|enemy> &7- Nations"));
        player.sendMessage(ConfigManager.color("&e/lands war <declare|surrender|list> &7- Wars"));
        player.sendMessage(ConfigManager.color("&e/lands here/list/inspect &7- Land info and your Land list"));
        player.sendMessage(ConfigManager.color("&e/lands invite/kick <player> &7- Invite or remove a member"));
        player.sendMessage(ConfigManager.color("&e/lands rename <name> &7- Rename your Land"));
        player.sendMessage(ConfigManager.color("&e/lands desc <text> &7- Set your Land description"));
        player.sendMessage(ConfigManager.color("&e/lands transfer <player> confirm &7- Give your Land away"));
        player.sendMessage(ConfigManager.color("&e/lands reload &7- Reload Land data"));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        if (args.length == 2) {
            return switch (sub) {
                case "delete", "view", "inspect" -> filter(landNames(), args[1]);
                case "trust", "untrust", "ban", "unban", "role", "kick", "invite", "transfer" -> filter(onlineNames(), args[1]);
                case "selection" -> filter(List.of("pos1", "pos2", "clear"), args[1]);
                case "subarea" -> filter(List.of("create", "delete", "list", "trust"), args[1]);
                case "flag" -> filter(List.of("role"), args[1]);
                case "bank" -> filter(List.of("deposit", "take", "withdraw", "info"), args[1]);
                case "baltop", "banktop", "claims" -> List.of();
                case "taxes" -> filter(List.of("set", "info"), args[1]);
                case "rent" -> filter(List.of("info", "stop", "join", "leave"), args[1]);
                case "sell" -> filter(List.of("info", "stop", "buy"), args[1]);
                case "nation" -> filter(List.of("create", "info", "list", "invite", "accept", "deny", "leave", "ally", "enemy"), args[1]);
                case "war" -> filter(List.of("declare", "surrender", "list"), args[1]);
                case "admin" -> filter(List.of("delete", "unclaim", "info", "reload"), args[1]);
                default -> List.of();
            };
        }
        if (args.length == 3) {
            return switch (sub) {
                case "trust", "role" -> filter(ROLES, args[2]);
                case "flag" -> filter(ROLES, args[2]);
                case "subarea" -> filter(landNames(), args[2]);
                case "nation" -> filter(List.of("create", "info", "list", "invite", "leave", "ally", "enemy"), args[2]);
                case "war" -> filter(landNames(), args[2]);
                case "admin" -> filter(landNames(), args[2]);
                default -> List.of();
            };
        }
        if (args.length == 4) {
            if (sub.equals("flag")) {
                return filter(NATURAL_FLAGS, args[3]);
            }
            if (sub.equals("subarea")) {
                return filter(onlineNames(), args[3]);
            }
        }
        return List.of();
    }

    private List<String> landNames() {
        return landsManager.getAllLands().stream().map(LandsManager.LandData::getName).sorted().toList();
    }

    private List<String> onlineNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).sorted().toList();
    }

    private List<String> filter(List<String> options, String prefix) {
        String lower = prefix == null ? "" : prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String option : options) {
            if (option.toLowerCase(Locale.ROOT).startsWith(lower)) {
                out.add(option);
            }
        }
        return out;
    }
}
