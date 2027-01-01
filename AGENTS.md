# CheatHunterPlugins

Paper and Velocity plugins that start a check from the game and pass its events to CheatHunter. These are the rules for people and for any agent. `CLAUDE.md` only includes this file.

## This repository is public

Everyone reads it: code, comments, tests, branches, commits, issues, PRs, releases. Deleting does not take back what was pushed. So disclose nothing here:

- how cheats are detected, thresholds, names of rules, what a check looks for, how it can be avoided;
- how the backend, the site and the checking program work inside, links to their private repositories and PRs;
- addresses of our servers, keys, logs, configs of real servers;
- players, moderators, server owners, their nicks, checks and complaints, and which servers use the plugin;
- an open vulnerability before the fix is released, and plans that are not announced.

What the plugin itself does on a server and sends from it is not a secret: [docs/data.md](docs/data.md) tells it in full. Write what is sent, and leave out what the backend concludes from it.

Before each commit, PR and release read the whole diff and the text with this list in mind. In doubt, do not push: ask the owner.

## Read before a change

- [CONTRIBUTING.md](CONTRIBUTING.md): build, code style, branches, PRs, which document to update
- [docs/architecture.md](docs/architecture.md): modules, main classes, threads
- [docs/data.md](docs/data.md): what goes to the backend and back
- [docs/security.md](docs/security.md): security requirements

## Agents

- Do only your task. Report anything else you find in a separate line, to the owner and not here.
- Report the real output of the commands you ran.
- Do not push, merge or release without a direct request from the owner.
- No `Co-Authored-By` or "Generated with ..." lines in commits and PRs.
