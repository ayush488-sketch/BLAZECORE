package com.ayush.blazecore.items;

import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * Shared visuals for every custom BLAZECORE item.
 *
 * <p>Each item gets a 1.21.4+ {@code item_model} component and a legacy
 * {@code custom_model_data} number. New clients use the item model, older
 * clients (and Geyser legacy mappings) use the number, so the resource pack
 * works across versions.</p>
 */
public final class CustomItemVisuals {

    public static final int URANIUM_ORE = 1001;
    public static final int FORMIDI_ORE = 1002;
    public static final int PLATINUM_ORE = 1003;
    public static final int URANIUM_INGOT = 1004;
    public static final int FORMIDI_SCRAP = 1005;
    public static final int FORMIDI_INGOT = 1006;
    public static final int PLATINUM_INGOT = 1007;
    public static final int SHARD_SWORD = 1050;
    public static final int SHARD_PICKAXE = 1051;
    public static final int SHARD_AXE = 1052;
    public static final int SELLWAND_LEVEL_1 = 1060;
    public static final int SELLWAND_LEVEL_2 = 1061;

    private static final List<String> SLOT_ORDER = List.of(
            "helmet", "chestplate", "leggings", "boots",
            "sword", "pickaxe", "axe", "shovel", "hoe");

    private CustomItemVisuals() {
    }

    /** Sets both the modern item model and the legacy custom model data. */
    public static void apply(ItemMeta meta, String model, int customModelData) {
        if (meta == null || model == null || model.isBlank()) {
            return;
        }
        NamespacedKey key = NamespacedKey.fromString("blazecore:" + model);
        if (key != null) {
            meta.setItemModel(key);
        }
        if (customModelData >= 0) {
            meta.setCustomModelData(customModelData);
        }
    }

    /** Custom model data for mineral gear. Returns -1 for an unknown slot. */
    public static int gearModelData(String tier, String slot) {
        int base = switch (tier) {
            case "formidi" -> 1020;
            case "platinum" -> 1030;
            default -> 1010;
        };
        int index = SLOT_ORDER.indexOf(slot);
        return index < 0 ? -1 : base + index;
    }

    /** Custom model data for BLAZE special gear. Returns -1 for an unknown slot. */
    public static int blazeModelData(String slot) {
        return switch (slot) {
            case "helmet" -> 1070;
            case "chestplate" -> 1071;
            case "leggings" -> 1072;
            case "boots" -> 1073;
            case "sword" -> 1074;
            case "axe" -> 1075;
            default -> -1;
        };
    }
}
