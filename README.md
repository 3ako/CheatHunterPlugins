<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/img/logo-dark.svg">
  <img src="docs/img/logo-light.svg" alt="CheatHunter" width="360">
</picture>

Check players for cheats right from your server

![Paper 1.16.5+](https://img.shields.io/badge/Paper-1.16.5+-2f6feb) ![Velocity 3.4+](https://img.shields.io/badge/Velocity-3.4+-1f9ede) ![Java 17+](https://img.shields.io/badge/Java-17+-e76f00)

[Site](https://cheathunter.ru) · [Data](docs/data.md) · [API](docs/api.md) · [Security](docs/security.md)

</div>

A moderator types `/cheathunter <nick>` or `/ch <nick>`. The player freezes in place and gets a code with a link to the checking program.

## Install the plugin

Copy the jar to `plugins/`, start the server, write your key to `plugins/CheatHunter/config.yml` and type `cheathunter reload` in the console. On Velocity the command is `chvelocity reload`.

| | Where to install | Where to put the key |
|---|---|---|
| **One server** | Paper | Paper, with `mode: standalone` |
| **Network with Velocity** | Velocity and every Paper server | only Velocity |

A network with Velocity must have player information forwarding turned on. With `mode: proxy` on a server without it the plugin writes a warning and does not connect. `mode: proxy` needs CheatHunter on the proxy itself: without it checks do not work, so set `mode: standalone` on the game servers then.

> [!WARNING]
> The key gives access to CheatHunter in the name of your server. Do not publish `config.yml`.

The plugin looks for a new version once an hour and tells the console and, on Paper, those with `cheathunter.update`. It downloads nothing. To turn this off, set `check-updates: false`. Update the plugins on the proxy and on the game servers together, the game servers first: a version that the site no longer supports cannot start new checks.

## Commands

`/ch` is the same command as `/cheathunter`. Change the names in `commands`.

| Command | What it does | Permission |
|---|---|---|
| `/cheathunter <nick>` | start or end a check | `cheathunter.check` |
| `/cheathunter again <nick>` | start a check even if the player was checked a short time ago; a player on a check of another moderator is refused | `cheathunter.check` |
| `/cheathunter confess <nick>` | the player confessed, so run your punishment commands | `cheathunter.check` |
| `/cheathunter pause <nick>` | pause or resume the timer | `cheathunter.check` |
| `/cheathunter time <nick> +5` | add or take away minutes | `cheathunter.check` |
| `/cheathunter take <nick>` | handle a player who waits for a moderator | `cheathunter.check` |
| `/cheathunter queue` | open the menu of players who wait for a moderator | `cheathunter.check` |
| `/cheathunter log <nick>` | show the last 10 checks of a player or by a moderator | `cheathunter.check` and `cheathunter.log` |
| `/cantdownload` | only for a player who still has to start CheatHunter, `call-delay-seconds` after the start: call a moderator. The check goes on, the code still works | none, only during a check |
| `/cheathunter link` | link the account of a moderator | `cheathunter.check` and `cheathunter.link` |
| `/cheathunter login` | get a code to sign in to the panel | `cheathunter.check` |
| `/cheathunter reload` | reload the config, also from the console | `cheathunter.check` and `cheathunter.reload` |
| `/chvelocity reload` | reload the config on the proxy | `cheathunter.reload` |

A config with an error is not applied: the old one stays in use and the console shows the reason. Paper does not reload while a check is running.

If your own plugin runs the checks through the [API](docs/api.md), turn on `api-only`: only `link`, `login` and `reload` remain.

The check log (who checked whom, when, on which server and how it ended) stays with you, in `plugins/CheatHunter/checks.csv` or in your MySQL. Choose which in `check-log`. `/cheathunter log <nick>` searches it from the game. The plugin does not send it to CheatHunter.

CheatHunter remembers which players are held, so a restart or a change of the server in the network does not free them. On the next server the timer goes on from the start of the check, with at least 2 minutes the first time; time added or paused by a moderator stays on the old server. Quitting the game ends the check and runs `quit-commands`. With a text in `confess-button` the dialog has a button to confess: after a confirmation it runs `confess-commands` and ends the check. Whatever ends the connection of a held player counts as quitting: a lost connection, a timeout, an error and any kick, also by a moderator, also when the files are already in and when the site does not answer. Only a ban of this player does not: 3 seconds after a kick the plugin looks whether the player is banned and does not punish again. A check that is over, cancelled or not started yet is not punished. A stop or a crash of the server is not quitting, and neither is that of the proxy, unless `quit-commands-behind-proxy` is on. On a network a kick from a server that does not hold the player, such as a lobby, is quitting if the proxy has nowhere else to send them. A lobby that stops is told from a kick by its standard text "Server closed", so keep it: with another text its stop counts as quitting. A proxy that hangs is: the game server then kicks its players for a timeout. A plugin that kicks everybody long before a stop looks like a kick, so release the players first.

A player who is already banned, by the server itself or by LiteBans, is not punished again: `timeout-commands` and `quit-commands` do not run. The plugin looks at the bans themselves and not at the commands: the ban list of the server, its list of banned IPs and LiteBans on this server. It does not see the bans of other plugins that keep their own list. A nick that is not safe to put into a command is not punished by itself: the check stays open, and the moderators are told to punish by hand.

If the connection to the running program breaks off, the bar at the top turns yellow and says so until the program is back. A player who cannot download the program, whose program broke off or whose time is up waits for a moderator. Moderators see how many wait in the bar at the top. In the `queue` menu, left click takes the player and brings you to them, on another server of the network too, right click gives the link to the check, and the drop key releases the player.

On a network, install the plugin on the proxy too: without it a change of the server ends the check like quitting the game, and `quit-commands` do not run. To run them there too, turn on `quit-commands-behind-proxy`: a move to a lobby is then punished as well. They run after 3 seconds, and not at all if the server or the plugin stops within them. Without the plugin on the proxy a crash or a restart of the proxy looks like a quit, so every checked player is punished then: release them before a restart.

The freeze, teleport, timer, punishments and command name are set in [`config.yml`](cheathunter-paper/src/main/resources/config.yml). With `check-chat: true`, the default, the chat messages of a checked player go only to the moderators on that server, past its mutes and chat limits.

## Permissions

| Permission | What it allows |
|---|---|
| `cheathunter.check` | use the check command, run checks and get check notifications |
| `cheathunter.log` | search the check log |
| `cheathunter.link` | link an account |
| `cheathunter.reload` | reload the config, on Paper and on Velocity |
| `cheathunter.update` | see a message about a new plugin version on join, on Paper |
| `cheathunter.exempt` | cannot be put on a check, on Paper. Nobody has it by default, operators neither |

On Paper operators have all of these except `cheathunter.exempt` by default. The check command itself needs `cheathunter.check`, so give `cheathunter.log`, `cheathunter.link` and `cheathunter.reload` together with it. The console needs no permissions. On Velocity, give `cheathunter.reload` with your permission plugin.

`cheathunter.exempt` stops the check command, `again` and the automatic checks of other plugins on this server. A check that is already running goes on and is released as usual, also if another server of the network has started it: give the permission on every server. A wildcard such as `*` in a permission plugin gives it too. A plugin that runs a check itself has to look at the permission on its own.

The settings on the site can turn on the removal of moderators who have no permission. A linked moderator without `cheathunter.check` then leaves the team when they join a server with the plugin or type the check command, so give the permission on every such server. Moderators who no longer join the game and other roles, for example admins, stay.

## Use the API in your plugin

Gradle:

```kotlin
repositories {
    mavenCentral()
}

dependencies {
    compileOnly("io.github.3ako:cheathunter-api:0.2.1")
}
```

Maven:

```xml
<dependency>
    <groupId>io.github.3ako</groupId>
    <artifactId>cheathunter-api</artifactId>
    <version>0.2.1</version>
    <scope>provided</scope>
</dependency>
```

Do not put the API into your jar: the CheatHunter plugin already contains it. [docs/api.md](docs/api.md) shows how to load your plugin after CheatHunter and start a check.

## What CheatHunter sees

| Gets | Does not get | Cannot |
|---|---|---|
| nicks and UUIDs of the checked player and the moderator | chat, commands, inventory, coordinates | run commands or ban |
| when the checked player joins and leaves, and on which server | IP addresses of players in plain form | read files of the server |
| a hash of the checked player's IP, from which [an IPv4 address can be found](docs/data.md#events-about-watched-players) | the list of players | update the plugin |

HTTPS only. Full list: [docs/data.md](docs/data.md).

## Change the plugin

[CONTRIBUTING.md](CONTRIBUTING.md) shows how to build it, [docs/architecture.md](docs/architecture.md) how it works inside.

## License

[MIT](LICENSE). The licenses of the libraries in the Paper jar are in [THIRD-PARTY-LICENSES](THIRD-PARTY-LICENSES).
