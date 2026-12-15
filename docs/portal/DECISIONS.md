# Nether portal key: decisions

Choices made without asking. Each says what was decided and why.

## What it builds on

1. **`ConstructNetherPortalBucketTask`'s casting, not the speedrun task.** `ConstructNetherPortalSpeedrunTask` is marked
   `@Deprecated`, builds a 14-block scaffold and pours one water source over the whole frame. It has many timers that
   work around its own failures. The bucket task casts one block at a time with `PlaceObsidianBucketTask`: a cup of
   throwaway blocks, lava in it, water poured on top, water picked up again. That is simpler and easier to check. But both
   tasks first look for a lava lake of 12 or more blocks and build next to it, so neither can build "where I stand". The
   new `BuildNetherPortalTask` (in `adris.altoclef.portal`) chooses its own site and uses `PlaceObsidianBucketTask` for
   each of the 10 frame blocks. The old tasks are unchanged, and BeatMinecraft still uses them.
2. **Fixed in `PlaceObsidianBucketTask` (this also helps BeatMinecraft):** the mold could be made of sand or gravel.
   Those fall when placed in mid-air, which leaves the cup open, so the lava runs out. The leaves filter also missed
   other flammable blocks, and magma could be used too. The mold now uses only throwaway blocks that don't fall, burn or
   hurt (`PlaceObsidianBucketTask.moldBlocks`).
3. **26.4 checks** (against the 26.4 jar with `javap`, and by compiling against it):
   - `LiquidBlock.shouldSpreadLiquid` still turns a lava source into obsidian when water touches it from above or from a side.
   - Filled buckets are used through the normal right click on a face. A filled bucket's raycast ignores fluids, so water
     clicked on the side of the cup's top block lands above the lava.
   - The block-state calls the planner uses exist in 26.4: `ignitedByLava`, `canBeReplaced`, `isFaceSturdy` and `FluidState.isSourceOfType`.
   - `InputConstants.KEY_K` exists. In 26.4 it is 14, not GLFW's 75, so the named constant is used.

## Where it builds

4. **Right where the player stands, or the nearest spot within 6 blocks** where it fits (`PortalPlan.findSite`, unit
   tested). A spot fits when it has:
   - a flat, solid floor of 3×4 blocks,
   - an empty 3×4×7 room above it (air, grass and flowers count as empty),
   - no water or lava within 2 blocks,
   - **nothing flammable within 3 blocks** (planks, logs, wool, leaves). Lava can light things about 3 blocks away, and a
     flammable block is most likely someone's build.

   If no spot fits, it stops and says "No room for a portal here".
5. **The portal stands on the ground; it is not dug into it.** The bottom frame row is placed on top of the floor, so the
   bot never breaks the ground or anything that was there before. Baritone is told not to break any block near the site
   that was there when the site was chosen. The portal is entered with one step up.
6. **One orientation:** the portal runs north–south and the bot works from its west side. `PlaceObsidianBucketTask`
   always stands on the -x side, and a single orientation keeps the layout simple to test.

## Getting what it needs

7. **Order:**
   - flint and steel (or a fire charge),
   - 2 buckets,
   - a water bucket,
   - mold blocks (as many as the cups need, plus 4 spare),
   - then a lava bucket before each block.

   Everything except lava goes through `SmartGetTask` (inventory, then depot, then craft, then gather). Mold blocks: dirt
   is fetched if there aren't enough throwaway blocks.
8. **Lava: from the nearest lava pool within 48 blocks for each block**, the speedrun way. A lava bucket in the depot is
   used only when no pool is that close. Smart get's order would go to the depot first, but the depot may be far away,
   and you asked for the pool. With no pool and no depot bucket, it stops with "Missing: lava".
9. **Water** must be in the inventory, in the depot, or within 48 blocks; otherwise it stops with "Missing: water bucket".
   A smart get that ends without the item is tried twice more, then it stops with "Missing: <item>".
10. **In the Nether the bucket method refuses** ("Water boils away in the Nether. Use @portal obsidian here").
11. **`@portal obsidian`** places 10 obsidian, with two throwaway corner blocks to hold the top row. Those are taken
    down again before it lights.

## Safety and tidying

12. Lava is only poured into a closed cup, while the bot stands one block to the side and one up. Before lighting, the bot:
    - picks up every water or lava source left in the cells that were empty,
    - takes down every block it put there (the mold, the scaffold and Baritone's pillars), top to bottom, so the inside is clear.
13. **Lighting:** from outside the frame. If the bot stands in the frame, it first steps 2 blocks west, so the fire is
    never on the player. Flint and steel is used first, then a fire charge.
14. **Stop:** the Stop key or `@stop` ends it at once, like any task. If it is stopped in the middle of a cast, a lava
    source can be left inside its closed cup. Run `@portal` again on the same spot to finish it.

## Key, button, messages

15. **K**, "Build nether portal" in the AltoClef controls category, can be changed in Controls. It does what `@portal`
    does. It is ignored while a screen is open or while a portal job is running.
16. **H screen:** a "Nether portal" button between Goto and Stop. It is labelled "Portal" when the screen is too narrow.
    It follows the Queue toggle like the other buttons.
17. **Messages (docs/NO-CHAT.md):**
    - At the start: the reply toast "Building a nether portal at x y z".
    - When done: "Done: @portal / Portal lit at x y z".
    - When something is missing: "Needs you: @portal / Missing: lava..."
    - Progress goes to the Activity tab.
18. **No playtest scenario:** `scripts/playtest.sh` does not exist on `26.4`, so none was added.
