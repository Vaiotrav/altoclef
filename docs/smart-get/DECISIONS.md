# Smart get: decisions

Choices made without asking (the user is often away). Each says what was decided and why. Causes are in
[FINDINGS.md](FINDINGS.md).

## `@get`

1. **A new task, `SmartGetTask`, replaces `DepotGetTask` inside `@get`.** `DepotGetTask` is left as it was (the depot
   session owns it); nothing uses it now. `@get ... nodepot` still means "never touch the depot": no taking, no storing,
   no coal or food from it (the farm queue relies on that).
2. **Plan first, from what is there now.** `GetPlanner` (plain Java, unit tested) works out the whole recipe chain:
   inventory first, then the depot, then craft or smelt, and gathers only what is still missing. The plan is made again
   whenever the task (re)starts, so after an interruption it simply continues from what is in hand.
3. **The recipe book** is AltoClef's own chain for the basics (planks from logs, sticks from planks, ingots from raw ore,
   crafting table, furnace, pickaxes) plus every recipe and mining tier the catalogue registers
   (`TaskCatalogue.plannerRecipes()` / `plannerTiers()`, recorded where the catalogue builds them). Anything the book
   does not know is treated as a raw resource and got by its catalogue task as before.
4. **One depot trip** takes everything the plan uses (for Case 2: 3 raw iron and 1 coal), then the missing raw
   resources are gathered cheapest pickaxe first (logs, then stone and coal, then iron), then AltoClef's own tasks craft
   and smelt with what is in hand. If the plan missed something, those tasks still get it themselves.
5. **Tools before long gathering.** A pickaxe the gathering needs is taken from the depot when one is stored (the cheapest
   that is good enough), otherwise made as soon as its materials are in hand and before the first resource that needs
   it (a stone pickaxe before raw iron). A pickaxe already carried counts.
6. **Exact amounts.** One coal per 8 smelts (coal, then charcoal, then a block of coal only when short); 3 ingots need 3
   raw iron; leftovers of one craft (4 sticks made, 2 used) serve the next. New setting `gatherBuffer` (default 0) adds
   that many of each gathered resource, never to what is taken from the depot.
7. **Stations.** A crafting table or furnace within 48 blocks (or the furnace bank, or one carried) is used; otherwise the
   plan includes making one.
8. **Storing while gathering** (inventory nearly full, depot in range): everything the plan touches, the targets, the
   planned tools, coal, charcoal, crafting table and furnace stay with the bot.

## Depot and fetching

9. **Fetch means fetch.** `@depot fetch` never gathers. With no count: 1 for unstackable items (tools, armor, weapons),
   otherwise what the depot holds, up to one stack. Asking for more than the depot holds takes what is there and says
   so up front (unless some containers were never opened: then it looks in them and reports what it found).
10. **Exact takes from a stack.** Taking 1 coal from a stack of 64 picks the stack up, drops what is wanted in the
    inventory one by one and puts the rest back (or the other way round when fewer go back), one click per container
    click delay (`containerItemMoveDelay`, 0.2 s): 3 clicks for 1 coal, at most about 34 clicks (about 7 s, taking 32
    of 64). If the take is interrupted (a mob, an emergency), the rest of the stack goes back before the chest closes.
    Small changes in `DepotFetchTask`, two hooks in `DepotVisitTask` (`workingWithCursor()`, `beforeClose()`), and
    `SlotHandler.forceAllowNextSlotAction()` made public for that last put-back click.
11. **H screen, Depot tab:** the quantity is per item: selecting another item sets the box to that item's default
    (empty box = default, shown as "auto"). Too much asked: `Qty` turns orange and the right panel says "Only N in the
    depot: Fetch takes N and stops". The tooltip shows what a double-click fetches.
12. **Only the depot.** `@get` never takes from other containers (`allowContainers` stays off). Smelting uses the
    furnace bank (the user's) or a single furnace; a furnace that held anything when the bot first opened it may be
    someone else's, so it is left alone and another is used or placed (`SharedFurnaces`).

## Fuel

13. **Burn times in 26.4** come from data-driven keys (`minecraft:cooking/time_coal` ...). The bot uses the vanilla
    values for those keys (`FuelMath`); a data pack that changes burn times is not read.
14. **`CollectFuelTask`** gets exactly the missing coal for the smelts asked, from the depot first (unless `nodepot`),
    mining only what the depot can't give. The target is fixed when it starts so it can't creep up.

## Food

15. **When to get food** (`FoodPlanner`, unit tested):
    - Carrying any food: never leave the task for more (it eats when hungry: `autoEat`).
    - Emergency (hunger 6 or less, or health 8 or less with hunger under 18 so it can't heal): take food from the depot,
      at any distance within `depotRange`; with none there, hunt nearby.
    - Top-up: carrying less than `minimumFoodAllowed` and within 24 blocks of the depot (there anyway): take some along.
      Not while a screen is open or a depot job runs, at most once a minute.
    - Otherwise nothing, whatever the settings say. Emergencies work even with `minimumFoodAllowed` 0.
16. **New defaults:** `minimumFoodAllowed` 10 (was 0 in code), `foodUnitsToCollect` 20 (was 0). The user's settings file
    keeps its own values (0 and 30): top-ups off, emergencies still handled.
17. **Food from the depot:** the most filling first, whole items, never junk that hurts (raw chicken, rotten flesh,
    spider eyes, poisonous potatoes, pufferfish, suspicious stew), chorus fruit, or golden apples.
18. **Starving hunts** stay within `gatherRadius` of the bot, never take crops, hay bales or berry bushes (on a shared
    server those are someone's farm), never a named or leashed animal, never wander, and stop at 12 hunger points.
    With nothing in reach it says so and tries again a minute later.

## Background chains and staying close

19. **Mob defense** fights only hostiles within 16 blocks while the player's task runs, and never chases further than 24
    blocks (40 when idle) from where the fight started. Running away, shields and low-health reactions are unchanged.
20. **Stay close:** new setting `gatherRadius` (default 64 blocks, measured in 3D from where the task started; 0 = no
    limit). Mining and chopping take the nearest source within it; only when none is known there do they go to the
    nearest anywhere, saying so once per resource and task ("No coal known within 64 blocks of where this task
    started: going to the nearest, 90 blocks from there"). Exploring for an unknown resource is said once too.

## Messages

21. `docs/NO-CHAT.md` did not exist when this was merged (checked again at the final merge with `26.4` at `f6cdd6a`). New lines use the existing log calls and are few: the plan
    when `@get` starts, a tool made first, going beyond the radius, a depot shortfall, a starving warning.
