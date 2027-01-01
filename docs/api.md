# Start checks and read verdicts from your plugin

For developers of Paper and Velocity plugins. The server needs the CheatHunter plugin with a server key, see [README](../README.md).

## Add the dependency

Run `./gradlew build` and take the jar from `cheathunter-api/build/libs/`. Add it as `compileOnly`, because the CheatHunter plugin already contains these classes:

```kotlin
dependencies {
    compileOnly(files("libs/cheathunter-api-0.2.1.jar"))
}
```

Load CheatHunter before your plugin. On Paper, in `plugin.yml`:

```yaml
depend: [CheatHunter]
```

On Velocity:

```java
@Plugin(id = "myplugin", dependencies = @Dependency(id = "cheathunter"))
```

## Get the API

```java
CheatHunterApi api = CheatHunterProvider.get();
```

`get()` throws `IllegalStateException` when CheatHunter has not started yet or has already stopped. On Paper the same object is in `Bukkit.getServicesManager()`.

`api.player(uuid)` and `api.player(nick)` return a `PlatformPlayer`, or nothing when the player is not on this server or proxy.

## Check a player automatically

An anticheat can start a check without a moderator:

```java
void check(Player suspect) {
    PlatformPlayer player = api.player(suspect.getUniqueId()).orElseThrow();
    api.startCheck(player, Release.AFTER_UPLOAD)
            .thenCompose(StartedCheck::verdict)
            .thenAccept(verdict -> getLogger().info(player.nick() + ": " + verdict))
            .exceptionally(error -> {
                if (error.getCause() instanceof RecentlyCheckedException recent) {
                    getLogger().info(player.nick() + " was checked " + recent.minutesAgo() + " min ago: "
                            + recent.earlierUrl());
                } else {
                    getLogger().warning("No check of " + player.nick() + ": " + error.getMessage());
                }
                return null;
            });
}
```

[A player checked a short time ago](#a-player-checked-a-short-time-ago) explains `RecentlyCheckedException`.

On Paper, CheatHunter runs this check like one that a moderator starts with the command, with the settings from `procedure` in `config.yml`. Any moderator can release the player, but players cannot release themselves. The check log, the site and the `<moderator>` placeholder show `CheatHunter` as the moderator.

`Release` says who lets the player go:

| Value | When the player is released |
|---|---|
| `BY_MODERATOR` | A moderator releases the player. After a restart of the server or a change of the server in the network, CheatHunter no longer knows this and releases the player like with `AFTER_UPLOAD`. |
| `AFTER_UPLOAD` | CheatHunter releases the player when the program has sent its data, before the verdict. If the data never comes, a moderator has to release the player. |

If the player is already being checked, the future fails with `IllegalStateException` and no second check starts. It fails the same way for a player with the permission `cheathunter.exempt`.

`Release` has no effect on Velocity and with `api-only: true`. There CheatHunter only registers the check and does not look at `cheathunter.exempt`.

## Check a player for a moderator

For a check command or a menu of your own, pass the moderator:

```java
void check(Player suspect, Player moderator) {
    api.startCheck(
                    api.player(suspect.getUniqueId()).orElseThrow(),
                    api.player(moderator.getUniqueId()).orElseThrow())
            .thenAccept(check -> Bukkit.getScheduler().runTask(this, () -> showCode(suspect, check.code())));
}
```

This only registers the check and returns its code. Your plugin does the freeze, the timer, the messages and the permission check. The moderator must have linked a CheatHunter account with `/cheathunter link`.

The future can complete outside the main thread, so the example goes back through the scheduler.

| `StartedCheck` | Value |
|---|---|
| `id()` | The id of the check. `CheckResultEvent` has the same id. |
| `code()` | The code that the player enters in the program, or `null` when the player has already connected with it. |
| `repeated()` | `true` when the player already had an open check and you got that one. |
| `url()` | The page of the check on the site. |
| `verdict()` | A future with the verdict. |

## Turn off the built-in procedure

If only your plugin runs checks, set `api-only: true` in `config.yml` on Paper. CheatHunter then does not run checks itself, and its command keeps only `link`, `login` and `reload`.

## A player checked a short time ago

The site can set a pause between checks. It works at two moments:

| When | What your plugin gets |
|---|---|
| Before the check: a player with this nick was checked a short time ago. | The future of `startCheck` fails, and the cause is `RecentlyCheckedException`. No check is created and nobody is held. |
| After the player starts the program: it is the same computer. | The verdict `PC_RECENTLY_CHECKED`, and `CheckEndEvent` with the reason `PC_RECENTLY_CHECKED`. CheatHunter releases the player and runs no timeout commands. |

`RecentlyCheckedException` has `nick()`, `minutesAgo()`, `minutesLeft()` until the next check of the same computer, and `earlierUrl()` with the page of the earlier check.

`earlierUrl()` is also in both events. It can be `null`, so be ready to use `url()` of the check:

```java
api.events().subscribe(CheckResultEvent.class, event -> {
    if (event.verdict() == CheckResultEvent.Verdict.PC_RECENTLY_CHECKED) {
        String page = event.earlierUrl() == null ? event.url() : event.earlierUrl();
        getLogger().info(event.player().nick() + " was not checked again, see " + page);
    }
});
```

A moderator can still start the check with `/cheathunter again <nick>`, for example when the player uses another computer now. The API has no such option.

## Read the verdict

| Verdict | Meaning |
|---|---|
| `CLEAN` | Nothing was found. |
| `REVIEW` | A person has to look at the check page. |
| `BANNED` | Something forbidden was found. |
| `NO_DATA` | The program sent no data, the check was cancelled, or there was no verdict for 3 hours. |
| `PC_RECENTLY_CHECKED` | This computer was checked a short time ago, so the check did not start. |

The analysis takes minutes, so the player may be offline when the verdict comes. `verdict()` is for one check that your plugin started, and `CheckResultEvent` is for all checks.

After a restart of the server, the verdicts of earlier checks are only on the site. Players that CheatHunter held stay held after the restart, and `CheckEndEvent` comes for them as usual. A Paper server behind Velocity gets verdicts only while at least one player is online, because it reaches the proxy through a player's connection.

## Listen to events

This listener stops a check of a player who is in a duel:

```java
Subscription duels = api.events().subscribe(CheckStartEvent.class, 10, event -> {
    if (inDuel(event.player().id())) {
        event.cancel();
    }
});
```

The number is the priority: higher runs earlier, the default is 0. Cancelling does not stop the other listeners. Call `unsubscribe()` when your plugin is disabled.

| Event | When it comes | Data besides `player()` |
|---|---|---|
| `CheckStartEvent` | Before a check is created, by the command or by `startCheck`. | `moderator()`, `cancel()`, `cancelled()` |
| `CheckEndEvent` | The check on the server is over. | `moderator()`, `reason()`, `earlierUrl()` |
| `CheckResultEvent` | The verdict is known. It comes once for each check. | `id()`, `moderator()`, `verdict()`, `url()`, `earlierUrl()` |
| `ConfessEvent` | The player confessed and the punishment commands have run. `CheckEndEvent` follows. | `moderator()` |
| `CheckQuitEvent` | The player left the server during the check. If the player quit the game or was kicked, `CheckEndEvent` with `LEFT` follows. | none |

`moderator()` is `null` for an automatic check. In `CheckEndEvent` of an automatic check it is the moderator who ended the check, or `null` when nobody did.

| `reason()` | What happened |
|---|---|
| `RELEASED` | The player was released. |
| `CONFESSED` | The player confessed. |
| `TIMED_OUT` | The player did not start the program in time, and the timeout commands ran. |
| `NO_MODERATOR` | The player asked for a moderator, and nobody came in time. |
| `LEFT` | The player quit the game or was kicked before the release. The quit commands run, unless the player is banned or the site says that the check was already over. With `quit-commands-behind-proxy` they run after the event, or are skipped. |
| `PC_RECENTLY_CHECKED` | This computer was checked a short time ago. The player is released. |

`CheckStartEvent` comes before the answer of CheatHunter, so a check can still fail to start after it. It also comes when a check of this player is already going on.

### Which events come where

| Event | Paper | Velocity |
|---|---|---|
| `CheckStartEvent`, `CheckResultEvent` | Every check that starts on this server, also with `api-only: true`. | Only checks that a plugin starts on the proxy. |
| `CheckEndEvent`, `ConfessEvent`, `CheckQuitEvent` | Only checks that CheatHunter runs itself, with `procedure.enabled: true`. | Never. |

CheatHunter runs a check itself when it starts with the command or with a `Release`. With a moderator in `startCheck`, your plugin runs the check and has to track its end and the exit of the player. CheatHunter does not look at `cheathunter.exempt` then.

## Threads

On Paper, call `startCheck` only from the main thread. Events and verdicts come on the main thread too, so do slow work elsewhere. On Velocity both can be on any thread.

An exception in a listener goes to the log and does not stop the check.

## Errors

| Error | How it comes | Reason |
|---|---|---|
| `IllegalArgumentException` | `startCheck` throws it | The player or the moderator is not online. |
| `IllegalStateException` | `startCheck` throws it | The call is not on the main thread of Paper. |
| `IllegalStateException` | The future fails with it | A listener cancelled the check, the player is already being checked or has `cheathunter.exempt`, CheatHunter has no server key, or it cannot reach the proxy. |
| `RecentlyCheckedException` as the cause | The future fails with it | A player with this nick was checked a short time ago. |
| Another exception | The future fails with it | CheatHunter refused the check or did not answer. The message has the reason. |
