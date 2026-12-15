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
@portal [bucket|obsidian] [enter] @portal   @portal enter   @portal obsidian
```

- `@portal` (or the `K` key) builds a nether portal where you stand, or on the nearest flat, open spot within 6 blocks,
  and lights it. The default is the speedrun way: it casts each obsidian block with a water bucket and a lava bucket in a
  small mold, and refills the lava at the nearest pool (within 48 blocks) for each block. It needs flint and steel or a
  fire charge, and gets what is missing the smart-get way. `obsidian` places 10 obsidian instead. `enter` walks in when
  the portal is lit. It stays away from water and flammable builds, and tidies up the mold and any water or lava it left.
  See docs/portal/DECISIONS.md.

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
    says when it is done or gave up.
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
@depot fetch <item> [n]    take n out, never gathers (default 1 for tools/armor, else what is there up to a stack)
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
  - `@get` plans first: what you carry, then what the depot has (also the materials: raw iron and the one coal that
    smelts it), then crafting and smelting; it gathers only what is still missing, exact amounts, making the pickaxe it
    needs first. While gathering, when the inventory is nearly full, it stores what the job doesn't use in the depot
    and carries on. `@get cobblestone 64 nodepot` never uses the depot.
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

### Smart get, food and staying close

- `gatherBuffer` (default 0): extra of each gathered resource on top of the exact amount `@get` works out.
- `gatherRadius` (default 64): gathering prefers sources within this many blocks of where the task started, goes further
  only when nothing closer is known, and says so. 0 = no limit.
- Food: the bot eats what it carries when hungry. It leaves a task for food only when starving (or hurt and too hungry
  to heal): from the depot first, otherwise hunting nearby (never crops, hay or someone's named animals). Below
  `minimumFoodAllowed` (default 10 hunger points) it takes food along when it is at the depot anyway;
  `foodUnitsToCollect` (default 20) is how much it brings.
- Mob defense fights only close threats during a task and doesn't chase far. Smelting never uses a furnace that has
  someone else's things in it.
- Details: `docs/smart-get/FINDINGS.md` and `docs/smart-get/DECISIONS.md`.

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
@project remove all-duplicates               remove copies (same design, place and turn); keeps the one built furthest
```

Confirming the same design twice (repeated clicks on **Confirm**) no longer adds a copy. The Projects tab has a
**Remove copies** button (click twice).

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
  look** (or double-click), **List materials** (into the Activity tab), **Refresh**. While a design is being placed: **Rotate**,
  **Mirror X/Z**, **Forward/Back/Left/Right/Up/Down**, **Move here**, **Confirm**, **Cancel**.

### Generators (original designs)

`@gen` makes a design from your numbers and a seed, the same words always giving the same design, and puts it where
you look like `@schem place` does: a yellow outline with its front toward you, nothing built until you confirm.
Every design is made here, block by block; none is copied from a published build.
[Pictures of every style with two seeds](docs/previews/index.md).

```text
@gen wall <length> <height> [style] [seed]           curtain wall, length 5-256, height 6-48 (default 24 12 stone)
@gen house <width> <depth> [floors] [style] [seed]   timber-framed house, 5-31 x 5-25, 1-4 floors (default 9 7 2 oak)
@gen tower <radius> <height> [style] [seed]          round tower, radius 3-16, 8-64 high to the eaves (default 5 20)
@gen castle [size] [style] [seed]                    walls, 4 corner towers, gatehouse, keep; 28-96 or small/medium/large (32/40/56)
@gen statue <skin> [scale] [palette] [pose]          a player skin in blocks: scale 0.5-3 (1 = 32 tall), stand or wave
@gen confirm | cancel                                make it a project / drop it
@gen again                                           same design with another seed, in the same spot
@gen preview                                         where it is, what it is and its biggest needs
@gen nudge | rotate | mirror | here | materials ...  same as @schem nudge / rotate / mirror / here / materials
@gen styles                                          the styles, palettes and poses
```

Styles: walls, towers and castles `stone`, `sand`, `deepslate`, `overgrown`; houses `oak`, `spruce`, `dark_oak`,
`birch`. Without a seed a random one is picked and shown, so a design you like can be made again (`@gen wall 24 12
stone 4821`); `@gen again` keeps the numbers and style and tries another seed. Walls take `nolanterns` too.

Example, from nothing to a built wall:

```text
@depot set                 (once, standing among your chests)
@gen wall 24 12 overgrown  (look at the ground where it should go)
@gen confirm
@project 1 gather
@project 1 build
```

- **What you get:** walls with a stepped foot, pilasters and buttresses, sunk panels, a moulding at mid height,
  corbels and machicolations under a crenellated parapet, arrow slits, and on the inner side a walkway with a railing,
  lanterns and a ladder up (`overgrown` adds vines, bushes and crumbled leafy merlons; stones are weathered and mossy
  by noise); houses with a stone ground floor, timber-framed upper floors jettied out over brackets, white infill,
  shuttered windows, a steep stair roof with a cornice, a brick chimney with a smoking campfire, and furnished rooms
  joined by a ladder; towers with plank floors every 5 blocks, a lantern under each, a ladder, slits, an arched door
  and a cone roof; castles with curtain walls between four corner towers (entered from the wall walk), an arched gate
  between two small towers (the raised portcullis shows as an iron bar in the arch), a keep with corner turrets, and a
  path from the gate to the keep. Hidden insides are cobblestone, and a foundation goes under the whole footprint.
- **Statues:** head 8x8x8, body 8x12x4, arms and legs 4x12x4 pixels (slim arms 3 wide), one block per pixel at
  scale 1, on a stone-brick pedestal; the hat layer counts where it is drawn. Each block's colour is the average of
  its texture from the game's own resource packs, matched in OKLab. Add `dither` to mix two blocks for in-between
  colours, `slim` or `wide` to override the arm width.
  - **Skin:** `me` (yours), the name of a PNG in `.minecraft/altoclef/statues/` (64x64 or old 64x32, HD skins too),
    a player online on the server, or any player name (looked up from Mojang; downloaded skins are saved in that folder).
  - **Palettes:** `natural` (stone, wood, sandstone and wool the bot can gather; default), `terracotta`, `wool`,
    `concrete`, `all`. The bot can't dye blocks itself (except wool from sheep of that colour), so with terracotta and
    concrete put the coloured blocks in the depot, or swap them: `@schem substitute white_concrete white_wool`.
- **H screen, Generate tab:** pick wall/house/tower/castle/statue, set the numbers with **-** / **+** buttons, cycle
  style, skin, palette and pose, **New seed**, then **Place where I look**. While it's placed the right side shows a
  picture of it (front or from above) and its biggest needs, with **Confirm**, **Cancel**, **Rotate**, **Up/Down**,
  **Forward/Back/Left/Right**, **Here** and **New seed**.
- Designs are made on a background thread; colour matching and skin downloads never stall the game.

### Creeper sky farm

```text
@farm site                 save your current X/Z (stand or boat over deep ocean) as the farm centre
@farm status               site, build stage, ladder from the sea, missing materials
@farm materials            exact bill of materials from the design (have = inventory + depot + bank chests)
@farm gather               queue everything still missing; it all ends up in the depot (or the bank chests)
@farm build                build it (resumes at the saved stage after @stop); also repairs the ladder from the sea
@farm collect              empty the farm chests into the depot: up the ladder from the sea and back
@farm afk [minutes|off]    stand on the AFK platform so the farm runs; with minutes, auto-collect that often
@farm stash                put farm materials from the inventory into the depot (or the bank chests)
@farm options floors <n>   default 4
@farm options flight on|off
@farm options access ladder|none      the ladder from the sea up to the farm (default ladder)
@farm options collect <minutes>|off   auto-collect while AFK, 5-600 minutes (default off)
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
- **Ladder from the sea** (`@farm options access ladder`, the default): a second cobblestone pillar with a ladder on
  its west side, from the sea surface up to the corridor floor (Y=62 to Y=171 with the default height), on the farm's
  east side 10 blocks east and 1 block south of the centre (`@farm status` shows where its foot is). A cobblestone step
  at the water line lets you climb out of the sea onto it, and the corridor floor over it becomes a ladder too (the
  hatch), so one ladder runs from the water to the AFK platform. Fall down it and the rungs catch you.
- 4 floors need: 3219 cobblestone, 1024 wooden trapdoors, 181 ladders, 112 glass, 15 fences, 10 torches, 4 chests,
  4 hoppers, 8 buckets, plus 192 dirt for scaffold (removed at the end). 110 of the cobblestone and 110 of the ladders
  are the ladder from the sea (one is used twice: it holds the top of the column until the room's floor replaces it);
  with `access none` it is 3109 cobblestone and 71 ladders. `@farm materials` prints it for any floor count.

`@farm gather` needs a depot (or a furnace bank) to store into. It queues (via the command queue) `smelt charcoal`,
`smelt glass`, `get hopper`, `get bucket` (smelting at the furnace bank when there is one, otherwise with a single
furnace), the small parts, and then trapdoors, dirt and cobblestone in inventory-sized batches, each followed by
`@farm stash`. A full depot grows by itself (`depotAutoExpand`). After `@stop`, run `@farm gather` again: it re-queues
only what is still missing (inventory + depot + bank chests).

`@farm build` works stage by stage: first the ladder from the sea, then collection room/shaft/ladder, the hatch into
the corridor, hoppers (checked to face down), water basin, then per floor the blocks and its 8 water sources, then
trapdoors/roof/AFK platform, then scaffold removal. Before each stage it loads materials from the depot first, then the
furnace bank chest (it stops and asks for `@farm gather` when neither has them). It gets to the site with Baritone and
fills buckets in the ocean. Water comes from buckets: first from the ocean, then refilled at the room's basin.
Baritone settings it changes while building (`buildInLayers`, `buildIgnoreProperties`, `acceptableThrowawayItems` =
dirt, `allowPlace`, `breakFromAbove`, `buildIgnoreExisting`) are restored when it stops. Progress is in the action
bar and saved in `altoclef/creeper_farm.json`.

- **Building the ladder from the sea:** the bot swims to the column's foot, puts down the step, and then climbs as it
  builds, the way a player would: a cobblestone block on the pillar, a ladder on its west face, up one rung, and so on
  up to the room's height (digging out kelp or stray blocks in the way), then steps off on top of the pillar. It works
  from what is already there, so after a disconnect it carries on from the last rung. If it gets stuck (something in
  the way, out of cobblestone or ladders, no safe way down), it stops and says what is wrong and what to do.
- **Getting up and down:** once the ladder and its hatch are built, every trip up to the farm and back down to the
  depot (materials, `@farm collect`, `@farm afk`) is by that ladder: it climbs up and lets itself drop down the rungs.
  Meanwhile Baritone may not break or place blocks in the farm or the column, so nothing gets dug through.
- **Repairs:** each `@farm build` run checks the column once it is close enough to see it; missing blocks or a lost
  hatch ladder are put back first. Run `@farm build` near a finished farm to check it this way.
- **Without the ladder** (`@farm options access none`, or before it is built), `@farm build` goes up either with
  Meteor's **flight** module (below) or by letting Baritone pillar up with dirt. `@farm afk` and `@farm collect` then
  only start from inside the farm (go up yourself first); `@farm collect` fills your inventory and leaves the way down
  to you, and auto-collect is skipped (it says so and AFK carries on).

`@farm collect` goes up to the collection room, shift-clicks the farm chests into the inventory (one slot kept free),
comes down and stores it all in the depot (or the furnace bank's chest), and goes again while the chests still had
more. `@farm afk` goes up to the AFK platform and stands there until `@stop`; with auto-collect (`@farm afk 30`, or
`@farm options collect 30`) it empties the chests every 30 minutes and climbs back. Both resume after a disconnect.

Flight assist: if Meteor Client is installed and `@farm options flight` is on (default), and there is no finished
ladder from the sea, `@farm build` switches Meteor's `flight` module on (by reflection) only to fly straight up beside
the farm's pillar, places the first pillar block if there is none, and switches flight off again on landing (also on
`@stop`). It is not used for anything else; NoFall is never touched. Without Meteor it pillars up instead.

**H screen, Projects tab:** the farm is listed as a project (its **Gather**, **Build** and **Materials** run the
`@farm` commands). With it selected there are also **Collect**, **AFK**, **Auto** (cycles auto-collect off / 15 / 30 /
60 / 120 minutes), **Flight** and **Access** (ladder / none).

### Resume after a disconnect (job journal)

```text
@resume                    continue the unfinished job, and the queue that was waiting behind it
@resume anyway             start it here although it was running in another dimension
@resume dismiss            forget it
@resume status             show what is saved
```

- The running job (`@get`, `@smelt`, `@farm build`, `@farm afk`, `@farm collect`, `@project 1 build`,
  `@project 1 gather`, `@hunt`, `@armor`, `@furnaces build`, `@depot sort`, `@goto`, ...) and the commands still in
  the queue are saved per world in `altoclef/jobs.json`: at once when the job or its stage
  changes, and every 30 s while it runs (with progress such as `stage 3/9: walls (120 blocks left)`).
- Join the same world or server in the same dimension while nothing runs, and a toast says
  `Unfinished job: @farm build - stage 3/9: ...` / `Press H to resume`. H then opens the Commands tab, which shows it
  as a banner with **Resume** / **Dismiss** buttons. In another dimension the toast says where to go
  (`Go to the Nether to resume it`); `@resume anyway` starts it where you are.
- `"autoResumeSeconds": 30` in `altoclef/altoclef_settings.json` resumes by itself 30 s after joining (0, the
  default, asks).
- A disconnect or a death keeps the job (the queue waits instead of skipping ahead). A real finish, Stop (key, button,
  `@stop`) or Dismiss clears it. `@smelt` saves what is left (`@smelt iron_ingot 96` after 96 of 192 are done);
  `@farm build` continues at its saved stage.
- `@resume` still unpauses the bot after `@pause` (`@unpause` does too).
- `/altoclef <command>` runs any AltoClef command as a slash command (the reply comes as a toast, like for every
  command). With `"chatMessages": true` the old clickable chat buttons come back and use it.

### Worlds: which saved data belongs here

The depot, projects, job journal, furnace bank and creeper farm are saved per world. The world's key is:

- **Realm**: the Realm's id and world slot (`realm:<id>/<slot>`). A Realm's address changes on every join, so older
  versions saw a new world each time (`mp:40.75.138.141`, `mp:172.202.75.184`, ...).
- **Server**: the address you typed, lower case, without the default port (`mp:play.example.com`).
- **Singleplayer**: the world's name (`sp:New World`), as before.

The first start of this version merges keys saved by older versions: several `mp:<IP address>` keys are one Realm and
become one world (the newest depot wins; an older depot somewhere else stays under its old key; all projects are kept,
renumbered when needed). Joining a Realm then links that data to the Realm, with a toast "Recognised your world /
depot and N projects restored". Every file is backed up first as `<name>.bak-world-key`.

A world with no saved data is also recognised by its depot: when the chests and barrels of another saved world's depot
are where they were (same blocks at the same spots, once those chunks load), that world's data is linked here.

```text
@world                     this world's key and what is saved for it
@world list                every saved world, numbered
@world link <number|key>   that saved world is this one: its depot, projects and the rest move here
@world forget <number|key> delete a saved world's data (backed up first), or undo a link
```

**H screen, Depot tab, World...:** this world and the other saved worlds, with **Link to this world** and **Forget**.
See `docs/world-key/DECISIONS.md`.

### Keybinds (Options > Controls > Key Binds > "AltoClef", rebindable)

| Key | Action |
| --- | --- |
| `H` | Open the command screen |
| `J` | Point-to-command (camera ray, works in third person / Shoulder Surfing) |
| `Shift` + `J` | Go to the block you point at instead of getting/hunting it |
| `K` | Build nether portal: same as `@portal` (ignored while one is being built) |
| `` ` `` (backtick) | Stop bot: same as `@stop` (stops every task and clears the queue), shows "Bot stopped" |
| unbound | Show key hints (Shoulder Surfing) again for 6 s |

The old hard-wired `Ctrl` + `K` stop is gone (it also toggled Iris shaders); rebind "Stop bot" if you want
another key.

**Command screen (H):** tabs at the top (Commands, Depot, Projects, Generate, Activity; short names on narrow
screens); H reopens the tab used last (Commands when an unfinished job can be resumed, Activity after an error you have
not looked at yet). Commands tab: search box and item/mob grid (click to select, double- or right-click to Get/Hunt,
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
with a toast.

### Messages: toasts and the Activity tab (nothing in chat)

AltoClef writes nothing in chat, and typing an `@` command leaves nothing there either.

- **Toasts** (top right, at most three, they fade by themselves) show what matters now: the reply to a command
  you ran, a task you started finishing or failing ("Done: @get furnace 1 / Finished in 20 s"), something the bot
  needs from you ("Unfinished job: ... / Press H to resume", "Depot full (12 items left) / Run @depot expand 2"), and
  errors ("Something went wrong / See Activity on the H screen").
- **H screen, Activity tab:** everything AltoClef and Baritone said (the last 200 entries), newest first, with the time
  and a colour per level (grey detail, white info, green done, orange warning, yellow needs you, red error). Search
  box, a filter (**All** / **No details** / **Important** / **Errors**) and **Clear**. Click a long entry or an error
  to open it (errors show their stack trace), right-click to copy it, hover for the time and repeats. Routine
  chatter (inventory refreshes, Baritone's path messages) is only here. The game log (`logs/latest.log`) has all of
  it too.
- `"chatMessages": true` in `altoclef/altoclef_settings.json` prints the old chat lines again, next to the toasts
  (default `false`). Rules for code: `docs/NO-CHAT.md`.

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
