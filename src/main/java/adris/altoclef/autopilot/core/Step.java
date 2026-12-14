package adris.altoclef.autopilot.core;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** A step in a running plan: the spec plus what happened to it. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class Step {
   public StepSpec spec;
   public StepStatus status = StepStatus.PENDING;
   /** Problems seen while running this step (each one got a fix). At the limit the step is skipped. */
   public int problems;
   /** Last problem, why it was skipped, or what the player has to do. */
   public String note;
   public long startedAt;
   public long finishedAt;
   /** Skipped by the player (not by the watchdog). */
   public boolean skippedByUser;
   /** The step was done once; for steps that can come undone (food, tools) a lower bar applies until it is done again. */
   public boolean wasDone;
   /** The goal no longer lists this step; it stays in the plan as a record and is not checked again. */
   public boolean retired;

   public Step() {
   }

   public Step(StepSpec spec) {
      this.spec = spec;
   }

   public String id() {
      return this.spec.id;
   }

   public boolean isOpen() {
      return this.status == StepStatus.PENDING || this.status == StepStatus.RUNNING;
   }
}
