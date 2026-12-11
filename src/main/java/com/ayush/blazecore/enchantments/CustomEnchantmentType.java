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
    FLYING_BLADE("flying_blade", "Flying Blade", "custom-enchantments.flying-blade", "FLYING_BLADE");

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

    public boolean canApplyTo(Material material) {
        if (material == null) {
            return false;
        }
        String name = material.name();
        return switch (this) {
            case PHOTOSYNTHESIS, THORNS_PLUS -> isArmor(name);
            case POWER_OF_STRENGTH -> name.endsWith("_BOOTS");
            case REPLANTER -> name.endsWith("_HOE");
            case GLIDER -> name.endsWith("_CHESTPLATE");
            case HASTEFUL -> name.endsWith("_PICKAXE");
            case FLYING_BLADE -> material == Material.TRIDENT;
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
            default -> null;
        };
    }
}
