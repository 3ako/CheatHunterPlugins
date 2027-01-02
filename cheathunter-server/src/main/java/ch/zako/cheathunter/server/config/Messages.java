package ch.zako.cheathunter.server.config;

import ch.zako.cheathunter.core.backend.BackendApi;
import ch.zako.cheathunter.core.config.PluginVersion;
import ch.zako.cheathunter.core.config.YamlFiles;
import jakarta.annotation.Nullable;
import java.io.IOException;
import java.nio.file.Path;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.spongepowered.configurate.objectmapping.ConfigSerializable;
import org.spongepowered.configurate.serialize.ScalarSerializer;
import org.spongepowered.configurate.serialize.TypeSerializer;

@ConfigSerializable
public record Messages(
        Component onlyPlayer,
        Help help,
        QueueMessages queue,
        LogMessages log,
        Component playerNotFound,
        Component playerExempt,
        Component unavailable,
        Component refused,
        Component recentlyChecked,
        Component earlierCheck,
        Component checkAgain,
        Component durationMinutes,
        Component durationHours,
        Component notLinked,
        Component keyRights,
        Component created,
        Component alreadyRunning,
        Component alreadyConnected,
        Component playerCode,
        Component playerCall,
        Component link,
        Component linked,
        Component forbidden,
        Component loginCode,
        Component reloaded,
        Component reloadFailed,
        Component reloadBusy,
        Component unsupportedVersion,
        Component updateAvailable,
        Component automaticCheck,
        Component checkPage,
        Component release,
        Component released,
        Component foreignCheck,
        Component notChecked,
        Component confessed,
        Component confessOff,
        Component unsafeNick,
        Component playerLeft,
        Component playerQuit,
        Component playerKicked,
        Component playerBack,
        Component notTaken,
        Component commandFailed,
        Component timer,
        Component timerModerator,
        Component timerPaused,
        Component timerExpired,
        Component timerClientStarted,
        Component timerClientAway,
        Component noTimer,
        Component playerReleased,
        Component pcRecentlyChecked,
        Component returnTitle,
        Component returnSubtitle,
        Component commandBlocked,
        Component checkChat,
        Component title,
        Component subtitle,
        Component dialogTitle,
        Component dialogText,
        Component dialogCopy,
        Component dialogDownload,
        Component dialogChat,
        Component dialogCall,
        Component confirmTitle,
        Component confirmText,
        Component confirmYes,
        Component confirmBack,
        Component confessTitle,
        Component confessText,
        Component confessYes,
        Component callSent,
        Component callEarly,
        Component moderatorCalled,
        Component moderatorNeeded,
        Component moderatorTake,
        Component moderatorTook,
        Component moderatorNotCalled,
        Component moderatorMissed) {
    private static final ScalarSerializer<Component> TEXT = TypeSerializer.of(
            Component.class,
            (text, supported) -> MiniMessage.miniMessage().serialize(text),
            value -> MiniMessage.miniMessage().deserialize(value.toString()));

    public static Messages load(Path directory, String language) throws IOException {
        YamlFiles.extract(directory, "lang/ru.yml");
        YamlFiles.extract(directory, "lang/en.yml");
        return YamlFiles.read(directory, "lang/" + language + ".yml", TEXT).require(Messages.class);
    }

    public static Component formatted(String text) {
        return MiniMessage.miniMessage().deserialize(text);
    }

    public static Component copyable(String text) {
        return Component.text(text).clickEvent(ClickEvent.copyToClipboard(text));
    }

    // a name from outside: no color codes and nothing invisible
    public static Component plain(String name) {
        return Component.text(name.replaceAll("[§\\p{C}]", ""));
    }

    public Component foreignCheck(String nick, String moderator) {
        return fill(forPlayer(foreignCheck, nick), "moderator", plain(moderator));
    }

    // null: the player is taken. other: the moderator who already has the player
    @Nullable public Component claimAnswer(String nick, @Nullable String other, @Nullable Throwable error) {
        if (other != null) {
            return foreignCheck(nick, other);
        }
        if (error == null) {
            return null;
        }
        BackendApi.RefusedException refusal = BackendApi.refusal(error);
        return refusal != null && "check_not_waiting".equals(refusal.code())
                ? forPlayer(moderatorNotCalled, nick)
                : unavailable;
    }

    public static Component forPlayer(Component message, String nick) {
        return fill(message, "player", plain(nick));
    }

    public Component duration(int minutes) {
        Component text = minutes < 60 ? durationMinutes : fill(durationHours, "hours", Component.text(minutes / 60));
        return fill(text, "minutes", Component.text(minutes % 60));
    }

    public Component page(String url) {
        return fill(checkPage, "page", Component.text(url)).clickEvent(ClickEvent.openUrl(url));
    }

    public Component earlierPage(String url) {
        return earlierCheck.clickEvent(ClickEvent.openUrl(url));
    }

    public Component updateAvailable(String version) {
        Component text = fill(updateAvailable, "version", Component.text(version));
        return fill(text, "current", Component.text(PluginVersion.CURRENT));
    }

    public static Component fill(Component message, String placeholder, Component value) {
        return message.replaceText(
                text -> text.matchLiteral("<" + placeholder + ">").replacement(value));
    }
}
