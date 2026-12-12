package com.ayush.blazecore.chat;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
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

/** Inventory menus for tags, chat colours and name colours. */
public final class ChatProfileGui implements Listener {

    private static final int SIZE = 54;
    private static final int CONTENT = 45;
    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final ChatProfileManager profiles;
    private final ChatListener chatListener;
    private final Map<UUID, Boolean> showAll = new HashMap<>();
    private final Map<UUID, Integer> tagPage = new HashMap<>();
    private final Map<UUID, Integer> chatPage = new HashMap<>();
    private final Map<UUID, Integer> namePage = new HashMap<>();

    private final String tagsTitle;
    private final String chatTitle;
    private final String nameTitle;

    public ChatProfileGui(BlazeCorePlugin plugin, ConfigManager configManager, ChatProfileManager profiles,
                          ChatListener chatListener) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.profiles = profiles;
        this.chatListener = chatListener;
        this.tagsTitle = ConfigManager.color(configManager.getMessage("chat.gui.tags-title",
                "&8&lTAGS &8» &7Choose your tag"));
        this.chatTitle = ConfigManager.color(configManager.getMessage("chat.gui.chat-title",
                "&8&lCHAT COLOURS &8» &7Choose your colour"));
        this.nameTitle = ConfigManager.color(configManager.getMessage("chat.gui.name-title",
                "&8&lNAME COLOURS &8» &7Choose your colour"));
    }

    // ------------------------------------------------------------------- tags

    public void openTags(Player player) {
        List<ChatProfileManager.Tag> all = new ArrayList<>(profiles.getTags());
        boolean allMode = showAll.getOrDefault(player.getUniqueId(), true);
        List<ChatProfileManager.Tag> visible = new ArrayList<>();
        for (ChatProfileManager.Tag tag : all) {
            if (allMode || profiles.canUseTag(player, tag.id())) {
                visible.add(tag);
            }
        }
        int page = pageFor(tagPage, player, visible.size());
        Inventory inv = baseInventory(tagsTitle);
        int from = page * CONTENT;
        for (int i = 0; i < CONTENT && from + i < visible.size(); i++) {
            ChatProfileManager.Tag tag = visible.get(from + i);
            boolean unlocked = profiles.canUseTag(player, tag.id());
            boolean selected = tag.id().equalsIgnoreCase(profiles.getSelectedTag(player.getUniqueId()));
            List<String> lore = new ArrayList<>();
            lore.add("&7" + tag.description());
            lore.add("");
            lore.add(unlocked ? (selected ? "&aSelected" : "&eClick to use this tag") : "&cLocked - ask staff for this tag");
            inv.setItem(i, item(Material.NAME_TAG, tag.display() + (selected ? " &a✔" : ""), lore, selected));
        }
        inv.setItem(45, item(Material.BOOK, allMode ? "&eShow unlocked tags" : "&eShow all tags",
                List.of("&7Current: " + (allMode ? "&fAll tags" : "&fUnlocked tags"),
                        "&7Locked tags are shown in red.", "&eClick to switch."), false));
        bottom(inv);
        pageButtons(inv, page, visible.size());
        player.openInventory(inv);
    }

    // ------------------------------------------------------------- chat colour

    public void openChatColours(Player player) {
        Inventory inv = baseInventory(chatTitle);
        List<Integer> slots = new ArrayList<>(profiles.getChatColours().keySet());
        int page = pageFor(chatPage, player, slots.size());
        int from = page * CONTENT;
        for (int i = 0; i < CONTENT && from + i < slots.size(); i++) {
            int slot = slots.get(from + i);
            String value = profiles.getChatColours().get(slot);
            boolean unlocked = profiles.canUseChatColour(player, slot);
            boolean selected = Objects.equals(profiles.getSelectedChat(player.getUniqueId()), slot);
            List<String> lore = new ArrayList<>();
            lore.add("&7Slot: &f" + slot);
            lore.add("&7Codes: &f" + value);
            lore.add("");
            lore.add(unlocked ? (selected ? "&aSelected" : "&eClick to use this colour") : "&cLocked - ask staff for this colour");
            inv.setItem(i, item(Material.YELLOW_DYE, ChatColors.parse(value) + "Example message",
                    lore, selected));
        }
        bottom(inv);
        pageButtons(inv, page, slots.size());
        player.openInventory(inv);
    }

    // ------------------------------------------------------------- name colour

    public void openNameColours(Player player) {
        Inventory inv = baseInventory(nameTitle);
        List<Integer> slots = new ArrayList<>(profiles.getNameColours().keySet());
        int page = pageFor(namePage, player, slots.size());
        int from = page * CONTENT;
        for (int i = 0; i < CONTENT && from + i < slots.size(); i++) {
            int slot = slots.get(from + i);
            String value = profiles.getNameColours().get(slot);
            boolean unlocked = profiles.canUseNameColour(player, slot);
            boolean selected = Objects.equals(profiles.getSelectedName(player.getUniqueId()), slot);
            List<String> lore = new ArrayList<>();
            lore.add("&7Slot: &f" + slot);
            lore.add("&7Codes: &f" + value);
            lore.add("");
            lore.add(unlocked ? (selected ? "&aSelected" : "&eClick to use this colour") : "&cLocked - ask staff for this colour");
            inv.setItem(i, item(Material.NAME_TAG, ChatColors.parse(value) + player.getName(), lore, selected));
        }
        bottom(inv);
        pageButtons(inv, page, slots.size());
        player.openInventory(inv);
    }

    // ------------------------------------------------------------------ clicks

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String title = event.getView().getTitle();
        boolean tags = title.equals(tagsTitle);
        boolean chat = title.equals(chatTitle);
        boolean name = title.equals(nameTitle);
        if (!tags && !chat && !name) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= SIZE) {
            return;
        }
        if (tags) {
            if (slot == 45) {
                showAll.put(player.getUniqueId(), !showAll.getOrDefault(player.getUniqueId(), true));
                openTags(player);
                return;
            }
            List<ChatProfileManager.Tag> all = new ArrayList<>(profiles.getTags());
            boolean allMode = showAll.getOrDefault(player.getUniqueId(), true);
            List<ChatProfileManager.Tag> visible = new ArrayList<>();
            for (ChatProfileManager.Tag tag : all) {
                if (allMode || profiles.canUseTag(player, tag.id())) {
                    visible.add(tag);
                }
            }
            int tagCurrent = pageFor(tagPage, player, visible.size());
            if (handlePage(slot, tagCurrent, visible.size(), player, tagPage, this::openTags)) {
                return;
            }
            int index = tagCurrent * CONTENT + slot;
            if (slot < CONTENT && index < visible.size()) {
                ChatProfileManager.Tag tag = visible.get(index);
                if (!profiles.canUseTag(player, tag.id())) {
                    player.sendMessage(typeMessage("chat.tag-locked", "&cYou have not unlocked this tag."));
                    return;
                }
                if (tag.id().equalsIgnoreCase(profiles.getSelectedTag(player.getUniqueId()))) {
                    profiles.selectTag(player, null);
                    player.sendMessage(typeMessage("chat.tag-cleared", "&7Tag removed."));
                } else {
                    profiles.selectTag(player, tag.id());
                    player.sendMessage(typeMessage("chat.tag-selected", "&aTag selected: ") + tag.display());
                }
                chatListener.updateTablist(player);
                openTags(player);
            }
            return;
        }
        Map<Integer, String> definitions = chat ? profiles.getChatColours() : profiles.getNameColours();
        Map<UUID, Integer> pages = chat ? chatPage : namePage;
        List<Integer> slots = new ArrayList<>(definitions.keySet());
        int page = pageFor(pages, player, slots.size());
        if (handlePage(slot, page, slots.size(), player, pages, chat ? this::openChatColours : this::openNameColours)) {
            return;
        }
        int index = page * CONTENT + slot;
        if (slot >= CONTENT || index >= slots.size()) {
            return;
        }
        int colourSlot = slots.get(index);
        boolean unlocked = chat ? profiles.canUseChatColour(player, colourSlot)
                : profiles.canUseNameColour(player, colourSlot);
        if (!unlocked) {
            player.sendMessage(typeMessage("chat.colour-locked", "&cYou have not unlocked this colour."));
            return;
        }
        if (chat) {
            if (Objects.equals(profiles.getSelectedChat(player.getUniqueId()), colourSlot)) {
                profiles.selectChat(player, null);
            } else {
                profiles.selectChat(player, colourSlot);
            }
            player.sendMessage(typeMessage("chat.chat-selected", "&aChat colour updated."));
            openChatColours(player);
        } else {
            if (Objects.equals(profiles.getSelectedName(player.getUniqueId()), colourSlot)) {
                profiles.selectName(player, null);
            } else {
                profiles.selectName(player, colourSlot);
            }
            chatListener.updateTablist(player);
            player.sendMessage(typeMessage("chat.name-selected", "&aName colour updated."));
            openNameColours(player);
        }
    }

    // ----------------------------------------------------------------- helpers

    private String typeMessage(String path, String fallback) {
        return configManager.getMessage(path, fallback);
    }

    private Inventory baseInventory(String title) {
        Inventory inv = Bukkit.createInventory(null, SIZE, title);
        ItemStack border = item(Material.BLACK_STAINED_GLASS_PANE, " ", List.of(), false);
        for (int i = 45; i < SIZE; i++) {
            inv.setItem(i, border);
        }
        return inv;
    }

    private void bottom(Inventory inv) {
        inv.setItem(49, item(Material.BARRIER, "&cClose", List.of("&7Close this menu."), false));
        inv.setItem(53, item(Material.BOOK, "&eInfo",
                List.of("&7You can equip one tag,", "&7one chat colour and one name colour.", "",
                        "&7Locked items need a permission from staff."), false));
    }

    private interface Opener {
        void open(Player player);
    }

    private void pageButtons(Inventory inv, int page, int total) {
        if (page > 0) {
            inv.setItem(48, item(Material.ARROW, "&ePrevious page", List.of("&7Page " + (page + 1)), false));
        }
        if ((page + 1) * CONTENT < total) {
            inv.setItem(50, item(Material.ARROW, "&eNext page", List.of("&7Page " + (page + 2)), false));
        }
    }

    private boolean handlePage(int slot, int page, int total, Player player,
                               Map<UUID, Integer> map, Opener opener) {
        if (slot == 49) {
            player.closeInventory();
            return true;
        }
        if (slot == 48 && page > 0) {
            map.put(player.getUniqueId(), page - 1);
            opener.open(player);
            return true;
        }
        if (slot == 50 && (page + 1) * CONTENT < total) {
            map.put(player.getUniqueId(), page + 1);
            opener.open(player);
            return true;
        }
        return false;
    }

    private int pageFor(Map<UUID, Integer> map, Player player, int total) {
        int page = map.getOrDefault(player.getUniqueId(), 0);
        int max = Math.max(0, (total - 1) / CONTENT);
        if (page > max) {
            page = max;
            map.put(player.getUniqueId(), page);
        }
        return page;
    }

    private ItemStack item(Material material, String name, List<String> lore, boolean glow) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            List<String> colored = new ArrayList<>();
            for (String line : lore) {
                colored.add(ConfigManager.color(line));
            }
            meta.setLore(colored);
            if (glow) {
                meta.addEnchant(org.bukkit.enchantments.Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(org.bukkit.inventory.ItemFlag.HIDE_ENCHANTS);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }
}
