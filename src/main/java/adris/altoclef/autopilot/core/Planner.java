package adris.altoclef.autopilot.core;

import adris.altoclef.autopilot.core.goals.GoalContext;
import adris.altoclef.autopilot.core.goals.GoalDefinition;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a goal into a plan and keeps the plan up to date as the world changes.
 *
 * <p>Re-planning keeps what happened so far: steps keep their status by id, skipped steps stay skipped, the player's
 * order (Move up) is kept, steps the world already satisfies are marked done, and state-based steps that came undone
 * (a tool broke, food ran low) open again.</p>
 */
public final class Planner {
   private Planner() {
   }

   public static Plan create(GoalDefinition goal, Map<String, String> args, Snapshot s, GoalContext ctx) {
      Plan plan = new Plan();
      plan.goalId = goal.id();
      plan.goalArgs = args == null ? new LinkedHashMap<>() : new LinkedHashMap<>(args);
      plan.createdAt = s.now;
      for (StepSpec spec : goal.steps(s, plan.goalArgs, ctx)) {
         plan.steps.add(new Step(spec));
      }

      updateStatuses(plan, s);
      plan.version++;
      return plan;
   }

   /** Re-plan from the current world, keeping statuses, skips and the player's order. */
   public static void refresh(Plan plan, GoalDefinition goal, Snapshot s, GoalContext ctx) {
      List<StepSpec> specs = goal.steps(s, plan.goalArgs, ctx);
      Map<String, Step> old = new HashMap<>();
      for (Step step : plan.steps) {
         old.put(step.id(), step);
      }

      // Old order for ids that are still wanted, new ids after the step that comes before them in the goal's order.
      List<String> order = new ArrayList<>();
      for (Step step : plan.steps) {
         if (containsId(specs, step.id())) {
            order.add(step.id());
         } else if (step.status == StepStatus.DONE || step.status == StepStatus.SKIPPED) {
            // Finished steps the goal no longer lists stay visible as history (e.g. a gathered material).
            order.add(step.id());
         }
      }

      for (int i = 0; i < specs.size(); i++) {
         String id = specs.get(i).id;
         if (order.contains(id)) {
            continue;
         }

         int insertAt = 0;
         for (int j = i - 1; j >= 0; j--) {
            int at = order.indexOf(specs.get(j).id);
            if (at >= 0) {
               insertAt = at + 1;
               break;
            }
         }

         order.add(insertAt, id);
      }

      List<Step> steps = new ArrayList<>();
      for (String id : order) {
         StepSpec spec = findSpec(specs, id);
         Step step = old.get(id);
         if (step == null) {
            step = new Step(spec);
         } else if (spec != null) {
            step.spec = spec;
            step.retired = false;
         } else {
            step.retired = true;
         }

         steps.add(step);
      }

      plan.steps = steps;
      updateStatuses(plan, s);
      plan.version++;
   }

   /** Mark satisfied steps done, reopen state-based steps that came undone, block steps that wait for the player. */
   public static void updateStatuses(Plan plan, Snapshot s) {
      for (Step step : plan.steps) {
         if (step.status == StepStatus.SKIPPED || step.retired) {
            continue;
         }

         if (step.spec.kind.oneShot) {
            if (step.status == StepStatus.BLOCKED) {
               step.status = StepStatus.PENDING;
            }

            continue;
         }

         boolean ok = StepCheck.satisfied(step.spec, s, step.wasDone);
         if (ok) {
            if (step.status != StepStatus.DONE) {
               step.status = StepStatus.DONE;
               step.finishedAt = s.now;
               step.note = step.startedAt == 0 ? "Already done." : null;
            }

            step.wasDone = true;
         } else if (step.status == StepStatus.DONE && !step.spec.kind.reopens) {
            // Stays done (gathered materials get used up by the build, new dark spots appear, ...).
         } else if (step.status == StepStatus.DONE) {
            step.status = StepStatus.PENDING;
            step.note = "Needed again.";
            step.problems = 0;
         } else if (waitsForPlayer(step.spec)) {
            step.status = StepStatus.BLOCKED;
         } else if (step.status == StepStatus.BLOCKED) {
            step.status = StepStatus.PENDING;
         }
      }
   }

   public static boolean waitsForPlayer(StepSpec spec) {
      return spec.kind == StepKind.NEEDS_USER || "true".equals(spec.arg("manual"));
   }

   private static boolean containsId(List<StepSpec> specs, String id) {
      return findSpec(specs, id) != null;
   }

   private static StepSpec findSpec(List<StepSpec> specs, String id) {
      for (StepSpec spec : specs) {
         if (spec.id.equals(id)) {
            return spec;
         }
      }

      return null;
   }
}
