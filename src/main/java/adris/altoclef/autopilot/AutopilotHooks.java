package adris.altoclef.autopilot;

import adris.altoclef.Debug;

/**
 * The few calls AltoClef's own classes make into Autopilot. Each call site is one line marked {@code // autopilot}, so
 * merges with the main branch stay simple. Every hook is safe: an error here never reaches AltoClef.
 */
public final class AutopilotHooks {
   private AutopilotHooks() {
   }

   /** From the client entrypoint: load settings and saved plans, listen to ticks; load the catalog in the background. */
   public static void onClientInit() {
      try {
         Autopilot.get().init();
      } catch (Throwable t) {
         Debug.logWarning("Autopilot failed to start: " + t);
      }

      try {
         adris.altoclef.catalog.Catalog.get().init();
      } catch (Throwable t) {
         Debug.logWarning("Autopilot catalog failed to start: " + t);
      }

      try {
         adris.altoclef.ui.autopilot.AutopilotKeys.init();
      } catch (Throwable t) {
         Debug.logWarning("Autopilot screen key failed to register: " + t);
      }
   }

   /** From {@code AltoClef.stopTasks()} (Stop key, {@code @stop}, Stop button), before the tasks are stopped. */
   public static void onStopTasks() {
      try {
         Autopilot.get().onStopTasks();
      } catch (Throwable t) {
         Debug.logInternal("Autopilot stop hook: " + t);
      }
   }

   /**
    * From AltoClef's client tick, around the task runner: an error while Autopilot runs is logged and handled as a
    * problem of the current step instead of crashing the game. Returns false when the error is not Autopilot's to handle
    * (AltoClef then behaves exactly as before).
    */
   public static boolean handleTickError(RuntimeException e) {
      try {
         return Autopilot.get().onRunnerError(e);
      } catch (Throwable t) {
         return false;
      }
   }
}
