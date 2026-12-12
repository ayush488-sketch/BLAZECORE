package com.ayush.blazecore.enchantments;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Villager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.World;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public final class CustomEnchantmentManager implements Listener, CommandExecutor, TabCompleter {

    private record RiptideRun(long expiresAt, Set<java.util.UUID> hitPlayers) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final NamespacedKey bookTypeKey;
    private final Map<java.util.UUID, RiptideRun> riptideRuns = new HashMap<>();
    private final Set<java.util.UUID> gliderActive = new HashSet<>();
    private final Map<java.util.UUID, Long> shockwaveCooldowns = new HashMap<>();
    private final Map<java.util.UUID, Long> lightnerCooldowns = new HashMap<>();
    private final NamespacedKey glassSpeedKey;
    private final NamespacedKey levelKey;
    private boolean applyingRetaliation;
    private boolean applyingShockwave;

    public CustomEnchantmentManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.bookTypeKey = new NamespacedKey(plugin, "custom_enchantment_book");
        this.glassSpeedKey = new NamespacedKey(plugin, "glass_breaker_speed");
        this.levelKey = new NamespacedKey(plugin, "custom_enchant_level");
        startPassiveEffects();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!sender.isOp()) {
            sender.sendMessage(configManager.getMessage("no-permission", "%prefix%&cYou do not have permission to use this command."));
            return true;
        }
        if (!isEnabled()) {
            sender.sendMessage(ConfigManager.color("&cCustom enchantments are disabled."));
            return true;
        }
        if (args.length >= 2 && "apply".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can do that."));
                return true;
            }
            CustomEnchantmentType type = CustomEnchantmentType.parse(args[1]);
            ItemStack hand = player.getInventory().getItemInMainHand();
            if (type == null || !type.canApplyTo(hand.getType())) {
                player.sendMessage(configManager.getMessage("custom-enchantments.invalid-type",
                        "%prefix%&cThat enchantment cannot go on the item in your hand."));
                return true;
            }
            int level = 1;
            if (args.length >= 3) {
                try {
                    level = Math.min(type.maxLevel(), Math.max(1, Integer.parseInt(args[2])));
                } catch (NumberFormatException ignored) {
                }
            }
            ItemStack result = buildResult(hand, type, level);
            if (result != null) {
                player.getInventory().setItemInMainHand(result);
                player.sendMessage(configManager.getMessage("custom-enchantments.applied",
                                "%prefix%&aApplied &d%enchantment% &ato your item.")
                        .replace("%enchantment%", type.displayName()
                                + (level > 1 ? " " + roman(level) : "")));
            }
            return true;
        }
        if (args.length < 4 || !"give".equalsIgnoreCase(args[0])) {
            sender.sendMessage(configManager.getMessage("custom-enchantments.usage",
                    "%prefix%&eUsage: /customenchantment give <player> <type> <amount> [level] | /customenchantment apply <type> [level]"));
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(configManager.getMessage("player-not-found", "%prefix%&cPlayer '&f%player%&c' was not found or is offline.")
                    .replace("%player%", args[1]));
            return true;
        }
        CustomEnchantmentType type = CustomEnchantmentType.parse(args[2]);
        if (type == null) {
            sender.sendMessage(configManager.getMessage("custom-enchantments.invalid-type",
                    "%prefix%&cUnknown enchantment type. Use /customenchantment give <player> <type> <amount>."));
            return true;
        }
        int amount;
        try {
            amount = Integer.parseInt(args[3]);
            if (amount < 1 || amount > 4096) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            sender.sendMessage(configManager.getMessage("custom-enchantments.invalid-amount",
                    "%prefix%&cAmount must be between 1 and 4096."));
            return true;
        }

        int level = 1;
        if (args.length >= 5) {
            try {
                level = Math.min(type.maxLevel(), Math.max(1, Integer.parseInt(args[4])));
            } catch (NumberFormatException ignored) {
            }
        }
        ItemStack book = createBook(type, level);
        int remaining = amount;
        while (remaining > 0) {
            int stackAmount = Math.min(remaining, book.getMaxStackSize());
            ItemStack stack = book.clone();
            stack.setAmount(stackAmount);
            Map<Integer, ItemStack> overflow = target.getInventory().addItem(stack);
            for (ItemStack excess : overflow.values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), excess);
            }
            remaining -= stackAmount;
        }
        target.sendMessage(configManager.getMessage("custom-enchantments.received",
                        "%prefix%&aYou received &e%amount%x %enchantment%&a.")
                .replace("%amount%", String.valueOf(amount))
                .replace("%enchantment%", type.displayName()));
        sender.sendMessage(configManager.getMessage("custom-enchantments.given",
                        "%prefix%&aGave &e%amount%x %enchantment% &ato &f%player%&a.")
                .replace("%amount%", String.valueOf(amount))
                .replace("%enchantment%", type.displayName())
                .replace("%player%", target.getName()));
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!sender.isOp()) {
            return List.of();
        }
        if (args.length == 1) {
            return List.of("give");
        }
        if (args.length == 2) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        if (args.length == 3) {
            return List.of("photosynthesis", "power_of_strength", "replanter", "glider",
                    "hasteful", "thorns_plus", "flying_blade", "glass_breaker",
                    "lucky_harvest", "shockwave", "frostwalker_plus", "the_lightner");
        }
        return List.of();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLootGenerated(LootGenerateEvent event) {
        if (!isEnabled() || !plugin.getConfig().getBoolean("custom-enchantments.loot.enabled", true)
                || event.getLootTable() == null || event.getLootTable().getKey() == null) {
            return;
        }
        String tableKey = event.getLootTable().getKey().getKey().toLowerCase(Locale.ROOT);
        for (CustomEnchantmentType type : lootTypesFor(tableKey)) {
            double chance = plugin.getConfig().getDouble(
                    "custom-enchantments.loot-chances." + type.lootChancePath(), defaultLootChance(type));
            if (chance <= 0 || chance > 100 || ThreadLocalRandom.current().nextDouble(100.0) >= chance) {
                continue;
            }
            int level = type == CustomEnchantmentType.GLASS_BREAKER
                    ? ThreadLocalRandom.current().nextInt(1, 4) : 1;
            event.getLoot().add(createBook(type, level));
        }
    }

    private List<CustomEnchantmentType> lootTypesFor(String tableKey) {
        List<CustomEnchantmentType> types = new ArrayList<>();
        if (tableKey.contains("shipwreck")) {
            types.add(CustomEnchantmentType.PHOTOSYNTHESIS);
            types.add(CustomEnchantmentType.FROSTWALKER_PLUS);
        }
        if (tableKey.contains("desert_pyramid")) {
            types.add(CustomEnchantmentType.GLASS_BREAKER);
        }
        if (tableKey.contains("village_weaponsmith") || tableKey.contains("village_toolsmith")
                || tableKey.contains("village_armorer")) {
            types.add(CustomEnchantmentType.LUCKY_HARVEST);
        }
        if (tableKey.contains("bastion")) {
            types.add(CustomEnchantmentType.POWER_OF_STRENGTH);
        }
        if (tableKey.contains("ancient_city")) {
            types.add(CustomEnchantmentType.HASTEFUL);
            types.add(CustomEnchantmentType.SHOCKWAVE);
        }
        if (tableKey.contains("trail_ruins")) {
            types.add(CustomEnchantmentType.THORNS_PLUS);
        }
        if (tableKey.contains("nether_bridge")) {
            types.add(CustomEnchantmentType.THE_LIGHTNER);
        }
        if (tableKey.contains("trial_chambers")
                && (tableKey.contains("ominous") || tableKey.contains("vault"))) {
            types.add(CustomEnchantmentType.FLYING_BLADE);
        }
        return types;
    }

    private double defaultLootChance(CustomEnchantmentType type) {
        return switch (type) {
            case REPLANTER, GLIDER -> 0.0;
            case PHOTOSYNTHESIS -> 0.06;
            case POWER_OF_STRENGTH -> 0.05;
            case HASTEFUL -> 1.2;
            case THORNS_PLUS -> 0.321;
            case FLYING_BLADE -> 0.02;
            case GLASS_BREAKER -> 4.1;
            case LUCKY_HARVEST -> 6.0;
            case SHOCKWAVE -> 0.01;
            case FROSTWALKER_PLUS -> 0.08;
            case THE_LIGHTNER -> 0.196;
        };
    }

    @EventHandler
    public void onVillagerTrade(VillagerAcquireTradeEvent event) {
        if (!isEnabled() || !(event.getEntity() instanceof Villager villager)
                || villager.getProfession() != Villager.Profession.LIBRARIAN) {
            return;
        }
        double chance = plugin.getConfig().getDouble(
                "custom-enchantments.villager-trade-chance", 12.0);
        if (chance <= 0 || ThreadLocalRandom.current().nextDouble(100.0) >= chance) {
            return;
        }
        int level = ThreadLocalRandom.current().nextInt(1, 4);
        ItemStack book = createBook(CustomEnchantmentType.GLASS_BREAKER, level);
        MerchantRecipe recipe = new MerchantRecipe(book, 4);
        recipe.addIngredient(new ItemStack(Material.EMERALD,
                20 + ThreadLocalRandom.current().nextInt(13)));
        recipe.setVillagerExperience(5);
        event.setRecipe(recipe);
    }

    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        if (!isEnabled()) {
            return;
        }
        AnvilInventory anvil = event.getInventory();
        ItemStack first = anvil.getFirstItem();
        ItemStack second = anvil.getSecondItem();
        CustomEnchantmentType type = getBookType(first);
        ItemStack target = second;
        if (type == null) {
            type = getBookType(second);
            target = first;
        }
        if (type == null) {
            return;
        }
        int bookLevel = type == getBookType(first) ? getBookLevel(first) : getBookLevel(second);
        int newLevel = nextLevel(target, type, bookLevel);
        if (newLevel <= 0) {
            event.setResult(null);
            anvil.setRepairCost(0);
            return;
        }
        if (type == CustomEnchantmentType.FROSTWALKER_PLUS && !hasDepthStriderThree(target)) {
            event.setResult(null);
            anvil.setRepairCost(0);
            return;
        }
        event.setResult(buildResult(target, type, newLevel));
        anvil.setRepairCost(0);
    }

    private int nextLevel(ItemStack target, CustomEnchantmentType type, int bookLevel) {
        if (target == null || target.getType().isAir() || target.getAmount() != 1
                || !type.canApplyTo(target.getType())) {
            return 0;
        }
        int current = getEnchantLevel(target, type);
        if (type.maxLevel() <= 1) {
            return current > 0 ? 0 : 1;
        }
        if (current >= type.maxLevel()) {
            return 0;
        }
        return current == 0 ? Math.min(bookLevel, type.maxLevel())
                : Math.min(type.maxLevel(), current + 1);
    }

    private ItemStack buildResult(ItemStack target, CustomEnchantmentType type, int level) {
        ItemStack result = target.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null) {
            return null;
        }
        meta.getPersistentDataContainer().set(enchantmentKey(type), PersistentDataType.BYTE, (byte) 1);
        if (type.maxLevel() > 1) {
            meta.getPersistentDataContainer().set(levelKey, PersistentDataType.INTEGER, level);
        }
        List<String> lore = meta.hasLore() && meta.getLore() != null
                ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        String plainName = org.bukkit.ChatColor.stripColor(ConfigManager.color(type.displayName()));
        String description = message(type.messagePath() + ".description", "&7A rare BLAZECORE custom enchantment.");
        String descLine = ConfigManager.color(message("custom-enchantments.book-lore",
                "&7%description%").replace("%description%", description));
        lore.removeIf(line -> line != null && org.bukkit.ChatColor.stripColor(line).startsWith(plainName));
        lore.removeIf(line -> line != null && (line.equals(descLine)
                || org.bukkit.ChatColor.stripColor(line).equals(org.bukkit.ChatColor.stripColor(descLine))
                || org.bukkit.ChatColor.stripColor(line).equals(org.bukkit.ChatColor.stripColor(description))));
        lore.add(ConfigManager.color("&d" + type.displayName() + (level > 1 ? " " + roman(level) : "")));
        lore.add(descLine);
        meta.setLore(lore);
        result.setItemMeta(meta);
        return result;
    }

    private String roman(int level) {
        return switch (level) {
            case 2 -> "II";
            case 3 -> "III";
            default -> "I";
        };
    }

    private boolean hasDepthStriderThree(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta() || stack.getItemMeta() == null) {
            return false;
        }
        return stack.getItemMeta().getEnchantLevel(Enchantment.DEPTH_STRIDER) >= 3;
    }

    @EventHandler
    public void onApplyAnvilResult(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory() instanceof AnvilInventory anvil)
                || event.getRawSlot() != 2) {
            return;
        }
        CustomEnchantmentType inputType = getBookType(anvil.getFirstItem());
        if (inputType == null) {
            inputType = getBookType(anvil.getSecondItem());
        }
        if (inputType == null) {
            return;
        }
        ItemStack preview = event.getCurrentItem();
        if (preview == null || preview.getType().isAir()) {
            return;
        }
        event.setCancelled(true);

        ItemStack first = anvil.getFirstItem();
        ItemStack second = anvil.getSecondItem();
        ItemStack book = getBookType(first) != null ? first : second;
        ItemStack target = book == first ? second : first;
        CustomEnchantmentType bookType = getBookType(book);
        if (bookType == null) {
            anvil.setItem(2, null);
            return;
        }
        int newLevel = nextLevel(target, bookType, getBookLevel(book));
        if (newLevel <= 0) {
            anvil.setItem(2, null);
            return;
        }
        if (bookType == CustomEnchantmentType.FROSTWALKER_PLUS && !hasDepthStriderThree(target)) {
            anvil.setItem(2, null);
            player.sendMessage(configManager.getMessage("custom-enchantments.needs-depth-strider",
                    "%prefix%&cPut Depth Strider III on the boots first, then apply Frostwalker+."));
            return;
        }

        int cost = Math.max(0, anvil.getRepairCost());
        if (cost > 0 && player.getGameMode() != org.bukkit.GameMode.CREATIVE
                && player.getLevel() < cost) {
            player.sendMessage(configManager.getMessage("custom-enchantments.insufficient-levels",
                    "%prefix%&cYou need &e%levels% &clevel to apply this enchantment.")
                    .replace("%levels%", String.valueOf(cost)));
            return;
        }
        if (cost > 0 && player.getGameMode() != org.bukkit.GameMode.CREATIVE) {
            player.setLevel(player.getLevel() - cost);
        }

        ItemStack result = buildResult(target, bookType, newLevel);
        if (result == null) {
            anvil.setItem(2, null);
            return;
        }
        result.setAmount(1);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(result);
        for (ItemStack excess : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), excess);
        }

        if (book.getAmount() <= 1) {
            anvil.setItem(book == first ? 0 : 1, null);
        } else {
            ItemStack remaining = book.clone();
            remaining.setAmount(book.getAmount() - 1);
            anvil.setItem(book == first ? 0 : 1, remaining);
        }
        anvil.setItem(book == first ? 1 : 0, null);
        anvil.setRepairCost(0);
        anvil.setItem(2, null);
        player.updateInventory();
        player.sendMessage(configManager.getMessage("custom-enchantments.applied",
                        "%prefix%&aApplied &d%enchantment% &ato your item.")
                .replace("%enchantment%", bookType.displayName()
                        + (newLevel > 1 ? " " + roman(newLevel) : "")));
    }

    @EventHandler(ignoreCancelled = true)
    public void onCropBreak(BlockBreakEvent event) {
        if (!isEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack hoe = player.getInventory().getItemInMainHand();
        if (!hasEnchantment(hoe, CustomEnchantmentType.REPLANTER)) {
            return;
        }
        Block crop = event.getBlock();
        Material seed = seedFor(crop.getType());
        if (seed == null || !(crop.getBlockData() instanceof Ageable ageable)
                || ageable.getAge() < ageable.getMaximumAge() || !hasSuitableSoil(crop, crop.getType())) {
            return;
        }
        List<ItemStack> drops = crop.getDrops(hoe, player).stream()
                .map(ItemStack::clone).collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        boolean seedFromDrops = takeOne(drops, seed);
        boolean seedFromInventory = !seedFromDrops && player.getInventory().contains(seed);
        if (!seedFromDrops && !seedFromInventory) {
            return;
        }

        event.setDropItems(false);
        boolean consumeInventorySeed = seedFromInventory;
        Material cropType = crop.getType();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (consumeInventorySeed) {
                Map<Integer, ItemStack> removed = player.getInventory().removeItem(new ItemStack(seed, 1));
                if (!removed.isEmpty()) {
                    for (ItemStack drop : drops) {
                        crop.getWorld().dropItemNaturally(crop.getLocation(), drop);
                    }
                    return;
                }
            }
            if (crop.getType().isAir() && hasSuitableSoil(crop, cropType)) {
                crop.setType(cropType);
                if (crop.getBlockData() instanceof Ageable replanted) {
                    replanted.setAge(0);
                    crop.setBlockData(replanted);
                }
            } else {
                drops.add(new ItemStack(seed, 1));
            }
            for (ItemStack drop : drops) {
                crop.getWorld().dropItemNaturally(crop.getLocation(), drop);
            }
        });
    }

    private Material seedFor(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT_SEEDS;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT_SEEDS;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }

    private boolean hasSuitableSoil(Block crop, Material cropType) {
        Material soil = crop.getRelative(0, -1, 0).getType();
        return cropType == Material.NETHER_WART
                ? soil == Material.SOUL_SAND
                : soil == Material.FARMLAND;
    }

    private boolean takeOne(List<ItemStack> drops, Material material) {
        for (java.util.Iterator<ItemStack> iterator = drops.iterator(); iterator.hasNext();) {
            ItemStack drop = iterator.next();
            if (drop.getType() == material && drop.getAmount() > 0) {
                if (drop.getAmount() == 1) {
                    iterator.remove();
                } else {
                    drop.setAmount(drop.getAmount() - 1);
                }
                return true;
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onLuckyHarvest(BlockBreakEvent event) {
        if (!isEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!hasEnchantment(tool, CustomEnchantmentType.LUCKY_HARVEST)
                || hasEnchantment(tool, CustomEnchantmentType.REPLANTER)) {
            return;
        }
        Block block = event.getBlock();
        Material produce = produceFor(block.getType());
        if (produce == null || !(block.getBlockData() instanceof Ageable ageable)
                || ageable.getAge() < ageable.getMaximumAge()) {
            return;
        }
        List<ItemStack> drops = new ArrayList<>(block.getDrops(tool, player));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextDouble() < 0.30) {
            drops.add(new ItemStack(produce, 1 + random.nextInt(2)));
        }
        Material seed = seedFor(block.getType());
        if (seed != null && random.nextDouble() < 0.25) {
            drops.add(new ItemStack(seed, 1 + random.nextInt(2)));
        }
        if (block.getType() == Material.POTATOES && random.nextDouble() < 0.08) {
            drops.add(new ItemStack(Material.POISONOUS_POTATO));
        }
        if (random.nextDouble() < 0.03) {
            drops.add(new ItemStack(random.nextBoolean() ? Material.EMERALD : Material.GOLD_NUGGET,
                    1 + random.nextInt(3)));
        }
        event.setDropItems(false);
        for (ItemStack drop : drops) {
            block.getWorld().dropItemNaturally(block.getLocation(), drop);
        }
    }

    private Material produceFor(Material crop) {
        return switch (crop) {
            case WHEAT -> Material.WHEAT;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT;
            case NETHER_WART -> Material.NETHER_WART;
            default -> null;
        };
    }

    @EventHandler(ignoreCancelled = true)
    public void onShockwave(EntityDamageByEntityEvent event) {
        if (!isEnabled() || applyingShockwave) {
            return;
        }
        Player attacker = resolvePlayer(event.getDamager());
        if (attacker == null) {
            return;
        }
        ItemStack hand = attacker.getInventory().getItemInMainHand();
        if (hand.getType() != Material.MACE
                || !hasEnchantment(hand, CustomEnchantmentType.SHOCKWAVE)) {
            return;
        }
        long now = System.currentTimeMillis();
        Long until = shockwaveCooldowns.get(attacker.getUniqueId());
        if (until != null && now < until) {
            return;
        }
        long cooldown = Math.max(1L, plugin.getConfig().getLong(
                "custom-enchantments.shockwave-cooldown-seconds", 20L)) * 1000L;
        shockwaveCooldowns.put(attacker.getUniqueId(), now + cooldown);

        org.bukkit.Location eye = attacker.getEyeLocation();
        org.bukkit.util.Vector direction = eye.getDirection();
        RayTraceResult hit = attacker.getWorld().rayTrace(eye, direction, 15,
                org.bukkit.FluidCollisionMode.NEVER, true, 0.4,
                entity -> entity != attacker && entity instanceof LivingEntity);
        org.bukkit.Location point = eye.clone().add(direction.clone().multiply(12));
        if (hit != null && hit.getHitPosition() != null) {
            point = hit.getHitPosition().toLocation(attacker.getWorld());
        }
        attacker.getWorld().spawnParticle(Particle.SONIC_BOOM, point, 1, 0, 0, 0, 0);
        attacker.getWorld().playSound(eye, Sound.ENTITY_WARDEN_SONIC_BOOM, 1.5f, 1.0f);
        if (hit != null && hit.getHitEntity() instanceof LivingEntity target) {
            applyingShockwave = true;
            try {
                org.bukkit.damage.DamageSource source = org.bukkit.damage.DamageSource.builder(
                        org.bukkit.damage.DamageType.SONIC_BOOM)
                        .withCausingEntity(attacker)
                        .withDirectEntity(attacker)
                        .build();
                target.damage(8.0, source);
            } finally {
                applyingShockwave = false;
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerDamage(EntityDamageByEntityEvent event) {
        if (!isEnabled() || applyingRetaliation || !(event.getEntity() instanceof Player wearer)) {
            return;
        }
        Player attacker = resolvePlayer(event.getDamager());
        if (attacker == null || attacker.equals(wearer)) {
            return;
        }
        boolean hasThornsPlus = false;
        for (ItemStack armor : wearer.getInventory().getArmorContents()) {
            if (hasEnchantment(armor, CustomEnchantmentType.THORNS_PLUS)) {
                hasThornsPlus = true;
                break;
            }
        }
        if (!hasThornsPlus) {
            return;
        }

        double damage = 0.0;
        if (ThreadLocalRandom.current().nextDouble() < 0.45) {
            damage += ThreadLocalRandom.current().nextDouble(1.0, 4.0);
        }
        if (hasNoArmor(attacker)) {
            damage += 3.0;
        }
        if (damage > 0) {
            applyingRetaliation = true;
            try {
                attacker.damage(damage, wearer);
            } finally {
                applyingRetaliation = false;
            }
        }
    }

    @EventHandler
    public void onRiptide(PlayerRiptideEvent event) {
        if (!isEnabled()) {
            return;
        }
        ItemStack trident = event.getPlayer().getInventory().getItemInMainHand();
        if (!hasEnchantment(trident, CustomEnchantmentType.FLYING_BLADE)) {
            trident = event.getPlayer().getInventory().getItemInOffHand();
        }
        if (hasEnchantment(trident, CustomEnchantmentType.FLYING_BLADE)) {
            long duration = Math.max(1L, plugin.getConfig().getLong("custom-enchantments.flying-blade-active-seconds", 3L));
            riptideRuns.put(event.getPlayer().getUniqueId(),
                    new RiptideRun(System.currentTimeMillis() + duration * 1000L, new HashSet<>()));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTridentHit(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
        if (!isEnabled() || !(event.getEntity() instanceof org.bukkit.entity.LivingEntity target)) {
            return;
        }
        org.bukkit.entity.Player player = null;
        org.bukkit.inventory.ItemStack trident = null;
        org.bukkit.entity.Entity damager = event.getDamager();
        if (damager instanceof org.bukkit.entity.Player p) {
            trident = p.getInventory().getItemInMainHand();
            if (!hasEnchantment(trident, CustomEnchantmentType.THE_LIGHTNER)) {
                trident = p.getInventory().getItemInOffHand();
            }
            if (hasEnchantment(trident, CustomEnchantmentType.THE_LIGHTNER)) {
                player = p;
            }
        } else if (damager instanceof org.bukkit.entity.Trident t) {
            trident = t.getItem();
            if (t.getShooter() instanceof org.bukkit.entity.Player p
                    && hasEnchantment(trident, CustomEnchantmentType.THE_LIGHTNER)) {
                player = p;
            }
        }
        if (player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        Long until = lightnerCooldowns.get(player.getUniqueId());
        if (until != null && now < until) {
            return;
        }
        lightnerCooldowns.put(player.getUniqueId(), now + 2000L);
        target.getWorld().strikeLightning(target.getLocation());
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!isEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (event.getTo() == null) {
            return;
        }

        if (event.getFrom().getX() == event.getTo().getX()
                && event.getFrom().getY() == event.getTo().getY()
                && event.getFrom().getZ() == event.getTo().getZ()) {
            return;
        }

        ItemStack chestplate = player.getInventory().getChestplate();
        boolean hasGlider = hasEnchantment(chestplate, CustomEnchantmentType.GLIDER);
        if (!hasGlider || player.isOnGround()) {
            gliderActive.remove(player.getUniqueId());
        } else if (!player.isGliding() && player.getVelocity().getY() < 0
                && gliderActive.add(player.getUniqueId())) {
            player.setGliding(true);
            if (!player.isGliding()) {
                gliderActive.remove(player.getUniqueId());
            }
        }

        applyFrostwalker(player, event.getFrom(), event.getTo());

        RiptideRun run = riptideRuns.get(player.getUniqueId());
        if (run == null) {
            return;
        }
        if (System.currentTimeMillis() >= run.expiresAt() || player.isOnGround()) {
            riptideRuns.remove(player.getUniqueId());
            return;
        }
        for (Entity nearby : player.getNearbyEntities(1.25, 1.25, 1.25)) {
            if (!(nearby instanceof Player target) || target.equals(player)
                    || run.hitPlayers().contains(target.getUniqueId()) || !hasNoArmor(target)) {
                continue;
            }
            run.hitPlayers().add(target.getUniqueId());
            target.damage(6.0, player);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        riptideRuns.remove(event.getPlayer().getUniqueId());
        gliderActive.remove(event.getPlayer().getUniqueId());
        shockwaveCooldowns.remove(event.getPlayer().getUniqueId());
    }

    private void startPassiveEffects() {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!isEnabled()) {
                    return;
                }
                for (Player player : Bukkit.getOnlinePlayers()) {
                    applyWornEffects(player);
                    applyGlassBreakerSpeed(player);
                    if (hasEnchantmentInInventory(player, CustomEnchantmentType.HASTEFUL)) {
                        maintainEffect(player, PotionEffectType.HASTE);
                    }
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void applyWornEffects(Player player) {
        ItemStack[] armor = player.getInventory().getArmorContents();
        ItemStack boots = player.getInventory().getBoots();
        if (hasEnchantment(boots, CustomEnchantmentType.POWER_OF_STRENGTH)) {
            maintainEffect(player, PotionEffectType.STRENGTH);
        }
        if (!isInSunlight(player)) {
            return;
        }
        for (ItemStack piece : armor) {
            if (hasEnchantment(piece, CustomEnchantmentType.PHOTOSYNTHESIS)
                    && piece.getItemMeta() instanceof Damageable damageable
                    && damageable.getDamage() > 0) {
                damageable.setDamage(damageable.getDamage() - 1);
                piece.setItemMeta((ItemMeta) damageable);
            }
        }
    }

    private boolean isInSunlight(Player player) {
        if (player.getWorld().getEnvironment() != World.Environment.NORMAL
                || player.getWorld().hasStorm()
                || player.getWorld().getTime() >= 12300L
                || player.getLocation().getBlockY() < player.getWorld().getHighestBlockYAt(
                player.getLocation().getBlockX(), player.getLocation().getBlockZ())) {
            return false;
        }
        return player.getLocation().getBlock().getLightFromSky() > 0;
    }

    private void maintainEffect(Player player, PotionEffectType effectType) {
        PotionEffect current = player.getPotionEffect(effectType);
        if (current == null || (current.getAmplifier() == 0 && current.getDuration() <= 20)) {
            player.addPotionEffect(new PotionEffect(effectType, 40, 0, true, false, true));
        }
    }

    private boolean hasEnchantmentInInventory(Player player, CustomEnchantmentType type) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (hasEnchantment(item, type)) {
                return true;
            }
        }
        return false;
    }

    private boolean isEnabled() {
        return plugin.getConfig().getBoolean("custom-enchantments.enabled", true);
    }

    private void applyFrostwalker(Player player, org.bukkit.Location from, org.bukkit.Location to) {
        ItemStack boots = player.getInventory().getBoots();
        if (!hasEnchantment(boots, CustomEnchantmentType.FROSTWALKER_PLUS)) {
            return;
        }
        double moved = Math.hypot(to.getX() - from.getX(), to.getZ() - from.getZ());
        if (moved < 0.08 && !player.isSprinting()) {
            return;
        }
        Block below = player.getLocation().getBlock().getRelative(0, -1, 0);
        if (below.getType() != Material.WATER) {
            below = player.getLocation().getBlock();
            if (below.getType() != Material.WATER) {
                return;
            }
        }
        int radius = Math.max(1, plugin.getConfig().getInt("custom-enchantments.frostwalker-radius", 2));
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                Block water = below.getRelative(x, 0, z);
                if (water.getType() == Material.WATER) {
                    water.setType(Material.FROSTED_ICE);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (water.getType() == Material.FROSTED_ICE) {
                            water.setType(Material.WATER);
                        }
                    }, 100L);
                }
            }
        }
    }

    private void applyGlassBreakerSpeed(Player player) {
        org.bukkit.attribute.AttributeInstance instance =
                player.getAttribute(Attribute.BLOCK_BREAK_SPEED);
        if (instance == null) {
            return;
        }
        instance.removeModifier(glassSpeedKey);
        ItemStack hand = player.getInventory().getItemInMainHand();
        int level = getEnchantLevel(hand, CustomEnchantmentType.GLASS_BREAKER);
        if (level <= 0) {
            return;
        }
        double boost = level >= 3 ? 0.70 : level == 2 ? 0.40 : 0.15;
        instance.addModifier(new AttributeModifier(glassSpeedKey, boost,
                AttributeModifier.Operation.ADD_SCALAR));
    }

    private boolean hasNoArmor(Player player) {
        for (ItemStack armor : player.getInventory().getArmorContents()) {
            if (armor != null && !armor.getType().isAir()) {
                return false;
            }
        }
        return true;
    }

    private Player resolvePlayer(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof org.bukkit.entity.Projectile projectile
                && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }

    private ItemStack createBook(CustomEnchantmentType type) {
        return createBook(type, 1);
    }

    private ItemStack createBook(CustomEnchantmentType type, int level) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        if (meta != null) {
            meta.setMaxStackSize(64);
            meta.setDisplayName(ConfigManager.color(message(type.messagePath() + ".name",
                    "&d&l" + type.displayName())));
            String description = message(type.messagePath() + ".description", "&7A rare BLAZECORE custom enchantment.");
            List<String> lore = new ArrayList<>();
            if (level > 1) {
                lore.add(ConfigManager.color("&7Level: &d" + roman(level)));
            }
            lore.add(ConfigManager.color(message("custom-enchantments.book-lore",
                    "&7%description%").replace("%description%", description)));
            meta.setLore(lore);
            meta.getPersistentDataContainer().set(bookTypeKey, PersistentDataType.STRING, type.id());
            meta.getPersistentDataContainer().set(levelKey, PersistentDataType.INTEGER, level);
            book.setItemMeta(meta);
        }
        return book;
    }

    private int getBookLevel(ItemStack book) {
        if (book == null || !book.hasItemMeta()) {
            return 1;
        }
        Integer level = book.getItemMeta().getPersistentDataContainer()
                .get(levelKey, PersistentDataType.INTEGER);
        return level == null ? 1 : Math.max(1, level);
    }

    private int getEnchantLevel(ItemStack stack, CustomEnchantmentType type) {
        if (!hasEnchantment(stack, type)) {
            return 0;
        }
        Integer level = stack.getItemMeta().getPersistentDataContainer()
                .get(levelKey, PersistentDataType.INTEGER);
        return level == null ? 1 : Math.max(1, level);
    }

    private String message(String path, String fallback) {
        return configManager.getMessage(path, fallback);
    }

    private CustomEnchantmentType getBookType(ItemStack stack) {
        if (stack == null || stack.getType() != Material.ENCHANTED_BOOK || !stack.hasItemMeta()) {
            return null;
        }
        String id = stack.getItemMeta().getPersistentDataContainer().get(bookTypeKey, PersistentDataType.STRING);
        return CustomEnchantmentType.parse(id);
    }

    private boolean hasEnchantment(ItemStack stack, CustomEnchantmentType type) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) {
            return false;
        }
        return stack.getItemMeta().getPersistentDataContainer()
                .has(enchantmentKey(type), PersistentDataType.BYTE);
    }

    private NamespacedKey enchantmentKey(CustomEnchantmentType type) {
        return new NamespacedKey(plugin, "custom_enchant_" + type.id());
    }

}
