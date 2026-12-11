package com.ayush.blazecore.quests;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.*;

public final class QuestGui implements Listener {

    private final BlazeCorePlugin plugin;
    private final QuestManager questManager;
    private final PlayerDataManager dataManager;
    private final Map<UUID, QuestManager.QuestRarity> openRarity = new HashMap<>();
    private final Map<UUID, Integer> openPage = new HashMap<>();

    public QuestGui(BlazeCorePlugin plugin, QuestManager questManager, PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.questManager = questManager;
        this.dataManager = dataManager;
    }

    public void reload() {
        questManager.generateQuests();
    }

    public void openCategoryMenu(Player player) {
        if (player == null) {
            return;
        }
        String title = ConfigManager.color(plugin.getConfig().getString("quests.gui-title", "&8&lBLAZE QUESTS"));
        Inventory inv = Bukkit.createInventory(null, 27, title);

        inv.setItem(10, createCategoryItem(Material.LIME_DYE, QuestManager.QuestRarity.EASY, player));
        inv.setItem(11, createCategoryItem(Material.YELLOW_DYE, QuestManager.QuestRarity.MEDIUM, player));
        inv.setItem(12, createCategoryItem(Material.ORANGE_DYE, QuestManager.QuestRarity.HARD, player));
        inv.setItem(13, createCategoryItem(Material.RED_DYE, QuestManager.QuestRarity.EXTREME, player));
        inv.setItem(14, createCategoryItem(Material.PURPLE_DYE, QuestManager.QuestRarity.MYTHIC, player));
        inv.setItem(16, createCategoryItem(Material.DRAGON_EGG, QuestManager.QuestRarity.CHALLENGE, player));

        openRarity.remove(player.getUniqueId());
        openPage.remove(player.getUniqueId());
        player.openInventory(inv);
    }

    public void openRarityPage(Player player, QuestManager.QuestRarity rarity, int page) {
        if (player == null || rarity == null) {
            return;
        }
        List<QuestManager.QuestEntry> list = questManager.getQuestsByRarity(rarity);
        int perPage = 45;
        int maxPage = Math.max(0, (list.size() - 1) / perPage);
        int safePage = Math.max(0, Math.min(page, maxPage));

        String title = ConfigManager.color("&8" + rarity.name() + " QUESTS &7(" + (safePage + 1) + "/" + (maxPage + 1) + ")");
        Inventory inv = Bukkit.createInventory(null, 54, title);

        int start = safePage * perPage;
        int end = Math.min(list.size(), start + perPage);

        for (int i = start; i < end; i++) {
            QuestManager.QuestEntry quest = list.get(i);
            boolean done = dataManager.hasCompletedQuest(player.getUniqueId(), quest.id());
            int prog = done ? quest.targetAmount() : questManager.getProgress(player.getUniqueId(), quest.id());

            Material icon = done ? Material.EMERALD_BLOCK : (quest.serverFirstDragonEgg() ? Material.DRAGON_EGG : Material.PAPER);
            ItemStack item = new ItemStack(icon);
            ItemMeta meta = item.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(ConfigManager.color((done ? "&a&l[DONE] " : "&e") + quest.title()));
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7ID: &f" + quest.id()));
                lore.add(ConfigManager.color("&7Progress: &e" + prog + "&7/&f" + quest.targetAmount()));
                lore.add(ConfigManager.color("&7Money Reward: &6+$" + quest.moneyReward()));
                lore.add(ConfigManager.color("&7XP Levels: &e+" + quest.xpLevelReward()));
                lore.add(ConfigManager.color("&7Shard Reward: &b+" + quest.shardReward() + " Shards"));
                if (quest.serverFirstDragonEgg()) {
                    UUID claimer = dataManager.getFirstDragonEggClaimer(quest.id());
                    if (claimer == null) {
                        lore.add(ConfigManager.color("&d&lSERVER FIRST: &f1x Dragon Egg (Available!)"));
                    } else {
                        lore.add(ConfigManager.color("&8Server First Egg claimed by &7" + dataManager.getPlayerName(claimer)));
                    }
                }
                meta.setLore(lore);
                item.setItemMeta(meta);
            }
            inv.setItem(i - start, item);
        }

        if (safePage > 0) {
            inv.setItem(45, createNavItem(Material.ARROW, "&ePrevious Page"));
        }
        inv.setItem(49, createNavItem(Material.BARRIER, "&cBack to Rarities"));
        if (safePage < maxPage) {
            inv.setItem(53, createNavItem(Material.ARROW, "&aNext Page"));
        }

        openRarity.put(player.getUniqueId(), rarity);
        openPage.put(player.getUniqueId(), safePage);
        player.openInventory(inv);
    }

    private ItemStack createCategoryItem(Material mat, QuestManager.QuestRarity rarity, Player player) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            String path = "quests.rarities." + rarity.getConfigKey() + ".display-name";
            String label = plugin.getConfig().getString(path, rarity.getDefaultDisplay());
            meta.setDisplayName(ConfigManager.color(label));
            int count = questManager.getQuestsByRarity(rarity).size();
            List<String> lore = new ArrayList<>();
            lore.add(ConfigManager.color("&7Total Quests: &f" + count));
            lore.add(ConfigManager.color("&eClick to browse quests!"));
            meta.setLore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }

    private ItemStack createNavItem(Material mat, String name) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String mainTitle = ConfigManager.color(plugin.getConfig().getString("quests.gui-title", "&8&lBLAZE QUESTS"));
        String viewTitle = event.getView().getTitle();
        QuestManager.QuestRarity activeRarity = openRarity.get(player.getUniqueId());

        if (viewTitle.equals(mainTitle)) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            QuestManager.QuestRarity clicked = switch (slot) {
                case 10 -> QuestManager.QuestRarity.EASY;
                case 11 -> QuestManager.QuestRarity.MEDIUM;
                case 12 -> QuestManager.QuestRarity.HARD;
                case 13 -> QuestManager.QuestRarity.EXTREME;
                case 14 -> QuestManager.QuestRarity.MYTHIC;
                case 16 -> QuestManager.QuestRarity.CHALLENGE;
                default -> null;
            };
            if (clicked != null) {
                openRarityPage(player, clicked, 0);
            }
            return;
        }

        if (activeRarity != null && viewTitle.startsWith(ConfigManager.color("&8" + activeRarity.name() + " QUESTS"))) {
            event.setCancelled(true);
            int slot = event.getRawSlot();
            int currentPage = openPage.getOrDefault(player.getUniqueId(), 0);
            if (slot == 45 && currentPage > 0) {
                openRarityPage(player, activeRarity, currentPage - 1);
            } else if (slot == 49) {
                openCategoryMenu(player);
            } else if (slot == 53) {
                openRarityPage(player, activeRarity, currentPage + 1);
            }
        }
    }
          }
                                                                            
