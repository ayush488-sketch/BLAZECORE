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
            case "land_bank", "land_bank_balance", "land_balance", "bank" -> landValue(player, "bank");
            case "land_bank_formatted", "bank_formatted" -> landValue(player, "bank_formatted");
            case "land_tax", "land_tax_rate" -> landValue(player, "tax");
            case "land_rent", "land_rent_price" -> landValue(player, "rent");
            case "land_owner" -> landValue(player, "owner");
            case "land_chunks", "land_chunks_max" -> landValue(player, "limit");
            case "land_description", "land_desc" -> landValue(player, "description");
            case "land_claim_cost" -> landValue(player, "cost");
            case "land_here_owner" -> landValue(player, "here_owner");
            default -> "";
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
        int limit = landsManager.getClaimLimit(player);
        if ("here_owner".equals(type)) {
            if (here == null || here.getOwnerId() == null) {
                return "None";
            }
            org.bukkit.OfflinePlayer owner = org.bukkit.Bukkit.getOfflinePlayer(here.getOwnerId());
            return owner.getName() != null ? owner.getName() : "None";
        }
        if ("cost".equals(type)) {
            return String.format(Locale.US, "%.2f",
                    plugin.getConfig().getDouble("lands.claim-cost-per-chunk", 0.0));
        }
        if (land == null) {
            return switch (type) {
                case "name" -> "None";
                case "role" -> "NONE";
                case "nation" -> "None";
                case "description" -> "None";
                case "owner" -> "None";
                case "limit" -> String.valueOf(limit);
                case "name_here" -> here != null ? here.getName() : "Wilderness";
                default -> "0";
            };
        }
        int used = land.getChunks().size();
        boolean unlimited = limit <= 0;
        return switch (type) {
            case "name" -> land.getName();
            case "used" -> String.valueOf(used);
            case "limit" -> String.valueOf(limit);
            case "left" -> unlimited ? "unlimited" : String.valueOf(Math.max(0, limit - used));
            case "role" -> land.getRoleOf(player.getUniqueId());
            case "nation" -> land.getNationName() == null ? "None" : land.getNationName();
            case "members" -> String.valueOf(land.getMemberRoles().size());
            case "description" -> land.getDescription();
            case "owner" -> {
                org.bukkit.OfflinePlayer owner = land.getOwnerId() == null
                        ? null : org.bukkit.Bukkit.getOfflinePlayer(land.getOwnerId());
                yield owner == null || owner.getName() == null ? "None" : owner.getName();
            }
            case "bank" -> String.format(Locale.US, "%.2f", land.getBankBalance());
            case "bank_formatted" -> String.format(Locale.US, "%,.2f", land.getBankBalance());
            case "tax" -> String.format(Locale.US, "%.1f", land.getTaxRate());
            case "rent" -> land.getRentPrice() == null
                    ? "0.00" : String.format(Locale.US, "%.2f", land.getRentPrice());
            default -> "";
        };
    }
}
