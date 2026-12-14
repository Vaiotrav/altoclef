package adris.altoclef.autopilot.core.goals;

import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepKind;
import adris.altoclef.autopilot.core.StepSpec;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** Build a project: gather every material (inventory + depot), then build it. Farms are added to the farm list after. */
public final class BuildGoal implements GoalDefinition {
   @Override
   public String id() {
      return "build";
   }

   @Override
   public String title() {
      return "Build";
   }

   @Override
   public String tagline() {
      return "Gather everything, then build a project";
   }

   @Override
   public String icon() {
      return "bricks";
   }

   @Override
   public List<StepSpec> steps(Snapshot s, Map<String, String> args, GoalContext ctx) {
      String projectId = args == null ? null : args.get("project");
      Snapshot.ProjectView p = projectId == null ? null : s.projects.get(projectId);
      if (p == null) {
         List<StepSpec> steps = new ArrayList<>();
         steps.add(new StepSpec("build.pick", StepKind.NEEDS_USER, "Pick something to build",
            "Open the Catalog and press Get it, or make a project with the project tools.").arg("flag", "build:picked").icon("book"));
         return steps;
      }

      return projectSteps(p, s, ctx, "build");
   }

   /** Gather (one step per material), build, and for farms: register and the farm's requirements. */
   public static List<StepSpec> projectSteps(Snapshot.ProjectView p, Snapshot s, GoalContext ctx, String prefix) {
      List<StepSpec> steps = new ArrayList<>();
      String base = prefix + "." + p.id;
      List<Map.Entry<String, Integer>> materials = new ArrayList<>(p.materials.entrySet());
      materials.sort(Comparator.comparingInt((Map.Entry<String, Integer> e) -> e.getValue()).reversed().thenComparing(Map.Entry::getKey));
      for (Map.Entry<String, Integer> m : materials) {
         String item = ItemNames.bare(m.getKey());
         int need = m.getValue();
         if (need <= 0) {
            continue;
         }

         boolean manual = s.unobtainable.contains(item);
         StepSpec step = new StepSpec(base + ".gather." + item, StepKind.GATHER,
               (manual ? "Bring " : "Gather ") + need + " " + ItemNames.pretty(item),
               manual
                  ? "I can't make " + ItemNames.pretty(item) + " by myself. Put them in your inventory or the " + ctx.depotName + "."
                  : p.name + " needs " + need + "; I count what is in your inventory and the " + ctx.depotName + ".")
            .item(item, need).arg("batchSlots", ctx.batchSlots).arg("project", p.id).icon(item);
         if (manual) {
            step.arg("manual", true);
         }

         steps.add(step);
      }

      steps.add(new StepSpec(base + ".build", StepKind.BUILD_PROJECT, "Build " + p.name,
         materials.isEmpty() ? "Builds it block by block." : "With the materials ready, it can be built block by block.")
         .arg("project", p.id).icon("bricks"));
      if ("farm".equals(p.category)) {
         steps.add(new StepSpec(base + ".register", StepKind.REGISTER_FARM, "Start using " + p.name,
            "I find its output chests, so I can empty them on a schedule.").arg("farm", p.id).arg("project", p.id).icon("hopper"));
         if (!p.requirements.isEmpty()) {
            steps.add(new StepSpec(base + ".requirements", StepKind.NEEDS_USER, "Needs: " + String.join(", ", p.requirements),
               "I don't move mobs. Bring them to the farm yourself, then press Done.").arg("flag", "requirements:" + p.id).icon("villager_spawn_egg"));
         }
      }

      return steps;
   }
}
