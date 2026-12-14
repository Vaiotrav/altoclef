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
  `ProjectAccess` (implemented by `LocalProjects` until shared projects (`@projects`) land on `26.4`).
- `adris.altoclef.autopilot.tasks`: the few tasks AltoClef did not have (batch gathering, building a schematic with
  supplies from the depot, emptying farm chests, lighting an area, a crafting corner, a first depot chest).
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
- Builds use Baritone's builder with `allowPlace` on (as `@farm build` does); materials come from the depot first,
  then AltoClef gets them. No other Baritone setting is changed.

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
