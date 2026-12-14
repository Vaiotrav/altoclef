package adris.altoclef.autopilot.core.goals;

import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepKind;
import adris.altoclef.autopilot.core.StepSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Farms: build farm projects that are not built yet, then keep them going: empty the output chests into the depot when
 * they are due, and otherwise stay near the busiest farm so it keeps working (farms only run near a player).
 */
public final class FarmsGoal implements GoalDefinition {
   @Override
   public String id() {
      return "farms";
   }

   @Override
   public String title() {
      return "Farms";
   }

   @Override
   public String tagline() {
      return "Build farms, collect them, store the loot";
   }

   @Override
   public String icon() {
      return "wheat";
   }

   @Override
   public boolean continuous() {
      return true;
   }

   @Override
   public List<StepSpec> steps(Snapshot s, Map<String, String> args, GoalContext ctx) {
      List<StepSpec> steps = new ArrayList<>();
      for (Snapshot.ProjectView p : s.projects.values()) {
         if ("farm".equals(p.category) && !p.built) {
            steps.addAll(BuildGoal.projectSteps(p, s, ctx, "farms"));
         }
      }

      boolean any = false;
      Snapshot.FarmView idleAt = null;
      long soonest = Long.MAX_VALUE;
      for (Snapshot.FarmView f : s.farms.values()) {
         if (!f.registered) {
            continue;
         }

         any = true;
         if (f.due(s.now)) {
            steps.add(new StepSpec("farms.collect." + f.id, StepKind.COLLECT_FARM, "Collect " + f.name,
               "Its chests fill up; emptying them keeps the farm running.").arg("farm", f.id).icon("hopper"));
         } else {
            long next = f.lastCollectedMs + f.collectEveryMinutes * 60_000L;
            if (next < soonest) {
               soonest = next;
               idleAt = f;
            }
         }
      }

      boolean collecting = steps.stream().anyMatch(st -> st.kind == StepKind.COLLECT_FARM);
      if (collecting && s.depotExists) {
         steps.add(new StepSpec("farms.store", StepKind.DEPOT_STORE, "Store the loot in the " + ctx.depotName,
            "Keeps the inventory free for the next collection.").icon("chest"));
      }

      if (steps.isEmpty() && idleAt != null) {
         long minutes = Math.max(2L, Math.min(ctx.farmAfkMinutes, (soonest - s.now + 59_999L) / 60_000L));
         steps.add(new StepSpec("farms.run." + idleAt.id, StepKind.RUN_FARM, "Stay near " + idleAt.name + " (" + minutes + " min)",
            "Farms only work while a player is close by.").arg("farm", idleAt.id).arg("minutes", minutes).icon("clock"));
      }

      if (steps.isEmpty() && !any) {
         steps.add(new StepSpec("farms.pick", StepKind.NEEDS_USER, "Pick a farm in the Catalog",
            "Open the Catalog, choose a farm and press Get it. I build it and look after it.").arg("flag", "farms:picked").icon("book"));
      }

      return steps;
   }
}
