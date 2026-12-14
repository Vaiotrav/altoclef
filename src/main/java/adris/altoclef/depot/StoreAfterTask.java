package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.tasksystem.Task;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.world.item.Item;

/**
 * Runs a job, then (if {@code when} holds) stores what it made of some items in the depot, e.g. what was just smelted.
 * What you carried of those items before the job stays with you.
 */
public class StoreAfterTask extends Task {
   private final Task job;
   private final BooleanSupplier when;
   private final Item[] items;
   private final String what;
   private DepotStoreTask store;
   private boolean jobDone;
   private boolean finished;
   private int before;
   private Map<Item, Integer> carriedBefore;

   public StoreAfterTask(Task job, BooleanSupplier when, String what, Item... items) {
      this.job = job;
      this.when = when;
      this.what = what;
      this.items = items;
   }

   @Override
   protected void onStart() {
      this.finished = false;
      this.store = null;
      if (this.carriedBefore == null) {
         AltoClef mod = AltoClef.getInstance();
         this.carriedBefore = new LinkedHashMap<>();
         for (Item item : this.items) {
            this.carriedBefore.put(item, mod.getItemStorage().getItemCountInventoryOnly(item));
         }
      }
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.finished) {
         return null;
      }

      if (!this.jobDone) {
         if (!this.job.isFinished()) {
            return this.job;
         }

         this.jobDone = true;
         if (!this.when.getAsBoolean() || !Depot.get().usable() || mod.getItemStorage().getItemCountInventoryOnly(this.items) <= 0) {
            this.finished = true;
            return null;
         }

         this.before = mod.getItemStorage().getItemCountInventoryOnly(this.items);
         this.store = DepotStoreTask.keeping(this.carriedBefore).quiet();
         return null;
      }

      if (this.store != null && !this.store.isFinished()) {
         this.setDebugState("Storing the " + this.what + " in the depot");
         return this.store;
      }

      int stored = this.before - mod.getItemStorage().getItemCountInventoryOnly(this.items);
      if (stored > 0) {
         Debug.logMessage("Stored " + stored + " " + this.what + " in the depot (" + mod.getModSettings().getCommandPrefix()
            + "depot fetch to take them, or the Depot tab of the H screen).");
      }

      this.finished = true;
      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof StoreAfterTask t && t.job.equals(this.job);
   }

   @Override
   protected String toDebugString() {
      return this.job.toString();
   }
}
