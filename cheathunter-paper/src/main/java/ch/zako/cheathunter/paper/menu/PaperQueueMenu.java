package ch.zako.cheathunter.paper.menu;

import ch.zako.cheathunter.core.queue.QueueUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate.Waiting;
import ch.zako.cheathunter.paper.platform.PaperPlayer;
import ch.zako.cheathunter.server.platform.GameServer;
import ch.zako.cheathunter.server.platform.ServerPlayer;
import ch.zako.cheathunter.server.queue.ModeratorQueue;
import ch.zako.cheathunter.server.queue.QueueMenu;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.plugin.Plugin;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class PaperQueueMenu implements QueueMenu, Listener {
    Plugin plugin;
    GameServer server;
    Map<Player, QueueInventory> viewers = new HashMap<>();

    @Override
    public void open(ServerPlayer moderator, ModeratorQueue queue) {
        QueueInventory opened = new QueueInventory(queue);
        opened.fill();
        ((PaperPlayer) moderator).player().openInventory(opened.getInventory());
    }

    @Override
    public void refresh(ModeratorQueue queue) {
        // a copy: closing a menu changes the map
        Map.copyOf(viewers).forEach((player, opened) -> {
            if (queue.allowed(new PaperPlayer(plugin, player))) {
                opened.fill();
            } else {
                player.closeInventory();
            }
        });
    }

    // without the listener the heads could be taken out
    @Override
    public void closeAll() {
        List.copyOf(viewers.keySet()).forEach(Player::closeInventory);
    }

    // the last word: another plugin may cancel the opening
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        QueueInventory opened = opened(event.getInventory());
        if (opened != null) {
            viewers.put((Player) event.getPlayer(), opened);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (opened(event.getInventory()) != null) {
            viewers.remove((Player) event.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (opened(event.getView().getTopInventory()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        QueueInventory opened = opened(event.getView().getTopInventory());
        if (opened == null) {
            return;
        }
        boolean drops = event.getClick() == ClickType.DROP || event.getClick() == ClickType.CONTROL_DROP;
        boolean inChest = event.getRawSlot() >= 0 && event.getRawSlot() < QueueUpdate.LIMIT;
        if (drops && !inChest) {
            return;
        }
        event.setCancelled(true);
        ServerPlayer moderator = new PaperPlayer(plugin, (Player) event.getWhoClicked());
        // an inventory must not be closed or changed inside its own click
        if (!opened.queue().allowed(moderator)) {
            server.run(() -> event.getWhoClicked().closeInventory());
            return;
        }
        Waiting waiting = inChest ? opened.at(event.getRawSlot()) : null;
        if (waiting == null) {
            return;
        }
        if (event.getClick() == ClickType.LEFT) {
            server.run(() -> {
                event.getWhoClicked().closeInventory();
                opened.queue().take(moderator, waiting);
            });
        } else if (event.getClick() == ClickType.RIGHT) {
            opened.queue().link(moderator, waiting);
        } else if (drops) {
            server.run(() -> opened.queue().release(moderator, waiting));
        }
    }

    @Nullable private static QueueInventory opened(Inventory top) {
        // the holder of a block copies its state: only a custom inventory is asked
        return top.getLocation() == null && top.getHolder() instanceof QueueInventory opened ? opened : null;
    }
}
