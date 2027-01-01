package ch.zako.cheathunter.server.platform;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;

public record FakePlayer(
        UUID id, String nick, Set<String> permissions, List<Component> received, List<Component> countdowns)
        implements ServerPlayer {
    public FakePlayer(long id, String nick, String... permissions) {
        this(new UUID(0, id), nick, new HashSet<>(Set.of(permissions)), new ArrayList<>(), new ArrayList<>());
    }

    public static String plain(Component text) {
        String own = text instanceof TextComponent words ? words.content() : "";
        return own + text.children().stream().map(FakePlayer::plain).collect(Collectors.joining());
    }

    @Override
    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    @Override
    public void send(Component message) {
        received.add(message);
    }

    @Override
    public void title(Component title, Component subtitle) {}

    @Override
    public void countdownTitle(Component title, Component subtitle) {
        countdowns.add(title);
    }

    @Override
    public void clearTitle() {
        countdowns.clear();
    }

    @Override
    public void updateCommands() {}

    @Override
    public void leaveVehicleAndInventory() {}

    @Override
    public void teleport(ServerPlayer target) {
        received.add(Component.text("teleported to " + target.nick()));
    }

    @Override
    public String server() {
        return null;
    }

    @Override
    public InetSocketAddress address() {
        return null;
    }

    @Override
    public void sendJunk(byte[] junk) {}
}
