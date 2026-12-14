package adris.altoclef.autopilot.core;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The ordered steps for a goal, with their status. Saved in {@code altoclef/autopilot.json}. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class Plan {
   public String goalId;
   public Map<String, String> goalArgs = new LinkedHashMap<>();
   public List<Step> steps = new ArrayList<>();
   public long createdAt;
   /** Bumped on every change, so screens can refresh cheaply. */
   public int version;

   public Optional<Step> byId(String id) {
      for (Step s : this.steps) {
         if (s.id().equals(id)) {
            return Optional.of(s);
         }
      }

      return Optional.empty();
   }

   /** The step that runs now or would run next: the first open step. */
   @JsonIgnore
   public Optional<Step> current() {
      for (Step s : this.steps) {
         if (s.isOpen()) {
            return Optional.of(s);
         }
      }

      return Optional.empty();
   }

   /** The first open step, or a blocked one if nothing else is left. */
   @JsonIgnore
   public Optional<Step> currentOrBlocked() {
      Optional<Step> open = this.current();
      if (open.isPresent()) {
         return open;
      }

      for (Step s : this.steps) {
         if (s.status == StepStatus.BLOCKED) {
            return Optional.of(s);
         }
      }

      return Optional.empty();
   }

   @JsonIgnore
   public boolean isComplete() {
      for (Step s : this.steps) {
         if (s.isOpen() || s.status == StepStatus.BLOCKED) {
            return false;
         }
      }

      return true;
   }

   /** Player skip. Returns false if there is no such open step. */
   public boolean skip(String id, String why) {
      Optional<Step> step = this.byId(id);
      if (step.isEmpty() || step.get().status == StepStatus.DONE || step.get().status == StepStatus.SKIPPED) {
         return false;
      }

      step.get().status = StepStatus.SKIPPED;
      step.get().skippedByUser = true;
      step.get().note = why;
      this.version++;
      return true;
   }

   /** Bring a skipped step back. */
   public boolean unskip(String id) {
      Optional<Step> step = this.byId(id);
      if (step.isEmpty() || step.get().status != StepStatus.SKIPPED) {
         return false;
      }

      step.get().status = StepStatus.PENDING;
      step.get().skippedByUser = false;
      step.get().problems = 0;
      step.get().note = null;
      this.version++;
      return true;
   }

   /** Swap a step with the one before it. A skipped step that is moved up is given another chance. */
   public boolean moveUp(String id) {
      for (int i = 0; i < this.steps.size(); i++) {
         Step s = this.steps.get(i);
         if (s.id().equals(id)) {
            if (s.status == StepStatus.SKIPPED) {
               this.unskip(id);
            }

            if (i == 0) {
               return s.status == StepStatus.PENDING;
            }

            this.steps.set(i, this.steps.get(i - 1));
            this.steps.set(i - 1, s);
            this.version++;
            return true;
         }
      }

      return false;
   }

   @JsonIgnore
   public int countWith(StepStatus status) {
      int n = 0;
      for (Step s : this.steps) {
         if (s.status == status) {
            n++;
         }
      }

      return n;
   }
}
