package com.ayush.blazecore.placeholder;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.data.PlayerDataManager;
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
            default -> null;
        };
    }
          }
                                                   
