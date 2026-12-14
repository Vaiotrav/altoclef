package adris.altoclef.autopilot.core.goals;

import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepKind;
import adris.altoclef.autopilot.core.StepSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Stone tools, iron tools and armor, then diamond tools and armor, with food, a bed and a safe sleep spot on the way. */
public final class ProgressGoal implements GoalDefinition {
   @Override
   public String id() {
      return "progress";
   }

   @Override
   public String title() {
      return "Progress";
   }

   @Override
   public String tagline() {
      return "Iron, then diamond tools and armor";
   }

   @Override
   public String icon() {
      return "diamond_pickaxe";
   }

   @Override
   public List<StepSpec> steps(Snapshot s, Map<String, String> args, GoalContext ctx) {
      List<StepSpec> steps = new ArrayList<>();
      steps.add(new StepSpec("progress.food", StepKind.FOOD, "Pack some food", "Food keeps your health up while you work.")
         .arg("units", ctx.foodUnits).arg("reopenBelow", Math.max(4, ctx.foodUnits / 3)).icon("bread"));
      steps.add(new StepSpec("progress.stone_tools", StepKind.GET, "Make stone tools", "A stone pickaxe is needed to mine iron ore.")
         .item("stone_pickaxe", 1).item("stone_axe", 1).item("stone_sword", 1).icon("stone_pickaxe"));
      steps.add(new StepSpec("progress.bed", StepKind.PLACE_BED, "Set your spawn with a bed",
         "Sleeping skips the night, and if you die you come back here.").icon("red_bed"));
      steps.add(new StepSpec("progress.iron_tools", StepKind.GET, "Make iron tools", "An iron pickaxe can mine diamonds, and iron tools last much longer.")
         .item("iron_pickaxe", 1).item("iron_sword", 1).item("iron_axe", 1).item("iron_shovel", 1).icon("iron_pickaxe"));
      steps.add(new StepSpec("progress.iron_armor", StepKind.EQUIP_ARMOR, "Wear full iron armor", "Armor cuts the damage mobs do to you.")
         .arg("tier", "iron").icon("iron_chestplate"));
      steps.add(new StepSpec("progress.shelter", StepKind.LIGHT_AREA, "Shelter: light up your sleep spot",
         "Torches around the bed stop mobs from spawning next to you at night.").arg("radius", 8).icon("torch"));
      steps.add(new StepSpec("progress.diamond_tools", StepKind.GET, "Make diamond tools", "Diamond tools are the best you can make before netherite.")
         .item("diamond_pickaxe", 1).item("diamond_sword", 1).item("diamond_axe", 1).icon("diamond_pickaxe"));
      steps.add(new StepSpec("progress.diamond_armor", StepKind.EQUIP_ARMOR, "Wear full diamond armor", "Diamond armor protects you much better than iron.")
         .arg("tier", "diamond").icon("diamond_chestplate"));
      steps.add(new StepSpec("progress.enchanting", StepKind.GET, "Enchanting table (later)",
         "Enchanting makes your gear stronger. It needs diamonds, obsidian and a book.").item("enchanting_table", 1).icon("enchanting_table").optional());
      return steps;
   }
}
