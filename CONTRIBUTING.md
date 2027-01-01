# Contribute a change

## Build

You need JDK 21. The formatter crashes on JDK 25.

```bash
./gradlew spotlessApply build
```

This formats the code, runs the tests and builds the jars for `plugins/`: `cheathunter-paper/build/libs/` and `cheathunter-velocity/build/libs/`.

How the modules and classes fit together is in [docs/architecture.md](docs/architecture.md).

## Code

- The bytecode is for Java 17. Data is a `record`, JSON goes through Gson, and Lombok writes constructors and getters.
- Dependencies come through the constructor. The only static entry point is `CheatHunterProvider`.
- Discuss a new library in an issue first.
- Logs are in English. Texts for players and moderators are in the `lang/` files, in every language.
- A message that the plugin does not understand, or a refusal, goes to the log. The server key and IP addresses never do.
- Write a comment only where the reader would miss a trap without it. One line, no Javadoc.
- Write a test for logic: branches, parsing, limits, the order of events.

## Pull request

- Everything here is public. Check the diff and the description against [the list of what we do not disclose](AGENTS.md#this-repository-is-public).
- Name the branch `feat/<short>` or `fix/<short>` and open the PR to `master`. One task is one PR, with up to about 1000 added lines.
- Write commits in English as Conventional Commits, for example `feat(paper): remind the code of a running check`.
- Put a refactoring or a rename in a separate PR.
- In the description, give the commands that you used to check the change, and their output.
- Update the documents in the same PR:
  - [README.md](README.md): installation, commands, permissions and settings
  - [docs/data.md](docs/data.md): what the plugin sends or accepts
  - [docs/api.md](docs/api.md): the API for other plugins
  - [docs/architecture.md](docs/architecture.md): modules, the main classes and threads

## Release the API

`cheathunter-api` goes to Maven Central as `io.github.3ako:cheathunter-api`. A published version cannot be changed or deleted.

1. Set the new version in `gradle.properties`.
2. Run `./gradlew build :cheathunter-api:centralBundle`. It signs the files with your default GPG key.
3. Upload `cheathunter-api/build/libs/cheathunter-api-<version>-central.zip` at [central.sonatype.com](https://central.sonatype.com/publishing), check it and publish.

## Security

The requirements are in [docs/security.md](docs/security.md). Report a vulnerability [directly](docs/security.md#7-vulnerabilities) and not in an issue.
