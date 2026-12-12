package com.ayush.blazecore.enchantments;

import org.bukkit.Material;

import java.util.Locale;

public enum CustomEnchantmentType {
    PHOTOSYNTHESIS("photosynthesis", "Photosynthesis", "custom-enchantments.photosynthesis", "PHOTOSYNTHESIS"),
    POWER_OF_STRENGTH("power_of_strength", "The Power of Strength", "custom-enchantments.power-of-strength", "POWER_OF_STRENGTH"),
    REPLANTER("replanter", "The Replanter", "custom-enchantments.replanter", "REPLANTER"),
    GLIDER("glider", "Glider", "custom-enchantments.glider", "GLIDER"),
    HASTEFUL("hasteful", "Hasteful", "custom-enchantments.hasteful", "HASTEFUL"),
    THORNS_PLUS("thorns_plus", "Thorns+", "custom-enchantments.thorns-plus", "THORNS_PLUS"),
    FLYING_BLADE("flying_blade", "Flying Blade", "custom-enchantments.flying-blade", "FLYING_BLADE"),
    GLASS_BREAKER("glass_breaker", "Glass Breaker", "custom-enchantments.glass-breaker", "GLASS_BREAKER"),
    LUCKY_HARVEST("lucky_harvest", "Lucky Harvest", "custom-enchantments.lucky-harvest", "LUCKY_HARVEST"),
    SHOCKWAVE("shockwave", "Shockwave", "custom-enchantments.shockwave", "SHOCKWAVE"),
    FROSTWALKER_PLUS("frostwalker_plus", "Frostwalker+", "custom-enchantments.frostwalker-plus", "FROSTWALKER_PLUS"),
    THE_LIGHTNER("the_lightner", "THE LIGHTNER", "custom-enchantments.the-lightner", "THE_LIGHTNER");

    private final String id;
    private final String displayName;
    private final String messagePath;
    private final String lootChancePath;

    CustomEnchantmentType(String id, String displayName, String messagePath, String lootChancePath) {
        this.id = id;
        this.displayName = displayName;
        this.messagePath = messagePath;
        this.lootChancePath = lootChancePath;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    public String messagePath() {
        return messagePath;
    }

    public String lootChancePath() {
        return lootChancePath;
    }

    public int maxLevel() {
        return this == GLASS_BREAKER ? 3 : 1;
    }

    public boolean canApplyTo(Material material) {
        if (material == null) {
            return false;
        }
        String name = material.name();
        return switch (this) {
            case PHOTOSYNTHESIS, THORNS_PLUS -> isArmor(name);
            case POWER_OF_STRENGTH, FROSTWALKER_PLUS -> name.endsWith("_BOOTS");
            case REPLANTER -> name.endsWith("_HOE");
            case GLIDER -> name.endsWith("_CHESTPLATE");
            case HASTEFUL -> name.endsWith("_PICKAXE");
            case FLYING_BLADE -> material == Material.TRIDENT;
            case GLASS_BREAKER -> name.endsWith("_PICKAXE") || name.endsWith("_SHOVEL")
                    || name.endsWith("_HOE");
            case LUCKY_HARVEST -> name.endsWith("_HOE") || name.endsWith("_PICKAXE");
            case SHOCKWAVE -> material == Material.MACE;
            case THE_LIGHTNER -> material == Material.TRIDENT;
        };
    }

    private boolean isArmor(String name) {
        return name.endsWith("_HELMET") || name.endsWith("_CHESTPLATE")
                || name.endsWith("_LEGGINGS") || name.endsWith("_BOOTS");
    }

    public static CustomEnchantmentType parse(String value) {
        if (value == null) {
            return null;
        }
        String normalized = value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return switch (normalized) {
            case "photosynthesis" -> PHOTOSYNTHESIS;
            case "powerofstrength", "strength", "strengthpower" -> POWER_OF_STRENGTH;
            case "replanter" -> REPLANTER;
            case "glider" -> GLIDER;
            case "hasteful" -> HASTEFUL;
            case "thornsplus", "thorns" -> THORNS_PLUS;
            case "flyingblade" -> FLYING_BLADE;
            case "glassbreaker" -> GLASS_BREAKER;
            case "luckyharvest", "lucky" -> LUCKY_HARVEST;
            case "shockwave", "sonicboom" -> SHOCKWAVE;
            case "frostwalkerplus", "frostwalker" -> FROSTWALKER_PLUS;
            case "thelightner", "lightner" -> THE_LIGHTNER;
            default -> null;
        };
    }
}
