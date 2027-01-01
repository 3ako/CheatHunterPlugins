# How the plugin is built

For those who change the code. What goes to the backend is in [data.md](data.md), the API for other plugins in [api.md](api.md).

## Modules

An arrow means "depends on". Every module also depends on `cheathunter-api`.

```mermaid
flowchart LR
    paper[cheathunter-paper] --> server[cheathunter-server] --> core[cheathunter-core]
    paper --> core
    velocity[cheathunter-velocity] --> core
```

| Module | What is in it |
|---|---|
| `cheathunter-api` | interfaces for other plugins and `CheatHunterProvider`, nothing else |
| `cheathunter-core` | the connection to the backend, shared by Paper and Velocity |
| `cheathunter-server` | the check on a game server: procedure, timers, commands, texts, settings and check log |
| `cheathunter-paper` | the Paper plugin: events, teleport, windows, boss bar and scheduler |
| `cheathunter-velocity` | the Velocity plugin: passes the checks and the queue on to the game servers |

`api`, `core` and `server` do not depend on Bukkit, Paper or Velocity. `server` reaches the game through the interfaces of its package `platform`, and `cheathunter-paper` implements them. In tests `FakeServer` and `FakePlayer` do.

## Who talks to the backend

With `mode: standalone` the Paper server connects itself: `SiteConnection` creates `CheatHunter` from `core`.

With `mode: proxy` only Velocity connects and has the key. A game server sends its requests over a plugin channel (`ProxyTransport`), and the proxy checks them before it passes them on (`PaperRequests`, `RequestHandler`).

`Transport` hides the difference: `BackendApi` and everything above it are the same in both modes.

## The life of a check

1. `CheckToggle` runs the command and asks the backend for a check.
2. `Procedure.start` freezes the player and shows the code.
3. The backend sends the list of held players over the permanent connection. `HoldSync` compares it with what this server knows: whom to hold, whom to let go, how far each check is.
4. The check ends in `CheckEnding`: the player is let go, the backend, other plugins and the log are told.

The list of the backend is the truth. That is why a check survives a restart and a change of the server.

## Procedure

Paper and the commands reach a check only through `Procedure`. It has little logic of its own, it connects these parts:

| Class | Its job |
|---|---|
| `Checked`, `CheckedPlayers` | the state of a check and the list of checks here |
| `CheckStart` | starts a check |
| `HoldSync`, `HeldChecks` | the list of the backend |
| `CheckTimeouts` | the time is up |
| `Departures`, `QuitPunisher` | the player left: a quit, a kick or another server |
| `ModeratorCalls` | the player waits for a moderator, and one takes the player |
| `Confessions` | the player confessed |
| `CheckEnding` | every way a check ends |
| `ReleaseOutbox` | ended checks that the backend does not know about yet |
| `PlayerScreen`, `TimerBars`, `ReturnCountdowns` | what the player sees |

`Checked` is a record. A new state comes only from its named methods, for example `takenBy`, and is stored with `CheckedPlayers.update`.

## Queue

`ModeratorQueue` holds the players of the whole network who wait for a moderator. `ModeratorTrips` brings a moderator to the player, `QueueBar` shows the number, `PaperQueueMenu` is the menu. The bar changes on events and not on a timer. An open menu is also refreshed on a timer for the waiting times, but only the items that changed are built again.

## Threads

- On a game server the state of the checks belongs to the main thread. An answer of the backend comes on another thread and returns with `GameServer.run`.
- Slow work, such as the check log and LiteBans, goes to `Background`: a virtual thread on Java 21, one own thread before that.
- On Velocity events come on many threads, so `HoldRelay` guards its state and the classes it uses with one lock.

## Different versions of Paper

`cheathunter-paper` has more than one source folder:

| Folder | What is in it |
|---|---|
| `main` | the plugin, compiled against Paper 1.16.5 for Java 17 |
| `modern` | classes for Java 21 and new Paper, such as the dialog. In the jar they are in `META-INF/versions/21` |
| `server` | classes that use the Adventure and Netty of the server, so they are not relocated |
| `stubs` | classes of the server that its API lacks. Only to compile, not in the jar |
