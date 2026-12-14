package adris.altoclef.autopilot.core;

/** Status of a plan step. */
public enum StepStatus {
   PENDING,
   RUNNING,
   DONE,
   /** Skipped by the player, or by the watchdog after repeated problems (see {@link Step#note}). */
   SKIPPED,
   /** Waiting for the player (or for a feature that is not there yet). */
   BLOCKED
}
