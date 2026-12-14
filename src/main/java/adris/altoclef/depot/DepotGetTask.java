package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.depot.plan.KeepPlanner;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.StorageHelper;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.Item;

/**
 * {@code @get} with a depot: take what the depot already has first, then gather the rest. While gathering, when the
 * inventory is nearly full, go back and store everything else (not the items being gathered, not the keep-list) in
 * the depot, then carry on. Without a usable depot this is just the gather task.
 */
public class DepotGetTask extends Task {
   private static final int MAX_STORE_TRIPS = 12;
   private final ItemTarget[] targets;
   private final Task gather;
   private DepotFetchTask fetch;
   private DepotStoreTask store;
   private boolean fetchDone;
   private int storeTrips;
   private int fetchedFrom;

   public DepotGetTask(ItemTarget[] targets, Task gather) {
      this.targets = targets;
      this.gather = gather;
   }

   private Item[] targetItems() {
      return Arrays.stream(this.targets).flatMap(t -> Arrays.stream(t.getMatches())).toArray(Item[]::new);
   }

   private boolean depotHasSome() {
      for (ItemTarget t : this.targets) {
         if (Depot.get().count(t.getMatches()) > 0) {
            return true;
         }
      }

      return false;
   }

   @Override
   protected void onStart() {
      this.fetch = null;
      this.store = null;
      this.fetchDone = !Depot.get().usable() || !this.depotHasSome() || StorageHelper.itemTargetsMet(AltoClef.getInstance(), this.targets);
      this.fetchedFrom = 0;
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

   /** Stacks a deposit would move (not the keep-list, not what we gather). */
   private int storable(AltoClef mod) {
      List<KeepPlanner.Stack> stacks = InventoryFacts.stacks(mod);
      Set<Integer> keep = KeepPlanner.keepSlots(stacks, KeepPlanner.parse(mod.getModSettings().getDepotKeep()));
      List<Item> gathered = Arrays.asList(this.targetItems());
      int n = 0;
      for (KeepPlanner.Stack s : stacks) {
         if (!keep.contains(s.slot()) && !gathered.contains(mod.getPlayer().getInventory().getItem(s.slot()).getItem())) {
            n++;
         }
      }

      return n;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (!this.fetchDone) {
         if (this.fetch == null) {
            this.fetchedFrom = mod.getItemStorage().getItemCountInventoryOnly(this.targetItems());
            this.fetch = new DepotFetchTask(this.targets).quiet();
         }

         if (!this.fetch.isFinished()) {
            this.setDebugState("Taking what the depot has first");
            return this.fetch;
         }

         this.fetchDone = true;
         int got = mod.getItemStorage().getItemCountInventoryOnly(this.targetItems()) - this.fetchedFrom;
         if (got > 0) {
            Debug.logMessage("Took " + got + " from the depot" + (this.isFinished() ? "." : "; gathering the rest."));
         }

         return null;
      }

      if (this.store != null) {
         if (!this.store.isFinished()) {
            this.setDebugState("Inventory full: storing in the depot");
            return this.store;
         }

         this.store = null;
         return null;
      }

      if (Depot.get().usable() && this.storeTrips < MAX_STORE_TRIPS && freeSlots(mod) <= 1 && this.storable(mod) >= 4
         && (Depot.get().freeSlots() > 0 || mod.getModSettings().isDepotAutoExpand())) {
         this.storeTrips++;
         Debug.logMessage("Inventory nearly full: storing the rest in the depot, then gathering on.");
         this.store = DepotStoreTask.all().except(this.targetItems()).quiet();
         return null;
      }

      this.setDebugState("Gathering");
      return this.gather;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.fetchDone && this.store == null && StorageHelper.itemTargetsMet(AltoClef.getInstance(), this.targets);
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DepotGetTask t && Arrays.equals(t.targets, this.targets);
   }

   @Override
   protected String toDebugString() {
      List<String> names = new ArrayList<>();
      for (ItemTarget t : this.targets) {
         names.add(t.toString());
      }

      return "Get " + String.join(", ", names) + " (depot first)";
   }
}
