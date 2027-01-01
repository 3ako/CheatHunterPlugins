package ch.zako.cheathunter.server.procedure;

import ch.zako.cheathunter.core.backend.message.CheckStatus;
import ch.zako.cheathunter.core.event.BasicPlayer;
import ch.zako.cheathunter.server.config.ProcedureSettings;
import ch.zako.cheathunter.server.platform.GameServer;
import jakarta.annotation.Nullable;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;

@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
class QuitPunisher {
    // a stop of this server or a ban by hand may follow the quit
    private static final int WAIT_SECONDS = 3;
    private static final int BAN_SECONDS = 5;
    static final String BANNED = "banned by hand";
    private static final Pattern BAN = Pattern.compile("/?(\\w+:)?(temp|ip)*ban(ip)?");

    GameServer server;
    ProcedureSettings settings;
    OutcomeCommands outcomeCommands;
    // by nick in lower case: why quit-commands must not run, null: they run
    Map<String, CompletableFuture<String>> excuses = new HashMap<>();
    Set<String> bannedByHand = new HashSet<>();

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

    // by a moderator or the console: a second ban would replace theirs
    void commandUsed(String line) {
        String[] words = line.toLowerCase(Locale.ROOT).split(" ");
        if (!words[0].contains("ban")) {
            return;
        }
        for (String word : words) {
            CompletableFuture<String> excuse = excuses.get(word);
            if (excuse != null) {
                excuse.complete(BANNED);
            }
        }
        // the first argument only: a nick may also stand in the reason of somebody else's ban
        if (BAN.matcher(words[0]).matches()) {
            Stream.of(words)
                    .skip(1)
                    .filter(word -> !word.isEmpty() && !word.startsWith("-"))
                    .findFirst()
                    .ifPresent(nick -> {
                        bannedByHand.add(nick);
                        server.later(BAN_SECONDS, () -> bannedByHand.remove(nick));
                    });
        }
    }

    // once for every ban
    boolean takeBanByHand(String nick) {
        return bannedByHand.remove(nick.toLowerCase(Locale.ROOT));
    }

    CompletableFuture<String> excuse(String nick) {
        return excuses.getOrDefault(nick.toLowerCase(Locale.ROOT), CompletableFuture.completedFuture(null));
    }

    // status null: the site does not answer
    @Nullable String doubt(@Nullable CheckStatus status) {
        if (!settings.quitCommandsBehindProxy()) {
            return null;
        }
        if (status == null) {
            return "the site does not answer";
        }
        return status.pcRecentlyChecked() || status.cancelled() ? "the check was already over" : null;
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
        server.banned(check.player())
                .whenCompleteAsync(
                        (banned, error) -> {
                            if (error == null) {
                                finish(check, banned ? BANNED : null);
                            } else {
                                server.retry(() -> punish(check, null));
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
