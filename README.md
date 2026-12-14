> **This documentation is AI-generated.** Review the code and dependencies before use.

# Altoclef for Minecraft 26.4

An automated port of MiranCZ/Altoclef from Minecraft 1.21.1 Yarn to Minecraft 26.3 Mojmap/Fabric, retargeted to 26.4.

## Requirements

- Java 25 toolchain, Java 21 bytecode
- Gradle 9.8 via the included wrapper
- Fabric Loom 1.19.7 (`net.fabricmc.fabric-loom`, no mappings: 26.x is unobfuscated)
- Minecraft 26.4
- Fabric Loader 0.20.1
- Fabric API 0.169.3+26.4
- Meteor-fork Baritone 26.4 (mod id `baritone-meteor`), unoptimized jar, committed at
  `libs/baritone-unoptimized-fabric-26.4-SNAPSHOT.jar` (from Vaiotrav/claudirone branch `26.4`)

Do not use the API-only Baritone jar.

## Build

```bash
./gradlew clean build --no-daemon
```

To compile against a different Baritone jar, add `-PbaritoneJar=/path/to/baritone-unoptimized-fabric-26.4-SNAPSHOT.jar`.

Output:

```text
build/libs/altoclef-0.19-26.4.jar
```

Jackson and MixinExtras are bundled. Baritone remains an external dependency.

## Run

Install Fabric Loader, Fabric API, the Meteor-fork Baritone 26.4 (unoptimized jar; the same one Meteor Client uses), and the built Altoclef jar. A prebuilt jar is at `dist/altoclef-26.4.jar`.

Start normally through the title screen and then enter a world. Quick-play world launch is not supported because it bypasses Altoclef initialization.

## Commands

The command prefix is `@`, not `/`. Commands are case-sensitive.

```text
@help
@status
@coords
@inventory
@get stone
@goto 100 64 100
@food 16
@meat 8
@equip iron_sword
@deposit
@follow <player-name>
@hero
@gamer
@pause
@unpause
@stop
@gamma 1.0
@reload_settings
```

### Quick-command additions

```text
@hunt <mob|hostile> [count|all] [radius] [drops|nodrops]
                                  @hunt zombie 5   @hunt creeper 3 32   @hunt cow all
                                  @hunt hostile all 48   @hunt skeleton 10 64 nodrops
@queue <cmd> ; <cmd> ...          @queue get oak_log 16 ; get crafting_table ; hunt cow 3
@queue list | clear | skip
@armor <leather|iron|gold|diamond|netherite>     @armor diamond
```

- `@hunt` kills mobs around the spot where the hunt starts, closest reachable first.
  - **count** is exact: it stops at N kills. A kill counts when a mob of that type dies after the player
    damaged it (the bot's swings, your own hits and Meteor KillAura all count), so it cannot stall or skip.
  - **all** (or no count) kills every matching mob inside the radius when the hunt starts, then stops. Mobs
    that spawn later are not added, so it always ends.
  - **radius** defaults to 48 blocks (4-256).
  - **hostile** hunts any hostile mob instead of one type. It skips endermen, zombified piglins, piglins, the
    warden and bosses; name them explicitly to hunt them.
  - **nodrops** turns off picking up the drops (within 8 blocks of each kill), which is on by default.
  - It gives up when no target is visible for 20 s ("No more creeper nearby (killed 2/5)"), skips a target it
    can't get closer to or hurt within 5 s (in water, up a cliff, behind walls) for the rest of the hunt, and
    gives up after 2 minutes without a kill.
  - It re-picks the closest target every half second, attacks anything valid in reach at once, sprints while
    chasing and does not wander while it has a target.
  - Progress shows on the action bar ("Hunting creeper 2/5 · radius 48") and in the command screen. A toast
    and a chat line say when it is done or gave up.
  - Mob defense stays on. When any creeper within 7 blocks starts to fuse, the bot backs off to 8 blocks
    before re-engaging. While hunting the bot eats only when hunger is 12 or lower (or health is very low),
    eats just enough, and does not leave to collect food.
  - It never targets players, villagers, wandering traders, iron/snow/copper golems, tamed or owned pets, or
    name-tagged mobs.
- `@queue` runs commands one after another. An entry is done when its task finishes (or fails to parse, or
  the bot goes idle). `@stop` stops the bot and clears the queue; `@queue skip` stops only the current entry.
- `@armor` gets any missing pieces of the set (crafting/smithing as needed) and wears all four.

### Keybinds (Options > Controls > Key Binds > "AltoClef", rebindable)

| Key | Action |
| --- | --- |
| `H` | Open the command screen |
| `J` | Point-to-command (camera ray, works in third person / Shoulder Surfing) |
| `Shift` + `J` | Go to the block you point at instead of getting/hunting it |
| `` ` `` (backtick) | Stop bot: same as `@stop` (stops every task and clears the queue), shows "Bot stopped" |
| unbound | Show key hints (Shoulder Surfing) again for 6 s |

The old hard-wired `Ctrl` + `K` stop is gone (it also toggled Iris shaders); rebind "Stop bot" if you want
another key.

**Command screen (H):** search box and item/mob grid (click to select, double- or right-click to Get/Hunt,
scroll wheel scrolls), quantity box, a hunt row (Radius 16/32/48/64, "Any hostile", "Collect drops"), goto
box (`x y z`, `x z`, `y`, or a dimension), buttons Get, Equip, Hunt, Goto, Stop, Pause/Resume, and a free-form
command line (Enter runs it). Hunt uses the quantity box as the count (`all` or empty = every one in the
radius); with "Any hostile" ticked it hunts hostile mobs and needs no selection. The Stop button turns red and
shows its key while the bot is busy. "Queue: ON" makes every action add to the queue instead of replacing the
current task. The right side shows what the bot is doing (for a hunt: "Hunting creeper 2/5 · radius 48"), the
last 10 commands (click to re-run) and the queue (`x` removes an entry, Skip, Clear).

**Point-to-command (J):** looking at a mob opens the hunt popup: count (type it, or 1 / 3 / 5 / 10 / All),
radius 16 / 32 / 48 / 64, "Collect drops" and "Any hostile" checkboxes, and Hunt / Queue hunt / Cancel. The
choices are remembered and shared with the command screen. Looking at a block AltoClef can get opens a
quantity popup for `@get` (ores map to their drops, e.g. diamond ore -> `diamond`, stone -> `cobblestone`),
with "Queue get" and "Go here" buttons; anything else runs `@goto` to that spot. Enter runs the first button,
Esc cancels, and while the bot is busy the popup also shows a red "Stop bot" button. Each action is confirmed
in chat and with a toast.

### Shoulder Surfing key hints

With Shoulder Surfing Reloaded installed, a small panel in the bottom-right corner lists its keys: a key cap
with the bound key's name, then a label (Camera, Swap shoulder, Free look, Zoom, Camera lock). Unbound keys
are skipped. The panel appears when you enter Shoulder Surfing view or press one of those keys while in it,
stays for 6 seconds, then fades out over 1 second. Leaving Shoulder Surfing view hides it at once. It is
always hidden while F1 hides the GUI, a screen is open, or F3 is showing, and never drawn if Shoulder Surfing
is not installed. Turn it off with `"showKeyHints": false` in `altoclef/altoclef_settings.json`.

## Layout

```text
src/          Java sources and resources
gradle/       Gradle wrapper
```

## License

Altoclef is MIT-licensed. Baritone is LGPL-3.0 and is not included. See `LICENSE`.
