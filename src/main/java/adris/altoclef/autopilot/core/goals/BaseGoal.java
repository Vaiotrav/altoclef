package adris.altoclef.autopilot.core.goals;

import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepKind;
import adris.altoclef.autopilot.core.StepSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Home: storage, a furnace bank, a crafting corner, a bed, and light. */
public final class BaseGoal implements GoalDefinition {
   @Override
   public String id() {
      return "base";
   }

   @Override
   public String title() {
      return "Base";
   }

   @Override
   public String tagline() {
      return "Storage, furnaces, crafting and light at home";
   }

   @Override
   public String icon() {
      return "chest";
   }

   @Override
   public List<StepSpec> steps(Snapshot s, Map<String, String> args, GoalContext ctx) {
      List<StepSpec> steps = new ArrayList<>();
      steps.add(new StepSpec("base.home", StepKind.SET_HOME, "Choose home (where you stand)", "Storage, furnaces and the bed all go here.")
         .icon("compass"));
      if (!ctx.depotIsFurnaceBank) {
         steps.add(new StepSpec("base.depot", StepKind.DEPOT_SETUP, "Set up the " + ctx.depotName,
            "Storage keeps your items safe, and I can find materials there later.").icon("chest"));
      }

      steps.add(new StepSpec("base.furnaces", StepKind.FURNACE_BANK, "Build a furnace bank (" + ctx.baseFurnaces + " furnaces)",
         ctx.depotIsFurnaceBank
            ? "Many furnaces smelt at once, and its chests are where I store things."
            : "Many furnaces smelt at once, so ore turns into ingots much faster.").arg("furnaces", ctx.baseFurnaces).icon("furnace"));
      steps.add(new StepSpec("base.crafting", StepKind.CRAFTING_CORNER, "Crafting corner", "A crafting table next to storage saves walking.")
         .icon("crafting_table"));
      steps.add(new StepSpec("base.bed", StepKind.PLACE_BED, "Bed at home", "You sleep at home and come back here if you die.").icon("red_bed"));
      steps.add(new StepSpec("base.light", StepKind.LIGHT_AREA, "Light up the area", "Mobs can't spawn on lit ground, so home stays safe.")
         .arg("radius", ctx.lightRadius).icon("torch"));
      steps.add(new StepSpec("base.store", StepKind.DEPOT_STORE, "Put spare items away", "Keeps your inventory free for the next job.").icon("barrel"));
      return steps;
   }
}
