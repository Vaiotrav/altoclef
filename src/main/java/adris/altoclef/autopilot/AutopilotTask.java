package adris.altoclef.autopilot;

import adris.altoclef.Debug;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.tasksystem.TaskChain;
import java.util.function.Predicate;

/**
 * The one user task Autopilot runs. Each tick it asks {@link Autopilot} what to do and runs that task itself (instead of
 * returning it as a sub-task), so that
 * <ul>
 *   <li>a new step task replaces the old one even if AltoClef would call them "equal" (same item, new count),</li>
 *   <li>an exception in a step's task is caught and reported instead of crashing the game, and</li>
 *   <li>a short interruption (eating, a fight) is passed on without counting as a stop.</li>
 * </ul>
 */
public final class AutopilotTask extends Task {
   private TaskChain chain;
   private Task running;
   private boolean interrupting;

   @Override
   public void tick(TaskChain parentChain) {
      this.chain = parentChain;
      try {
         super.tick(parentChain);
      } catch (Throwable t) {
         Task failed = this.running;
         this.stopRunning(null);
         Autopilot.get().onTaskError(failed, t);
      }
   }

   @Override
   protected void onStart() {
   }

   @Override
   protected Task onTick() {
      Task next = Autopilot.get().nextTask(this);
      if (next != this.running) {
         this.stopRunning(next);
         this.running = next;
      }

      if (this.running != null) {
         Task r = this.running;
         try {
            r.tick(this.chain);
         } catch (Throwable t) {
            this.stopRunning(null);
            Autopilot.get().onTaskError(r, t);
         }
      }

      this.setDebugState(this.running == null ? "Thinking" : "Step: " + this.running);
      return null;
   }

   private void stopRunning(Task interruptTask) {
      Task r = this.running;
      this.running = null;
      if (r != null) {
         try {
            r.stop(interruptTask);
         } catch (Throwable t) {
            Debug.logInternal("Autopilot: stopping " + r + " failed: " + t);
         }
      }
   }

   @Override
   public void interrupt(Task interruptTask) {
      this.interrupting = true;
      try {
         super.interrupt(interruptTask);
      } finally {
         this.interrupting = false;
      }
   }

   @Override
   protected void onStop(Task interruptTask) {
      if (this.interrupting) {
         // Another chain (food, fighting, falling) takes over for a moment; the step continues afterwards.
         Task r = this.running;
         if (r != null) {
            try {
               r.interrupt(interruptTask);
            } catch (Throwable t) {
               Debug.logInternal("Autopilot: interrupting " + r + " failed: " + t);
            }
         }

         return;
      }

      this.stopRunning(interruptTask);
      Autopilot.get().onTaskStopped(this, interruptTask);
   }

   /** The step's task counts as our child for AltoClef's checks (crafting grid, eating only when hungry, ...). */
   @Override
   public boolean thisOrChildSatisfies(Predicate<Task> pred) {
      return pred.test(this) || this.running != null && this.running.thisOrChildSatisfies(pred);
   }

   @Override
   public boolean isFinished() {
      return Autopilot.get().goalComplete();
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof AutopilotTask;
   }

   @Override
   protected String toDebugString() {
      return "Autopilot";
   }
}
