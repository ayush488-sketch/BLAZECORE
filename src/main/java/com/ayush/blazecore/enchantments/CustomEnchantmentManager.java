package com.ayush.blazecore.enchantments;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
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
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRiptideEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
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
    private boolean applyingRetaliation;

    public CustomEnchantmentManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.bookTypeKey = new NamespacedKey(plugin, "custom_enchantment_book");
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
        if (args.length != 4 || !"give".equalsIgnoreCase(args[0])) {
            sender.sendMessage(configManager.getMessage("custom-enchantments.usage",
                    "%prefix%&eUsage: /customenchantment give <player> <type> <amount>"));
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

        ItemStack book = createBook(type);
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
                    "hasteful", "thorns_plus", "flying_blade");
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
        CustomEnchantmentType type = lootTypeFor(tableKey);
        if (type == null) {
            return;
        }
        double chance = plugin.getConfig().getDouble(
                "custom-enchantments.loot-chances." + type.lootChancePath(), defaultLootChance(type));
        if (chance <= 0 || chance > 100 || ThreadLocalRandom.current().nextDouble(100.0) >= chance) {
            return;
        }
        event.getLoot().add(createBook(type));
    }

    private CustomEnchantmentType lootTypeFor(String tableKey) {
        if (tableKey.contains("shipwreck")) {
            return CustomEnchantmentType.PHOTOSYNTHESIS;
        }
        if (tableKey.contains("bastion")) {
            return CustomEnchantmentType.POWER_OF_STRENGTH;
        }
        if (tableKey.contains("ancient_city")) {
            return CustomEnchantmentType.HASTEFUL;
        }
        if (tableKey.contains("trail_ruins")) {
            return CustomEnchantmentType.THORNS_PLUS;
        }
        if (tableKey.contains("trial_chambers")
                && (tableKey.contains("ominous") || tableKey.contains("vault"))) {
            return CustomEnchantmentType.FLYING_BLADE;
        }
        return null;
    }

    private double defaultLootChance(CustomEnchantmentType type) {
        return switch (type) {
            case PHOTOSYNTHESIS -> 0.06;
            case POWER_OF_STRENGTH -> 0.05;
            case HASTEFUL -> 1.2;
            case THORNS_PLUS -> 0.321;
            case FLYING_BLADE -> 0.02;
            default -> 0.0;
        };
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
        if (target == null || target.getType().isAir()
                || target.getAmount() != 1 || !type.canApplyTo(target.getType()) || hasEnchantment(target, type)) {
            event.setResult(null);
            anvil.setRepairCost(0);
            return;
        }

        ItemStack result = target.clone();
        ItemMeta meta = result.getItemMeta();
        if (meta == null) {
            event.setResult(null);
            anvil.setRepairCost(0);
            return;
        }
        meta.getPersistentDataContainer().set(enchantmentKey(type), PersistentDataType.BYTE, (byte) 1);
        List<String> lore = meta.hasLore() && meta.getLore() != null
                ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add(ConfigManager.color("&d" + type.displayName()));
        meta.setLore(lore);
        result.setItemMeta(meta);
        event.setResult(result);
        anvil.setRepairCost(1);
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
        int cost = Math.max(1, anvil.getRepairCost());
        if (player.getGameMode() != org.bukkit.GameMode.CREATIVE && player.getLevel() < cost) {
            player.sendMessage(configManager.getMessage("custom-enchantments.insufficient-levels",
                    "%prefix%&cYou need &e%levels% &clevel to apply this enchantment.")
                    .replace("%levels%", String.valueOf(cost)));
            return;
        }

        ItemStack first = anvil.getFirstItem();
        ItemStack second = anvil.getSecondItem();
        ItemStack book = getBookType(first) != null ? first : second;
        ItemStack target = book == first ? second : first;
        CustomEnchantmentType bookType = getBookType(book);
        if (bookType == null || target == null || target.getAmount() != 1
                || !bookType.canApplyTo(target.getType()) || hasEnchantment(target, bookType)) {
            anvil.setItem(2, null);
            return;
        }
        if (player.getGameMode() != org.bukkit.GameMode.CREATIVE) {
            player.setLevel(player.getLevel() - cost);
        }

        ItemStack result = preview.clone();
        result.setAmount(1);
        Map<Integer, ItemStack> overflow = player.getInventory().addItem(result);
        for (ItemStack excess : overflow.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), excess);
        }

        if (book.getAmount() <= 1) {
            if (book == first) {
                anvil.setItem(0, null);
            } else {
                anvil.setItem(1, null);
            }
        } else {
            ItemStack remaining = book.clone();
            remaining.setAmount(book.getAmount() - 1);
            if (book == first) {
                anvil.setItem(0, remaining);
            } else {
                anvil.setItem(1, remaining);
            }
        }
        if (book == first) {
            anvil.setItem(1, null);
        } else {
            anvil.setItem(0, null);
        }
        anvil.setRepairCost(0);
        anvil.setItem(2, null);
        player.updateInventory();
        player.sendMessage(configManager.getMessage("custom-enchantments.applied",
                        "%prefix%&aApplied &d%enchantment% &ato your item.")
                .replace("%enchantment%", bookType.displayName()));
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
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!isEnabled()) {
            return;
        }
        Player player = event.getPlayer();
        if (event.getTo() == null) {
            return;
        }

        @EventHandler
        public void onPlayerQuit(PlayerQuitEvent event) {
            riptideRuns.remove(event.getPlayer().getUniqueId());
            gliderActive.remove(event.getPlayer().getUniqueId());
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

    private void startPassiveEffects() {
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!isEnabled()) {
                    return;
                }
                for (Player player : Bukkit.getOnlinePlayers()) {
                    applyWornEffects(player);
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

            private boolean isEnabled() {
                return plugin.getConfig().getBoolean("custom-enchantments.enabled", true);
            }
        }
        return false;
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
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        if (meta != null) {
            meta.setMaxStackSize(64);
            meta.setDisplayName(ConfigManager.color(message(type.messagePath() + ".name",
                    "&d&l" + type.displayName())));
            String description = message(type.messagePath() + ".description", "&7A rare BLAZECORE custom enchantment.");
            meta.setLore(List.of(ConfigManager.color(message("custom-enchantments.book-lore",
                    "&7%description%").replace("%description%", description))));
            meta.getPersistentDataContainer().set(bookTypeKey, PersistentDataType.STRING, type.id());
            book.setItemMeta(meta);
        }
        return book;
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
