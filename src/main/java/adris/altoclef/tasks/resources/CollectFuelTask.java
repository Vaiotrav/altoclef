package adris.altoclef.tasks.resources;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotFetchTask;
import adris.altoclef.smartget.WorkArea;
import adris.altoclef.smartget.plan.FuelMath;
import adris.altoclef.tasks.movement.DefaultGoToDimensionTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.Dimension;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.helpers.WorldHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Gets enough fuel in the inventory for {@code targetFuel} smelts: exactly the coal that is missing (1 per 8 smelts),
 * from the depot first, mined only when the depot has none.
 *
 * <p>Before, it was "done" only when the number of coal reached the number of smelts (4 smelts wanted 4 coal) and every
 * fuel was worth 0 in 26.4, so smelting kept sending the bot after coal.</p>
 */
public class CollectFuelTask extends Task {
   private static final Item[] COALS = new Item[]{Items.COAL, Items.CHARCOAL};
   private final double targetFuel;
   private int coalTarget;
   private DepotFetchTask depotFetch;
   private boolean depotTried;

   public CollectFuelTask(double targetFuel) {
      this.targetFuel = targetFuel;
   }

   private int smelts() {
      return Math.max(0, (int)Math.ceil(this.targetFuel - 1e-9));
   }

   private static double fuelHeld(AltoClef mod) {
      return StorageHelper.calculateInventoryFuelCount(mod);
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      // Fixed once: the coal held now plus what is missing, so the target can't creep up while mining.
      this.coalTarget = mod.getItemStorage().getItemCountInventoryOnly(Items.COAL) + FuelMath.coalStillNeeded(this.smelts(), fuelHeld(mod));
      this.depotFetch = null;
      this.depotTried = false;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      switch (WorldHelper.getCurrentDimension()) {
         case OVERWORLD:
            Task fromDepot = this.fromDepot(mod);
            if (fromDepot != null) {
               return fromDepot;
            }

            this.setDebugState("Collecting coal (" + this.coalTarget + ").");
            return TaskCatalogue.getItemTask(Items.COAL, Math.max(1, this.coalTarget));
         case END:
            this.setDebugState("Going to overworld, since, well, no more fuel can be found here.");
            return new DefaultGoToDimensionTask(Dimension.OVERWORLD);
         case NETHER:
            this.setDebugState("Going to overworld, since we COULD use wood but wood confuses the bot. A bug at the moment.");
            return new DefaultGoToDimensionTask(Dimension.OVERWORLD);
         default:
            this.setDebugState("INVALID DIMENSION: " + WorldHelper.getCurrentDimension());
            return null;
      }
   }

   /** Takes the missing coal (or charcoal) from the depot, once. Null when there is nothing to take there. */
   private Task fromDepot(AltoClef mod) {
      if (this.depotFetch != null) {
         if (!this.depotFetch.isFinished()) {
            this.setDebugState("Taking coal from the depot.");
            return this.depotFetch;
         }

         this.depotFetch = null;
         this.depotTried = true;
      }

      if (this.depotTried || !WorkArea.depotAllowed() || !Depot.get().usable()) {
         return null;
      }

      int missing = FuelMath.coalStillNeeded(this.smelts(), fuelHeld(mod));
      if (missing <= 0 || Depot.get().count(COALS) <= 0) {
         this.depotTried = true;
         return null;
      }

      int held = mod.getItemStorage().getItemCountInventoryOnly(COALS);
      Debug.logInternal("Fuel: taking " + missing + " coal from the depot for " + this.smelts() + " smelts.");
      this.depotFetch = new DepotFetchTask(new ItemTarget(COALS, held + missing)).quiet();
      return this.depotFetch;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof CollectFuelTask task ? Math.abs(task.targetFuel - this.targetFuel) < 0.01 : false;
   }

   @Override
   public boolean isFinished() {
      AltoClef mod = AltoClef.getInstance();
      // Enough fuel for the smelts; the coal count is a backstop for fuels the settings don't count.
      return fuelHeld(mod) + 1e-6 >= this.targetFuel
         || this.coalTarget > 0 && mod.getItemStorage().getItemCountInventoryOnly(Items.COAL) >= this.coalTarget;
   }

   @Override
   protected String toDebugString() {
      return "Collect Fuel: " + this.smelts() + " smelts";
   }
}
