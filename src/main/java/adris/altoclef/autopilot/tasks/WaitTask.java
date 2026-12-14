package adris.altoclef.autopilot.tasks;

import adris.altoclef.tasksystem.Task;

/** Stands still for a while (Keep busy with nothing to do, healing). Other chains still eat and fight. */
public final class WaitTask extends Task {
   private final long millis;
   private final String what;
   private long startedAt;

   public WaitTask(long millis, String what) {
      this.millis = millis;
      this.what = what;
   }

   @Override
   protected void onStart() {
      this.startedAt = System.currentTimeMillis();
   }

   @Override
   protected Task onTick() {
      long left = Math.max(0L, this.millis - (System.currentTimeMillis() - this.startedAt));
      this.setDebugState(this.what + " (" + left / 1000L + " s)");
      return null;
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      return this.startedAt > 0 && System.currentTimeMillis() - this.startedAt >= this.millis;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return this.what;
   }
}
