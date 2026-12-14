# Smart get: why the bot looked dumb

Two real cases from the user's game log, the code paths behind them, and what caused each part. Line references
are to the code as it was on `26.4` at b9522f8 (before this work).

The world is a multiplayer server. The user's depot is two double chests at 611 152 -3188 and 611 153 -3188.

## Case 1: `@depot fetch wooden_pickaxe 64` ran off hunting chickens

What happened: the H screen's Depot tab ran `@depot fetch wooden_pickaxe 64`. The depot held exactly one wooden
pickaxe. The bot ran far away (the logged clutch targets went from y 152 down to y 62) while the food chain kept
logging `Blacklisting chicken jockey`. Settings at the time: `minimumFoodAllowed` 10, `foodUnitsToCollect` 30; the
player carried a few carrots.

### Cause 1.1: the food chain outranks every user task (the real hijack)

`FoodChain.getPriority()` returned **55** whenever the food in the inventory (hunger points: 3 per carrot) was below
`minimumFoodAllowed` (10). `UserTaskChain.getPriority()` is **50**, and `TaskRunner` always runs the highest
priority chain, so the user's fetch never got a tick:

```java
// FoodChain.getPriority()
if (!isLowHungerOnly() && (this.needsFood || cachedFoodScore < settings.getMinimumFoodAllowed())) {
   this.needsFood = cachedFoodScore < settings.getFoodUnitsToCollect();
   if (cachedFoodScore < settings.getFoodUnitsToCollect()) {
      this.setTask(new CollectFoodTask(settings.getFoodUnitsToCollect()));
      return 55.0F;
```

- It looked only at food *carried*, never at the actual hunger bar: a full hunger bar with three carrots still
  started a hunt.
- Once started it latched (`needsFood`) until 30 points were collected.
- It never looked in the depot for food, although the bot was standing at the depot.

### Cause 1.2: food collection has no range

`CollectFoodTask` hunts the closest cow/pig/chicken/sheep/rabbit the entity tracker knows, at any distance, and
wanders (`TimeoutWanderTask`) when it knows none. It also breaks hay bales within 300 blocks and harvests crops
within 96 blocks, which on a shared server can be other players' farms. Starting at the depot on a mountain
(y 152), it chased chickens down the mountainside. The "clutch targets" in the log are `MLGBucketTask` picking
landing spots while the bot dropped down ledges after them.

`blackListChickenJockeys` logged `Blacklisting chicken jockey` every tick while the nearest chicken carried a
rider, which is the repeated message in the log.

### Cause 1.3: the Depot tab always asked for 64

`DepotScreen` keeps one remembered quantity, `"64"`, for every item, so the fetch asked for 64 wooden pickaxes. A
pickaxe does not stack. `DepotFetchTask` itself does not gather: after taking the one pickaxe it finds no more and
finishes ("The depot ran out: still missing 63"). But the amount was wrong, the shortfall only showed up at the
end, and `@depot fetch <item>` without a count also defaulted to a full stack (64 coal when the depot holds 10).

## Case 2: `@get iron_pickaxe 1` mined a cave of coal and never smelted

What happened: the bot collected raw iron, then mined coal through a whole cave and came back with a stack. The
depot now holds `coal: 72` and `raw_iron: 3`, unsmelted; the pickaxe was never crafted. Restarting did not help.

The task tree: `GetCommand` → `DepotGetTask(iron_pickaxe)` → `CraftInTableTask(iron_pickaxe)` →
`CollectRecipeCataloguedResourcesTask` → `CollectIronIngotTask(3)` → `SmeltInFurnaceTask`, which since ec25930
hands the smelt to `BankSmeltTask` when a furnace bank is within 300 blocks, and otherwise runs
`DoSmeltInFurnaceTask`.

### Cause 2.1 (the coal loop): every fuel is worth 0 in 26.4

`ItemHelper.getFuelTimeMap()` builds the fuel table from each item's `COOKING_FUEL` component, but only accepts a
constant burn time:

```java
CookingFuel fuel = item.getDefaultInstance().get(DataComponents.COOKING_FUEL);
if (fuel != null && fuel.burnTime() instanceof ResolvableInt.Constant constant) { ... }
```

In 26.4 every vanilla fuel is declared with `Item.Properties.cookingFuel(ResourceKey<ContextIntProvider>)` (checked
with `javap -c` on `Items` and `Item$Properties`): `CookingFuel(ResourceKey, ResourceKey)` wraps the key with
`ResolvableInt.fromKey`, which builds a `ResolvableInt$Reference` to a data-driven value
(`minecraft:cooking/time_coal` = 1600 ticks, set in `ContextIntProviders.bootstrap`). No item has a `Constant`, so
the table is empty, and:

- `ItemHelper.getFuelAmount(coal) == 0`, `ItemHelper.isFuel(x) == false` for everything;
- `StorageHelper.calculateInventoryFuelCount() == 0` whatever the bot carries.

Effects:

- **Furnace bank path** (`BankSmeltTask.onTick`): `inventoryFuel()` is always 0, so with raw iron in hand it asks for
  `TaskCatalogue.getItemTask("coal", have + coal)`, where `have` is the coal already carried. Every coal it picks up
  raises the target by one: it mines coal until something stops it (the cave ran out, the inventory filled up).
  This matches the log exactly.
- **Single furnace path** (`DoSmeltInFurnaceTask.onTick`): `calculateInventoryFuelCount(mod) < fuelNeeded` is always
  true, so it returns `CollectFuelTask` forever and never reaches the furnace. The finished coal subtask keeps being
  ticked (`Task.tick` keeps a returned-equal subtask), and `MineAndCollectTask` keeps mining while it is ticked.

### Cause 2.2: `CollectFuelTask` mixes up coal and smelts

`CollectFuelTask(targetFuel)` asks for `ceil(targetFuel / 8)` coal but finishes only when the coal *count* reaches
`targetFuel` (a number of smelts): for 3 iron it wanted 4 coal instead of 1. `DoSmeltInFurnaceTask` also added one
extra smelt (`fuelNeeded + 1.0`), and neither path looked in the depot for coal.

### Cause 2.3: `@get` stored its own materials in the depot

`DepotGetTask` stores "everything but the target" in the depot when the inventory is nearly full
(`DepotStoreTask.all().except(targetItems())`). The target was only `iron_pickaxe`, so when the coal cave filled the
inventory it carried the **raw iron and the coal it was working with** back to the depot. That is why the depot holds
`raw_iron: 3` and `coal: 72`.

### Cause 2.4: the depot is only checked for the final item

`DepotGetTask` fetches from the depot once, at the start, and only the items asked for (`iron_pickaxe`). It never
looks for the materials (raw iron, ingots, coal, sticks, planks, cobblestone) or for the tools a step needs (a stone
pickaxe to mine iron). Everything below the top item is gathered from the world, so a restart re-mined raw iron
while 3 sat in the depot.

### What was not a cause

- `@get` never takes from other players' chests: `ResourceTask.allowContainers` defaults to false and no catalogue
  entry turns it on. The depot is the only storage it uses (kept that way).
- The recipe tree itself asks for exact amounts (3 raw iron for 3 ingots, 2 sticks for a pickaxe); only fuel was
  wrong.
- Tool requirements are handled (`MineAndCollectTask` crafts a stone pickaxe before mining iron), but always from
  scratch, never from the depot.

## Other things found on the way

- **Mob defense chases.** `MobDefenseChain` attacks "annoying" hostiles with `KillEntitiesTask(toKill.getClass())`:
  the closest mob *of that class* at any distance, at priority 65. A skeleton that backs off is chased away from
  the user's task.
- **Gathering drifts.** `MineOrCollectTask` always goes for the block nearest the *player*, so working through a vein or
  a cave pulls the bot along with no memory of where the task started, and nothing logs why it went far.
- **Hay bales and crops.** Food collection breaks hay bales and harvests crops it finds, which on a shared server are
  usually someone's build or farm.
- **Other players' furnaces.** Without a furnace bank, `DoSmeltInFurnaceTask` walks to the nearest furnace and takes
  whatever is in its output slot, and swaps out its input and fuel: on a shared server that can be someone else's.

## What changed

| Cause | Fix |
| --- | --- |
| 1.1 food chain outranks user tasks | `FoodChain` asks `FoodPlanner`: carrying any food never leaves the task; it goes for food only in an emergency (hunger 6 or less, or hurt and too hungry to heal), depot first; a quick top-up only when standing at the depot anyway. No latch. |
| 1.2 food anywhere, farms, log spam | Starving hunts use `CollectFoodTask.nearby`: within `gatherRadius`, no crops, hay or berry bushes, no named or leashed animals, no wandering, at most 12 points. The chicken jockey line is said once per chicken. |
| 1.3 Depot tab asked for 64 | `FetchAmounts`: 1 for tools, armor and weapons, otherwise what the depot has up to a stack, per item. Asking for more takes what is there and says so (message, orange `Qty`, a line in the right panel). `@depot fetch` takes exact amounts (1 coal out of a stack of 64). |
| 2.1 fuel worth 0 | `ItemHelper` reads 26.4's data-driven burn times from the vanilla table (`FuelMath.ticksForKey`). |
| 2.2 coal vs smelts | `CollectFuelTask` gets exactly the missing coal (1 per 8 smelts), from the depot first, fixed when it starts; the `+ 1` smelt is gone; the furnace bank uses it too. |
| 2.3 stored its own materials | `@get` is now `SmartGetTask`; when it stores, it keeps everything the plan touches. |
| 2.4 depot only for the final item | `GetPlanner` plans the whole chain: inventory, then depot, then craft or smelt, gathering only what is missing; one depot trip takes everything the plan uses (raw iron and the one coal). Pickaxes the gathering needs are taken from the depot or made first. |
| mob defense chases | During a user task only hostiles within 16 blocks are fought, and a fight never chases more than 24 blocks (40 when idle) from where it started. |
| gathering drifts | `MineOrCollectTask` takes the nearest block within `gatherRadius` of where the task started; only when there is none it goes further, and says why. |
| other players' furnaces | `SharedFurnaces`: a furnace that held something when the bot first opened it is left alone (another one is used or placed). |
