package ch.zako.cheathunter.paper.menu;

import ch.zako.cheathunter.core.queue.QueueUpdate;
import ch.zako.cheathunter.core.queue.QueueUpdate.Waiting;
import ch.zako.cheathunter.paper.platform.PaperText;
import ch.zako.cheathunter.server.queue.ModeratorQueue;
import jakarta.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.experimental.Accessors;
import lombok.experimental.FieldDefaults;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.md_5.bungee.api.chat.BaseComponent;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;

@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class QueueInventory implements InventoryHolder {
    @Getter(AccessLevel.PACKAGE)
    @Accessors(fluent = true)
    ModeratorQueue queue;

    @Getter
    Inventory inventory;

    Head[] heads = new Head[QueueUpdate.LIMIT];

    QueueInventory(ModeratorQueue queue) {
        this.queue = queue;
        inventory = Bukkit.createInventory(
                this, QueueUpdate.LIMIT, PaperText.legacy(queue.texts().title()));
    }

    // nobody moves to another slot while it is open: a click would hit the wrong player
    void fill() {
        Map<UUID, Waiting> left = queue.waiting().stream()
                .collect(Collectors.toMap(
                        Waiting::checkId, Function.identity(), (first, second) -> first, LinkedHashMap::new));
        boolean[] free = new boolean[heads.length];
        for (int slot = 0; slot < heads.length; slot++) {
            free[slot] = heads[slot] == null;
            if (!free[slot]) {
                put(slot, left.remove(heads[slot].waiting().checkId()));
            }
        }
        int slot = 0;
        for (Waiting waiting : left.values()) {
            while (slot < heads.length && !free[slot]) {
                slot++;
            }
            if (slot == heads.length) {
                return;
            }
            put(slot++, waiting);
        }
    }

    private void put(int slot, @Nullable Waiting waiting) {
        Head head = waiting == null ? null : head(waiting);
        if (!Objects.equals(head, heads[slot])) {
            heads[slot] = head;
            inventory.setItem(slot, head == null ? null : item(head));
        }
    }

    @Nullable Waiting at(int slot) {
        if (heads[slot] == null) {
            return null;
        }
        UUID check = heads[slot].waiting().checkId();
        return queue.waiting().stream()
                .filter(waiting -> waiting.checkId().equals(check))
                .findFirst()
                .orElse(null);
    }

    // the game writes on items in italics
    private static BaseComponent[] upright(Component text) {
        return PaperText.bungee(text.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
    }

    private Head head(Waiting waiting) {
        Player online = Bukkit.getPlayerExact(waiting.playerNick());
        return new Head(
                online == null ? null : online.getUniqueId(),
                waiting,
                queue.texts().minutes(waiting));
    }

    private ItemStack item(Head shown) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        Player online = shown.online() == null ? null : Bukkit.getPlayer(shown.online());
        // the skin only of who is here: anybody else would be asked for from Mojang
        if (online != null) {
            meta.setPlayerProfile(online.getPlayerProfile());
        }
        meta.setDisplayNameComponent(upright(queue.texts().name(shown.waiting())));
        meta.setLoreComponents(queue.texts().lines(shown.waiting(), shown.minutes()).stream()
                .map(QueueInventory::upright)
                .toList());
        head.setItemMeta(meta);
        return head;
    }

    // everything the item shows. online null: not on this server
    private record Head(@Nullable UUID online, Waiting waiting, long minutes) {}
}
