# Security of the CheatHunter plugins

The plugin runs on someone else's server, sees its players and keeps the key to CheatHunter. These rules are mandatory and based on OWASP ASVS 5.0.

## 1. Review of every change

Every PR goes through two mandatory reviews before it leaves the draft state:

1. a security review of the diff of the branch;
2. a check against OWASP ASVS level L2, for the chapters that the change touches: communication, input validation, permissions, data protection, logs.

The result of both goes to the section "Security" of the PR description. Write the findings and what was done with them, or "no findings" with a list of what was checked. A PR without this section is not merged.

The PR is public. Report a vulnerability that released versions still have to the owner privately (section 7), and do not describe it in the PR before the fix is released.

**Assess the risk before you write code.** A new feature, protocol message or external address starts with five lines in the issue: what data it touches (a class from section 2), where the data comes from, where it goes, who sees it, and what happens if it leaks, is forged or fails.

**Sensitive areas** are merged only after a clear "yes" from the owner, even when the review has no findings:

- the connection to the backend, the certificate check, the outbound proxy (`backend/`, `outbound/`);
- the server key, how it is read and stored (`config/`);
- a new message from the backend, or a new action of the plugin on its message;
- new data that leaves the server, and a new external address;
- the channel between Paper and Velocity, and the permissions for commands;
- the build, CI and new dependencies.

## 2. Classes of data

| Class | What it is | Rule |
|---|---|---|
| Secrets | the server key, the login and the password of the outbound proxy and of MySQL | only in `config.yml`; never in logs, errors, commits, chat or command output |
| Personal | IP, nick and UUID of a player and a moderator | only what `docs/data.md` lists goes to the backend |

- **Never send an IP in plain form and never write it to the log.** Only `HMAC(salt, IP)` leaves the server. This is not anonymization: the backend knows the salt.
- Logs stay on the server of the owner. A nick is allowed in them. An IP and secrets are not.

## 3. Connection to the backend

- Use only HTTPS and WSS, with a certificate check. With an address of another scheme the plugin refuses to start. There is no setting that turns the certificate check off, and there will not be one.
- If a proxy is set but does not work, there is no connection. The plugin does not go around the proxy.
- For the plugin, the backend is a remote party and not the master of the server. It cannot send a console command, ban, read a file, load code or update the plugin, and we do not add such messages to the protocol. It can hold a player, and your own timer and commands then apply to that player.
- Every request has a timeout. The server keeps working when the backend is unavailable.

## 4. Incoming data

- Check everything that comes from outside: from the backend, from a player's client and, for Velocity, from a game server. The type must be known, and the size and the numbers must be in range. Drop what does not fit and write a line to the log. Garbage from a player's client is dropped without a line, because it would flood the log.
- Permissions are checked on the server for every action. Velocity accepts a request only in the name of the player whose connection it came through, and does not run messages that clients send on the service channel. It lets a game server start checks only on its own players and end only its own checks, and never gives it a link or a code meant for a moderator.
- On Paper behind Velocity, held checks and a refusal of the key count only for the player whose connection brought them: a proxy without the plugin would let clients write to this channel. A server that is not behind a proxy does not open it. Word that a player has quit counts only if this server itself was checking that player. The list of who waits for a moderator is only shown, and every action on it is checked by the backend or by the server that holds the player. After you remove the plugin from the proxy, restart the Paper servers.
- Show text from outside as plain text and do not parse markup in it. Remove control characters before it goes to the log.
- Do not load or run code from the network.

## 5. Open code

- This repository is public. What must never get into it is listed in [AGENTS.md](../AGENTS.md#this-repository-is-public).
- Never publish how cheats are detected, thresholds, names of rules or the internals of the backend. This covers code, comments, tests, commits, issues and PRs.
- Do not hide what the plugin does. `README.md` and `docs/data.md` describe everything that it does on the server and sends from it. There is no obfuscation and there are no hidden features.

## 6. Secrets and the repository

- If a key has leaked or could have leaked (to a log, a commit or a chat), replace it at once, without discussion.
- Do not print secrets, and do not put them in command arguments or URLs.
- Tests create their own keys and certificates. Real ones never go to the repository.
- `master` changes only through a PR, without force-push.
- Pin third-party GitHub Actions by the SHA of a commit. `GITHUB_TOKEN` has the permission `contents: read`, and more only in the step that needs it. `pull_request_target` with a checkout of someone else's code is forbidden.

## 7. Vulnerabilities

- Report a vulnerability to the address in <https://cheathunter.ru/.well-known/security.txt>. We answer within 3 days.
- Time to fix: critical (a leak of a key or data, code execution) in one day, high in 7 days, medium in 30 days, low as planned.
- In an incident, close the hole, replace the affected keys, find out what leaked and whose it was, warn the server owners, and add a rule or a test that prevents a repeat.
