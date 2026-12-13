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
@hunt <mob_type> [count]          @hunt zombie 5   @hunt creeper 3   @hunt cow
@queue <cmd> ; <cmd> ...          @queue get oak_log 16 ; get crafting_table ; hunt cow 3
@queue list | clear | skip
@armor <leather|iron|gold|diamond|netherite>     @armor diamond
```

- `@hunt` kills N mobs of one type near the bot, closest first. Mob defense stays on. It never targets
  players, villagers, wandering traders, iron/snow/copper golems, tamed or owned pets, or name-tagged mobs.
  When any creeper within 7 blocks starts to fuse, the bot backs off to 8 blocks before re-engaging. Only
  kills seen within 12 blocks count; despawns and creeper explosions do not.
- `@queue` runs commands one after another. An entry is done when its task finishes (or fails to parse, or
  the bot goes idle). `@stop` stops the bot and clears the queue; `@queue skip` stops only the current entry.
- `@armor` gets any missing pieces of the set (crafting/smithing as needed) and wears all four.

### Keybinds (Options > Controls > Key Binds > "AltoClef", rebindable)

| Key | Action |
| --- | --- |
| `H` | Open the command screen |
| `J` | Point-to-command (camera ray, works in third person / Shoulder Surfing) |
| `Shift` + `J` | Go to the block you point at instead of getting/hunting it |
| `Ctrl` + `K` | Stop all tasks (unchanged) |
| unbound | Show key hints (Shoulder Surfing) again for 6 s |

**Command screen (H):** search box and item/mob grid (click to select, double- or right-click to Get/Hunt,
scroll wheel scrolls), quantity box, goto box (`x y z`, `x z`, `y`, or a dimension), buttons Get, Equip, Hunt,
Goto, Stop, Pause/Resume, and a free-form command line (Enter runs it). "Queue: ON" makes every action add to
the queue instead of replacing the current task. The right side shows what the bot is doing, the last 10
commands (click to re-run) and the queue (`x` removes an entry, Skip, Clear).

**Point-to-command (J):** looking at a mob opens a count popup and hunts that mob type; looking at a block
AltoClef can get opens a quantity popup for `@get` (ores map to their drops, e.g. diamond ore -> `diamond`,
stone -> `cobblestone`), with "Queue get" and "Go here" buttons; anything else runs `@goto` to that spot.
Each action is confirmed in chat and with a toast.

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
