# Rehearsal

A Minecraft client mod (1.21.1 and 1.21.11, NeoForge and Fabric; 1.20.1 on Forge 47 and
Fabric, built with `-Pminecraft_versions=1.21.1,1.20.1`) that lets scripts drive
the game for automated tests: chat commands, teleports, screenshots, recorded
flights, frame times, shader pack switches, worlds opened or created. It does
nothing unless a test run turns it on, so its jar can sit in a pack.

It replaces two harnesses that grew apart: the test agent built into the
Farfield mod (live command inbox, windows out of the way, flights) and
`mc-test-harness` (JSON scenarios, frame time measures, shader switches,
screenshot comparison).

## Turning it on

JVM properties of the test run:

| Property | Effect |
|---|---|
| `-Drehearsal=true` | the command inbox (below) |
| `-Drehearsal.scenario=<file.json>` | runs a JSON scenario at launch, then closes the game (implies the inbox) |
| `-Drehearsal.dir=<dir>` | the inbox folder, `rehearsal` under the game directory by default |
| `-Drehearsal.window=minimized\|background` | the window opens without the focus, in the taskbar or behind the others |
| `-Drehearsal.extensions=<class>[,<class>]` | the mods under test's extension classes (below) |
| `-Drehearsal.timeout=<minutes>` | a scenario gives up after it (45 by default) |

NeoForge's early loading window takes the focus before any mod runs: set
`earlyWindowControl = false` in `config/fml.toml` for a run that must stay out
of the way (`scripts/neoforge_pack.py` does it and puts the file back).

## The inbox

`<dir>/inbox/*.cmd` holds command files, one command per line, read in name
order and deleted once read. Write a file under another name first, then
rename it to `.cmd`, so a half-written file is never read. Every command gets
one JSON line in `<dir>/outbox.jsonl` (`file`, `line`, `cmd`, `ok`, then its
fields). Screenshots go to `<dir>/shots/`, frame times to `<dir>/measures/`,
flights to `<dir>/flights/`. `#` starts a comment line.

```
command <text>                 a chat command, the leading '/' optional
tp <x> <y> <z> [<yaw> <pitch>]   teleports the player (a /tp, so operator rights)
look <yaw> <pitch>             turns the camera, client side
screenshot <name> [hud]        the last frame to shots/<name>.png, HUD hidden unless "hud"
state                          position, fps, the single player server's pace, and every extension's state
wait stable [timeout] [hold]   until the game's chunks, its own server and every extension are quiet for hold s (default 120, 2)
wait ticks <n> | wait seconds <s>
wait until [timeout] <path> <value>   until "state" holds that value at that path (default 10 s), then as "state"
window minimize|background|restore
record start <name> | record stop
replay <name> [speed <f>] [every <n>]   flies a recorded flight again, a screenshot every n ticks
measure <name> [frames]        frame times of the next frames (default 600) to measures/<name>.csv
shader <pack file> | shader off    switches Iris's shader pack in place
world <name> [create <seed>]   opens that single player world from the title screen, or creates it
reload                         reloads the resource packs, as F3+T
quit                           closes the game
```

In single player, `wait stable` also waits for the game's own server to keep
pace: at most one tick late to start its next tick, and its smoothed tick time within
a tick (50 ms at 20 ticks a second). A server catching up after a teleport or
a world's start keeps a core busy after the client's chunks are built; a
frame measure started then measures the catch-up. On a remote server only the
client counts. `state` and the `wait stable` reply hold the server's pace in
`server`: `mspt` (the smoothed tick time, as F3 shows it), `behindMs` and
`keepsUp`, so `wait until server.keepsUp true` and a bench can read it.

`wait until` waits on the game instead of a count of ticks, which passes on a
quiet machine and fails on a loaded one. The path is dotted through the
`state` reply (`mymod.panel.open`); a key may hold dots itself, and the
longest key that exists wins. Numbers compare by value (`1.2E7` and
`12000000.0` are one), null and a NaN as `null`, a path that leads nowhere
as `absent`, anything else by its text, words joined by one space. A map is
refused: wait for one of its keys. A first word that is a number is the
timeout when a path and a value follow it; a path is never a number. The
reply is the `state` of the tick the value came; at the deadline it fails,
with the value it had in `error`.

Screens and input (Minecraft 1.20.1 and 1.21.1 for now, `drag` 1.21.1 only; a
failed reply on the other versions):

```
use <x> <y> <z> [<face>]         right-clicks that block with the main hand (within 5 blocks)
use entity <type>                right-clicks the nearest entity of that type (minecraft:cow, or cow) within reach
hold <key> | release <key>|all   keeps a control down: sneak, sprint, jump, use, attack, forward, back, left, right
hotbar <1-9>                     selects that hotbar slot
screen                           the open screen: title, class, and a container's menu, frame and items
wait screen [timeout]            until a screen is open (default 10 s), then as "screen"
close                            closes the open screen
slot <n> [left|right|shift|middle|drop]   clicks slot n of the open container
cursor <x> <y> | cursor in <x> <y> | cursor slot <n> | cursor point <name> | cursor off
click [left|right|middle] [shift] [ctrl] [alt]   a mouse click at the virtual cursor
drag <dx> <dy> [left|right|middle]   a press at the virtual cursor, a move by dx, dy GUI pixels, a release
scroll <amount>                  the mouse wheel at the virtual cursor (positive is up)
key <name> [shift] [ctrl] [alt]  a key press and release (e, escape, enter, f3, left.shift, ...)
type <text>                      types that text into the focused widget
```

`cursor` places a virtual mouse cursor, in GUI pixels of the whole screen, of
the open container's frame (`in`), on a slot, or on a point an extension
names (`point`, see Extensions); it stays there, so the next
frames draw the hover and its tooltip, until `cursor off` gives the real mouse
back. `click`, `scroll`, `key` and `type` enter the game where the window's
own callbacks do: the loader's screen events fire and the mods listening to
them answer (a recipe viewer's keys work). The real mouse and keyboard are
left alone and the window needs no focus. `slot` sends what a click on the
slot sends, without the mouse. `click` and `scroll` need an open screen: in
the world a press would take the user's mouse, so the world is driven by
`use`, `hold` and `hotbar`. `use` and `use entity` are the main hand's click
on that target and stop there: when the block or the entity takes nothing,
the held item's own use (`Item.use`, a bow drawn) and the off hand are not
tried, as a real click would; `hold use` gives those. The modifiers of a `click` or a `key` go with its
event, and count as down for code that asks the keyboard itself
(`Screen.hasShiftDown()`, a recipe viewer's "move everything" click) from the
press to the release; the real keyboard is not touched.

Any other verb goes to the extensions; none taking it is a failed reply.

On a server (not in single player), `command`, `tp` and a replay's opening
teleport are paced under vanilla's chat spam guard: the server adds 20 per
command, takes 1 per tick, and kicks a player who is not an operator once it
reaches 200, which ten commands in one tick do. Rehearsal sends a burst of six,
then one every 24 ticks, and logs `commands are paced` the first time it holds
one. It paces operators too: from the client, operator status cannot be told
apart from command rights a permission mod grants. A scenario's other commands
wait behind a held one, in order. Extensions that send commands themselves are
not paced.

## JSON scenarios

```json
{ "world": "rehearsal", "createIfMissing": true, "seed": 12345,
  "steps": [
    {"type": "wait", "ticks": 100},
    {"type": "command", "run": "time set noon"},
    {"type": "screenshot", "name": "noon"},
    {"type": "measure", "name": "noon", "frames": 600},
    {"type": "setShader", "pack": "some-pack.zip"},
    {"type": "line", "run": "wait stable 60"}
  ] }
```

A scenario becomes the same command lines: `world`, a 100-tick settle, the
steps, `quit`. `line` takes any command line. The run ends with `DONE` or
`FAILED` (and the reason) in the inbox folder.

## Extensions

A mod under test adds its own state, its own idea of "quiet" and its own verbs
with one class and no dependency on Rehearsal. The class has a public
no-argument constructor and any of these public methods, called by name:

```java
String name()                       // the key of its state (default: the class's simple name)
Map<String, Object> state()         // added to "state", "wait stable" and replay replies
Boolean quiet()                     // "wait stable": false while busy, null for no opinion
String run(List<String> words)      // a verb: a reply message, or null when the verb is not its own;
                                    // IllegalArgumentException for a wrong use (its message is the reply)
double[] point(String name)         // "cursor point <name>": {x, y} in GUI pixels of the screen, or null
                                    // when the name is not its own (a button, a handle to drag)
```

`drag` presses at the virtual cursor, moves it in steps of at most 4 GUI
pixels and releases it where it ends; the cursor stays there. Each step enters
where the game turns the window's mouse moves into the screen's moved and
dragged events (the loader's events included). The game runs that path only
while its window is active, so a step marks a background window active for
its own length. `cursor point` then `drag` moves a mod's handle by name:

```
cursor point zonemap.side.depth
drag 0 -20
```

The mod ships the class in its own jar, where it does nothing without
Rehearsal; the run names it in `-Drehearsal.extensions`.

## Scripts

Python 3.11+, run with `python -I` (or `uv run`). Machine paths go in
`local.properties` (gitignored, see `local.properties.example`).

- `scripts/fabric_pack.py`: starts a Fabric pack instance in production
  (CurseForge's install, the real Fabric Loader on the vanilla jar) in a run
  dir of its own, with Rehearsal and the mods under test (`--mod`), a fresh
  template world, extensions. The instance is only read.
- `scripts/neoforge_pack.py`: launches a NeoForge pack instance in place
  through portablemc, with Rehearsal and the mods under test, a scenario
  (`--scenario`) or the inbox (`--inbox`); everything it changes in the
  instance is put back.
- `scripts/run-commands.sh <run dir> <command file> [timeout]` (Git Bash):
  waits for the inbox, drops the file, waits for the reply to `quit`; closes
  the game on a crash or a timeout. `REHEARSAL_FLIGHTS=<dir>` copies test
  flights in first.
- `scripts/compare.py <run A> <run B>`: SSIM of the screenshots of the same
  name and frame time statistics of two scenario runs.
- `scripts/analyze_multi.py <run>`: a variants by positions table of one run
  (measures named `<variant>_<position>`, repeats `#r<n>`).

## Getting the jar

Each version's jars are on the repository's
[releases](https://github.com/JordanOlivet/rehearsal/releases), one per loader
(NeoForge, Fabric) and Minecraft version from 1.21.1:
`rehearsal-<loader>-<minecraft>-<version>.jar`. The 1.20.1 jars are not
released: build them (below).

## Build

```
./gradlew build
```

Both jars are copied to `output/`. `core` holds what needs no Minecraft (the
command language, the inbox, scenarios, flights) and its unit tests.

## License

LGPL-3.0-only (`LICENSE`, `COPYING`).
