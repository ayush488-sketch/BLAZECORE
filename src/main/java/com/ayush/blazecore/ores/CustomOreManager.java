package com.ayush.blazecore.ores;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.items.CustomItemVisuals;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.SmithingInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.logging.Level;

public final class CustomOreManager implements Listener {

    private enum Ore {
        URANIUM("uranium", Material.DEEPSLATE_DIAMOND_ORE, Material.RAW_IRON,
                "Uranium Ore", "Uranium Ingot", World.Environment.NORMAL, -59, -20, 3.6),
        FORMIDI("formidi", Material.DEEPSLATE_LAPIS_ORE, Material.ANCIENT_DEBRIS,
                "Formidi Ore", "Formidi Scrap", World.Environment.NORMAL, -59, -10, 1.63),
        PLATINUM("platinum", Material.ANCIENT_DEBRIS, Material.RAW_GOLD,
                "Platinum Ore", "Platinum Ingot", World.Environment.NETHER, 8, 119, 100.0);

        private final String id;
        private final Material blockMaterial;
        private final Material itemMaterial;
        private final String oreName;
        private final String productName;
        private final World.Environment environment;
        private final int minY;
        private final int maxY;
        private final double chancePerTwentyChunks;

        Ore(String id, Material blockMaterial, Material itemMaterial, String oreName,
            String productName, World.Environment environment, int minY, int maxY,
            double chancePerTwentyChunks) {
            this.id = id;
            this.blockMaterial = blockMaterial;
            this.itemMaterial = itemMaterial;
            this.oreName = oreName;
            this.productName = productName;
            this.environment = environment;
            this.minY = minY;
            this.maxY = maxY;
            this.chancePerTwentyChunks = chancePerTwentyChunks;
        }
    }

    private enum Tier {
        URANIUM, FORMIDI, PLATINUM
    }

    private record Gear(Material material, String slot) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final NamespacedKey oreItemKey;
    private final NamespacedKey resourceKey;
    private final NamespacedKey gearKey;
    private final NamespacedKey autoSmeltKey;
    private final NamespacedKey generatedChunkKey;
    private final Map<Ore, NamespacedKey> oreCoordinateKeys = new HashMap<>();
    private final Map<String, Integer> chunkProgress = new HashMap<>();
    private final File generationFile;
    private YamlConfiguration generationData;
    private BukkitTask pendingSave;

    public CustomOreManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.oreItemKey = new NamespacedKey(plugin, "custom_ore_item");
        this.resourceKey = new NamespacedKey(plugin, "custom_ore_resource");
        this.gearKey = new NamespacedKey(plugin, "custom_ore_gear");
        this.autoSmeltKey = new NamespacedKey(plugin, "platinum_auto_smelt");
        this.generatedChunkKey = new NamespacedKey(plugin, "custom_ore_chunk_checked");
        for (Ore ore : Ore.values()) {
            oreCoordinateKeys.put(ore, new NamespacedKey(plugin, "custom_ore_" + ore.id + "_coords"));
        }
        this.generationFile = new File(plugin.getDataFolder(), "ore-generation.yml");
        loadGenerationData();
        registerRecipes();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onNewChunk(ChunkLoadEvent event) {
        if (!plugin.getConfig().getBoolean("custom-ores.enabled", true)
                || !event.isNewChunk()) {
            return;
        }
        var chunk = event.getChunk();
        PersistentDataContainer container = chunk.getPersistentDataContainer();
        if (container.has(generatedChunkKey, PersistentDataType.BYTE)) {
            return;
        }
        container.set(generatedChunkKey, PersistentDataType.BYTE, (byte) 1);
        World world = chunk.getWorld();
        if (world.getEnvironment() != World.Environment.NORMAL
                && world.getEnvironment() != World.Environment.NETHER) {
            return;
        }

        String worldId = world.getUID().toString();
        int progress = chunkProgress.merge(worldId, 1, Integer::sum);
        if (progress < 20) {
            scheduleSave();
            return;
        }
        chunkProgress.put(worldId, 0);
        scheduleSave();
        Random random = new Random(world.getSeed() ^ (((long) chunk.getX()) << 32) ^ chunk.getZ());
        for (Ore ore : Ore.values()) {
            if (world.getEnvironment() != ore.environment) {
                continue;
            }
            double chance = plugin.getConfig().getDouble(
                    "custom-ores." + ore.id + ".chance-per-20-chunks",
                    ore.chancePerTwentyChunks);
            if (chance > 0 && chance <= 100 && random.nextDouble(100.0) < chance) {
                generateVein(chunk, ore, random);
            }
        }
    }

    private void generateVein(org.bukkit.Chunk chunk, Ore ore, Random random) {
        int count = 1 + random.nextInt(3);
        int x = random.nextInt(16);
        int z = random.nextInt(16);
        int y = random.nextInt(ore.maxY - ore.minY + 1) + ore.minY;
        PersistentDataContainer data = chunk.getPersistentDataContainer();
        List<String> coordinates = readCoordinates(data, ore);

        for (int i = 0; i < count; i++) {
            int placeX = Math.max(0, Math.min(15, x + (i == 0 ? 0 : random.nextInt(3) - 1)));
            int placeZ = Math.max(0, Math.min(15, z + (i == 0 ? 0 : random.nextInt(3) - 1)));
            int placeY = Math.max(ore.minY, Math.min(ore.maxY, y + (i == 0 ? 0 : random.nextInt(3) - 1)));
            Block block = chunk.getBlock(placeX, placeY, placeZ);
            if (!isReplaceableHost(block.getType(), ore)) {
                continue;
            }
            block.setType(ore.blockMaterial, false);
            coordinates.add(placeX + "," + placeY + "," + placeZ);
        }
        if (!coordinates.isEmpty()) {
            data.set(oreCoordinateKeys.get(ore), PersistentDataType.STRING, String.join(";", coordinates));
        }
    }

    private boolean isReplaceableHost(Material material, Ore ore) {
        return switch (ore) {
            case URANIUM, FORMIDI -> material == Material.DEEPSLATE || material == Material.TUFF;
            case PLATINUM -> material == Material.NETHERRACK || material == Material.BASALT
                    || material == Material.BLACKSTONE;
        };
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onCustomOreBreak(BlockBreakEvent event) {
        Ore ore = oreAt(event.getBlock());
        if (ore == null) {
            return;
        }
        event.setDropItems(false);
        List<String> coordinates = readCoordinates(event.getBlock().getChunk().getPersistentDataContainer(), ore);
        coordinates.remove(localCoordinate(event.getBlock()));
        PersistentDataContainer chunkData = event.getBlock().getChunk().getPersistentDataContainer();
        if (coordinates.isEmpty()) {
            chunkData.remove(oreCoordinateKeys.get(ore));
        } else {
            chunkData.set(oreCoordinateKeys.get(ore), PersistentDataType.STRING, String.join(";", coordinates));
        }
        if (event.getPlayer().getGameMode() != GameMode.CREATIVE) {
            event.getBlock().getWorld().dropItemNaturally(event.getBlock().getLocation(), createOreItem(ore));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onAutoSmelt(BlockDropItemEvent event) {
        ItemStack tool = event.getPlayer().getInventory().getItemInMainHand();
        if (!plugin.getConfig().getBoolean("custom-ores.enabled", true) || !isAutoSmeltPickaxe(tool)) {
            return;
        }
        for (Item dropped : event.getItems()) {
            ItemStack stack = dropped.getItemStack();
            ItemStack smelted = smelt(stack);
            if (smelted != null) {
                dropped.setItemStack(smelted);
            }
        }
    }

    private ItemStack smelt(ItemStack input) {
        Ore customOre = oreForItem(input);
        if (customOre != null) {
            if (customOre == Ore.URANIUM) {
                return createResource(Material.IRON_INGOT, "uranium_ingot", "Uranium Ingot",
                        "&bA tough, blue alloy for durable armor.", 1);
            }
            if (customOre == Ore.FORMIDI) {
                return createResource(Material.NETHERITE_SCRAP, "formidi_scrap", "Formidi Scrap",
                        "&5Rare scrap used to forge Formidi gear.", 1);
            }
            return createResource(Material.GOLD_INGOT, "platinum_ingot", "Platinum Ingot",
                    "&fPlatinum alloy for Formidi upgrades and auto-smelting tools.", 1);
        }
        if (input.hasItemMeta()) {
            return null;
        }
        for (Recipe recipe : Bukkit.getRecipesFor(new ItemStack(input.getType()))) {
            if (recipe instanceof CookingRecipe<?> cooking
                    && cooking.getInput().getType() == input.getType()
                    && (cooking instanceof FurnaceRecipe || cooking instanceof BlastingRecipe)) {
                ItemStack result = cooking.getResult().clone();
                result.setAmount(Math.min(result.getMaxStackSize(), result.getAmount() * input.getAmount()));
                return result;
            }
        }
        return null;
    }

    private void registerRecipes() {
        registerSmeltingRecipe("uranium_ore_smelt",
                createOreItem(Ore.URANIUM),
                createResource(Material.IRON_INGOT, "uranium_ingot", "Uranium Ingot",
                        "&bA tough, blue alloy for durable armor.", 1));
        registerSmeltingRecipe("formidi_ore_smelt",
                createOreItem(Ore.FORMIDI),
                createResource(Material.NETHERITE_SCRAP, "formidi_scrap", "Formidi Scrap",
                        "&5Rare scrap used to forge Formidi gear.", 1));
        registerSmeltingRecipe("platinum_ore_smelt",
                createOreItem(Ore.PLATINUM),
                createResource(Material.GOLD_INGOT, "platinum_ingot", "Platinum Ingot",
                        "&fPlatinum alloy for Formidi upgrades and auto-smelting tools.", 1));

        ShapelessRecipe formidiIngot = new ShapelessRecipe(key("formidi_ingot"),
                createResource(Material.NETHERITE_INGOT, "formidi_ingot", "Formidi Ingot",
                        "&5Forged from Formidi scrap and gold.", 1));
        ItemStack scrap = createResource(Material.NETHERITE_SCRAP, "formidi_scrap", "Formidi Scrap",
                "&5Rare scrap used to forge Formidi gear.", 1);
        for (int i = 0; i < 4; i++) {
            formidiIngot.addIngredient(new RecipeChoice.ExactChoice(scrap));
            formidiIngot.addIngredient(Material.GOLD_INGOT);
        }
        addRecipe(formidiIngot);

        for (Tier tier : List.of(Tier.URANIUM, Tier.FORMIDI)) {
            registerGearRecipes(tier);
        }
    }

    private void registerSmeltingRecipe(String name, ItemStack input, ItemStack output) {
        FurnaceRecipe recipe = new FurnaceRecipe(key(name), output, new RecipeChoice.ExactChoice(input), 1.0f, 200);
        addRecipe(recipe);
        addRecipe(new BlastingRecipe(key(name + "_blast"), output, new RecipeChoice.ExactChoice(input), 1.0f, 100));
    }

    private void registerGearRecipes(Tier tier) {
        Material ingotMaterial = tier == Tier.URANIUM ? Material.IRON_INGOT : Material.NETHERITE_INGOT;
        String id = tier == Tier.URANIUM ? "uranium_ingot" : "formidi_ingot";
        String name = tier == Tier.URANIUM ? "Uranium Ingot" : "Formidi Ingot";
        String description = tier == Tier.URANIUM
                ? "&bA tough, blue alloy for durable armor."
                : "&5Forged from Formidi scrap and gold.";
        ItemStack ingot = createResource(ingotMaterial, id, name, description, 1);

        for (Gear gear : gearTypes()) {
            ShapedRecipe recipe = new ShapedRecipe(key(tier.name().toLowerCase(Locale.ROOT) + "_" + gear.slot()), createGear(tier, gear));
            switch (gear.slot()) {
                case "helmet" -> recipe.shape("III", "I I");
                case "chestplate" -> recipe.shape("I I", "III", "III");
                case "leggings" -> recipe.shape("III", "I I", "I I");
                case "boots" -> recipe.shape("I I", "I I");
                case "sword" -> recipe.shape("I", "I", "S");
                case "pickaxe" -> recipe.shape("III", " S ", " S ");
                case "axe" -> recipe.shape("II", "IS", " S");
                case "shovel" -> recipe.shape("I", "S", "S");
                case "hoe" -> recipe.shape("II", " S", " S");
                default -> throw new IllegalStateException("Unknown gear recipe: " + gear.slot());
            }
            recipe.setIngredient('I', new RecipeChoice.ExactChoice(ingot));
            if (shapeUsesStick(gear.slot())) {
                recipe.setIngredient('S', Material.STICK);
            }
            addRecipe(recipe);
        }
    }

    private boolean shapeUsesStick(String slot) {
        return switch (slot) {
            case "sword", "pickaxe", "axe", "shovel", "hoe" -> true;
            default -> false;
        };
    }

    private List<Gear> gearTypes() {
        List<Gear> gear = new ArrayList<>();
        Material[] materials = {Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE,
                Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS, Material.NETHERITE_SWORD,
                Material.NETHERITE_PICKAXE, Material.NETHERITE_AXE, Material.NETHERITE_SHOVEL,
                Material.NETHERITE_HOE};
        String[] slots = {"helmet", "chestplate", "leggings", "boots", "sword", "pickaxe", "axe", "shovel", "hoe"};
        for (int i = 0; i < materials.length; i++) {
            gear.add(new Gear(materials[i], slots[i]));
        }
        return gear;
    }

    private ItemStack createGear(Tier tier, Gear gear) {
        ItemStack item = new ItemStack(gear.material());
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        String tierName = tier == Tier.URANIUM ? "Uranium" : "Formidi";
        String id = tier.name().toLowerCase(Locale.ROOT) + ":" + gear.slot();
        meta.setDisplayName(ConfigManager.color((tier == Tier.URANIUM ? "&b&l" : "&5&l")
                + tierName + " " + capitalize(gear.slot())));
        meta.setLore(List.of(ConfigManager.color(tier == Tier.URANIUM
                ? "&7Durable blue alloy gear."
                : "&7Forged Formidi gear with enhanced durability.")));
        meta.getPersistentDataContainer().set(gearKey, PersistentDataType.STRING, id);
        String tierId = tier.name().toLowerCase(Locale.ROOT);
        CustomItemVisuals.apply(meta, tierId + "_" + gear.slot(),
                CustomItemVisuals.gearModelData(tierId, gear.slot()));
        setArmorModel(meta, tierId, gear);
        applyGearBonuses(meta, gear, tier == Tier.URANIUM ? 1.0 : 2.0, 1.0,
                tierId);
        meta.addEnchant(Enchantment.UNBREAKING, tier == Tier.URANIUM ? 1 : 2, true);
        if (tier == Tier.FORMIDI && gear.slot().equals("pickaxe")) {
            meta.addEnchant(Enchantment.EFFICIENCY, 1, true);
        }
        item.setItemMeta(meta);
        return item;
    }

    private void applyGearBonuses(ItemMeta meta, Gear gear, double armor, double toughness, String modifierPrefix) {
        if (gear.slot().equals("helmet") || gear.slot().equals("chestplate")
                || gear.slot().equals("leggings") || gear.slot().equals("boots")) {
            EquipmentSlotGroup slot = switch (gear.slot()) {
                case "helmet" -> EquipmentSlotGroup.HEAD;
                case "chestplate" -> EquipmentSlotGroup.CHEST;
                case "leggings" -> EquipmentSlotGroup.LEGS;
                default -> EquipmentSlotGroup.FEET;
            };
            meta.addAttributeModifier(Attribute.ARMOR, new AttributeModifier(
                    key(modifierPrefix + "_armor_" + gear.slot()), armor, AttributeModifier.Operation.ADD_NUMBER, slot));
            meta.addAttributeModifier(Attribute.ARMOR_TOUGHNESS, new AttributeModifier(
                    key(modifierPrefix + "_toughness_" + gear.slot()), toughness, AttributeModifier.Operation.ADD_NUMBER, slot));
        }
        if (meta instanceof Damageable damageable) {
            damageable.setDamage(0);
        }
    }

    private ItemStack upgradeGear(ItemStack base, ItemStack upgrade) {
        String id = base.getItemMeta().getPersistentDataContainer().get(gearKey, PersistentDataType.STRING);
        String upgradeId = getResourceId(upgrade);
        if (id == null) {
            if (upgradeId.equals("uranium_ingot") && isDiamondGear(base.getType())) {
                return upgradeGearItem(Tier.URANIUM, base);
            }
            return null;
        }
        if (id.startsWith("uranium:") && upgradeId.equals("formidi_ingot")) {
            return upgradeGearItem(Tier.FORMIDI, base);
        }
        if (id.startsWith("formidi:") && upgradeId.equals("platinum_ingot")) {
            ItemStack improved = base.clone();
            ItemMeta meta = improved.getItemMeta();
            if (meta == null) {
                return null;
            }
            Gear gear = gearFor(base.getType());
            CustomItemVisuals.apply(meta, "platinum_" + gear.slot(),
                    CustomItemVisuals.gearModelData("platinum", gear.slot()));
            setArmorModel(meta, "platinum", gear);
            applyGearBonuses(meta, gear, 1.0, 1.0, "platinum");
            meta.addEnchant(Enchantment.UNBREAKING,
                    meta.getEnchantLevel(Enchantment.UNBREAKING) + 1, true);
            meta.setDisplayName(ConfigManager.color("&f&lPlatinum " + capitalize(gear.slot())));
            List<String> lore = new ArrayList<>(meta.hasLore() && meta.getLore() != null ? meta.getLore() : List.of());
            lore.add(ConfigManager.color("&fImproved protection with platinum alloy."));
            if (gear.slot().equals("pickaxe")) {
                meta.getPersistentDataContainer().set(autoSmeltKey, PersistentDataType.BYTE, (byte) 1);
                lore.add(ConfigManager.color("&eAuto-smelts mined blocks."));
            }
            meta.setLore(lore);
            improved.setItemMeta(meta);
            return improved;
        }
        return null;
    }

    private ItemStack upgradeGearItem(Tier tier, ItemStack base) {
        ItemStack upgraded = createGear(tier, gearFor(base.getType()));
        for (Map.Entry<Enchantment, Integer> entry : base.getEnchantments().entrySet()) {
            int level = Math.max(entry.getValue(), upgraded.getEnchantmentLevel(entry.getKey()));
            upgraded.addUnsafeEnchantment(entry.getKey(), level);
        }
        return upgraded;
    }

    private void setArmorModel(ItemMeta meta, String asset, Gear gear) {
        boolean armor = gear.slot().equals("helmet") || gear.slot().equals("chestplate")
                || gear.slot().equals("leggings") || gear.slot().equals("boots");
        if (!armor) {
            return;
        }
        // Keep the base item's slot (head/chest/legs/feet); only swap the model.
        EquippableComponent equippable = meta.getEquippable();
        equippable.setModel(key(asset));
        meta.setEquippable(equippable);
    }

    private Gear gearFor(Material material) {
        String name = material.name();
        String slot = name.endsWith("_HELMET") ? "helmet"
                : name.endsWith("_CHESTPLATE") ? "chestplate"
                : name.endsWith("_LEGGINGS") ? "leggings"
                : name.endsWith("_BOOTS") ? "boots"
                : name.endsWith("_SWORD") ? "sword"
                : name.endsWith("_PICKAXE") ? "pickaxe"
                : name.endsWith("_AXE") ? "axe"
                : name.endsWith("_SHOVEL") ? "shovel" : "hoe";
        return new Gear(material, slot);
    }

    private boolean isDiamondGear(Material material) {
        return switch (material) {
            case DIAMOND_HELMET, DIAMOND_CHESTPLATE, DIAMOND_LEGGINGS, DIAMOND_BOOTS,
                    DIAMOND_SWORD, DIAMOND_PICKAXE, DIAMOND_AXE, DIAMOND_SHOVEL, DIAMOND_HOE -> true;
            default -> false;
        };
    }

    @EventHandler
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        if (!plugin.getConfig().getBoolean("custom-ores.enabled", true)) {
            return;
        }
        SmithingInventory inventory = event.getInventory();
        ItemStack base = inventory.getInputEquipment();
        ItemStack upgrade = inventory.getInputMineral();
        if (inventory.getInputTemplate() != null && !inventory.getInputTemplate().getType().isAir()) {
            return;
        }
        event.setResult(null);
        if (base == null || upgrade == null || base.getType().isAir() || upgrade.getType().isAir()) {
            return;
        }
        ItemStack result = upgradeGear(base, upgrade);
        if (result != null) {
            event.setResult(result);
        }
    }

    @EventHandler
    public void onSmithingClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory() instanceof SmithingInventory inventory)
                || event.getRawSlot() != 3 || !plugin.getConfig().getBoolean("custom-ores.enabled", true)) {
            return;
        }
        ItemStack result = event.getCurrentItem();
        if (result == null || result.getType().isAir() || !result.hasItemMeta()
                || !result.getItemMeta().getPersistentDataContainer().has(gearKey, PersistentDataType.STRING)) {
            return;
        }
        ItemStack base = inventory.getInputEquipment();
        ItemStack upgrade = inventory.getInputMineral();
        ItemStack checked = base == null || upgrade == null ? null : upgradeGear(base, upgrade);
        if (checked == null || !checked.isSimilar(result)) {
            event.setCancelled(true);
            return;
        }
        event.setCancelled(true);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(result.clone());
        for (ItemStack extra : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), extra);
        }
        inventory.setItem(1, null);
        inventory.setItem(2, null);
        inventory.setItem(3, null);
        player.updateInventory();
    }

    private boolean isAutoSmeltPickaxe(ItemStack tool) {
        return tool != null && tool.getType().name().endsWith("_PICKAXE")
                && tool.hasItemMeta()
                && tool.getItemMeta().getPersistentDataContainer().has(autoSmeltKey, PersistentDataType.BYTE);
    }

    private void addRecipe(Recipe recipe) {
        NamespacedKey recipeKey = recipe instanceof ShapedRecipe shaped ? shaped.getKey()
                : recipe instanceof ShapelessRecipe shapeless ? shapeless.getKey()
                : recipe instanceof FurnaceRecipe furnace ? furnace.getKey()
                : recipe instanceof BlastingRecipe blasting ? blasting.getKey() : null;
        if (recipeKey != null) {
            Bukkit.removeRecipe(recipeKey);
        }
        Bukkit.addRecipe(recipe);
    }

    private NamespacedKey key(String value) {
        return new NamespacedKey(plugin, value);
    }

    private ItemStack createOreItem(Ore ore) {
        ItemStack item = new ItemStack(ore.itemMaterial);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color("&b&l" + ore.oreName));
            int modelData = switch (ore) {
                case URANIUM -> CustomItemVisuals.URANIUM_ORE;
                case FORMIDI -> CustomItemVisuals.FORMIDI_ORE;
                case PLATINUM -> CustomItemVisuals.PLATINUM_ORE;
            };
            CustomItemVisuals.apply(meta, ore.id + "_ore", modelData);
            meta.setLore(List.of(message("ores." + ore.id + "-ore-description",
                    "&7Smelt to obtain &f" + ore.productName + "&7.")));
            meta.getPersistentDataContainer().set(oreItemKey, PersistentDataType.STRING, ore.id);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createResource(Material material, String id, String name, String description, int amount) {
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color("&b&l" + name));
            String descriptionPath = switch (id) {
                case "uranium_ingot" -> "ores.uranium-ingot-description";
                case "formidi_scrap" -> "ores.formidi-scrap-description";
                case "formidi_ingot" -> "ores.formidi-ingot-description";
                case "platinum_ingot" -> "ores.platinum-ingot-description";
                default -> null;
            };
            meta.setLore(List.of(descriptionPath == null
                    ? ConfigManager.color("&7" + description) : message(descriptionPath, "&7" + description)));
            if (descriptionPath != null) {
                int modelData = switch (id) {
                    case "uranium_ingot" -> CustomItemVisuals.URANIUM_INGOT;
                    case "formidi_scrap" -> CustomItemVisuals.FORMIDI_SCRAP;
                    case "formidi_ingot" -> CustomItemVisuals.FORMIDI_INGOT;
                    default -> CustomItemVisuals.PLATINUM_INGOT;
                };
                CustomItemVisuals.apply(meta, id, modelData);
            }
            meta.getPersistentDataContainer().set(resourceKey, PersistentDataType.STRING, id);
            item.setItemMeta(meta);
        }
        return item;
    }

    private Ore oreForItem(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return null;
        }
        String id = item.getItemMeta().getPersistentDataContainer().get(oreItemKey, PersistentDataType.STRING);
        if (id == null) {
            return null;
        }
        for (Ore ore : Ore.values()) {
            if (ore.id.equals(id)) {
                return ore;
            }
        }
        return null;
    }

    private String getResourceId(ItemStack item) {
        return item.hasItemMeta()
                ? item.getItemMeta().getPersistentDataContainer().getOrDefault(resourceKey, PersistentDataType.STRING, "")
                : "";
    }

    private Ore oreAt(Block block) {
        if (!plugin.getConfig().getBoolean("custom-ores.enabled", true)) {
            return null;
        }
        for (Ore ore : Ore.values()) {
            if (block.getType() != ore.blockMaterial) {
                continue;
            }
            if (readCoordinates(block.getChunk().getPersistentDataContainer(), ore)
                    .contains(localCoordinate(block))) {
                return ore;
            }
        }
        return null;
    }

    private String localCoordinate(Block block) {
        return (block.getX() & 15) + "," + block.getY() + "," + (block.getZ() & 15);
    }

    private List<String> readCoordinates(PersistentDataContainer data, Ore ore) {
        String value = data.get(oreCoordinateKeys.get(ore), PersistentDataType.STRING);
        return value == null || value.isBlank()
                ? new ArrayList<>() : new ArrayList<>(List.of(value.split(";")));
    }

    private void loadGenerationData() {
        if (!generationFile.exists()) {
            File parent = generationFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                plugin.getLogger().severe("Could not create data directory for custom ore generation.");
                generationData = new YamlConfiguration();
                return;
            }
        }
        generationData = YamlConfiguration.loadConfiguration(generationFile);
        var section = generationData.getConfigurationSection("world-chunk-progress");
        if (section != null) {
            for (String worldId : section.getKeys(false)) {
                chunkProgress.put(worldId, Math.max(0, Math.min(19, section.getInt(worldId, 0))));
            }
        }
    }

    private void scheduleSave() {
        if (pendingSave != null) {
            return;
        }
        pendingSave = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pendingSave = null;
            saveGenerationData();
        }, 100L);
    }

    public void saveGenerationData() {
        if (generationData == null) {
            return;
        }
        generationData.set("world-chunk-progress", null);
        for (Map.Entry<String, Integer> entry : chunkProgress.entrySet()) {
            generationData.set("world-chunk-progress." + entry.getKey(), entry.getValue());
        }
        try {
            generationData.save(generationFile);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not save ore-generation.yml.", exception);
        }
    }

    private String capitalize(String value) {
        return value.substring(0, 1).toUpperCase(Locale.ROOT) + value.substring(1);
    }

    private String message(String path, String fallback) {
        return configManager.getMessage(path, fallback);
    }
}
