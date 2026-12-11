package com.ayush.blazecore.mail;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public final class MailManager implements CommandExecutor, TabCompleter, Listener {

    private record Mail(UUID id, String recipientKey, String recipientName, UUID senderId,
                        String senderName, String message, long sentAt, boolean read) {
        private Mail withRead(boolean value) {
            return new Mail(id, recipientKey, recipientName, senderId, senderName, message, sentAt, value);
        }

        private Mail withRecipient(String key, String name) {
            return new Mail(id, key, name, senderId, senderName, message, sentAt, read);
        }
    }

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.systemDefault());
    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final File dataFile;
    private final NamespacedKey mailIdKey;
    private final Map<UUID, Integer> pageByPlayer = new HashMap<>();
    private final List<Mail> mails = new ArrayList<>();

    public MailManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.dataFile = new File(plugin.getDataFolder(), "mails.yml");
        this.mailIdKey = new NamespacedKey(plugin, "mail_id");
        load();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("mails")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                return true;
            }
            if (args.length == 0) {
                openInbox(player, 0);
                return true;
            }
            sender.sendMessage(message("mail.inbox-usage", "%prefix%&eUsage: /mails"));
            return true;
        }

        if (args.length >= 2 && args[0].equalsIgnoreCase("send")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                return true;
            }
            String recipientName = args[1];
            if (!recipientName.matches("[A-Za-z0-9_]{1,16}")) {
                player.sendMessage(message("mail.invalid-recipient", "%prefix%&cEnter a valid player name."));
                return true;
            }
            if (args.length < 3) {
                player.sendMessage(message("mail.send-usage", "%prefix%&eUsage: /mail send <player> <message>"));
                return true;
            }
            String body = String.join(" ", java.util.Arrays.copyOfRange(args, 2, args.length)).trim();
            int maxLength = Math.max(1, plugin.getConfig().getInt("mail.max-message-length", 1000));
            if (body.isEmpty() || body.length() > maxLength) {
                player.sendMessage(message("mail.invalid-message", "%prefix%&cMail must be between 1 and %max% characters.")
                        .replace("%max%", String.valueOf(maxLength)));
                return true;
            }
            sendMail(player, recipientName, body);
            return true;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("delete") && args[1].equalsIgnoreCase("all")) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage(configManager.getMessage("player-only", "%prefix%&cOnly players can execute this command."));
                return true;
            }
            deleteAllSentBy(player);
            return true;
        }

        sender.sendMessage(message("mail.usage", "%prefix%&eUsage: /mail send <player> <message> or /mail delete all"));
        return true;
    }

    private synchronized void sendMail(Player sender, String recipientName, String body) {
        Player onlineRecipient = Bukkit.getPlayerExact(recipientName);
        org.bukkit.OfflinePlayer knownRecipient = onlineRecipient != null
                ? onlineRecipient : Bukkit.getOfflinePlayerIfCached(recipientName);
        UUID recipientId = knownRecipient == null ? null : knownRecipient.getUniqueId();
        String recipientKey = recipientId == null
                ? "name:" + recipientName.toLowerCase(Locale.ROOT)
                : "uuid:" + recipientId;

        Mail mail = new Mail(UUID.randomUUID(), recipientKey, recipientName, sender.getUniqueId(),
                sender.getName(), body, System.currentTimeMillis(), false);
        mails.add(mail);
        if (!save()) {
            mails.remove(mail);
            sender.sendMessage(message("mail.save-failed", "%prefix%&cCould not save your mail. Please try again."));
            return;
        }

        sender.sendMessage(message("mail.sent", "%prefix%&aMail sent to &e%recipient%&a.")
                .replace("%recipient%", recipientName));
        if (onlineRecipient != null) {
            notifyUnread(onlineRecipient);
        }
    }

    private synchronized void deleteAllSentBy(Player sender) {
        List<Mail> removed = mails.stream()
                .filter(mail -> mail.senderId().equals(sender.getUniqueId()))
                .toList();
        if (removed.isEmpty()) {
            sender.sendMessage(message("mail.none-to-delete", "%prefix%&eYou have no sent mail to delete."));
            return;
        }
        mails.removeAll(removed);
        if (!save()) {
            mails.addAll(removed);
            sender.sendMessage(message("mail.save-failed", "%prefix%&cCould not save your mail changes."));
            return;
        }
        sender.sendMessage(message("mail.deleted-all", "%prefix%&aDeleted all &e%count% &amail(s) you sent.")
                .replace("%count%", String.valueOf(removed.size())));
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        String uuidKey = "uuid:" + player.getUniqueId();
        String nameKey = nameKey(player.getName());
        boolean changed = false;
        synchronized (this) {
            for (int i = 0; i < mails.size(); i++) {
                Mail mail = mails.get(i);
                if (mail.recipientKey().equals(nameKey)) {
                    mails.set(i, mail.withRecipient(uuidKey, player.getName()));
                    changed = true;
                }
            }
            if (changed && !save()) {
                plugin.getLogger().warning("Could not update recipient identifiers in mails.yml.");
            }
        }
        new BukkitRunnable() {
            @Override
            public void run() {
                if (player.isOnline()) {
                    notifyUnread(player);
                }
            }
        }.runTaskLater(plugin, 20L);
    }

    private void notifyUnread(Player player) {
        int unread = getUnreadCount(player);
        if (unread == 1) {
            player.sendMessage(message("mail.unread-one", "%prefix%&eYou have one unread mail. Use &6/mails&e to read it."));
        } else if (unread > 1) {
            player.sendMessage(message("mail.unread-many", "%prefix%&eYou have &6%count%&e unread mails. Use &6/mails&e to read them.")
                    .replace("%count%", String.valueOf(unread)));
        }
    }

    private synchronized int getUnreadCount(Player player) {
        String uuidKey = "uuid:" + player.getUniqueId();
        String nameKey = nameKey(player.getName());
        return (int) mails.stream()
                .filter(mail -> (mail.recipientKey().equals(uuidKey) || mail.recipientKey().equals(nameKey))
                        && !mail.read())
                .count();
    }

    private synchronized List<Mail> getInbox(Player player) {
        String uuidKey = "uuid:" + player.getUniqueId();
        String nameKey = nameKey(player.getName());
        return mails.stream()
                .filter(mail -> mail.recipientKey().equals(uuidKey) || mail.recipientKey().equals(nameKey))
                .sorted(Comparator.comparingLong(Mail::sentAt).reversed())
                .toList();
    }

    private void openInbox(Player player, int requestedPage) {
        List<Mail> inbox = getInbox(player);
        int perPage = 45;
        int pages = Math.max(1, (int) Math.ceil(inbox.size() / (double) perPage));
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        MailHolder holder = new MailHolder(page);
        Inventory inventory = Bukkit.createInventory(holder, 54,
                ConfigManager.color(plugin.getConfig().getString("mail.gui-title", "&8&lYOUR MAIL")));
        holder.setInventory(inventory);

        ItemStack pane = namedItem(Material.GRAY_STAINED_GLASS_PANE, " ");
        for (int slot = 45; slot < 54; slot++) {
            inventory.setItem(slot, pane);
        }
        int start = page * perPage;
        int end = Math.min(inbox.size(), start + perPage);
        for (int index = start; index < end; index++) {
            Mail mail = inbox.get(index);
            ItemStack letter = namedItem(mail.read() ? Material.PAPER : Material.WRITABLE_BOOK,
                    (mail.read() ? "&f" : "&e&l") + mail.senderName());
            ItemMeta meta = letter.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>();
                lore.add(ConfigManager.color("&7Received: &f" + DATE_FORMAT.format(Instant.ofEpochMilli(mail.sentAt()))));
                lore.add(ConfigManager.color("&7Status: " + (mail.read() ? "&7Read" : "&eUnread")));
                lore.add(ConfigManager.color("&7" + truncate(mail.message(), 45)));
                lore.add(ConfigManager.color("&aClick to read"));
                meta.setLore(lore);
                meta.getPersistentDataContainer().set(mailIdKey, PersistentDataType.STRING, mail.id().toString());
                letter.setItemMeta(meta);
            }
            inventory.setItem(index - start, letter);
        }
        if (inbox.isEmpty()) {
            inventory.setItem(22, namedItem(Material.BARRIER,
                    message("mail.empty-inbox", "&7Your inbox is empty.")));
        }
        if (page > 0) {
            inventory.setItem(45, namedItem(Material.ARROW, "&aPrevious page"));
        }
        if (page + 1 < pages) {
            inventory.setItem(53, namedItem(Material.ARROW, "&aNext page"));
        }
        inventory.setItem(49, namedItem(Material.PAPER,
                message("mail.gui-page", "&7Page &e%page%&7/&e%pages%")
                        .replace("%page%", String.valueOf(page + 1))
                        .replace("%pages%", String.valueOf(pages))));
        pageByPlayer.put(player.getUniqueId(), page);
        player.openInventory(inventory);
    }

    @EventHandler
    public void onInboxClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)
                || !(event.getView().getTopInventory().getHolder() instanceof MailHolder holder)) {
            return;
        }
        event.setCancelled(true);
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= event.getView().getTopInventory().getSize()) {
            return;
        }
        if (slot == 45 && holder.page > 0) {
            openInbox(player, holder.page - 1);
            return;
        }
        if (slot == 53) {
            openInbox(player, holder.page + 1);
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) {
            return;
        }
        String id = clicked.getItemMeta().getPersistentDataContainer()
                .get(mailIdKey, PersistentDataType.STRING);
        if (id == null) {
            return;
        }
        try {
            UUID mailId = UUID.fromString(id);
            Mail mail = markRead(mailId, player);
            if (mail != null) {
                player.sendMessage(message("mail.read-header", "&6&lMAIL &8» &7From &e%sender% &8| &7%date%")
                        .replace("%sender%", mail.senderName())
                        .replace("%date%", DATE_FORMAT.format(Instant.ofEpochMilli(mail.sentAt()))));
                for (String line : wrap(mail.message(), 70)) {
                    player.sendMessage(ConfigManager.color("&f" + line));
                }
                openInbox(player, holder.page);
            }
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid mail identifier in an inbox inventory.");
        }
    }

    private synchronized Mail markRead(UUID id, Player player) {
        String uuidKey = "uuid:" + player.getUniqueId();
        String nameKey = nameKey(player.getName());
        for (int i = 0; i < mails.size(); i++) {
            Mail mail = mails.get(i);
            if (mail.id().equals(id)
                    && (mail.recipientKey().equals(uuidKey) || mail.recipientKey().equals(nameKey))) {
                if (!mail.read()) {
                    Mail updated = mail.withRead(true);
                    mails.set(i, updated);
                    if (!save()) {
                        mails.set(i, mail);
                        player.sendMessage(message("mail.save-failed", "%prefix%&cCould not save your mail changes."));
                        return null;
                    }
                    return updated;
                }
                return mail;
            }
        }
        return null;
    }

    private synchronized void load() {
        if (!dataFile.exists()) {
            File parent = dataFile.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                plugin.getLogger().severe("Could not create the plugin data directory for mails.");
                return;
            }
            try {
                if (!dataFile.createNewFile()) {
                    plugin.getLogger().severe("Could not create mails.yml.");
                }
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Could not create mails.yml.", exception);
                return;
            }
        }
        YamlConfiguration data = YamlConfiguration.loadConfiguration(dataFile);
        for (Map<?, ?> row : data.getMapList("mails")) {
            try {
                UUID id = UUID.fromString(String.valueOf(row.get("id")));
                String recipientKey = String.valueOf(row.get("recipient-key"));
                String recipientName = String.valueOf(row.get("recipient-name"));
                UUID senderId = UUID.fromString(String.valueOf(row.get("sender-id")));
                String senderName = String.valueOf(row.get("sender-name"));
                String body = String.valueOf(row.get("message"));
                long sentAt = Long.parseLong(String.valueOf(row.get("sent-at")));
                boolean read = Boolean.parseBoolean(String.valueOf(row.get("read")));
                mails.add(new Mail(id, recipientKey, recipientName, senderId, senderName, body, sentAt, read));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Skipping an invalid mail entry in mails.yml.");
            }
        }
    }

    private synchronized boolean save() {
        YamlConfiguration data = new YamlConfiguration();
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Mail mail : mails) {
            Map<String, Object> row = new HashMap<>();
            row.put("id", mail.id().toString());
            row.put("recipient-key", mail.recipientKey());
            row.put("recipient-name", mail.recipientName());
            row.put("sender-id", mail.senderId().toString());
            row.put("sender-name", mail.senderName());
            row.put("message", mail.message());
            row.put("sent-at", mail.sentAt());
            row.put("read", mail.read());
            rows.add(row);
        }
        data.set("mails", rows);

        File temporary = new File(dataFile.getParentFile(), "mails.yml.tmp");
        try {
            data.save(temporary);
            try {
                Files.move(temporary.toPath(), dataFile.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicMoveException) {
                Files.move(temporary.toPath(), dataFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Could not save mails.yml.", exception);
            if (temporary.exists() && !temporary.delete()) {
                plugin.getLogger().warning("Could not remove temporary mail data file.");
            }
            return false;
        }
    }

    private String nameKey(String playerName) {
        return "name:" + playerName.toLowerCase(Locale.ROOT);
    }

    private String message(String path, String fallback) {
        return configManager.getMessage(path, fallback);
    }

    private ItemStack namedItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ConfigManager.color(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    private String truncate(String text, int limit) {
        return text.length() <= limit ? text : text.substring(0, limit - 3) + "...";
    }

    private List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (!line.isEmpty() && line.length() + word.length() + 1 > width) {
                lines.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) {
                line.append(' ');
            }
            line.append(word);
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                                @NotNull String alias, @NotNull String[] args) {
        if (!command.getName().equalsIgnoreCase("mail")) {
            return List.of();
        }
        if (args.length == 1) {
            return List.of("send", "delete");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("delete")) {
            return List.of("all");
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("send")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        return List.of();
    }

    private static final class MailHolder implements InventoryHolder {
        private final int page;
        private Inventory inventory;

        private MailHolder(int page) {
            this.page = page;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inventory;
        }
    }
}
