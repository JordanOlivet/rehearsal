# CLAUDE.md

Guidance for Claude Code in this repository.

## What this is

**Rehearsal**, a Minecraft client mod that lets scripts drive the game for
automated tests (README.md has the command language, the JSON scenarios and
the extension contract). MC 1.21.1, 1.21.11, 26.1.2, 26.2 and 26.3 by default
(`minecraft_versions` in gradle.properties), 1.20.1 on Forge 47 and Fabric on
request (Stonecutter: a node per version, versions/<mc>.properties), Java 21, NeoForge and Fabric from one
codebase (MultiLoader: `core` pure Java, `common` against vanilla, one thin
project per loader). It is generic: it never names a mod under test; a mod
plugs in through an extension class it ships itself.

The repository is public: no instance names, machine paths, host names or
world seeds in tracked files or commit messages. Machine paths go in
`local.properties` (gitignored); tracked files cite the key.

## Commands

```powershell
.\gradlew.bat build --no-daemon      # both jars (copied to output/), core unit tests
.\gradlew.bat :core:test             # the command language, inbox, scenarios, flights
```

## Releases

The mods tested with Rehearsal take its jar from a GitHub Release, by version
(`rehearsal-<loader>-<minecraft>-<version>.jar`), not from a checkout. A
change they wait for is not there until it is released:

1. Bump `version=` in `gradle.properties` (SemVer: a new verb is a minor, a
   fix a patch) and push the commit.
2. On the user's word, push the tag `v<version>`:
   `.github/workflows/release.yml` builds the jars at that version (the
   `minecraft_versions` of `gradle.properties`, NeoForge and Fabric) and
   creates the release.

A released version is never rebuilt: a fix is a new version.

## Rules

- Everything in git is in English. Talk to the user in French.
- The mod stays inert unless `-Drehearsal=true` or `-Drehearsal.scenario` is
  set, and does no file work while mods load: the inbox opens on the first
  client tick (a pack's racy start trips on early file work).
- A new verb goes into `core/.../Command.java` with a parser test, then into
  `RehearsalClient` (`start`, and `step` when it spans ticks). A verb that
  needs a mod's internals is that mod's extension verb, never Rehearsal's.
- The extension contract (README, `Extensions.java`) takes JDK types only:
  a mod must not need Rehearsal to compile.
- Prove a path ran from the log: every command logs `Rehearsal: <file> line
  <n> '<text>': ok|failed`.
- Conventional Commits. Add `Co-Authored-By: Claude <model> <noreply@anthropic.com>`
  when Claude wrote the change.
