package ch.zako.cheathunter.paper.procedure;

import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.config.Place;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.HoldingPlace;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import com.google.gson.Gson;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.experimental.FieldDefaults;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaperHoldingPlace implements HoldingPlace {
    private static final Gson GSON = new Gson();

    Plugin plugin;
    ProcedureSettings settings;
    // saved with the player: survives a quit and a crash
    NamespacedKey returnPlace;
    Map<UUID, Location> going = new HashMap<>();

    public PaperHoldingPlace(Plugin plugin, ProcedureSettings settings) {
        this.plugin = plugin;
        this.settings = settings;
        returnPlace = new NamespacedKey(plugin, "return");
    }

    @Override
    public CompletableFuture<Boolean> takeAway(ServerPlayer held) {
        Player player = ((PaperPlayer) held).player();
        if (player.isDead()) {
            return CompletableFuture.completedFuture(true);
        }
        String warp = settings.teleportWarp();
        Location place = warp.isEmpty() ? location(settings.teleport()) : EssentialsWarp.find(plugin, warp);
        if (place == null) {
            plugin.getSLF4JLogger()
                    .warn(
                            "{} {} is not available, {} stays in place",
                            warp.isEmpty() ? "World" : "Warp",
                            warp.isEmpty() ? settings.teleport().world() : warp,
                            player.getName());
            return CompletableFuture.completedFuture(false);
        }
        PersistentDataContainer data = player.getPersistentDataContainer();
        if (!data.has(returnPlace, PersistentDataType.STRING)) {
            data.set(returnPlace, PersistentDataType.STRING, GSON.toJson(place(player.getLocation())));
        }
        return move(player, place, () -> {});
    }

    private CompletableFuture<Boolean> move(Player player, Location place, Runnable arrived) {
        player.leaveVehicle();
        UUID id = player.getUniqueId();
        going.put(id, place);
        return player.teleportAsync(place).whenComplete((done, error) -> {
            // a newer teleport of ours: this one no longer decides where the player is
            boolean last = going.get(id) == place;
            if (last) {
                going.remove(id);
            }
            if (Boolean.TRUE.equals(done)) {
                if (last) {
                    arrived.run();
                }
            } else if (player.isOnline()) {
                plugin.getSLF4JLogger()
                        .warn(
                                "{} was not teleported to {} {} {} {}: {}",
                                player.getName(),
                                place.getWorld().getName(),
                                place.getX(),
                                place.getY(),
                                place.getZ(),
                                error == null ? "refused by the server or another plugin" : error.toString());
            }
        });
    }

    // a teleport begun before the release may end after it
    boolean moves(Player player, Location to) {
        Location place = going.get(player.getUniqueId());
        return place != null && place.getWorld().equals(to.getWorld()) && place.distanceSquared(to) < 1;
    }

    @Override
    public boolean canGiveBack(ServerPlayer held) {
        Player player = ((PaperPlayer) held).player();
        return !player.isDead() && player.getPersistentDataContainer().has(returnPlace, PersistentDataType.STRING);
    }

    @Override
    public void forget(ServerPlayer held) {
        ((PaperPlayer) held).player().getPersistentDataContainer().remove(returnPlace);
    }

    @Override
    public void giveBack(ServerPlayer held) {
        Player player = ((PaperPlayer) held).player();
        PersistentDataContainer data = player.getPersistentDataContainer();
        String saved = data.get(returnPlace, PersistentDataType.STRING);
        if (saved == null || player.isDead()) {
            return;
        }
        Location place = location(GSON.fromJson(saved, Place.class));
        if (place == null) {
            plugin.getSLF4JLogger().warn("The world {} came from is not loaded", player.getName());
            return;
        }
        move(player, place, () -> data.remove(returnPlace));
    }

    private static Place place(Location location) {
        return new Place(
                location.getWorld().getName(),
                location.getX(),
                location.getY(),
                location.getZ(),
                location.getYaw(),
                location.getPitch());
    }

    @Nullable private Location location(Place place) {
        World world = plugin.getServer().getWorld(place.world());
        return world == null ? null : new Location(world, place.x(), place.y(), place.z(), place.yaw(), place.pitch());
    }
}
