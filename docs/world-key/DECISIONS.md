# World keys: decisions

Why the depot and projects "didn't work": every join of the player's Realm used a new world key. Older versions
keyed online worlds by `ServerData.ip`, and for a Realm that is the address Mojang hands out for this join (four Azure
addresses in one day). The data files were fine; each join just looked like a new world.

## How worlds are keyed now

| World | Key | Source (checked with `javap` against 26.4) |
| --- | --- | --- |
| Realm | `realm:<id>/<slot>` | `RealmsConnect.connect(RealmsServer, ServerAddress)`; `RealmsServer.id`, `.activeSlot`, `.name` (mixin `RealmsConnectMixin`, `require = 0`) |
| Realm, id not captured | `realm-name:<name lower case>` | `ServerData.isRealm()`, `ServerData.name` (Realms build it with `RealmsServer.toServerData`, name = Realm name) |
| Server | `mp:<typed address, lower case, no :25565>` | `ServerData.ip` is the typed address for servers |
| Singleplayer | `sp:<level name>` | unchanged |

- **One place builds keys:** `adris.altoclef.world.WorldKey` (Minecraft side) and `WorldKeys` (pure, tested).
  `FurnaceBank.worldKey()` is kept for old callers and delegates. Depot, Projects (file and design folder), JobJournal,
  FurnaceBank and FarmSite all go through it.
- **The slot is part of a Realm's key:** a Realm has several world slots that are different worlds.
- **The mixin is optional (`require = 0`):** if a later Minecraft changes `RealmsConnect`, the game still starts and the
  Realm is keyed by name instead of crashing at load.
- **Aliases** (`altoclef/worlds.json`): old key -> key. Every store looks data up under the resolved key. Lookups are
  lock-free (an immutable snapshot) because stores call them while holding their own locks; linking runs on the client
  thread.

## Linking two worlds (merge rules)

- **Depot:** one per world and dimension. Where both have one, the newer (`setAt`) is filed under the new key and the
  older stays under the old key (nothing is deleted; `@world list` shows it as "older leftovers"; `@world link <old key>`
  would merge it again with the same rule). A dimension only the old world has moves over.
- **Projects:** all are kept. Ids that are taken get the next free number; each design is copied into the new world's
  folder under its new name and the original is renamed `<name>.bak-world-key`. A second creeper-farm entry is dropped
  (the farm's project entry is rebuilt from the farm site). A design being placed moves when the new world has none.
- **Job journal:** the newer job (`updatedAt`) wins; the other stays under the old key. After a link the journal looks
  at the world again, so "Unfinished job / Press H to resume" can still appear.
- **Furnace bank, creeper farm:** no time stamp, so the new world's entry stays if it has one; otherwise the old one
  moves.
- **Backups:** before any link or forget, every store file (`depot.json`, `projects.json`, `jobs.json`,
  `furnace_bank.json`, `creeper_farm.json`, `worlds.json`) is copied to `<name>.bak-world-key`, **once**: an existing
  backup is not overwritten, so the backup is always the state before the first change.
- **Forget:** removes the key's data from every store (after the backup) and any alias leading to it. Design files stay
  on disk. On an alias key it only removes the alias.

## Migration on first start (`v1-legacy-keys`, runs once, recorded in `worlds.json`)

1. Old server keys (typed address in any case, with `:25565`) are linked to their normalised form.
2. **Two or more `mp:<IPv4>` keys are one Realm.** They are merged into the key with the newest depot (for the reported
   files: `mp:172.202.75.184`, centre 245 118 -3879), and that key is recorded as the "old Realm" group. A single IP key
   is not grouped: someone may really play a server by typing its IP.
3. The first time the player joins a Realm with no data, the group is linked to that Realm, provided no other Realm has
   data yet. Toast: "Recognised your world / depot and N projects restored".

The design allows one depot per dimension, so older depots at other places stay under their old keys (decision 2a
of the task: "otherwise keep them under their old keys").

## Recognising a world by its depot

When a world's key has no data (depot, projects, furnace bank or farm; a job alone does not count):

1. On a Realm, at once: data under this join's address (`mp:<ip>`), under the Realm's name, or the old Realm group.
2. Otherwise every other saved world **of the same kind** (online worlds with online worlds, singleplayer with
   singleplayer) that has a depot in this dimension is a candidate. Once a second, the saved containers are compared with
   the loaded world (`DepotMatch`): wait until `min(3, containers)` positions are loaded; **match** when at least that
   many hold the same block as saved and at least 80% of the loaded ones do; **no match** when under half do, or when all
   are loaded without a match. A match links that world here (all matching worlds, if several do: they are the same
   world). Candidates are not aliases. Looking stops 30 minutes after joining or once the world has data.
- Singleplayer and online worlds never match automatically: a singleplayer copy of a Realm would otherwise take the
  Realm's data. `@world link` can still do it by hand.

## Commands and screen

- `@world`, `@world list`, `@world link <number|key>`, `@world forget <number|key>` (numbers from `@world list`).
- H screen, Depot tab, **World...** button: a small screen with this world, the other saved worlds, **Link to this
  world** and **Forget** (each clicked twice). Not a new tab: other sessions are changing the tab row, and this is
  rarely needed.

## Duplicate projects

- `@schem confirm` / `@gen confirm` of a placement that already is a project (same kind, source, name, dimension,
  position, turn and mirror) adds nothing: "Already saved as project #N; no copy added." `Projects.confirm()` checks it
  too.
- `@project remove all-duplicates` (also `remove duplicates`, `remove copies`) and **Remove copies** on the Projects tab
  (click twice) remove every copy, keeping the one built furthest (blocks placed, then layer), else the oldest.
  Removed copies' design files are deleted as with Remove. Duplicates are not removed automatically, also not when
  worlds are merged.

## `@equip` crash

The list argument holds catalogue names (`String`), not `ItemTarget`s, so `EquipCommand.call` threw
`ClassCastException`. Each entry is now turned into an `ItemTarget` (catalogue name, else item id). The armour aliases
also had `iron` and `gold` swapped and used `Item.toString()`; they now use the item ids.

## Not tested in game

There is no Minecraft client here. Tested: unit tests for keys, aliases, merges, the migration plan, project
renumbering, duplicates and the depot-match rule, plus a headless run of the real migration and Realm link
(`WorldRegistry`, all five stores, `.schem` files) on files shaped like the reported ones. Not tested: the Realm
mixin firing in a real Realm join, recognition by depot with real chunks, the World screen and button layout, the
`@equip` fix in game.
