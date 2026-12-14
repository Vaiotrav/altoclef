# Autopilot: decisions

Choices made while building Autopilot, Catalog and the Autopilot screen, with the reason for each. Newest
sections are added at the end of each part.

## Branches and merging

- Work lives on branch `autopilot`, created from `origin/26.4`. `origin/26.4` is merged in regularly (and before
  every push), so each `dist/altoclef-26.4-autopilot.jar` contains everything from `26.4`.
- Branch `library` (the built-in schematic library) did not exist yet when Part 1 was pushed; it is merged once it
  appears.
- The depot (`@depot`, `adris.altoclef.depot`) and the job journal (`altoclef/jobs.json`) landed on `26.4` while
  Part 1 was being written. Autopilot uses both directly: no copy of either exists in Autopilot.

## Code layout

- `adris.altoclef.autopilot.core` (and `.goals`, `.state`): all decisions, with no Minecraft classes. This is what
  the JUnit tests cover (`src/test/java/adris/altoclef/autopilot`).
- `adris.altoclef.autopilot`: the game side. `Autopilot` (controller), `AutopilotTask` (the one user task),
  `AutopilotCommand` (`@autopilot` / `@ap`), `StepRunner` (step -> AltoClef task), `Snapshots` (game -> plain facts).
- `adris.altoclef.autopilot.bridge`: `DepotAccess` (implemented by `AltoClefDepot` on top of `@depot`) and
  `SharedProjects` (Autopilot's view of AltoClef's own projects, `@projects`). Until projects landed on `26.4`, a
  stand-in list was used; see "Projects" at the end.
- `adris.altoclef.autopilot.tasks`: the few tasks AltoClef did not have (batch gathering, emptying farm chests,
  lighting an area, a crafting corner, a first depot chest).
- Shared AltoClef files are touched only by one-line hooks marked `// autopilot`:
  - `AltoClefCommands.init()`: registers `AutopilotCommand`.
  - `AltoClef.stopTasks()`: `AutopilotHooks.onStopTasks()` (so the Stop key pauses Autopilot instead of looking like
    a disconnect).
  - `AltoClef.onClientTick()`: `taskRunner.tick()` is wrapped; an exception is handed to
    `AutopilotHooks.handleTickError`, which handles it only while Autopilot runs (otherwise it is re-thrown exactly
    as before).
  - `AltoClefClientInit.onInitializeClient()`: `AutopilotHooks.onClientInit()`.

## Planning

- A goal turns a plain description of the world (`Snapshot`) into ordered steps, each with a one-line "why". The
  planner keeps step status by step id across re-plans (every 30 s and after every step), so skipped steps stay
  skipped, moved steps keep their order, new steps are inserted where the goal puts them, and steps the goal no longer
  lists are kept as records but not run ("retired").
- Steps check themselves against the world: a step that is already true is marked done without running (e.g. you
  already wear iron armor). Some kinds reopen when they become false again (tools broke, food ran low); gathering
  materials for a build does not reopen (the build uses them up on purpose).
- Goals: Progress, Base, Farms, Build, Keep busy. Farms and Keep busy never finish; they look for work again.
- Urgent upkeep (no pickaxe, food almost gone, a tool about to break) runs as a quick job before the next step of
  any goal except Keep busy (which does these itself). A quick job that fails waits 10 minutes before it is tried
  again, so a goal is never blocked by it.
- Items AltoClef cannot obtain by itself (`TaskCatalogue` has no task for them) become "Bring N x" steps that wait for
  the player instead of failing forever. `@autopilot done` (or the screen's button) confirms.

## Running steps

- `AutopilotTask` is the only user task. It runs each step's task itself instead of returning it as a sub-task:
  AltoClef treats two tasks for the same item as "equal" and would keep the old one (wrong count), and running it
  directly lets every exception in a step be caught, logged and handled as a step problem instead of crashing the
  game. AltoClef's own checks that walk sub-tasks (crafting grid, eating only when hungry) still see the step's task.
- When AltoClef's other chains take over for a moment (eating, fighting, MLG bucket), the step is interrupted, not
  stopped, and that time does not count against the watchdog.
- Builds run AltoClef's own project builder (`@project <id> build`: Baritone's builder, layer by layer, with
  Baritone's settings put back afterwards). Before that, Autopilot gathers what is missing, from the depot first.
  Autopilot itself changes no Baritone setting.

## Watchdog

- Rules: stuck (moved less than 2 blocks in 45 s), no progress (inventory and step progress unchanged for 5 min;
  15 min for smelting and building), walking in circles (80+ blocks walked inside an 8-block circle in 2 min with
  nothing gained), inventory full for 15 s while collecting, a needed tool missing, the step's task threw an error,
  the step's task gave up.
- Fixes, in order: walk a few blocks away then restart, restart, store in the depot (or throw away junk), get the
  missing tool. After 3 tries the step is skipped and the reason is written to the history in plain words
  ("Skipped after 3 tries: I keep walking in circles."). Limits are in `altoclef/autopilot_settings.json`.
- Errors outside the step (another AltoClef chain) while Autopilot runs: logged, counted as a step problem at most
  every 10 s; more than 30 in a minute pauses Autopilot.

## Survival

- Low health (6 = 3 hearts, setting `retreatHealth`) with a monster within 12 blocks: run away. Then wait until
  health is back to 14 (`healTo`) if there is food (AltoClef's food chain eats). Without any food, waiting does not
  help, so it carries on and the Keep busy/upkeep rules fetch food.
- Night in the Overworld with a known bed within 64 blocks (`maxBedDistance`) and no monster close: sleep through it.
  If sleeping does not work within a minute it is not tried again for 10 minutes.
- Lava and drops are left to Baritone's own safety rules and AltoClef's MLG bucket chain; Autopilot adds nothing that
  could fight them.
- Autopilot never flies and never switches Meteor modules. It runs only AltoClef and Baritone tasks, so Meteor's
  KillAura and NoFall keep working alongside it. (AltoClef's own `@farm build` can use Meteor flight; Autopilot does
  not run that task, so no setting is needed for it.)

## Pause, resume, disconnects

- The plan is saved per world in `altoclef/autopilot.json` (atomic write; a broken file is kept as
  `autopilot.json.broken` and a fresh one started). The job journal holds a single line, `autopilot resume`, so
  AltoClef's own `[Resume]` prompt, the H screen banner and `autoResumeSeconds` all work for Autopilot.
- After a disconnect or death, Autopilot continues by itself after a 10 s countdown (`autoResumeDelaySeconds`,
  `autoResume`); the Stop key during the countdown keeps it paused. `[Dismiss]` on the journal prompt keeps it paused.
- The Stop key, `@stop` and the Stop button pause Autopilot (the plan stays). `@pause` pauses it too and `@unpause`
  continues. Another command replacing Autopilot's task pauses it with "Another command took over".
- Starting a new goal while Autopilot runs keeps the same task (so the journal job is not ended); only the plan
  changes.

## Depot

- Storing keeps the player's own keep-list (`depotKeep`: tools, sword, 16 food, 64 torches, 64 scaffold blocks by
  default) and also never stores what the plan still needs, gear, beds, buckets, a shield, arrows and similar.
- Getting items for a step uses the depot's `DepotGetTask` (take from the depot first, store junk while gathering),
  the same as `@get`.
- The Base goal's "Set up the depot" uses the chests already near home (`@depot set`), or makes and places one chest;
  the depot then grows by itself (`depotAutoExpand`).

## Farms

- A farm is a set of output chests/barrels. Farms built by Autopilot get theirs from the build area; any existing
  farm can be added with `@autopilot farm add <name> [radius]` (depot and furnace bank chests are left out).
- Farms run only while a player is near, so the Farms goal stays near the busiest farm between collections.

## Build placement (before the Catalog's placement preview)

- A project without a position is built in front of the player: 2 free blocks between the player and the build,
  centred on the line of sight, at feet level. The chosen corner is written to the history.

## Catalog (Part 2)

### Code layout

- `adris.altoclef.catalog.core`: no Minecraft classes. Index parsing (`IndexParser`, format 1, unknown fields
  ignored), where files may come from (`Locations`), search and filters (`CatalogQuery`), materials against inventory
  and depot (`MaterialsCheck`), version warnings (`VersionCheck`), open licenses (`Licenses`), turning a GitHub file
  list into entries (`GitHubListing`), `catalog-sources.json` (`SourcesConfig`) and merging sources (`Merge`). Tested
  in `src/test/java/adris/altoclef/catalog/core`.
- `adris.altoclef.catalog`: `Catalog` (sources, background loading, downloads), `CatalogHttp` (https, saved copies),
  `GetIt` (download -> materials -> placement box -> project -> Build goal) and `CatalogCommands` (`@ap catalog`).
- No new hooks in shared AltoClef files: the catalog starts from the existing `AutopilotHooks.onClientInit()` and
  its commands are `@autopilot catalog ...`. The only shared-file change is a `processResources` block in
  `build.gradle` marked `// autopilot` that copies folder `library/` (from branch `library`) into the jar as
  `catalog/library/`.

### Sources, in order

1. **Built-in library** (branch `library`, `library/index.json`): bundled in the jar by the build. Its online index
   (`https://raw.githubusercontent.com/Vaiotrav/altoclef/library/library/index.json`) is checked for updates (at most
   every 6 hours); when it loads and has entries it is used, otherwise the jar's copy. A library file that can't be
   downloaded falls back to the jar's copy of the same entry. Branch `library` did not exist yet when Part 2 was
   pushed: the source then says "Not in this AltoClef build yet" and the next build after the merge bundles it.
2. **Lists** in `altoclef/catalog-sources.json` (`lists`): `index.json` files in the same format, from an https link
   or a path on this computer. One example ships in the jar and is written to `altoclef/catalog-example/index.json`:
   four stone rings by Greaby (CC0-1.0), pointing at their files on GitHub. Their size and stone count were read
   from the files themselves; they were saved by Minecraft 1.16 (data version 2580), which the list says.
3. **Community GitHub repositories** (`github` in the same file).

When two sources list the same file, the earlier source's entry is kept (so a list can describe community files
better). Entries are never mixed between sources.

Where files may be: a list from the internet may only point at `https` files. Only the jar's own library may use
files inside the jar (`resource:/catalog/...`), and only lists on this computer may use files on this computer.
Plain `http` is never used.

### Online sources chosen, and why

The brief allows sites with programmatic access allowed by their terms: a public API, direct-download links, or
GitHub repositories under open licenses. Chosen:

- **GitHub's REST API** (`api.github.com`, documented and public; unauthenticated use is allowed at 60 requests an
  hour) to read a repository's license and file list, and **raw.githubusercontent.com** for the files (direct
  links). A repository is used only while GitHub reports an open license for it (CC0, MIT, Apache, BSD, ISC, Zlib,
  Unlicense, 0BSD, CC-BY(-SA) 3.0/4.0, MPL, (L)GPL-3.0, WTFPL); this is checked again on every refresh, so a
  repository that drops its license disappears from the catalog.
- `DuskScorpio/Scorpio-File-Downloads` (CC0-1.0): about 85 Litematica files of technical farms by Scorpio (folder
  `Need Testing/` left out). Files whose names end in "by <name>" are credited to that person ("shared by
  DuskScorpio"). Cages, TNT dupers, mob switches, loaders, sorters and piston retracts are filed as utility, the
  rest as farms.
- `Greaby/minecraft-circles-schematics` (CC0-1.0): 64 flat circle guides, 1x1 to 64x64.

Every entry shows author, license and a link to the page that gets the credit. Files are downloaded from where
they are published when the player presses Get it; nothing third-party is in the jar (the example list holds only
links).

### Online sources rejected

- Schematic websites without an API whose terms do not allow automated downloading or scraping, or that need an
  account to download: Planet Minecraft, GrabCraft, minecraft-schematics.com, 9minecraft, ResourcePack.net,
  minecraftmaps.com, shulkr.com, mineschematic.com.
- CreateMod.com: schematics for the Create mod, not readable by Baritone, and no public API.
- BuiltByBit (and sellers there): paid marketplace.
- CurseForge: its API needs a personal key and its terms restrict passing files on.
- Modrinth: no schematic project type (and `modrinth.com` was blocked in this build session).
- Storage Tech 2 archive: its sites (`storage-tech-2.github.io`, `storage-tech-2-github-io.pages.dev`) were blocked
  in this build session, so terms and per-design licenses could not be checked. It can be added later as a list or
  a GitHub source if its license allows.
- GitHub collections without a license (no license means all rights reserved): BavouilleDev, eternum, DaPiCu,
  jacob124373, IfNullThenVoid, DevRedOWL, cornernote and similar; JahelCuadrado/schematic-vault; the rom1504 dataset
  (collected from other sites, so the files' own terms are unknown).

### Network

- `HttpURLConnection` (part of every Java runtime), https only, following redirects only within https. The
  User-Agent is generic (`AltoClef-Autopilot-Catalog/1`); nothing about the player is sent.
- Every answer is saved in `altoclef/catalog-cache/http/` and asked for again with its ETag, so unchanged lists cost
  almost nothing (GitHub does not count those answers against its hourly limit). Saved copies are used for: library
  6 hours, lists 1 hour, GitHub file lists 12 hours, schematic files 1 day, preview images 1 week.
- Game start loads only what needs no internet (the jar's library, lists on this computer, saved copies). The
  catalog looks online when it is opened (at most every 10 minutes) and when Refresh is pressed.
- When a site says "too many requests" (GitHub's 403 or 429 with its limit headers), the catalog waits as long as it
  asks (at most 2 hours) and shows the saved copy meanwhile. After a failed download a normal check waits 30 minutes
  before trying again; Refresh tries at once.
- Index files up to 4 MB, GitHub file lists up to 16 MB, schematics up to 16 MB, images up to 4 MB.
- `checkCatalogUpdates: false` in `autopilot_settings.json` turns off all online checks (saved copies stay).
  Get it still downloads the file you asked for.

### Get it

- Download (or copy) the file to `schematics/altoclef-catalog/<source>/<entry id>.<litematic|schem|schematic>`,
  next to Baritone's and Litematica's own schematics, then read it with AltoClef's schematic reader (the one `@schem`
  uses; Baritone's readers were used before projects landed). The file decides the
  size and the materials (one item per block, two for double slabs); items only the index lists (water or lava
  buckets, spawn eggs) are kept. What a file holds is remembered by its SHA-256 in
  `altoclef/catalog-cache/details.json`.
- Materials are compared with the inventory plus the depot. Items AltoClef can't get by itself are marked "bring
  these yourself".
- The placement is AltoClef's own placement being made (the one `@schem place` makes, drawn as a yellow outline with
  the bottom layer and an arrow out of the front): where the player looks, front toward them. "Here" puts it where
  you look now (like `@schem here`). Before projects landed this was a Baritone selection box.
- Build here confirms it (like `@schem confirm`), so it becomes one of AltoClef's projects. Autopilot keeps the
  catalog facts next to it (requirements, output, author, license, link) and starts
  `@autopilot start build <project>`, so the job journal records it like any other goal: Autopilot gathers what is
  missing (from the depot first) and builds it. Farms are then added to the farm list.
- One placement at a time per world (AltoClef's rule). Leaving the world or the dimension does not remove the
  outline (it is saved with the world's projects); coming back shows it as Get it again.

### Shown to the player

- Verified status in words: "tested" (game test), "checked design", "untested". Community files are always
  "untested".
- Version warning: farms made for another version get a strong warning (mechanics change between versions); builds
  a mild one (a few blocks may have changed); entries without a version warn only for farms.

## The Autopilot screen (Part 3)

### Code layout

- `adris.altoclef.ui.autopilot.layout`: the whole screen as plain layout code, with no Minecraft classes.
  `AutopilotLayout.build(model, view, measure, width, height)` returns a `Scene`: a list of elements (fills, text,
  buttons with an action and a tooltip, list rows, progress bars, items, icons, pictures, scroll areas). One view
  class per tab (`HomeView`, `PlanView`, `CatalogView`, `FarmsView`, `HistoryView`) plus `TutorialView`. `UiModel` is
  what the screen shows; `ViewState` is what the player picked (tab, filters, search, selection, scroll positions,
  two-click confirmations) and handles the actions that only change the view.
- `adris.altoclef.ui.autopilot`: the game side. `AutopilotScreen` draws the scene with `GuiGraphicsExtractor` and runs
  the actions. `ScreenModel` fills `UiModel` from `Autopilot`, `Catalog` and `GetIt` (at most every 250 ms, or at
  once when one of them changes). `PreviewTextures` turns catalog previews into textures. `AutopilotKeys` registers
  the U key.
- The same layout code draws the mockups in `docs/autopilot/screens/` with Java2D (`MockupRenderer` in the tests).
  `MockFont` reads Minecraft's own font from the game jar, so text is measured exactly as in the game. `LayoutTest`
  builds every tab in every state at GUI scales 2, 3 and 4 on 2560×1440 and checks that everything is inside the
  panel, every button has a tooltip and its label fits, no text, button, item or picture overlaps another, clickable
  things never overlap, and scrolling stays in range.
- Hooks in shared files, each marked `// autopilot`:
  - `ScreenTabs.Tab.AUTOPILOT`: the H screen gets an "Autopilot" tab. It is the first constant, so no existing line
    changed (the Projects and Generate tabs planned on `26.4` merge in after Depot). As with Depot, H reopens the tab
    used last.
  - The U key is registered from the existing `AutopilotHooks.onClientInit()`; no new hook.
  - `en_us.json` gets `key.altoclef.autopilot` (JSON has no comments).

### Choices

- **Own drawing instead of vanilla buttons.** One layout serves the game and the mockups, so the pictures show what
  the game draws. Vanilla buttons have no icons, colours per kind, or two-click confirmation. Only the search box is
  a vanilla `EditBox` (typing, cursor, selection, clipboard); it is moved to the layout's search field every frame.
- **The game keeps running** while the screen is open (`isPauseScreen` false, like the H screen), so Autopilot keeps
  working while you look.
- **Buttons use Autopilot's own commands** where one exists (`@autopilot start|pause|resume|stop|skip|unskip|up|done`),
  through AltoClef's command executor: the same path as typing them, so the job journal and history record them.
  Farm, catalog and Get it buttons call `Autopilot`, `Catalog` and `GetIt` directly and confirm in chat plus a toast.
- **Two clicks** for what is hard to undo: Stop (ends the goal; Pause keeps it), Remove farm, and switching to another
  goal while one runs. The first click turns the button into "Sure?" for 4 seconds.
- **Keys.** U was free (taken: AltoClef H, J, Shift+J, backtick; Shoulder Surfing Z, Left Alt, N, J, F5; Meteor Right
  Shift). It is in the "AltoClef" key category and can be changed there. Inside the screen U closes it, the Stop key
  pauses (exactly as in the game: `@stop`, which Autopilot treats as a pause) and H opens AltoClef's command screen.
  While the search box has focus these keys type letters instead.
- **First run.** The 5-page tour opens the first time the screen opens (once per game start, until it is finished or
  skipped; then `firstRunDone` is saved in `autopilot_settings.json`). Help in the top bar shows it again, and the
  empty Home card offers "Take the tour".
- **Preview pictures.** The catalog's PNG previews are loaded through the catalog's cache and handed to the texture
  manager with `Base64TextureProvider2d` (26.4 has no `DynamicTexture`). A file must be a PNG of at most 4096 pixels a
  side; at most 24 pictures are kept and older ones are released. A picture that can't load shows why in its place.
- **Placing a build.** The arrows in the Get it bar move the yellow outline one block relative to where you look
  (left, right, away, closer: the same words as `@schem nudge`, mapped by `Footprint.direction`, tested); Up and Down
  move it a block; Turn gives it a quarter turn; Here puts it where you look. When the bar is too narrow (GUI scale 4)
  Turn, Here and Show me go on a second row. While the outline waits for Build here and no screen is open, the action
  bar says every 4 seconds: "The yellow outline shows where X goes. Press U to build it there, move it or cancel."
- **Size.** The panel is at most 820×480 GUI pixels, centred. At GUI scale 4 on 2560×1440 (640×360) it fills the
  screen minus a margin; at scale 2 it sits in the middle. Lists scroll with the wheel or by dragging their bar. Long
  names are cut with "..." and the whole text is in the tooltip.

### Not checked in the game

The screen has been checked by unit tests and the mockups only. Drawing, clicks and keys use 26.4 methods checked
with javap (`GuiGraphicsExtractor.fill/outline/fillGradient/text/item/blit/enableScissor`, `setTooltipForNextFrame`,
`requestCursor`, `EditBox`, `ConfirmLinkScreen.confirmLinkNow`, `SimpleSoundInstance.forUI`), but nobody has
opened it in a real game yet.

## Projects (after `26.4` d2d4662)

Projects and schematic files (`@schem`, `@projects`, `@project`, `altoclef/projects.json`) landed on `26.4` in
d2d4662 and were merged into `autopilot` (8571656). Autopilot now uses them, and its stand-ins are gone.

- **One project list.** `SharedProjects` (in `autopilot.bridge`) reads AltoClef's `Projects` for the current world.
  A project made with `@schem confirm` can be built with `@autopilot start build <id>`, and one made by Get it shows in
  `@projects`. The creeper farm site, which `@projects` also lists, is left out: it is not built from a design.
- **What Autopilot keeps itself.** Only what the project list has no place for: the catalog entry, category,
  requirements, output per hour, author, license, link, and when it was built. It is stored in Autopilot's world
  state under the project's number.
- **Gathering, then building.** The Build goal still makes one step per material, so you can see and skip each one.
  The numbers come from the project's own count of what is still missing (`ProjectGatherTask.remainingNeeds`), so a
  half-built project asks only for the rest. The build step runs `ProjectBuildTask` (the same as
  `@project <id> build`), which takes materials from the depot or the furnace bank, checks the dimension, and stops
  with a reason in chat when it can't go on. Autopilot reports how far it got ("Building stopped at 40%") and the
  watchdog treats it like any other step.
- **Flight stays off.** Projects made by Get it keep AltoClef's default, flight off, so Autopilot builds legit.
  `@schem options flight on` can still turn it on for one project.
- **Reading files.** The catalog reads files with AltoClef's schematic reader, the same as `@schem`, so a file the
  catalog shows can always be built. Catalog files read before the switch are read again once (the saved details
  record which reader made them).
- **Old projects.** Projects from the stand-in list (made by Get it before the switch) are moved into AltoClef's list
  the first time you join that world: the file is placed again at the same corner, without a turn, and confirmed.
  Old records kept no dimension, so they go to the overworld (the old Get it worked only where you stood, nearly
  always there). This waits while something is being placed with `@schem`, and the history says what was moved.
- **Removed:** the stand-in project list (`ProjectAccess`, `LocalProjects`), Autopilot's own schematic builder and
  file reader (`BuildSchematicTask`, `autopilot.tasks.SchematicFiles`) and its placement maths (`Placement`). Their
  tests went with them, except the torch planner's (`TorchPlannerTest`).
- **Merge.** `26.4` and `autopilot` both changed the command list in `AltoClefCommands`. Autopilot's registration is
  now a line of its own after `26.4`'s list (still marked `// autopilot`), so later merges don't conflict there.
- **Not checked in the game:** Get it with the shared outline (move, turn, Here, Build here), Autopilot running
  `ProjectBuildTask` as a step, and moving old projects. They compile against `26.4`'s own project code and the
  logic around them is unit-tested, but nobody has run them in a real world yet.
