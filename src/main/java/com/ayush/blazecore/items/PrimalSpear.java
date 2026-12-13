package com.ayush.blazecore.items;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;

/**
 * PRIMAL SPEAR: a Netherite Spear with Poison II on hit.
 * Enchantments: Sharpness 8, Unbreaking 10, Mending, Fire Aspect 4,
 * Looting 8 and Lunge 4.
 */
public final class PrimalSpear implements Listener {

    public static final int CUSTOM_MODEL_DATA = 1080;

    private final NamespacedKey spearKey;

    public PrimalSpear(JavaPlugin plugin) {
        this.spearKey = new NamespacedKey(plugin, "primal_spear");
    }

    public ItemStack create() {
        ItemStack item = new ItemStack(Material.NETHERITE_SPEAR);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.setDisplayName(com.ayush.blazecore.config.ConfigManager.color("&2&lPRIMAL SPEAR"));
        List<String> lore = new ArrayList<>();
        lore.add(com.ayush.blazecore.config.ConfigManager.color("&7A living spear carved from the primal wilds."));
        lore.add(com.ayush.blazecore.config.ConfigManager.color("&aPoison II &7on every hit."));
        lore.add(com.ayush.blazecore.config.ConfigManager.color("&8Sharpness 8 | Fire Aspect 4 | Looting 8 | Lunge 4"));
        lore.add(com.ayush.blazecore.config.ConfigManager.color("&8Unbreaking 10 | Mending"));
        meta.setLore(lore);
        meta.addEnchant(Enchantment.SHARPNESS, 8, true);
        meta.addEnchant(Enchantment.UNBREAKING, 10, true);
        meta.addEnchant(Enchantment.MENDING, 1, true);
        meta.addEnchant(Enchantment.FIRE_ASPECT, 4, true);
        meta.addEnchant(Enchantment.LOOTING, 8, true);
        meta.addEnchant(Enchantment.LUNGE, 4, true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        meta.getPersistentDataContainer().set(spearKey, PersistentDataType.BYTE, (byte) 1);
        CustomItemVisuals.apply(meta, "primal_spear", CUSTOM_MODEL_DATA);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isPrimalSpear(ItemStack stack) {
        if (stack == null || stack.getType() != Material.NETHERITE_SPEAR || !stack.hasItemMeta()) {
            return false;
        }
        Byte value = stack.getItemMeta().getPersistentDataContainer()
                .get(spearKey, PersistentDataType.BYTE);
        return value != null && value == (byte) 1;
    }

    @EventHandler
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player attacker)
                || !(event.getEntity() instanceof Player victim)) {
            return;
        }
        if (!isPrimalSpear(attacker.getInventory().getItemInMainHand())) {
            return;
        }
        victim.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 200, 1, false, true, true));
    }
}
