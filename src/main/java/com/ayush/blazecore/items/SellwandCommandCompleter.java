package com.ayush.blazecore.items;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

public final class SellwandCommandCompleter implements TabCompleter {

    private final boolean isSellwand;

    public SellwandCommandCompleter(boolean isSellwand) {
        this.isSellwand = isSellwand;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("give");
        }
        if (args.length == 2 && "give".equalsIgnoreCase(args[0])) {
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                names.add(p.getName());
            }
            return names;
        }
        if (args.length == 3 && "give".equalsIgnoreCase(args[0])) {
            if (isSellwand) {
                return List.of("1", "2");
            }
            return List.of("PRIMAL_SPEAR", "BLAZE_BLADE", "BLAZE_AXE", "BLAZE_HELMET", "BLAZE_CHESTPLATE", "BLAZE_LEGGINGS", "BLAZE_BOOTS");
        }
        if (args.length == 4 && "give".equalsIgnoreCase(args[0])) {
            return List.of("1", "5", "10");
        }
        return List.of();
    }
                           }
      
