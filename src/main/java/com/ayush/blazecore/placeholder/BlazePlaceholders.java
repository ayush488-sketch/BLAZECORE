package com.ayush.blazecore.placeholder;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.data.PlayerDataManager;
import com.ayush.blazecore.lands.LandsManager;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public final class BlazePlaceholders extends PlaceholderExpansion {

    private final BlazeCorePlugin plugin;
    private final PlayerDataManager dataManager;

    public BlazePlaceholders(BlazeCorePlugin plugin, PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.dataManager = dataManager;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "blazecore";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Ayush";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public @Nullable String onPlaceholderRequest(Player player, @NotNull String params) {
        if (player == null || dataManager == null) {
            return "";
        }
        String lower = params.toLowerCase(Locale.ROOT);
        return switch (lower) {
            case "shards" -> String.valueOf(dataManager.getShards(player.getUniqueId()));
            case "level" -> String.valueOf(dataManager.getLevel(player.getUniqueId()));
            case "kills" -> String.valueOf(dataManager.getKills(player.getUniqueId()));
            case "deaths" -> String.valueOf(dataManager.getDeaths(player.getUniqueId()));
            case "killstreak" -> String.valueOf(dataManager.getKillstreak(player.getUniqueId()));
            case "best_killstreak" -> String.valueOf(dataManager.getBestKillstreak(player.getUniqueId()));
            case "playtime_hours" -> String.format(Locale.US, "%.1f", dataManager.getPlaytimeSeconds(player.getUniqueId()) / 3600.0);
            case "completed_quests" -> String.valueOf(dataManager.getCompletedQuests(player.getUniqueId()).size());
            case "land_name", "land" -> landValue(player, "name");
            case "claims", "claims_used", "land_claims", "land_claims_used" -> landValue(player, "used");
            case "claims_limit", "land_claims_limit" -> landValue(player, "limit");
            case "claims_left", "land_claims_left" -> landValue(player, "left");
            case "land_role" -> landValue(player, "role");
            case "land_nation" -> landValue(player, "nation");
            case "land_members" -> landValue(player, "members");
            case "land_here", "land_at" -> landValue(player, "here");
            case "in_land" -> landValue(player, "in");
            default -> null;
        };
    }

    private String landValue(Player player, String type) {
        LandsManager landsManager = plugin.getLandsManager();
        if (landsManager == null) {
            return "0";
        }
        LandsManager.LandData land = landsManager.getPrimaryLandOf(player.getUniqueId());
        LandsManager.LandData here = landsManager.getLandAt(player.getLocation());
        if ("here".equals(type)) {
            return here != null ? here.getName() : "Wilderness";
        }
        if ("in".equals(type)) {
            return here != null ? "true" : "false";
        }
        if (land == null) {
            return switch (type) {
                case "name" -> "None";
                case "role" -> "NONE";
                case "nation" -> "None";
                case "limit" -> String.valueOf(landsManager.getClaimLimit(player));
                default -> "0";
            };
        }
        int used = land.getChunks().size();
        int limit = landsManager.getClaimLimit(player);
        return switch (type) {
            case "name" -> land.getName();
            case "used" -> String.valueOf(used);
            case "limit" -> String.valueOf(limit);
            case "left" -> limit <= 0 ? "0" : String.valueOf(Math.max(0, limit - used));
            case "role" -> land.getRoleOf(player.getUniqueId());
            case "nation" -> land.getNationName() == null ? "None" : land.getNationName();
            case "members" -> String.valueOf(land.getMemberRoles().size());
            default -> "";
        };
    }
}
