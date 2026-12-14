package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.tasks.movement.GetWithinRangeOfBlockTask;
import adris.altoclef.tasksystem.Task;
import net.minecraft.core.BlockPos;

/** Goes near a spot and stays there for a while (farms only run while a player is close). */
public final class StayNearTask extends Task {
   private final BlockPos center;
   private final int range;
   private final long millis;
   private long arrivedAt;

   public StayNearTask(BlockPos center, int range, long millis) {
      this.center = center;
      this.range = range;
      this.millis = millis;
   }

   @Override
   protected void onStart() {
      this.arrivedAt = 0;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      double d = Math.sqrt(mod.getPlayer().blockPosition().distSqr(this.center));
      if (d > this.range + 2) {
         this.setDebugState("Going to the farm");
         return new GetWithinRangeOfBlockTask(this.center, this.range);
      }

      if (this.arrivedAt == 0) {
         this.arrivedAt = System.currentTimeMillis();
      }

      this.setDebugState("Staying near the farm (" + Math.max(0L, (this.millis - (System.currentTimeMillis() - this.arrivedAt)) / 1000L) + " s)");
      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.arrivedAt > 0 && System.currentTimeMillis() - this.arrivedAt >= this.millis;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Staying near " + this.center.toShortString();
   }
}
