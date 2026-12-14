package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.autopilot.McItems;
import adris.altoclef.autopilot.bridge.DepotAccess;
import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.tasksystem.Task;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Gathers a big amount of one item in batches: get a batch with AltoClef's own task for that item, put it in the depot
 * when the inventory fills up, repeat. Counts what is in the inventory and the depot.
 */
public final class GatherTask extends Task {
   private final String item;
   private final int target;
   private final int batchSlots;
   private final DepotAccess depot;
   private final Supplier<Map<String, Integer>> keep;
   private int batchGoal = -1;
   private Task batchTask;
   private Task storeTask;
   private String problem;

   public GatherTask(String item, int target, int batchSlots, DepotAccess depot, Supplier<Map<String, Integer>> keep) {
      this.item = ItemNames.bare(item);
      this.target = target;
      this.batchSlots = Math.max(1, batchSlots);
      this.depot = depot;
      this.keep = keep;
   }

   /** Why gathering can't go on (e.g. AltoClef has no way to get this item), or null. */
   public String problem() {
      return this.problem;
   }

   private int inventory() {
      return ItemNames.count(McItems.inventory(AltoClef.getInstance().getPlayer()), this.item);
   }

   private int total() {
      int depotCount = this.depot != null && this.depot.exists() ? ItemNames.count(this.depot.counts(), this.item) : 0;
      return this.inventory() + depotCount;
   }

   @Override
   protected void onStart() {
      this.batchGoal = -1;
      this.batchTask = null;
      this.storeTask = null;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.storeTask != null) {
         if (!this.storeTask.isFinished()) {
            this.setDebugState("Storing in the " + this.depot.name());
            return this.storeTask;
         }

         this.storeTask = null;
      }

      int total = this.total();
      if (total >= this.target) {
         return null;
      }

      int inv = this.inventory();
      boolean full = McItems.emptySlots(mod.getPlayer()) <= 1;
      if (full && inv > 0 && this.depot != null && this.depot.exists()) {
         Map<String, Integer> keep = this.keep.get();
         keep.put(this.item, 0);
         this.storeTask = this.depot.storeAllExcept(keep);
         this.batchGoal = -1;
         if (this.storeTask != null) {
            return this.storeTask;
         }
      }

      if (this.batchGoal < 0 || inv >= this.batchGoal) {
         int stack = ItemNames.stackSize(this.item);
         int batch = Math.min(this.target - total, this.batchSlots * stack);
         this.batchGoal = inv + Math.max(1, batch);
         String name = TaskCatalogue.taskExists(this.item) ? this.item : null;
         this.batchTask = name != null ? TaskCatalogue.getItemTask(name, this.batchGoal) : TaskCatalogue.getItemTask(McItems.target(this.item, this.batchGoal));
         if (this.batchTask == null) {
            this.problem = "AltoClef has no way to get " + ItemNames.pretty(this.item);
         }
      }

      this.setDebugState("Gathering " + ItemNames.pretty(this.item) + ": " + total + "/" + this.target);
      return this.batchTask;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.problem != null || AltoClef.getInstance().getPlayer() != null && this.total() >= this.target;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Gather " + this.target + " " + ItemNames.pretty(this.item);
   }
}
