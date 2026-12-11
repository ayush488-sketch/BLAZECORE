package com.ayush.blazecore.quests;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import com.ayush.blazecore.data.PlayerDataManager;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class QuestManager {

    public enum QuestRarity {
        EASY("easy", "&a&lEASY"),
        MEDIUM("medium", "&e&lMEDIUM"),
        HARD("hard", "&6&lHARD"),
        EXTREME("extreme", "&c&lEXTREME"),
        MYTHIC("mythic", "&5&lMYTHIC"),
        CHALLENGE("challenge", "&4&lCHALLENGE");

        private final String configKey;
        private final String defaultDisplay;

        QuestRarity(String configKey, String defaultDisplay) {
            this.configKey = configKey;
            this.defaultDisplay = defaultDisplay;
        }

        public String getConfigKey() {
            return configKey;
        }

        public String getDefaultDisplay() {
            return defaultDisplay;
        }
    }

    public enum QuestType {
        BLOCK_BREAK,
        MOB_KILL,
        PLAYER_KILL,
        CRAFT_ITEM,
        FISH_ITEM,
        ITEM_PICKUP
    }

    public record QuestEntry(
            String id,
            String title,
            QuestRarity rarity,
            QuestType type,
            String targetKey,
            int targetAmount,
            double moneyReward,
            int xpLevelReward,
            long shardReward,
            boolean serverFirstDragonEgg
    ) {}

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final PlayerDataManager dataManager;
    private final List<QuestEntry> allQuests = new ArrayList<>();
    private final Map<String, QuestEntry> questById = new HashMap<>();
    private final Map<UUID, Map<String, Integer>> playerProgress = new ConcurrentHashMap<>();

    public QuestManager(BlazeCorePlugin plugin, ConfigManager configManager, PlayerDataManager dataManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataManager = dataManager;
        generateQuests();
    }

    public void generateQuests() {
        allQuests.clear();
        questById.clear();

        String[] blocks = {"STONE", "COBBLESTONE", "DEEPSLATE", "COAL_ORE", "IRON_ORE", "GOLD_ORE", "DIAMOND_ORE", "EMERALD_ORE", "OAK_LOG", "SAND"};
        String[] mobs = {"ZOMBIE", "SKELETON", "CREEPER", "SPIDER", "ENDERMAN", "BLAZE", "WITCH", "SLIME", "PHANTOM", "WARDEN"};
        String[] crafts = {"TORCH", "BREAD", "CRAFTING_TABLE", "SHIELD", "ARROW", "GOLDEN_APPLE", "EXPERIENCE_BOTTLE", "BOOKSHELF", "ANVIL", "ENDER_CHEST"};

        QuestRarity[] rarities = QuestRarity.values();
        int totalTarget = 1020;

        for (int i = 1; i <= totalTarget; i++) {
            QuestRarity rarity = rarities[(i - 1) % rarities.length];
            String basePath = "quests.rarities." + rarity.getConfigKey();
            double minMoney = plugin.getConfig().getDouble(basePath + ".min-reward-money", 500.0);
            double maxMoney = plugin.getConfig().getDouble(basePath + ".max-reward-money", 2000.0);
            long minShards = plugin.getConfig().getLong(basePath + ".min-reward-shards", 5L);
            long maxShards = plugin.getConfig().getLong(basePath + ".max-reward-shards", 15L);

            double money = Math.round((minMoney + ((maxMoney - minMoney) * ((i % 10) / 10.0))) * 100.0) / 100.0;
            long shards = minShards + ((maxShards - minShards) * (i % 10)) / 10L;
            int xpLevels = switch (rarity) {
                case EASY -> 1;
                case MEDIUM -> 2;
                case HARD -> 5;
                case EXTREME -> 10;
                case MYTHIC -> 25;
                case CHALLENGE -> 50;
            };

            QuestType type;
            String target;
            String title;
            int amount = Math.max(1, (i % 64) + (rarity.ordinal() * 8));

            int mode = i % 4;
            if (mode == 0) {
                type = QuestType.MOB_KILL;
                target = mobs[i % mobs.length];
                title = "Hunt " + amount + "x " + target.replace('_', ' ');
            } else if (mode == 1) {
                type = QuestType.CRAFT_ITEM;
                target = crafts[i % crafts.length];
                title = "Craft " + amount + "x " + target.replace('_', ' ');
            } else if (mode == 2 && rarity == QuestRarity.CHALLENGE) {
                type = QuestType.PLAYER_KILL;
                target = "ANY_PLAYER";
                amount = Math.max(5, (i % 25) + 5);
                title = "Eliminate " + amount + " Players in Combat";
            } else {
                type = QuestType.BLOCK_BREAK;
                target = blocks[i % blocks.length];
                title = "Mine " + amount + "x " + target.replace('_', ' ');
            }

            boolean firstEgg = i == 6
                    && plugin.getConfig().getBoolean("quests.rarities.challenge.first-completion-dragon-egg", true);

            String id = "QUEST_" + String.format(Locale.ROOT, "%04d", i);
            if (firstEgg) {
                type = QuestType.ITEM_PICKUP;
                target = "DRAGON_EGG";
                title = "Be the first player to obtain the Dragon Egg";
                amount = 1;
                money = 100_000_000.0;
                xpLevels = 400;
            }
            QuestEntry entry = new QuestEntry(id, title, rarity, type, target, amount, money, xpLevels, shards, firstEgg);
            allQuests.add(entry);
            questById.put(id, entry);
        }
    }

    public void handleProgress(Player player, QuestType type, String targetKey, int delta) {
        if (player == null || type == null || targetKey == null || delta <= 0) {
            return;
        }
        UUID uuid = player.getUniqueId();
        Map<String, Integer> map = playerProgress.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>());

        for (QuestEntry quest : allQuests) {
            if (quest.type() != type) {
                continue;
            }
            if (!"ANY_PLAYER".equalsIgnoreCase(quest.targetKey()) && !quest.targetKey().equalsIgnoreCase(targetKey)) {
                continue;
            }
            if (dataManager.hasCompletedQuest(uuid, quest.id())) {
                continue;
            }

            int nextVal = map.getOrDefault(quest.id(), 0) + delta;
            if (nextVal >= quest.targetAmount()) {
                map.put(quest.id(), quest.targetAmount());
                completeQuest(player, quest);
            } else {
                map.put(quest.id(), nextVal);
            }
        }
    }

    private void completeQuest(Player player, QuestEntry quest) {
        if (player == null || quest == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (dataManager.hasCompletedQuest(uuid, quest.id())) {
            return;
        }
        if (quest.serverFirstDragonEgg() && dataManager.getFirstDragonEggClaimer(quest.id()) != null) {
            UUID claimer = dataManager.getFirstDragonEggClaimer(quest.id());
            player.sendMessage(configManager.getMessage("quests.already-claimed-egg",
                            "%prefix%&cThe Server-First Dragon Egg reward has already been claimed by &f%winner%&c.")
                    .replace("%winner%", dataManager.getPlayerName(claimer)));
            return;
        }
        if (quest.serverFirstDragonEgg() && !dataManager.claimFirstDragonEgg(quest.id(), uuid)) {
            return;
        }
        dataManager.markQuestCompleted(uuid, quest.id());

        Economy econ = plugin.getEconomy();
        if (econ != null && quest.moneyReward() > 0) {
            econ.depositPlayer(player, quest.moneyReward());
        }
        if (quest.shardReward() > 0) {
            dataManager.addShards(uuid, quest.shardReward());
        }
        if (quest.xpLevelReward() > 0) {
            player.giveExpLevels(quest.xpLevelReward());
        }

        String msg = configManager.getMessage("quests.completed", "%prefix%&aQuest completed: &e%quest% &7(&6+$%money% &7| &b+%shards% Shards&7)")
                .replace("%quest%", quest.title())
                .replace("%money%", String.valueOf(quest.moneyReward()))
                .replace("%shards%", String.valueOf(quest.shardReward()));
        player.sendMessage(msg);

        if (quest.serverFirstDragonEgg()) {
            String broadcast = configManager.getMessage(
                            "quests.challenge-first-egg",
                            "&4&l[SERVER FIRST] &d&l%player% &fcompleted Challenge Quest &6%quest% &fand claimed the &5&lDRAGON EGG&f!")
                    .replace("%player%", player.getName())
                    .replace("%quest%", quest.title());
            Bukkit.broadcastMessage(broadcast);
        }
    }

    public int getProgress(UUID uuid, String questId) {
        if (uuid == null || questId == null) {
            return 0;
        }
        Map<String, Integer> map = playerProgress.get(uuid);
        return map == null ? 0 : map.getOrDefault(questId, 0);
    }

    public List<QuestEntry> getQuestsByRarity(QuestRarity rarity) {
        if (rarity == null) {
            return Collections.emptyList();
        }
        List<QuestEntry> list = new ArrayList<>();
        for (QuestEntry q : allQuests) {
            if (q.rarity() == rarity) {
                list.add(q);
            }
        }
        return list;
    }

    public List<QuestEntry> getAllQuests() {
        return Collections.unmodifiableList(allQuests);
    }

    public QuestEntry getQuest(String id) {
        return id == null ? null : questById.get(id);
    }
}
