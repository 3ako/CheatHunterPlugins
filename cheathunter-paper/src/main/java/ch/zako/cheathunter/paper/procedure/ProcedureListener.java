package ch.zako.cheathunter.paper.procedure;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.paper.platform.PaperText;
import ch.zako.cheathunter.server.config.Messages;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.procedure.Procedure;
import ch.zako.cheathunter.server.procedure.Relocation;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerKickEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class ProcedureListener implements Listener {
    private static final String TIMED_OUT = "Timed out";
    private static final String BAD_PACKET = "Bad packet";

    Plugin plugin;
    GameServer server;
    Procedure procedure;
    PaperHoldingPlace place;
    Messages messages;
    Set<String> allowedCommands;
    // false: only the proxy knows, a change of the server looks the same here
    boolean quitIsFinal;
    Predicate<UUID> brokenByClient;
    Map<UUID, String> kickReasons = new HashMap<>();

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        procedure.appeared(new PaperPlayer(plugin, event.getPlayer()));
    }

    // the respawn itself is still ahead
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        server.run(() -> procedure.appeared(new PaperPlayer(plugin, event.getPlayer())));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKick(PlayerKickEvent event) {
        kickReasons.put(event.getPlayer().getUniqueId(), ChatColor.stripColor(event.getReason()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        String reason = kickReasons.remove(id);
        boolean broken = brokenByClient.test(id);
        boolean quit = quitIsFinal && quit(event.getReason(), reason, broken);
        procedure.left(
                new PaperPlayer(plugin, event.getPlayer()),
                quit ? null : kickReason(event.getReason(), reason, broken, quitIsFinal),
                quit);
    }

    // null: no kick. The proxy leaves it to this server to tell why this server ended the connection
    @Nullable static String kickReason(
            PlayerQuitEvent.QuitReason reason,
            @Nullable String kickReason,
            boolean brokenByClient,
            boolean quitIsFinal) {
        if (reason == PlayerQuitEvent.QuitReason.KICKED) {
            return Objects.requireNonNullElse(kickReason, "");
        }
        boolean broken = reason == PlayerQuitEvent.QuitReason.ERRONEOUS_STATE && brokenByClient;
        return broken && !quitIsFinal ? BAD_PACKET : null;
    }

    // behind a hidden proxy nobody knows who broke the connection: turned on, every loss is a quit
    public static Predicate<UUID> broken(ProcedureSettings settings, Predicate<UUID> byClient) {
        return settings.quitCommandsBehindProxy() ? player -> true : byClient;
    }

    static boolean quit(PlayerQuitEvent.QuitReason reason, @Nullable String kickReason, boolean brokenByClient) {
        return switch (reason) {
            // a timeout comes as a kick too
            case KICKED -> TIMED_OUT.equals(kickReason);
            // a killed client, but also a bad packet or an error of another plugin
            case ERRONEOUS_STATE -> brokenByClient;
            default -> true;
        };
    }

    // falling is allowed: a player held in the air is kicked for flying
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        boolean still = to.getX() == from.getX() && to.getZ() == from.getZ() && to.getY() <= from.getY();
        if (still || !procedure.frozen(event.getPlayer().getUniqueId())) {
            return;
        }
        Location held = to.clone();
        held.setX(from.getX());
        held.setZ(from.getZ());
        held.setY(Math.min(from.getY(), to.getY()));
        event.setTo(held);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onTeleport(PlayerTeleportEvent event) {
        if (event.getCause() == TeleportCause.ENDER_PEARL || event.getCause() == TeleportCause.CHORUS_FRUIT) {
            hold(event, event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleported(PlayerTeleportEvent event) {
        teleported(event);
    }

    // a subclass with its own listeners
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent event) {
        teleported(event);
    }

    private void teleported(PlayerTeleportEvent event) {
        Location to = event.getTo();
        if (to == null || place.moves(event.getPlayer(), to)) {
            return;
        }
        Location from = event.getFrom();
        boolean sameWorld = from.getWorld().equals(to.getWorld());
        double distance = sameWorld ? from.distance(to) : 0;
        if (Relocation.leaves(event.getCause().name(), sameWorld, distance)) {
            procedure.teleported(new PaperPlayer(plugin, event.getPlayer()));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        hold(event, event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        hold(event, event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(PlayerDropItemEvent event) {
        hold(event, event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageEvent event) {
        boolean attacks = event instanceof EntityDamageByEntityEvent attack
                && procedure.frozen(attack.getDamager().getUniqueId());
        if (attacks || procedure.frozen(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // a moderator checking themselves must still be able to end it
    @EventHandler(priority = EventPriority.LOWEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (!procedure.frozen(event.getPlayer().getUniqueId())) {
            return;
        }
        String command = event.getMessage().substring(1).split(" ", 2)[0].toLowerCase(Locale.ROOT);
        if (command.equals(Procedure.CALL_COMMAND)
                || allowedCommands.contains(command)
                || event.getPlayer().hasPermission(Procedure.PERMISSION)) {
            return;
        }
        event.setCancelled(true);
        PaperText.send(event.getPlayer(), messages.commandBlocked());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onModeratorCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (player.hasPermission(Procedure.PERMISSION)
                && !procedure.checks(player.getUniqueId())
                && mayRun(player, event.getMessage())) {
            procedure.commandUsed(event.getMessage());
        }
    }

    static boolean mayRun(Player player, String line) {
        Command command =
                player.getServer().getCommandMap().getCommand(line.substring(1).split(" ", 2)[0]);
        return command != null && command.testPermissionSilent(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsoleCommand(ServerCommandEvent event) {
        procedure.commandUsed(event.getCommand());
    }

    private void hold(PlayerEvent event, Cancellable action) {
        if (procedure.frozen(event.getPlayer().getUniqueId())) {
            action.setCancelled(true);
        }
    }
}
