package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.api.Release;
import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class QuitPunisher {
    // a stop of this server or a ban by hand may follow the quit
    private static final int WAIT_SECONDS = 3;
    static final String BANNED = "banned by hand";

    GameServer server;
    ProcedureSettings settings;
    OutcomeCommands outcomeCommands;
    // by nick in lower case: why quit-commands must not run, null: they run
    Map<String, CompletableFuture<String>> excuses = new HashMap<>();

    void quit(String player) {
        if (!settings.quitCommandsBehindProxy()) {
            return;
        }
        String nick = player.toLowerCase(Locale.ROOT);
        CompletableFuture<String> excuse = new CompletableFuture<>();
        excuses.put(nick, excuse);
        server.later(WAIT_SECONDS, () -> {
            excuses.remove(nick, excuse);
            excuse.complete(null);
        });
    }

    CompletableFuture<String> excuse(String nick) {
        return excuses.getOrDefault(nick.toLowerCase(Locale.ROOT), CompletableFuture.completedFuture(null));
    }

    // status null: the site does not answer
    @Nullable String over(Checked check, @Nullable CheckStatus status) {
        if (status == null) {
            return null;
        }
        boolean over = status.pcRecentlyChecked()
                || status.cancelled()
                || status.uploaded() && check.release() == Release.AFTER_UPLOAD;
        return over ? "the check was already over" : null;
    }

    boolean canPunish(Checked check) {
        return settings.quitCommands().isEmpty() || CommandNick.safe(check.nick());
    }

    // excuse: why quit-commands must not run
    void punish(Checked check, @Nullable String excuse) {
        if (excuse != null || settings.quitCommands().isEmpty()) {
            finish(check, excuse == null ? "none are set" : excuse);
            return;
        }
        punishUnlessBanned(check, true);
    }

    private void punishUnlessBanned(Checked check, boolean firstTry) {
        server.banned(check.player())
                .whenCompleteAsync(
                        (banned, error) -> {
                            if (error == null) {
                                finish(check, banned ? BANNED : null);
                            } else {
                                server.retry(
                                        firstTry,
                                        check.nick() + " quit during the check, the ban is not known yet",
                                        error,
                                        () -> punishUnlessBanned(check, false));
                            }
                        },
                        server::run);
    }

    private void finish(Checked check, @Nullable String excuse) {
        String nick = check.nick();
        BasicPlayer moderator = check.moderator();
        log(nick, excuse == null ? "run, checked by " + moderator.nick() : "skipped, " + excuse);
        if (excuse == null) {
            outcomeCommands.run(check.id(), nick, moderator, settings.quitCommands());
        }
    }

    void stop(Predicate<String> stillChecked) {
        excuses.forEach((nick, excuse) -> {
            // the site has not answered yet: nobody else would log it
            if (stillChecked.test(nick)) {
                log(nick, "skipped, the plugin stops");
            }
            excuse.complete("the plugin stops");
        });
        excuses.clear();
    }

    private void log(String nick, String commands) {
        server.logger().info("{} quit during the check, quit-commands: {}", nick, commands);
    }
}
