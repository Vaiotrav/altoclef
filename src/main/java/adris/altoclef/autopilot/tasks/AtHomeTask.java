package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.tasks.movement.GetWithinRangeOfBlockTask;
import adris.altoclef.tasksystem.Task;
import net.minecraft.core.BlockPos;

/** Walks home first, then runs the wrapped task there (furnace bank, crafting corner, ...). */
public final class AtHomeTask extends Task {
   private final BlockPos home;
   private final Task inner;
   private boolean arrived;

   public AtHomeTask(BlockPos home, Task inner) {
      this.home = home;
      this.inner = inner;
   }

   public Task inner() {
      return this.inner;
   }

   @Override
   protected void onStart() {
   }

   @Override
   protected Task onTick() {
      if (!this.arrived && this.home != null) {
         double d = Math.sqrt(AltoClef.getInstance().getPlayer().blockPosition().distSqr(this.home));
         if (d > 4) {
            this.setDebugState("Going home first");
            return new GetWithinRangeOfBlockTask(this.home, 2);
         }

         this.arrived = true;
      }

      return this.inner;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.inner.isFinished();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "At home: " + this.inner;
   }
}
