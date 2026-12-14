package adris.altoclef.chains;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.eventbus.EventBus;
import adris.altoclef.eventbus.events.TaskFinishedEvent;
import adris.altoclef.smartget.WorkArea;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.tasksystem.TaskRunner;
import adris.altoclef.ui.notify.Notifier;
import adris.altoclef.util.time.Stopwatch;

public class UserTaskChain extends SingleTaskChain {
   private final Stopwatch taskStopwatch = new Stopwatch();
   private Runnable currentOnFinish = null;
   private boolean runningIdleTask;
   private boolean nextTaskIdleFlag;
   /** quiet-ui: true while {@link #cancel} runs, so the task end is reported as stopped, not done. */
   private boolean cancelling;

   public UserTaskChain(TaskRunner runner) {
      super(runner);
   }

   private static String prettyPrintTimeDuration(double seconds) {
      int minutes = (int)(seconds / 60.0);
      int hours = minutes / 60;
      int days = hours / 24;
      String result = "";
      if (days != 0) {
         result = result + days + " days ";
      }

      if (hours != 0) {
         result = result + hours % 24 + " hours ";
      }

      if (minutes != 0) {
         result = result + minutes % 60 + " minutes ";
      }

      if (!result.isEmpty()) {
         result = result + "and ";
      }

      return result + String.format("%.3f", seconds % 60.0);
   }

   @Override
   protected void onTick() {
      if (AltoClef.inGame()) {
         super.onTick();
      }
   }

   public void cancel(AltoClef mod) {
      this.cancelling = true; // quiet-ui

      try {
         if (this.mainTask != null && this.mainTask.isActive()) {
            this.stop();
            this.onTaskFinish(mod);
         }

         mod.getTaskRunner().disable();
         mod.setStoredTask(null);
         mod.setPaused(false);
         Notifier.taskEnded(true, null); // quiet-ui: a paused task has no onTaskFinish; nothing to do if it ended above
      } finally {
         this.cancelling = false; // quiet-ui
      }
   }

   @Override
   public float getPriority() {
      return 50.0F;
   }

   @Override
   public String getName() {
      return "User Tasks";
   }

   public void runTask(AltoClef mod, Task task, Runnable onFinish) {
      this.runningIdleTask = this.nextTaskIdleFlag;
      this.nextTaskIdleFlag = false;
      this.currentOnFinish = onFinish;
      if (!this.runningIdleTask) {
         Notifier.taskStarted(task, task.toString()); // quiet-ui: named after the command that started it
         Debug.logDetail("User Task Set: " + task.toString()); // quiet-ui: routine, Activity tab only
      }

      mod.getTaskRunner().enable();
      this.taskStopwatch.begin();
      // Gathering for this task stays near where it starts (gatherRadius).
      if (mod.getPlayer() != null) {
         WorkArea.start(mod.getPlayer().position());
      }

      this.setTask(task);
      if (mod.getModSettings().failedToLoad()) {
         Debug.logWarning("Settings file failed to load at some point. Check logs for more info, or delete the file to re-load working settings.");
      }
   }

   @Override
   protected void onTaskFinish(AltoClef mod) {
      if (!this.runningIdleTask) {
         Notifier.taskEnding(); // quiet-ui: what the task says from here on is its outcome
      }

      boolean shouldIdle = mod.getModSettings().shouldRunIdleCommandWhenNotActive();
      if (!shouldIdle) {
         mod.getTaskRunner().disable();
         mod.getClientBaritone().getInputOverrideHandler().clearAllKeys();
      }

      double seconds = this.taskStopwatch.time();
      Task oldTask = this.mainTask;
      this.mainTask = null;
      if (this.currentOnFinish != null) {
         this.currentOnFinish.run();
      }

      boolean actuallyDone = this.mainTask == null;
      if (actuallyDone) {
         WorkArea.clear();
         if (!this.runningIdleTask) {
            // quiet-ui: "Done: @cmd" / "Stopped: @cmd" toast and Activity entry instead of the chat line.
            Notifier.taskEnded(this.cancelling, String.format("User task FINISHED. Took %s seconds.", prettyPrintTimeDuration(seconds)));
            EventBus.publish(new TaskFinishedEvent(seconds, oldTask));
         }

         if (shouldIdle) {
            AltoClef.getCommandExecutor().executeWithPrefix(mod.getModSettings().getIdleCommand());
            this.signalNextTaskToBeIdleTask();
            this.runningIdleTask = true;
            Notifier.taskIdle(); // quiet-ui
         }
      }
   }

   public boolean isRunningIdleTask() {
      return this.isActive() && this.runningIdleTask;
   }

   public void signalNextTaskToBeIdleTask() {
      this.nextTaskIdleFlag = true;
   }
}
