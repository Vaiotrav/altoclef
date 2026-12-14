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
@resume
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

### Furnace bank (mass furnaces)

```text
@furnaces build [n]        @furnaces build 16     row of n furnaces + 1 chest
@furnaces                  status (furnaces, chests, what is cooking, smelt job)
@furnaces forget           drop the saved bank (blocks stay)
@smelt <item> <count>      @smelt iron_ingot 192   @smelt iron 192   @smelt glass 104   @smelt charcoal 16
@smelt resume | status
```

- `@furnaces build` places the row on flat ground at your feet: it starts 2 blocks in front of you and runs along the
  direction you face, with the chest at the far end. Gaps under the row get a throwaway block, plants are cleared, and
  missing furnaces/chest (and so cobblestone/planks) are gathered first. The bank (dimension + positions) is saved per
  world in `altoclef/furnace_bank.json`; its blocks are protected from Baritone breaking/placing.
- `@smelt` goes to the bank, splits the input evenly over all furnaces and fuels each one (coal, charcoal or planks;
  mines coal if there is no fuel). While everything cooks it runs the rest of the queue (it re-queues
  `@smelt resume` and lets the next entry go), or waits at the bank if nothing is queued; then it comes back, collects
  the output and refills until the count is reached. The action bar shows e.g. `Smelting iron 96/192 at bank (16 furnaces)`.
  Without a bank in the current dimension `@smelt` falls back to AltoClef's single-furnace smelting.
- AltoClef's own smelting (iron for tools, armor, hoppers, ...) uses the bank automatically when one exists in the same
  dimension within 300 blocks; otherwise it keeps the old single-furnace behaviour.
- H screen: **Smelt** next to Get uses the same quantity box (enabled for smeltable items).

### Depot (storage chests)

```text
@depot                     status: where, how full, what it holds most of, sections
@depot set [radius]        every chest (any kind) and barrel within radius (default 8) of you becomes the depot
@depot scan                open every container once to read what it holds
@depot deposit [all|item]  store your inventory except the keep-list, or every stack of some items
@depot fetch <item> [n]    take n out (default one stack)       @depot fetch iron_ingot 32   @depot fetch log 64
@depot expand [n]          craft and place n more double chests in a tidy wall next to the depot
@depot sort                sections + signs (see below)
@depot forget              forget the depot here (chests and contents stay)
```

- One depot per world and dimension, saved in `altoclef/depot.json` with a copy of what each container holds. The copy
  is updated whenever a depot container is open (by you or the bot), so the bot knows what is where without opening
  everything again. Shulker boxes, ender chests, hoppers, furnaces and the furnace bank's own chest are never part of it.
  Depot containers are protected: Baritone never breaks or builds over them.
- **Keep-list** (`depotKeep` in `altoclef/altoclef_settings.json`): what deposits leave on you. Default
  `["tools", "sword", "food 16", "torch 64", "scaffold 64"]`: the best pickaxe, axe, shovel, hoe and shears, the best
  sword, 16 good food, 64 torches and 64 scaffold blocks (the kind you have most of). Worn armor and the offhand are never
  stored. Other entries: an item name with an optional count, e.g. `"water_bucket 1"`.
- **Full depot:** with `depotAutoExpand` (on by default) a deposit that finds no room crafts a double chest and adds it to
  the expansion wall: a straight row 3 blocks from the depot with a 2-block aisle, chests facing the aisle; later
  expansions continue the same row. With it off, the message says to run `@depot expand 2`.
- **Sort** gives every container a section: Ores & ingots, Building blocks, Wood, Food, Tools & armor, Mob drops,
  Redstone or Misc (containers no section needs stay Spare). It first stores your inventory (keep-list stays), then
  moves misplaced items to their section, then puts a standing sign on top of each stack of containers with its
  section (2-high stacks get a temporary block to stand on, removed afterwards; signs you wrote yourself are kept).
  Sections are sticky, so sorting again moves nothing unless something changed. When a section has no room the depot
  grows first (`depotAutoExpand`), or the report says `@depot expand N`. Signs need wood (or signs in the depot);
  `"depotSortSigns": false` skips them.
- **Used automatically** when the depot is in the same dimension within `depotRange` blocks (300; 0 = never):
  - `@get` takes what the depot has first and gathers only the rest. While gathering, when the inventory is nearly
    full, it stores everything else in the depot (not what it is gathering, not the keep-list) and carries on.
    `@get cobblestone 64 nodepot` always gathers.
  - A finished `@smelt` job stores what it smelted in the depot (`"depotStoreSmelted": false` turns that off); what you
    carried of it before stays with you.
  - `@farm build` loads its materials from the depot first, then the furnace bank chest, planning each trip
    (current and next stages, as much as fits, 2 slots kept free). `@farm stash` stores in the depot (or the bank chest
    without one); `@farm materials` / `@farm status` count the depot.
- `@depot deposit`, `scan`, `sort` and `expand` resume after a disconnect like other long jobs (expand saves how many
  chests are left).
- **H screen, Depot tab:** searchable list of what the depot holds with counts (two columns on wide screens; hover for
  where and how many you carry), a quantity box with **Fetch** (double-click an item does the same), **Deposit all**,
  **Scan**, **Sort**, **Expand +1** and **Set depot here**; the right side shows the sections with free slots and the
  keep-list.

### Projects and schematic files

```text
@schem list [filter]                         files in .minecraft/schematics with size and block count
@schem materials [name|#id]                  bill of materials: need, on you, in storage, missing
@schem place <name> [rotate 90|180|270] [mirror x|z]
                                             put a design where you look (outline preview, not built yet)
@schem nudge <dx> <dy> <dz>                  move it; or by direction: @schem nudge forward 2 / back / left / right / up / down / north ...
@schem rotate [90|180|270|left|right]        turn it in place (default 90 clockwise)
@schem mirror x|z                            mirror it east-west (x) or north-south (z)
@schem here                                  move it to where you look now
@schem confirm                               make it a project
@schem cancel                                drop it
@schem substitute <from> <to|skip|reset>     build another block instead, leave it out, or undo
@schem gather | build [#id]                  same as @project <id> gather | build
@schem options [#id] flight on|off           fly up to high layers with Meteor's flight module (off by default)
@schem options [#id] terrain keep|clear      where the design has air: clear what is there (default) or keep it
@schem save [#id|pending] [name] [schem]     write the design as placed into the schematics folder (.litematic unless schem)
@schem preview [#id]                         show or hide a project's outline for 2 minutes
@projects                                    projects in this world with progress
@project <id> build | gather | materials | preview | pause | remove | select | options ...
```

Example, with a file `keep.litematic` in `.minecraft/schematics`:

```text
@depot set               (once, standing among your chests)
@schem place keep        (look at the ground where it should go)
@schem confirm
@project 1 gather
@project 1 build
```

- **Files:** Litematica `.litematic` (all regions merged), Sponge/WorldEdit `.schem` (versions 1-3), MCEdit/old
  WorldEdit `.schematic` (old number ids converted) and vanilla structure-block `.nbt` (cells the structure leaves out
  are left alone). Subfolders are listed as `folder/name`; a unique start of the name is enough. Files are read on a
  background thread, and empty space around the design is trimmed.
- **Placing:** the design starts at the block you look at (up to 96 blocks away; grass, flowers, snow and water are
  built over) or 2 blocks in front of you, runs away from you, centred sideways, with its front (the file's north side)
  toward you. The box and the bottom layer are outlined in yellow, with an arrow pointing out of the front (particles if
  the outline can't be drawn). Turning keeps the near edge where you aimed, so turning four times puts it back.
  Nothing is built until `@schem confirm`; one placement at a time per world.
- **Materials:** doors, beds and tall plants count once; double slabs count 2; candles, sea pickles, turtle eggs, snow
  layers and petals by their number; waterlogged blocks and water need water (buckets, refilled); wall torches, signs,
  banners and heads use their item; crops need seeds; potted plants a flower pot plus the plant; farmland and paths are
  placed as dirt. Air and structure void are left out. Blocks nobody can gather in survival (bedrock, spawners, command
  and structure blocks, barriers, light, portals, reinforced deepslate, budding amethyst, infested blocks, ...) are
  listed separately and skipped unless you swap them: `@schem substitute bedrock stone`.
- **Projects** are saved per world in `altoclef/projects.json`, with each design in
  `altoclef/projects/<world>/<id>.schem` (turning and swaps are applied when building, the file stays as loaded).
  The creeper farm site shows up as a project too; its build, gather and materials run the `@farm` commands.
- **Gather** collects what the layers not yet built need, minus what you carry and what the depot and furnace-bank
  chests hold, in inventory-sized batches with AltoClef's normal recipes (smelting goes to the furnace bank when there
  is one), and stores each batch in the depot. What AltoClef can't get is listed at the end.
- **Build** goes layer by layer from the bottom with Baritone's builder. Before each layer it takes from the depot (or
  bank chests) what this layer needs plus as many following layers as fit (3 slots kept free), and stops with a message
  naming the item when neither has it. Where the design has air it clears what is there (`terrain keep` leaves it).
  After Baritone it finishes the details itself: second slabs, extra candles/pickles/eggs/snow layers/petals,
  waterlogging, and water/lava sources from buckets. Blocks that still can't be placed after several tries are skipped
  and counted; build a finished project again to check every layer and retry them. Dug-up junk goes into the depot;
  scaffold blocks come from storage (64 cobblestone or dirt) or are mined. Baritone settings it changes are restored
  when it stops.
- **Progress** shows in the action bar (`Project #1 keep: layer 5/14 - 1200/3400 blocks (35%)`), is saved at every
  layer and every 30 s, and `@project <id> build` / `gather` resume after a disconnect like other long jobs.
- **Save:** `@schem save` writes the design turned as placed, with swaps applied, to the schematics folder
  (never over an existing file), so Litematica or WorldEdit can use it.
- **H screen, Projects tab:** projects with progress bars and status; for the selected one a materials checklist
  (need, on you, stored, missing; missing first) and **Gather**, **Build**, **Pause**, **Preview**, **Remove** (click
  twice), **Materials**, **Flight** and **Terrain**. **Schematic files** lists the files with sizes: **Place where I
  look** (or double-click), **Materials in chat**, **Refresh**. While a design is being placed: **Rotate**,
  **Mirror X/Z**, **Forward/Back/Left/Right/Up/Down**, **Move here**, **Confirm**, **Cancel**.

### Creeper sky farm

```text
@farm site                 save your current X/Z (stand or boat over deep ocean) as the farm centre
@farm status               site, build stage, missing materials
@farm materials            exact bill of materials from the design (have = inventory + bank chests)
@farm gather               queue everything still missing; it all ends up in the bank chests
@farm build                build it (resumes at the saved stage after @stop)
@farm stash                put farm materials from the inventory into the bank chests
@farm options floors <n>   default 4
@farm options flight on|off
```

The farm is code (`farm/CreeperFarmDesign.java`), fed to Baritone's builder as an `ISchematic`, no schematic file.
Default: bottom floor at Y=200, 4 floors stacked every 3 blocks.

- Each floor: 18x18 inside a 2-high cobblestone wall (20x20 outside). A 2x2 drop hole in the centre goes through every
  floor. Four 2-wide, 8-long water channels run from the hole to the wall; their floor is 1 block below the pads, and
  each has 2 water sources at the outer end, so the water reaches the block next to the hole and stops. Four 8x8
  cobblestone spawning pads fill the corners.
- Top-half closed trapdoors hang under every floor (and under the roof) above the pads: 1.8125 blocks of space, enough
  for creepers (1.7) but not zombies/skeletons. Spiders can still spawn. Full cobblestone roof; 4 torches on top keep
  the roof spawn-proof. Everything inside is dark.
- The shaft drops 26 blocks below the bottom floor (fall damage kills creepers) into 2x2 hoppers over 2 double chests,
  inside a lit collection room with a glass ceiling and a 2x2 infinite water basin.
- A cobblestone pillar with a ladder goes from the collection room (corridor on the east side) up to the AFK platform:
  5x5 glass with a fence edge, 30 blocks above the roof (Y=242 with 4 floors), straight above the hole. From there
  every pad is 24-128 blocks away and the ocean floor is more than 128 blocks below.
- 4 floors need: 3109 cobblestone, 1024 wooden trapdoors, 112 glass, 71 ladders, 15 fences, 10 torches, 4 chests,
  4 hoppers, 8 buckets, plus 192 dirt for scaffold (removed at the end). `@farm materials` prints it for any floor count.

`@farm gather` needs a furnace bank. It queues (via the command queue) `smelt charcoal`, `smelt glass`, `get hopper`,
`get bucket` (iron is smelted at the bank automatically), the small parts, and then trapdoors, dirt and cobblestone in
inventory-sized batches, each followed by `@farm stash`. Full bank chests get another chest added to the end of the
row. After `@stop`, run `@farm gather` again: it re-queues only what is still missing (inventory + bank chests).

`@farm build` works stage by stage: collection room/shaft/ladder, hoppers (checked to face down), water basin, then per
floor the blocks and its 8 water sources, then trapdoors/roof/AFK platform, then scaffold removal. Before each stage it
checks the inventory and fetches materials from the bank chests if needed (it stops and asks for `@farm gather` when
the bank has none). It gets to the site with Baritone, fills buckets in the ocean, and goes up either with Meteor's
**flight** module (see below) or by letting Baritone pillar up with dirt. Water comes from buckets: first from the
ocean, then refilled at the room's basin. Baritone settings it changes while building (`buildInLayers`,
`buildIgnoreProperties`, `acceptableThrowawayItems` = dirt, `allowPlace`, `breakFromAbove`, `buildIgnoreExisting`) are
restored when it stops. Progress is in the action bar and saved in `altoclef/creeper_farm.json`.

Flight assist: if Meteor Client is installed and `@farm options flight` is on (default), `@farm build` switches
Meteor's `flight` module on (by reflection) only to fly straight up beside the access pillar, places the first pillar
block if there is none, and switches flight off again on landing (also on `@stop`). It is not used for anything else;
NoFall is never touched. Without Meteor it pillars up instead.

The ladder starts in the collection room, so there is no way up from the sea once the scaffold is removed: fly up,
pillar, or let `@farm build` take you.

### Resume after a disconnect (job journal)

```text
@resume                    continue the unfinished job, and the queue that was waiting behind it
@resume anyway             start it here although it was running in another dimension
@resume dismiss            forget it
@resume status             show what is saved
```

- The running job (`@get`, `@smelt`, `@farm build`, `@project 1 build`, `@project 1 gather`, `@hunt`, `@armor`,
  `@furnaces build`, `@depot sort`, `@goto`, ...) and
  the commands still in the queue are saved per world in `altoclef/jobs.json`: at once when the job or its stage
  changes, and every 30 s while it runs (with progress such as `stage 3/9: walls (120 blocks left)`).
- Join the same world or server in the same dimension while nothing runs, and chat shows
  `Unfinished job: @farm build - stage 3/9: ... [Resume] [Dismiss]` (click one). The H screen shows the same as a
  banner with **Resume** / **Dismiss** buttons. In another dimension it says which one the job was last running in
  and offers **[Resume here]**.
- `"autoResumeSeconds": 30` in `altoclef/altoclef_settings.json` resumes by itself 30 s after joining (0, the
  default, asks).
- A disconnect or a death keeps the job (the queue waits instead of skipping ahead). A real finish, Stop (key, button,
  `@stop`) or Dismiss clears it. `@smelt` saves what is left (`@smelt iron_ingot 96` after 96 of 192 are done);
  `@farm build` continues at its saved stage.
- `@resume` still unpauses the bot after `@pause` (`@unpause` does too).
- `/altoclef <command>` runs any AltoClef command as a slash command; the clickable chat buttons use it.

### Keybinds (Options > Controls > Key Binds > "AltoClef", rebindable)

| Key | Action |
| --- | --- |
| `H` | Open the command screen |
| `J` | Point-to-command (camera ray, works in third person / Shoulder Surfing) |
| `Shift` + `J` | Go to the block you point at instead of getting/hunting it |
| `` ` `` (backtick) | Stop bot: same as `@stop` (stops every task and clears the queue), shows "Bot stopped" |
| unbound | Show key hints (Shoulder Surfing) again for 6 s |
| `U` | Open the Autopilot screen (see [Autopilot](#autopilot)) |

The old hard-wired `Ctrl` + `K` stop is gone (it also toggled Iris shaders); rebind "Stop bot" if you want
another key.

**Command screen (H):** tabs at the top (Commands, Depot); H reopens the tab used last. Commands tab: search box and item/mob grid (click to select, double- or right-click to Get/Hunt,
scroll wheel scrolls), quantity box, a hunt row (Radius 16/32/48/64, "Any hostile", "Collect drops"), goto
box (`x y z`, `x z`, `y`, or a dimension), buttons Get, Smelt, Equip, Hunt, Goto, Stop, Pause/Resume, and a free-form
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

## Autopilot

Autopilot plays for you: pick a goal and it works out the steps, does them one by one with AltoClef, and tells
you what it is doing and why. It eats, sleeps at night and runs away when hurt, fixes itself when it gets stuck, and
carries on by itself after a disconnect. It plays legit: no flying, no cheats, and it never switches Meteor modules
(KillAura and NoFall keep working next to it).

### The Autopilot screen (U)

Press **U**, or the **Autopilot** tab at the top of the H screen. Everything works with the mouse, and every button
says what it does when you point at it. The game keeps running while the screen is open.

| Tab | What you do there |
| --- | --- |
| **Home** | Pick a goal and press **Start**. The top card shows what Autopilot is doing and why, with a progress bar, the time left, and **Pause**, **Resume** and **Stop**. |
| **Plan** | Every step of the goal and how it went. **Skip** a step, move one **up**, press **I did it** when a step waits for you, or **Bring back** a skipped step. |
| **Catalog** | Search farms and builds, and filter by kind, size, difficulty or "Tested only". Each one shows a picture, the materials (green: you have enough, red: missing), the author, the license and a link to its page. **Get it** downloads it and shows a yellow outline where it would go: move it with the arrows, **Up** and **Down**, **Turn** it, or press **Here** to put it where you look. Then press **Build here**. |
| **Farms** | Your farms: what they make and when they were last emptied. **Collect now**, **Collect all**, and **Add farm here** (stand next to the farm's chests first). |
| **History** | What happened, in plain sentences (also saved in `altoclef/autopilot.log`). |

- **Stop**, **Remove**, and switching to another goal while one runs need two clicks, so a slip of the mouse does
  nothing.
- The first time, a 5-page tour explains the screen; **Help** shows it again.
- Inside the screen, **U** closes it, the Stop key (`` ` ``) pauses Autopilot, and **H** goes to AltoClef's own
  screen. All three can be changed in Options > Controls > Key Binds > "AltoClef".
- Pictures of every tab: [docs/autopilot](docs/autopilot/).

Everything below can also be typed as a command.

### Start a goal

```text
@autopilot start progress     iron tools, iron armor, diamond tools, diamond armor (with food, a bed, a lit shelter)
@autopilot start base         home, depot, furnace bank, crafting corner, bed, lit area, spare items put away
@autopilot start farms        build farm projects, empty their chests on a schedule, store the loot in the depot
@autopilot start build <id>   gather what project <id> still needs (inventory + depot), then build it (ids: @projects)
@autopilot start busy         keep busy: top up food, smelt ore, sort the depot, collect farms, replace worn tools
```

`@ap` is short for `@autopilot`. Base uses the spot where you stand as home (`@autopilot home` sets it again).

### While it runs

```text
@autopilot                    what it is doing now, and how long that should take
@autopilot plan               every step, with done / now / waiting for you / skipped
@autopilot history            what happened, in plain sentences (also in altoclef/autopilot.log)
@autopilot skip [step]        skip the current step (or the one named); @autopilot unskip <step> brings it back
@autopilot up <step>          do that step earlier
@autopilot done               "I did it": for steps that wait for you (bring an item it can't make)
@autopilot pause              stop and keep the plan; @autopilot resume continues
@autopilot stop               end the goal
```

- **Pause any time** with the Stop key (`` ` ``, the same key as `@stop`): Autopilot keeps its plan and waits.
  `@autopilot resume` continues where it stopped.
- **Disconnects and deaths:** the plan is saved in `altoclef/autopilot.json`. When you come back it says
  "Continuing in 10 s" and carries on; press the Stop key during the countdown to keep it paused. AltoClef's own
  `[Resume] [Dismiss]` chat prompt works too.
- **When something goes wrong** (stuck, walking in circles, inventory full, a tool missing, nothing happening for a
  long time) it tries up to 3 fixes, then skips that step and writes why in the history.
- **Staying alive comes first:** low health with monsters near -> run away, then wait to heal; night with your bed
  within 64 blocks -> sleep.
- **Farms you built yourself:** stand next to the farm's output chests and run `@autopilot farm add <name>`;
  Farms and Keep busy then empty them on a schedule (`@autopilot collect <farm>` does it now).

### Catalog: farms and builds to get

The catalog lists farms, builds and decorations from three places: the **built-in library** (inside AltoClef,
checked online for new entries), **your own lists**, and **community GitHub collections** that have an open license
(right now Scorpio's technical farms and Greaby's circle guides, both public domain, CC0). Every entry shows who made
it, its license and a link to its page.

```text
@ap catalog                     list everything (add words to search: @ap catalog iron farm small tested)
@ap catalog show 2              details: size, materials (and how many you have), what it needs, author, license, link
@ap catalog get 2               download it, count materials, show a yellow outline where it would go
@ap catalog build               build it there: Autopilot gathers what is missing, then builds it
@ap catalog here                move the outline to where you look now
@ap catalog cancel              forget it
@ap catalog refresh             look online for new entries now
@ap catalog sources             where the entries come from, and whether each one loaded
```

- Search words: `farm`, `build`, `decoration`, `utility`, `small`, `large`, `tested`, or any word from the name,
  description or tags. Numbers refer to the last list.
- "Untested" means nobody built it in a test world for AltoClef yet: big technical farms may need fixing by hand.
  A warning appears when an entry was made for another Minecraft version.
- Downloaded files go to `schematics/altoclef-catalog/` (Litematica and Baritone can use them too).
- The yellow outline is AltoClef's normal placement preview, so `@schem nudge`, `@schem rotate`, `@schem mirror` and
  `@schem here` move it too, and it is still there after a disconnect. **Build here** makes it one of AltoClef's
  projects (see `@projects`): Autopilot gathers what is missing, then builds it with `@project <id> build`. Nothing
  is built while you only look at the outline.
- **Your own lists:** copy `altoclef/catalog-example/index.json`, change it, and add its path (or an https link to
  it) under `lists` in `altoclef/catalog-sources.json`, then `@ap catalog refresh`. Set `enabled` to `false` there to
  hide a source. `"checkCatalogUpdates": false` in `autopilot_settings.json` keeps the catalog offline.

### Settings

`altoclef/autopilot_settings.json` (created on first start; `@autopilot settings` reloads it):

| Setting | Default | What it does |
| --- | --- | --- |
| `autoResume`, `autoResumeDelaySeconds` | `true`, `10` | carry on by itself after a disconnect or death |
| `sleepAtNight`, `maxBedDistance` | `true`, `64` | sleep through the night when the bed is this close |
| `retreatHealth`, `healTo` | `6`, `14` | run away at 3 hearts, wait until 7 hearts |
| `stuckSeconds`, `noProgressSeconds`, `loopWindowSeconds`, `maxFixAttempts` | `45`, `300`, `120`, `3` | the watchdog |
| `farmCollectMinutes`, `farmAfkMinutes` | `60`, `10` | how often farms are emptied, how long to stay near one |
| `lightRadius`, `baseFurnaces`, `foodUnits` | `16`, `8`, `20` | size of the lit area, furnace bank, food to carry |
| `showActionBar` | `true` | show the current step above the hotbar |
| `checkCatalogUpdates` | `true` | let the catalog look online for new entries |

## Layout

```text
src/          Java sources and resources
gradle/       Gradle wrapper
```

## License

Altoclef is MIT-licensed. Baritone is LGPL-3.0 and is not included. See `LICENSE`.
