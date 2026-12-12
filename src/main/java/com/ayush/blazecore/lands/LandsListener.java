package com.ayush.blazecore.lands;

import com.ayush.blazecore.BlazeCorePlugin;
import com.ayush.blazecore.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.entity.EntityType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class LandsListener implements Listener {

    private final BlazeCorePlugin plugin;
    private final ConfigManager configManager;
    private final LandsManager landsManager;
    private final Map<UUID, String> lastEnteredLand = new HashMap<>();

    public LandsListener(BlazeCorePlugin plugin, ConfigManager configManager, LandsManager landsManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.landsManager = landsManager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player == null || player.hasPermission("blazecore.lands.bypass")) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(event.getBlock().getLocation());
        if (land != null && !land.hasRoleFlag(player.getUniqueId(), "BLOCK_BREAK", false)) {
            event.setCancelled(true);
            player.sendMessage(configManager.getMessage("lands.protected", "%prefix%&cProtected by Land '&f%land%&c'!")
                    .replace("%land%", land.getName()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        if (player == null || player.hasPermission("blazecore.lands.bypass")) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(event.getBlock().getLocation());
        if (land != null && !land.hasRoleFlag(player.getUniqueId(), "BLOCK_PLACE", false)) {
            event.setCancelled(true);
            player.sendMessage(configManager.getMessage("lands.protected", "%prefix%&cProtected by Land '&f%land%&c'!")
                    .replace("%land%", land.getName()));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getClickedBlock() == null) {
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("blazecore.lands.bypass")) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(event.getClickedBlock().getLocation());
        if (land != null && !land.hasRoleFlag(player.getUniqueId(), "CONTAINER_OPEN", false)) {
            if (event.getClickedBlock().getState() instanceof org.bukkit.block.Container) {
                event.setCancelled(true);
                player.sendMessage(configManager.getMessage("lands.protected", "%prefix%&cProtected by Land '&f%land%&c'!")
                        .replace("%land%", land.getName()));
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onExplosion(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> {
            LandsManager.LandData land = landsManager.getLandAt(block.getLocation());
            return land != null && !land.getNaturalFlag("TNT_DAMAGE", false);
        });
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPvp(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) {
            return;
        }
        Player attacker = null;
        if (event.getDamager() instanceof Player player) {
            attacker = player;
        } else if (event.getDamager() instanceof org.bukkit.entity.Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof Player player) attacker = player;
        }
        if (attacker == null || attacker.equals(victim)) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(victim.getLocation());
        if (land != null && !land.getNaturalFlag("PVP", true)) {
            event.setCancelled(true);
            attacker.sendMessage(ConfigManager.color("&cPvP is disabled in Land '&f" + land.getName() + "&c'!"));
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFireSpread(BlockSpreadEvent event) {
        if (event.getSource().getType() != org.bukkit.Material.FIRE) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(event.getBlock().getLocation());
        if (land != null && !land.getNaturalFlag("FIRE_SPREAD", false)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFireIgnite(BlockIgniteEvent event) {
        LandsManager.LandData land = landsManager.getLandAt(event.getBlock().getLocation());
        if (land != null && !land.getNaturalFlag("FIRE_SPREAD", false)
                && event.getCause() != BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobSpawn(CreatureSpawnEvent event) {
        if (event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(event.getLocation());
        if (land == null) {
            return;
        }
        EntityType type = event.getEntityType();
        boolean monster = type == EntityType.ZOMBIE || type == EntityType.SKELETON || type == EntityType.CREEPER
                || type == EntityType.SPIDER || type == EntityType.WITCH || type == EntityType.ENDERMAN
                || type == EntityType.SLIME || type == EntityType.PHANTOM || type == EntityType.DROWNED
                || type == EntityType.HUSK || type == EntityType.STRAY || type == EntityType.PILLAGER;
        if (monster && !land.getNaturalFlag("MONSTER_SPAWN", true)) {
            event.setCancelled(true);
        } else if (!monster && !land.getNaturalFlag("ANIMAL_SPAWN", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityGrief(EntityChangeBlockEvent event) {
        if (event.getEntity() instanceof Player) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(event.getBlock().getLocation());
        if (land != null && !land.getNaturalFlag("ENTITY_GRIEF", false)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLiquidFlow(BlockFromToEvent event) {
        if (event.getBlock().getType() != org.bukkit.Material.WATER
                && event.getBlock().getType() != org.bukkit.Material.LAVA) {
            return;
        }
        LandsManager.LandData land = landsManager.getLandAt(event.getToBlock().getLocation());
        if (land != null && !land.getNaturalFlag("WATER_FLOW", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        LandsManager.LandData land = landsManager.getLandAt(event.getBlock().getRelative(event.getDirection()).getLocation());
        if (land != null && !land.getNaturalFlag("PISTON_FLOW", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        LandsManager.LandData land = landsManager.getLandAt(event.getBlock().getRelative(event.getDirection()).getLocation());
        if (land != null && !land.getNaturalFlag("PISTON_FLOW", true)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) {
            return;
        }
        Player player = event.getPlayer();
        if (event.getFrom().getChunk().getX() != event.getTo().getChunk().getX()
                || event.getFrom().getChunk().getZ() != event.getTo().getChunk().getZ()) {
            if (landsManager.getAutoClaimPlayers().contains(player.getUniqueId())) {
                if (landsManager.claimChunk(player, event.getTo().getChunk(), null)) {
                    landsManager.saveAll();
                    landsManager.showLandBorder(player);
                }
            }
        }

        LandsManager.LandData current = landsManager.getLandAt(event.getTo());
        String prevName = lastEnteredLand.get(player.getUniqueId());
        String curName = current != null ? current.getName() : null;

        if (curName != null && !curName.equals(prevName)) {
            if (current.getBannedPlayers().contains(player.getUniqueId()) && !player.hasPermission("blazecore.lands.bypass")) {
                event.setCancelled(true);
                player.sendMessage(ConfigManager.color("&cYou are banned from Land '&f" + current.getName() + "&c'!"));
                return;
            }
            lastEnteredLand.put(player.getUniqueId(), curName);
            if (current.getNaturalFlag("ENTER_LEAVE_MESSAGES", true)) {
                player.sendMessage(configManager.getMessage("lands.enter", "&aEntering &e%land% &7- &f%description%")
                        .replace("%land%", current.getName())
                        .replace("%description%", current.getDescription()));
                player.sendTitle(ConfigManager.color("&6&l" + current.getName()),
                        ConfigManager.color("&7" + current.getDescription()), 10, 40, 10);
            }
        } else if (curName == null && prevName != null) {
            LandsManager.LandData prev = landsManager.getLandByName(prevName);
            lastEnteredLand.remove(player.getUniqueId());
            if (prev != null && prev.getNaturalFlag("ENTER_LEAVE_MESSAGES", true)) {
                player.sendMessage(configManager.getMessage("lands.leave", "&7Leaving &e%land%")
                        .replace("%land%", prev.getName()));
                player.sendTitle(ConfigManager.color("&7Leaving"),
                        ConfigManager.color("&e" + prev.getName()), 10, 30, 10);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLandChat(AsyncPlayerChatEvent event) {
        Player sender = event.getPlayer();
        if (!landsManager.getLandChatPlayers().contains(sender.getUniqueId())) {
            return;
        }
        LandsManager.LandData land = landsManager.getPrimaryLandOf(sender.getUniqueId());
        if (land == null) {
            return;
        }
        event.setCancelled(true);
        String formatted = ConfigManager.color("&6[LandChat &e" + land.getName() + "&6] &f" + sender.getName() + "&7: &r" + event.getMessage());
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (land.getMemberRoles().containsKey(online.getUniqueId()) || online.getUniqueId().equals(land.getOwnerId())) {
                online.sendMessage(formatted);
            }
        }
    }
                               }
      
