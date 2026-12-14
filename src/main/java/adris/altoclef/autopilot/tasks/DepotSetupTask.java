package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.TaskCatalogue;
import adris.altoclef.depot.Depot;
import adris.altoclef.depot.DepotScanTask;
import adris.altoclef.tasks.construction.PlaceBlockNearbyTask;
import adris.altoclef.tasks.movement.GetWithinRangeOfBlockTask;
import adris.altoclef.tasksystem.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/**
 * Sets up AltoClef's depot at home: uses the chests and barrels already there ({@code @depot set}), or makes and places
 * a first chest. The depot grows by itself when it fills up ({@code depotAutoExpand}).
 */
public final class DepotSetupTask extends Task {
   private final BlockPos near;
   private BlockPos center;
   private Task scan;
   private boolean done;

   public DepotSetupTask(BlockPos near) {
      this.near = near;
   }

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      if (this.center == null) {
         this.center = this.near != null ? this.near : mod.getPlayer().blockPosition();
      }
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (Depot.get().exists()) {
         // Read what the containers hold, then it's ready.
         if (this.scan == null) {
            this.scan = new DepotScanTask(true);
         }

         if (this.scan.isFinished()) {
            this.done = true;
            return null;
         }

         this.setDebugState("Reading the depot chests");
         return this.scan;
      }

      if (Math.sqrt(mod.getPlayer().blockPosition().distSqr(this.center)) > 5) {
         this.setDebugState("Going home");
         return new GetWithinRangeOfBlockTask(this.center, 3);
      }

      if (!Depot.detect(mod, this.center, Depot.DEFAULT_RADIUS).isEmpty()) {
         Depot.get().set(mod, this.center, Depot.DEFAULT_RADIUS);
         return null;
      }

      if (!mod.getItemStorage().hasItem(Items.CHEST)) {
         this.setDebugState("Making a chest for the depot");
         return TaskCatalogue.getItemTask("chest", 1);
      }

      this.setDebugState("Placing the first depot chest");
      return new PlaceBlockNearbyTask(Blocks.CHEST);
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.done;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Set up the depot";
   }
}
