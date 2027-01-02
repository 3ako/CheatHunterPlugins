# Data exchange with CheatHunter

What the plugin sends from your server, and what the backend (the server of CheatHunter) can make it do.

## What goes to the backend

Every connection uses HTTPS or WSS and goes to the address in `url`. The server key goes in the `Authorization` header, and the plugin does not write it to the log.

### The permanent connection

When a key is set, the plugin keeps a WebSocket connection to the backend. It is the plugin on Velocity, or on Paper with `standalone`. To connect, it sends the key, a random identifier `X-Proxy-Id` that is new after each start, and the standard headers of the Java HTTP client. Every 5 seconds it sends an empty ping.

### Requests about checks and moderators

| When | Fields |
|---|---|
| a check starts | `playerNick` and `playerUuid` of the player, `moderatorId` (UUID of the moderator; an automatic check does not have this field), `again` = `true` if the moderator starts it with `again`, `hold` = `true` if this plugin freezes the player |
| while a check has no verdict, at most once in 10 seconds, or once a minute after CheatHunter has sent its data | `checkId`, to learn the state of the check and its verdict |
| the player is released | `checkId`, to cancel an unfinished check and close CheatHunter on the player's computer |
| the plugin stops holding the player | `checkId`, `reason` (`released`, `uploaded`, `timed_out`, `confessed`, `no_moderator`, `left` or `pc_recently_checked`) |
| a held player waits for a moderator | `checkId`, `reason` (`cant_download`, `broke_off` or `timed_out`) |
| a moderator takes a waiting player, and every 2 minutes while they are on a server with the plugin | `checkId`, `moderatorId`, `moderatorName` |
| the moderator could not get to the player | `checkId`, `moderatorId` |
| a held player joins, leaves or changes the server | `checkId`, `server` (its name; not sent when the player has left) |
| `link` | `id` (UUID of the moderator), `name` (their nick), `role` = `moderator` |
| `login` | `id` (UUID of the moderator) |
| the plugin starts, and once an hour, unless `check-updates` is `false` | `version` (of the plugin) |
| a moderator does not have the permission `cheathunter.check` | `id` (UUID of the moderator), to remove them from the team |

Each request also has the language in `Accept-Language` and the version of the plugin in `X-Plugin-Version`. The backend can refuse a new check from a version it no longer supports, also with `check-updates: false`. Behind a proxy it is the version of the plugin on the proxy.

### Removal of moderators without the permission

Every 5 minutes the plugin asks for the UUIDs of the moderators of the team and sends no data in that request. While the removal is turned off on the site, the answer is empty.

The plugin checks the permission 5 seconds after a player joins and when a player types the check command. It sends a removal request only if the player is in the list. The backend checks the same again and removes only the moderator role. The plugin sends no requests about other players.

### Events about watched players

The backend sends a nick, and while that nick is watched, the plugin sends these events:

| Event | When | Fields |
|---|---|---|
| `player.online` | the player is online, has joined or has changed the server | `type`, `checkId`, `server`, `ipHash` |
| `player.offline` | the player has left | `type`, `checkId` |
| `burst.started`, `burst.finished` | the plugin starts and ends sending data to the player | `type`, `checkId` |

`server` is the name of the server in Velocity. With `standalone` the plugin does not send this field.

`ipHash` is HMAC-SHA256 of the player's IP address with a salt that the backend sent. For IPv4 the plugin takes the whole address, and for IPv6 the first 8 bytes. It adds a mark to the hash that says whether the address is IPv4 or IPv6, and whether it is local or shared (NAT). The address itself is not sent, but this is not anonymization: the backend knows the salt, and there are few enough IPv4 addresses to try them all.

### What the player gets

During a check the plugin sends the checked player short portions of random bytes on the channel `cheathunter:bind`. They carry no data about the player or the server.

### What the plugin does inside a network without CheatHunter on the proxy

With `standalone` behind a proxy the plugin uses the channel `BungeeCord`: it asks the proxy for the name of its own server and moves a moderator to the server of a player they took. This name goes to the backend as `server`. The name from `check-log` does not.

### What the plugin watches with CheatHunter on the proxy

With `mode: proxy` the plugin adds the handler `cheathunter-quit` to the connections on a Paper server. It only watches how a connection ended, to tell an error on this server from a change of the server. The address of a player stays in memory while they are connected.

### What the plugin does not send

The plugins have no code that sends any of these to the backend:

- chat, commands that players type, inventory, coordinates and data about the world;
- IP addresses in plain form and the list of players;
- files and settings of the server, and the check log;
- usage statistics.

With `check-chat: true`, the default, the plugin shows the chat messages of a checked player to the moderators on that game server and writes them to its console. They do not leave the server.

Nicks and addresses of players whom the backend does not watch go nowhere. The exceptions are the requests about checks and moderators in the table above. Like any remote server, the backend sees the IP address that the connection comes from, or the address of your proxy.

## What the backend can make the server do

The plugin accepts only four messages over the WebSocket. It writes any other message to the log and drops it.

| Message | Action |
|---|---|
| `watch` | watch a nick and send the events from the table above about it. Once a player with this nick is found, only that player is watched |
| `unwatch` | stop watching |
| `burst` | send random data to a watched player |
| `checks` | the full list of held checks: hold the listed players, release those who are gone from it. `clientAway` tells that CheatHunter broke off and may still come back: only the bar changes |

The code limits a `burst` to 120 intervals, each from 100 to 5000 ms long and with at most 64 KiB, so one burst is at most 7.5 MiB. A player gets one burst at a time: a new one replaces it. The plugin watches at most 1000 nicks, a nick has at most 64 characters and a salt at most 256. An incoming message larger than 256 KiB breaks the connection. The plugin drops an answer to a request if it is larger than 16 KiB or does not arrive in full in 10 seconds.

The plugin does not check that your moderator is really checking the nick from `watch`. You trust the backend with this. The same goes for `checks`: a listed player is frozen, unless `procedure.enabled` is `false` or `api-only` is `true`. The list can also end a check. It does not run commands itself, but holding a player starts your timer, and when that is over, or the player quits, your `timeout-commands` or `quit-commands` run.

The list survives a restart of the game server and a change of the server in the network. Without a connection the plugin keeps the last list, stops the timers and punishes nobody for the time. Quitting the game is still punished. The end of a hold is sent again until the backend takes it. A release from the queue for a player of another server is sent once: if the backend does not take it, the player stays held and in the queue. Moderators can still release players. If the backend refuses the server key, the plugin releases everybody.

The answers of the backend also have these effects:

- Moderators see the held players who wait for a moderator: the nick, the server, the reason, since when, who took them and the link to the check. A moderator who took a player is teleported to them once, when they join the server of the player.
- The moderator and the player see the code of the check.
- The moderator sees a link to the page of the check.
- The moderator sees the text of a refusal as plain text.
- The moderator sees how long ago the player was checked, with a link to the page of that check.
- An answer that this computer was checked a short time ago releases the player.
- The moderator gets a clickable link to link their account, or a code to sign in. On a network the proxy shows them itself and does not give them to the game server.
- A `burst` message or an answer without a code means that the player has started the program, so the timer stops.
- A message that the data has been sent releases the player, if the plugin that started the check asked for that.
- CheatHunter passes the verdict to the other plugins of the server and does nothing else with it.

The protocol has no messages that run console commands, ban, kick, read files or update the plugin. The only teleport it causes is the one of a moderator above.

### Requests from game servers to Velocity

When a player joins, a game server that runs the procedure asks the proxy for the held checks of this player, and from then on it holds the player. The proxy tells the server that held the player before to stop its timer. A server that does not ask, such as a lobby without the plugin, holds nobody: for the last server the player has simply left. When the player quits the network, the proxy tells the server that held them, and that server ends the check. The proxy remembers the quit until then, but not after its own restart: the player is then held again on the return.

The proxy accepts from a game server only the requests from the table above. A request that names a player or a moderator must name the player whose connection it came through. For an automatic check that is the checked player. A request for the state of a check or for its cancellation has only `checkId`, a request that ends the hold or calls a moderator also has `reason`, and the backend refuses a check of another project. The proxy refuses these requests, except the one for the state, for a check that another game server has started or holds. A moderator may still release a player who waits in the queue from any server.

A new check is accepted only for a player who is on the game server that asks. Fields and reasons that are not in the table are refused, and the proxy puts in the nicks itself. To the question whether another server holds a check the proxy answers only about the check that is named.

The proxy sends every server that runs the procedure the list of who waits for a moderator, without the codes. It is only to show. A game server can also ask to move the player whose connection it came through to another server of the network.

A game server can add only the role `moderator`. In a removal request the proxy puts in the UUID itself. The proxy does not forward or run messages that clients send on the channel `cheathunter:proxy`, even without a server key. The game server checks the permissions of the moderator, and the proxy trusts it. The proxy passes at most 300 requests a minute from one game server to the backend and answers the rest with the status 429.

## Outbound proxy

The section `outbound-proxy` sends all connections to CheatHunter through an HTTP CONNECT or SOCKS5 proxy. The backend then sees the address of the proxy and not the address of your server.

```yaml
outbound-proxy:
  type: socks5
  host: "<proxy address>"
  port: 1080
  username: "<login>"
  password: "<password>"
```

If the proxy does not work, the plugin does not connect directly, and CheatHunter stays unavailable. If the section is incomplete or has a mistake, the plugin does not start.

TLS is set up with the backend, so the proxy sees the destination address but not the key and not the content. The login and the password of the proxy itself go to it without encryption.

For the proxy to work, the plugin opens a service port on `127.0.0.1` (loopback) only. This port leads only to the backend.
