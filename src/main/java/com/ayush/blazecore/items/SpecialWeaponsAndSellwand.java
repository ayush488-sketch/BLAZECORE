package com.ayush.blazecore.items;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.Container;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.jetbrains.annotations.NotNull;

import java.util.*;

public final class SpecialWeaponsAndSellwand implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final NamespacedKey wandLevelKey;
    private final NamespacedKey wandUsesKey;
    private final NamespacedKey wandUniqueKey;
    private final PrimalSpear primalSpear;

    public SpecialWeaponsAndSellwand(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.primalSpear = new PrimalSpear(plugin);
        this.wandLevelKey = new NamespacedKey(plugin, "sellwand_level");
        this.wandUsesKey = new NamespacedKey(plugin, "sellwand_uses");
        this.wandUniqueKey = new NamespacedKey(plugin, "sellwand_uid");
    }

    public ItemStack createSpecialItem(String type, int amount) {
        String upper = type == null ? "BLAZE_BLADE" : type.toUpperCase(Locale.ROOT);
        if ("PRIMAL_SPEAR".equals(upper)) {
            return primalSpear.create();
        }
        Material mat = switch (upper) {
            case "BLAZE_AXE" -> Material.NETHERITE_AXE;
            case "BLAZE_HELMET" -> Material.NETHERITE_HELMET;
            case "BLAZE_CHESTPLATE" -> Material.NETHERITE_CHESTPLATE;
            case "BLAZE_LEGGINGS" -> Material.NETHERITE_LEGGINGS;
            case "BLAZE_BOOTS" -> Material.NETHERITE_BOOTS;
            default -> Material.NETHERITE_SWORD;
        };
        ItemStack stack = new ItemStack(mat, Math.max(1, amount));
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color("&6&l" + upper.replace('_', ' ')));
            meta.setLore(List.of(ConfigManager.color("&7BLAZECORE Special Gear"), ConfigManager.color("&eForged for SMP Warriors")));
            if (mat.name().endsWith("_SWORD") || mat.name().endsWith("_AXE")) {
                meta.addEnchant(Enchantment.SHARPNESS, 6, true);
                meta.addEnchant(Enchantment.UNBREAKING, 5, true);
            } else {
                meta.addEnchant(Enchantment.PROTECTION, 5, true);
                meta.addEnchant(Enchantment.UNBREAKING, 5, true);
            }
            String slot = mat.name().endsWith("_HELMET") ? "helmet"
                    : mat.name().endsWith("_CHESTPLATE") ? "chestplate"
                    : mat.name().endsWith("_LEGGINGS") ? "leggings"
                    : mat.name().endsWith("_BOOTS") ? "boots"
                    : mat.name().endsWith("_AXE") ? "axe" : "sword";
            CustomItemVisuals.apply(meta, "blaze_" + slot,
                    CustomItemVisuals.blazeModelData(slot));
            setArmorModel(meta, "blaze", slot);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    public ItemStack createNonStackableSellwand(int level) {
        int safeLevel = (level == 2) ? 2 : 1;
        String path = "sellwand.level-" + safeLevel;
        int uses = Math.max(1, plugin.getConfig().getInt(path + ".uses", safeLevel == 2 ? 50 : 5));
        double mult = Math.max(1.0, plugin.getConfig().getDouble(path + ".multiplier", safeLevel == 2 ? 3.0 : 2.0));
        String name = plugin.getConfig().getString(path + ".name", safeLevel == 2 ? "&c&lSELLWAND &7[&6Level 2&7]" : "&6&lSELLWAND &7[&eLevel 1&7]");

        ItemStack wand = new ItemStack(Material.STICK, 1);
        ItemMeta meta = wand.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            meta.setLore(List.of(
                    ConfigManager.color("&7Right-click a chest/container to sell items!"),
                    ConfigManager.color("&7Multiplier: &6" + mult + "x"),
                    ConfigManager.color("&7Uses Left: &b" + uses)
            ));
            meta.getPersistentDataContainer().set(wandLevelKey, PersistentDataType.INTEGER, safeLevel);
            meta.getPersistentDataContainer().set(wandUsesKey, PersistentDataType.INTEGER, uses);
            meta.getPersistentDataContainer().set(wandUniqueKey, PersistentDataType.STRING, UUID.randomUUID().toString());
            CustomItemVisuals.apply(meta, "sellwand_" + safeLevel,
                    safeLevel == 2 ? CustomItemVisuals.SELLWAND_LEVEL_2 : CustomItemVisuals.SELLWAND_LEVEL_1);
            wand.setItemMeta(meta);
        }
        return wand;
    }

    private void setArmorModel(ItemMeta meta, String asset, String slot) {
        if (!slot.equals("helmet") && !slot.equals("chestplate")
                && !slot.equals("leggings") && !slot.equals("boots")) {
            return;
        }
        // Keep the base item's slot (head/chest/legs/feet); only swap the model.
        EquippableComponent equippable = meta.getEquippable();
        NamespacedKey model = NamespacedKey.fromString("blazecore:" + asset);
        if (model != null) {
            equippable.setModel(model);
        }
        meta.setEquippable(equippable);
    }

    @EventHandler
    public void onSellwandClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType().isAir() || !hand.hasItemMeta() || hand.getItemMeta() == null) {
            return;
        }
        Integer uses = hand.getItemMeta().getPersistentDataContainer().get(wandUsesKey, PersistentDataType.INTEGER);
        if (uses == null) {
            return;
        }
        event.setCancelled(true);

        Block clicked = event.getClickedBlock();
        if (clicked == null || !(clicked.getState() instanceof Container container)) {
            player.sendMessage(ConfigManager.color("&cClick a storage container (like a Chest or Barrel) with your Sellwand!"));
            return;
        }

        double mult = Math.max(1.0, plugin.getConfig().getDouble("sellwand.level-" + hand.getItemMeta().getPersistentDataContainer().getOrDefault(wandLevelKey, PersistentDataType.INTEGER, 1) + ".multiplier", 2.0));
        ConfigurationSection prices = plugin.getConfig().getConfigurationSection("sellwand.default-prices");
        Inventory inv = container.getInventory();

        double totalEarned = 0.0;
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            double unitPrice = prices != null ? prices.getDouble(item.getType().name(), 0.0) : 0.0;
            if (unitPrice > 0.0) {
                totalEarned += unitPrice * item.getAmount() * mult;
                inv.setItem(i, null);
            }
        }

        if (totalEarned <= 0.0) {
            player.sendMessage(configManager.getMessage("sellwand.nothing-to-sell", "%prefix%&eNo sellable items found to sell."));
            return;
        }

        Economy econ = plugin.getEconomy();
        if (econ != null) {
            econ.depositPlayer(player, totalEarned);
        }

        int remainingUses = uses - 1;
        if (remainingUses <= 0) {
            player.getInventory().setItemInMainHand(null);
            player.sendMessage(configManager.getMessage("sellwand.broken", "%prefix%&cYour Sellwand has run out of uses and broke!"));
        } else {
            ItemMeta meta = hand.getItemMeta();
            meta.getPersistentDataContainer().set(wandUsesKey, PersistentDataType.INTEGER, remainingUses);
            List<String> lore = meta.hasLore() && meta.getLore() != null ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
            if (!lore.isEmpty()) {
                lore.set(lore.size() - 1, ConfigManager.color("&7Uses Left: &b" + remainingUses));
            }
            meta.setLore(lore);
            hand.setItemMeta(meta);
            player.sendMessage(configManager.getMessage("sellwand.sold", "%prefix%&aSold items worth &6$%earned% &7(&e%multiplier%x&7) | Uses left: &b%uses%&7.")
                    .replace("%earned%", String.format(Locale.US, "%.2f", totalEarned))
                    .replace("%multiplier%", String.valueOf(mult))
                    .replace("%uses%", String.valueOf(remainingUses)));
        }
    }

    @EventHandler
    public void preventSellwandStacking(InventoryClickEvent event) {
        ItemStack cursor = event.getCursor();
        ItemStack current = event.getCurrentItem();
        if (isSellwand(cursor) || isSellwand(current)) {
            if (cursor != null && current != null && cursor.getType() == current.getType() && isSellwand(cursor) && isSellwand(current)) {
                event.setCancelled(true);
            }
        }
    }

    private boolean isSellwand(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta() || stack.getItemMeta() == null) {
            return false;
        }
        return stack.getItemMeta().getPersistentDataContainer().has(wandUsesKey, PersistentDataType.INTEGER);
    }

    public CommandExecutor specialWeaponsCommand() {
        return (sender, cmd, label, args) -> {
            if (!sender.hasPermission("blazecore.specialweapons") && !sender.hasPermission("blazecore.admin")) {
                sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                return true;
            }
            if (args.length < 3 || !"give".equalsIgnoreCase(args[0])) {
                sender.sendMessage(ConfigManager.color("&eUsage: /specialweapons give <player> <type> <amount>"));
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null || !target.isOnline()) {
                sender.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found."));
                return true;
            }
            int amt = 1;
            if (args.length >= 4) {
                try {
                    amt = Math.max(1, Integer.parseInt(args[3]));
                } catch (NumberFormatException ignored) {
                }
            }
            target.getInventory().addItem(createSpecialItem(args[2], amt));
            sender.sendMessage(ConfigManager.color("&aGiven &e" + amt + "x " + args[2] + " &ato &f" + target.getName()));
            return true;
        };
    }

    public CommandExecutor sellwandCommand() {
        return (sender, cmd, label, args) -> {
            if (!sender.hasPermission("blazecore.sellwand") && !sender.hasPermission("blazecore.admin")) {
                sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                return true;
            }
            // Only operators can give sellwands from a command.
            if (sender instanceof Player playerSender && !playerSender.isOp()) {
                sender.sendMessage(configManager.getMessage("no-permission", "&cNo permission."));
                return true;
            }
            if (args.length < 3 || !"give".equalsIgnoreCase(args[0])) {
                sender.sendMessage(ConfigManager.color("&eUsage: /sellwand give <player> <1|2> [amount]"));
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            if (target == null || !target.isOnline()) {
                sender.sendMessage(configManager.getMessage("player-not-found", "&cPlayer not found."));
                return true;
            }
            int level = "2".equals(args[2]) ? 2 : 1;
            int amt = 1;
            if (args.length >= 4) {
                try {
                    amt = Math.max(1, Integer.parseInt(args[3]));
                } catch (NumberFormatException ignored) {
                }
            }
            for (int i = 0; i < amt; i++) {
                target.getInventory().addItem(createNonStackableSellwand(level));
            }
            sender.sendMessage(ConfigManager.color("&aGiven &e" + amt + "x &aLevel &e" + level + " &aSellwand to &f" + target.getName()));
            return true;
        };
    }
          }
          
