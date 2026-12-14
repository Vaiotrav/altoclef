package adris.altoclef.smartget;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.bank.FurnaceBank;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotFetchTask;
import adris.altoclef.depot.DepotStoreTask;
import adris.altoclef.smartget.plan.GetPlanner;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.StorageHelper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * {@code @get}, planned before it moves (see {@link GetPlanner}):
 *
 * <ol>
 *    <li>works out what the target and everything below it in the recipe chain needs, using the inventory first, then the
 *    depot, then crafting and smelting, and gathering only what is still missing (exact amounts, plus
 *    {@code gatherBuffer});</li>
 *    <li>takes everything the plan uses from the depot in one trip (raw iron and the one coal that smelts it, not just the
 *    finished item);</li>
 *    <li>gathers the missing raw resources cheapest pickaxe first, making each planned pickaxe as soon as its materials are
 *    in hand and before what needs it (a stone pickaxe before mining iron);</li>
 *    <li>then crafts and smelts with AltoClef's own tasks, which use what is in hand and get anything the plan did not
 *    foresee themselves.</li>
 * </ol>
 *
 * <p>Only the depot is taken from: never other containers (a shared server). When the inventory fills up while gathering it
 * stores what this job doesn't use in the depot, never anything the plan needs.</p>
 */
public class SmartGetTask extends Task {
   private static final int MAX_STORE_TRIPS = 12;
   /** A crafting table or furnace this close is used instead of making one. */
   private static final double STATION_RANGE = 48.0;
   private final ItemTarget[] targets;
   private final Task makeTask;
   private final boolean useDepot;
   private GetPlanner.Plan plan;
   private DepotFetchTask take;
   private boolean takeDone;
   private List<String> leaves = List.of();
   private int leafIndex;
   private String leaf;
   private int leafTarget;
   private Task leafTask;
   private Task toolTask;
   private DepotStoreTask store;
   private int storeTrips;
   private Item[] keep = new Item[0];
   private final Set<String> said = new HashSet<>();

   /**
    * @param makeTask the catalogue task for the targets (crafts and smelts; gets anything missing itself)
    * @param useDepot false for {@code @get ... nodepot}: never touch the depot
    */
   public SmartGetTask(ItemTarget[] targets, Task makeTask, boolean useDepot) {
      this.targets = targets;
      this.makeTask = makeTask;
      this.useDepot = useDepot;
   }

   // ------------------------------------------------------------------ plan

   private static String nameOf(ItemTarget t) {
      if (t.isCatalogueItem()) {
         return t.getCatalogueName();
      }

      return t.getMatches().length > 0 ? Depot.id(t.getMatches()[0]) : null;
   }

   private static boolean tableNearby(AltoClef mod) {
      return mod.getItemStorage().getItemCountInventoryOnly(Items.CRAFTING_TABLE) > 0
         || mod.getBlockScanner().anyFoundWithinDistance(STATION_RANGE, Blocks.CRAFTING_TABLE);
   }

   private static boolean furnaceNearby(AltoClef mod) {
      return FurnaceBank.get().usableFromHere(mod)
         || mod.getItemStorage().getItemCountInventoryOnly(Items.FURNACE) > 0
         || mod.getBlockScanner().anyFoundWithinDistance(STATION_RANGE, Blocks.FURNACE);
   }

   private GetPlanner.Plan makePlan(AltoClef mod) {
      Map<String, Integer> goals = new LinkedHashMap<>();
      for (ItemTarget t : this.targets) {
         String name = nameOf(t);
         if (name != null) {
            goals.merge(name, t.getTargetCount(), Integer::sum);
         }
      }

      boolean depot = this.useDepot && Depot.get().usable();
      GetPlanner.Options options = new GetPlanner.Options()
         .buffer(mod.getModSettings().getGatherBuffer())
         .pickaxe(StorageHelper.getCurrentMiningRequirement().ordinal())
         .stations(tableNearby(mod), furnaceNearby(mod))
         .depot(depot);
      return GetPlanner.plan(goals, GameRecipes.inventory(mod), depot ? Depot.get().totals() : Map.of(), GameRecipes.book(), options);
   }

   /** Never stored while working on this: everything the plan touches, the targets, the planned tools, fuel, stations. */
   private Item[] keepItems() {
      Set<Item> keep = new LinkedHashSet<>();
      for (String name : this.plan.involved()) {
         keep.addAll(Arrays.asList(GameRecipes.items(name)));
      }

      for (ItemTarget t : this.targets) {
         keep.addAll(Arrays.asList(t.getMatches()));
      }

      for (GetPlanner.Tool tool : this.plan.tools()) {
         keep.addAll(Arrays.asList(GameRecipes.items(tool.item())));
      }

      keep.addAll(List.of(Items.CRAFTING_TABLE, Items.FURNACE, Items.COAL, Items.CHARCOAL));
      return keep.toArray(Item[]::new);
   }

   private ItemTarget[] takeTargets(AltoClef mod) {
      List<ItemTarget> out = new ArrayList<>();
      for (Map.Entry<String, Integer> e : this.plan.take().entrySet()) {
         Item[] matches = GameRecipes.items(e.getKey());
         if (matches.length > 0 && e.getValue() > 0) {
            out.add(new ItemTarget(matches, mod.getItemStorage().getItemCountInventoryOnly(matches) + e.getValue()));
         }
      }

      return out.toArray(ItemTarget[]::new);
   }

   private String label() {
      return Arrays.stream(this.targets).map(t -> t.getTargetCount() + " " + String.valueOf(nameOf(t)).replace('_', ' ')).collect(Collectors.joining(", "));
   }

   private void sayOnce(String line) {
      if (this.said.add(line)) {
         Debug.logMessage(line);
      }
   }

   // ------------------------------------------------------------------ task

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      WorkArea.setDepotAllowed(this.useDepot);
      // Planned from what is there now: after an interruption it simply continues from what is in hand.
      this.plan = this.makePlan(mod);
      this.take = null;
      this.takeDone = !this.plan.takesFromDepot();
      this.leaves = this.plan.gatherOrder();
      this.leafIndex = 0;
      this.leaf = null;
      this.leafTask = null;
      this.toolTask = null;
      this.store = null;
      this.keep = this.keepItems();
      mod.getBehaviour().push();
      mod.getBehaviour().addProtectedItems(this.keep);
      if (!StorageHelper.itemTargetsMet(mod, this.targets)) {
         this.sayOnce("Get " + this.label() + ": " + this.plan.describe() + ".");
      }
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      // 1. One trip to the depot for everything the plan takes from it.
      if (!this.takeDone) {
         if (this.take == null) {
            this.take = new DepotFetchTask(this.takeTargets(mod)).quiet();
         }

         if (!this.take.isFinished()) {
            this.setDebugState("Taking from the depot what the plan uses");
            return this.take;
         }

         this.takeDone = true;
         if (!this.take.gotEverything()) {
            this.sayOnce("The depot had less than it listed; getting the rest another way.");
         }
      }

      // 2. Inventory nearly full: store what this job doesn't use.
      Task storing = this.storeIfFull(mod);
      if (storing != null) {
         return storing;
      }

      // 3. Gather what is missing, cheapest pickaxe first; each planned pickaxe is made before what needs it.
      Task gathering = this.gatherStep(mod);
      if (gathering != null) {
         return gathering;
      }

      // 4. Craft and smelt with what is in hand (anything the plan did not foresee is got by the task itself).
      this.setDebugState("Making " + this.label());
      return this.makeTask;
   }

   private Task gatherStep(AltoClef mod) {
      while (true) {
         if (this.leaf == null) {
            if (this.leafIndex >= this.leaves.size()) {
               return null;
            }

            String next = this.leaves.get(this.leafIndex);
            Task tool = this.toolFor(mod, this.plan.tierOf(next), next);
            if (tool != null) {
               return tool;
            }

            int amount = this.plan.gather().getOrDefault(next, 0);
            Item[] matches = GameRecipes.items(next);
            if (amount <= 0 || matches.length == 0 || !TaskCatalogue.taskExists(next)) {
               this.leafIndex++;
               continue;
            }

            this.leaf = next;
            this.leafTarget = mod.getItemStorage().getItemCount(matches) + amount;
            this.leafTask = TaskCatalogue.getItemTask(next, this.leafTarget);
            if (this.leafTask == null) {
               this.leaf = null;
               this.leafIndex++;
               continue;
            }
         }

         if (mod.getItemStorage().getItemCount(GameRecipes.items(this.leaf)) >= this.leafTarget) {
            this.leaf = null;
            this.leafTask = null;
            this.leafIndex++;
            continue;
         }

         this.setDebugState("Gathering " + this.leaf.replace('_', ' ') + " (" + mod.getItemStorage().getItemCount(GameRecipes.items(this.leaf)) + "/" + this.leafTarget + ")");
         return this.leafTask;
      }
   }

   /** The planned pickaxe for this tier, made now (its materials were gathered first); null when one is in hand. */
   private Task toolFor(AltoClef mod, int tier, String forWhat) {
      if (tier <= 0 || StorageHelper.getCurrentMiningRequirement().ordinal() >= tier) {
         this.toolTask = null;
         return null;
      }

      if (this.toolTask != null) {
         return this.toolTask;
      }

      for (GetPlanner.Tool tool : this.plan.toolsToMake()) {
         if (tool.tier() >= tier && TaskCatalogue.taskExists(tool.item())) {
            this.sayOnce("Making a " + tool.item().replace('_', ' ') + " first: " + forWhat.replace('_', ' ') + " needs it.");
            this.setDebugState("Making a " + tool.item().replace('_', ' '));
            this.toolTask = TaskCatalogue.getItemTask(tool.item(), 1);
            return this.toolTask;
         }
      }

      // Not planned (a resource the planner has no tier for): its gathering task gets its own pickaxe.
      return null;
   }

   private static int freeSlots(AltoClef mod) {
      int free = 0;
      for (int i = 0; i < 36; i++) {
         if (mod.getPlayer().getInventory().getItem(i).isEmpty()) {
            free++;
         }
      }

      return free;
   }

   private Task storeIfFull(AltoClef mod) {
      if (this.store != null) {
         if (!this.store.isFinished()) {
            this.setDebugState("Inventory full: storing what this job doesn't use in the depot");
            return this.store;
         }

         this.store = null;
      }

      if (this.useDepot && Depot.get().usable() && this.storeTrips < MAX_STORE_TRIPS && freeSlots(mod) <= 1
         && DepotStoreTask.storableStacks(mod, this.keep) >= 4 && (Depot.get().freeSlots() > 0 || mod.getModSettings().isDepotAutoExpand())) {
         this.storeTrips++;
         this.sayOnce("Inventory nearly full: storing what this job doesn't use in the depot, then carrying on.");
         this.store = DepotStoreTask.all().except(this.keep).quiet();
         return this.store;
      }

      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getBehaviour().pop();
   }

   @Override
   public boolean isFinished() {
      return this.store == null && StorageHelper.itemTargetsMet(AltoClef.getInstance(), this.targets);
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof SmartGetTask t && Arrays.equals(t.targets, this.targets) && t.useDepot == this.useDepot;
   }

   @Override
   protected String toDebugString() {
      return "Get " + this.label() + (this.plan != null ? " (" + this.plan.describe() + ")" : "");
   }
}
