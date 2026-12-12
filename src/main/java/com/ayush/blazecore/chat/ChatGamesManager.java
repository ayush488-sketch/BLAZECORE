package com.ayush.blazecore.chat;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Runs the games from CHATGAMES.yml and pays the reward through Vault. */
public final class ChatGamesManager implements Listener, CommandExecutor {

    private record Game(String question, int duration, String answer, int gap, double reward) {
    }

    private record Announcement(String message, int gap) {
    }

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final List<Game> games = new ArrayList<>();
    private final List<Announcement> announcements = new ArrayList<>();
    private BukkitTask task;
    private Game current;
    private boolean running;
    private boolean answered;
    private long roundStart;
    private int gameIndex;
    private int announceIndex;

    public ChatGamesManager(BlazeCorePlugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public void reload() {
        stop();
        load();
        if (configManager.getConfig("CHATGAMES.yml") != null) {
            start(60);
        }
    }

    private void load() {
        games.clear();
        announcements.clear();
        FileConfiguration cfg = configManager.getConfig("CHATGAMES.yml");
        if (cfg == null || !cfg.getBoolean("enabled", true)) {
            return;
        }
        ConfigurationSection gameSection = cfg.getConfigurationSection("chat-games");
        if (gameSection != null) {
            for (String key : gameSection.getKeys(false)) {
                String question = gameSection.getString(key + ".question", "");
                String answer = gameSection.getString(key + ".answer", "");
                if (question.isBlank() || answer.isBlank()) {
                    continue;
                }
                games.add(new Game(question, Math.max(5, gameSection.getInt(key + ".duration", 30)),
                        answer, Math.max(0, gameSection.getInt(key + ".time-between-games", 120)),
                        Math.max(0.0, gameSection.getDouble(key + ".reward", 0.0))));
            }
        }
        ConfigurationSection announceSection = cfg.getConfigurationSection("announcements");
        if (announceSection != null) {
            for (String key : announceSection.getKeys(false)) {
                String message = announceSection.getString(key + ".announcement", "");
                if (message.isBlank()) {
                    continue;
                }
                announcements.add(new Announcement(message,
                        Math.max(5, announceSection.getInt(key + ".time-between-announcements", 60))));
            }
        }
    }

    public void start(int initialDelaySeconds) {
        if (games.isEmpty()) {
            return;
        }
        stop();
        running = true;
        gameIndex = 0;
        schedule(this::startGame, Math.max(1, initialDelaySeconds));
    }

    public void stop() {
        running = false;
        current = null;
        answered = false;
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void schedule(Runnable action, int seconds) {
        if (!running) {
            return;
        }
        if (task != null) {
            task.cancel();
        }
        task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (running) {
                action.run();
            }
        }, Math.max(1, seconds) * 20L);
    }

    private void startGame() {
        if (!running || games.isEmpty()) {
            return;
        }
        current = games.get(gameIndex);
        answered = false;
        roundStart = System.currentTimeMillis();
        broadcast("chatgames.question", "&8&m------------------------------------------------\n&e&lCHAT GAME &8» &f%question%\n&7You have &e%duration% seconds&7. Type your answer in chat!\n&8&m------------------------------------------------",
                "%question%", current.question(), "%duration%", String.valueOf(current.duration()));
        schedule(this::endRound, current.duration());
    }

    private void endRound() {
        if (!running || current == null) {
            return;
        }
        if (!answered) {
            broadcast("chatgames.nobody", "&e&lCHAT GAME &8» &cNobody answered in time. The answer was &f%answer%&c.",
                    "%answer%", current.answer());
        }
        advance();
    }

    private void advance() {
        current = null;
        if (gameIndex + 1 < games.size()) {
            int gap = games.get(gameIndex).gap();
            gameIndex++;
            schedule(this::startGame, gap);
        } else {
            gameIndex = 0;
            announceIndex = 0;
            schedule(this::startAnnouncement, 5);
        }
    }

    private void startAnnouncement() {
        if (!running) {
            return;
        }
        if (announcements.isEmpty()) {
            schedule(this::startGame, 60);
            return;
        }
        Announcement announcement = announcements.get(announceIndex);
        broadcast(announcement.message());
        announceIndex++;
        if (announceIndex < announcements.size()) {
            schedule(this::startAnnouncement, announcement.gap());
        } else {
            schedule(this::startGame, 60);
        }
    }

    private void broadcast(String path, String fallback, String... replacements) {
        String message = configManager.getMessage(path, fallback);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            message = message.replace(replacements[i], replacements[i + 1]);
        }
        broadcast(message);
    }

    private void broadcast(String message) {
        for (String line : ConfigManager.color(message).split("\n")) {
            Bukkit.broadcastMessage(line);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        if (!running || current == null || answered) {
            return;
        }
        Player player = event.getPlayer();
        String text = PlainTextComponentSerializer.plainText().serialize(event.message()).trim();
        if (!text.equalsIgnoreCase(current.answer().trim())) {
            return;
        }
        answered = true;
        long millis = System.currentTimeMillis() - roundStart;
        double seconds = millis / 1000.0;
        Game game = current;
        Bukkit.getScheduler().runTask(plugin, () -> {
            String reward = String.format(Locale.US, "%.2f", game.reward());
            broadcast("chatgames.correct", "&e&lCHAT GAME &8» &a%player% &fgot the correct answer: &e%answer%\n&7Time taken: &b%time%s",
                    "%player%", player.getName(), "%answer%", game.answer(), "%time%",
                    String.format(Locale.US, "%.1f", seconds));
            if (game.reward() > 0 && plugin.getEconomy() != null) {
                plugin.getEconomy().depositPlayer(Bukkit.getOfflinePlayer(player.getUniqueId()), game.reward());
                player.sendMessage(configManager.getMessage("chatgames.reward",
                        "&aYou received &6$%amount% &afor winning the chat game!")
                        .replace("%amount%", reward));
            }
        });
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player && !player.isOp() && !player.hasPermission("blazecore.chatgames.admin")) {
            sender.sendMessage(configManager.getMessage("no-permission", "&cYou do not have permission."));
            return true;
        }
        String action = args.length == 0 ? "help" : args[0].toLowerCase(Locale.ROOT);
        switch (action) {
            case "start" -> {
                load();
                start(1);
                sender.sendMessage(configManager.getMessage("chatgames.started", "&aChat games started."));
            }
            case "stop" -> {
                stop();
                sender.sendMessage(configManager.getMessage("chatgames.stopped", "&cChat games stopped."));
            }
            case "reload" -> {
                reload();
                sender.sendMessage(configManager.getMessage("chatgames.reloaded", "&aChat games reloaded."));
            }
            default -> sender.sendMessage(configManager.getMessage("chatgames.usage",
                    "&eUsage: /chatgames <start|stop|reload>"));
        }
        return true;
    }
}
