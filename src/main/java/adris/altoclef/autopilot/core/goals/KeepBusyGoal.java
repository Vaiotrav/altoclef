package adris.altoclef.autopilot.core.goals;

import adris.altoclef.autopilot.core.ItemNames;
import adris.altoclef.autopilot.core.Snapshot;
import adris.altoclef.autopilot.core.StepKind;
import adris.altoclef.autopilot.core.StepSpec;
import adris.altoclef.autopilot.core.Tiers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** When there is nothing else to do: the most useful chore right now (food, gear, farms, smelting, storage, light). */
public final class KeepBusyGoal implements GoalDefinition {
   private static final String[] RAW = new String[]{"raw_iron", "raw_gold", "raw_copper"};

   @Override
   public String id() {
      return "busy";
   }

   @Override
   public String title() {
      return "Keep busy";
   }

   @Override
   public String tagline() {
      return "Do the most useful chore, again and again";
   }

   @Override
   public String icon() {
      return "clock";
   }

   @Override
   public boolean continuous() {
      return true;
   }

   @Override
   public List<StepSpec> steps(Snapshot s, Map<String, String> args, GoalContext ctx) {
      List<Chore> chores = chores(s, ctx);
      List<StepSpec> steps = new ArrayList<>();
      if (!chores.isEmpty()) {
         StepSpec best = chores.get(0).spec;
         best.why = best.why + " (" + chores.get(0).reason + ")";
         steps.add(best);
      }

      return steps;
   }

   /** A possible chore and how urgent it is (higher first). */
   public record Chore(int score, String reason, StepSpec spec) {
   }

   /** Every chore that makes sense now, most urgent first. Always ends with waiting at home. */
   public static List<Chore> chores(Snapshot s, GoalContext ctx) {
      List<Chore> list = new ArrayList<>();
      // Food.
      if (s.foodUnits < 6) {
         list.add(new Chore(90, "almost no food left", food(ctx)));
      } else if (s.foodUnits < ctx.foodUnits) {
         list.add(new Chore(35, "food is getting low", food(ctx)));
      }

      // Tools: missing or worn out.
      if (Tiers.bestToolTier(s.inventory, "pickaxe") == Tiers.NONE) {
         String pick = s.haveWithDepot("iron_ingot") >= 3 ? "iron_pickaxe" : "stone_pickaxe";
         list.add(new Chore(95, "you have no pickaxe", new StepSpec("busy.pickaxe", StepKind.GET, "Make " + ItemNames.withArticle(pick),
            "Almost every job needs a pickaxe.").item(pick, 1).icon(pick)));
      }

      for (String kind : new String[]{"pickaxe", "sword", "axe"}) {
         int tier = Tiers.bestToolTier(s.inventory, kind);
         if (tier > Tiers.NONE && s.worstToolDurabilityPercent(kind) < 10) {
            String id = toolId(tier, kind);
            int have = countAtLeast(s, kind, tier);
            list.add(new Chore(70, "your " + ItemNames.pretty(id) + " is almost broken", new StepSpec("busy.replace." + kind, StepKind.GET,
               "Replace worn-out " + ItemNames.pretty(id), "A spare is ready before the old one breaks.").item(id, have + 1).icon(id)));
         }
      }

      // Armor: a piece of the set is missing.
      int bestWorn = Tiers.NONE;
      for (String id : s.armor.values()) {
         bestWorn = Math.max(bestWorn, Tiers.armorTier(id));
      }

      if (bestWorn >= Tiers.IRON && Tiers.piecesAtLeast(s.armor, bestWorn) < 4) {
         String tier = Tiers.tierName(bestWorn);
         list.add(new Chore(60, "an armor piece is missing", new StepSpec("busy.armor", StepKind.EQUIP_ARMOR, "Complete your " + tier + " armor",
            "Every missing piece lets more damage through.").arg("tier", tier).icon(tier + "_chestplate")));
      }

      // Storage.
      if (s.depotExists && s.emptySlots <= 4) {
         list.add(new Chore(65, "the inventory is nearly full", new StepSpec("busy.store", StepKind.DEPOT_STORE, "Put spare items away",
            "A full inventory can't pick anything up.").icon("chest")));
      }

      // Farms.
      for (Snapshot.FarmView f : s.farms.values()) {
         if (f.due(s.now)) {
            int score = 50 + (int)Math.min(30L, f.minutesOverdue(s.now) / 10L);
            list.add(new Chore(score, f.name + " is due", new StepSpec("busy.collect." + f.id, StepKind.COLLECT_FARM, "Collect " + f.name,
               "Its chests fill up; emptying them keeps the farm running.").arg("farm", f.id).icon("hopper")));
         }
      }

      // Smelting raw ore at the furnace bank.
      if (s.furnaceBankExists) {
         for (String raw : RAW) {
            int n = s.haveWithDepot(raw);
            if (n >= 16) {
               String out = raw.replace("raw_", "") + "_ingot";
               int target = s.haveWithDepot(out) + n;
               list.add(new Chore(40, n + " " + ItemNames.pretty(raw) + " waiting", new StepSpec("busy.smelt." + raw, StepKind.SMELT,
                  "Smelt " + n + " " + ItemNames.pretty(raw), "Ingots are what tools, armor and builds need.")
                  .arg("output", out).arg("count", n).arg("target", target).arg("startCount", target - n).icon(out)));
               break;
            }
         }
      }

      // Bed and light at home.
      if (s.baseSet && !s.spawnBedKnown) {
         int score = Snapshot.isNight(s.timeOfDay + 1500) ? 55 : 25;
         list.add(new Chore(score, "there is no bed yet", new StepSpec("busy.bed", StepKind.PLACE_BED, "Bed at home",
            "Sleeping skips the night and sets where you come back.").icon("red_bed")));
      }

      if (s.baseSet && s.darkSpotsNearBase > 0) {
         list.add(new Chore(30, s.darkSpotsNearBase + " dark spots near home", new StepSpec("busy.light", StepKind.LIGHT_AREA, "Light up home",
            "Mobs can't spawn on lit ground.").arg("radius", ctx.lightRadius).icon("torch")));
      }

      if (s.depotExists && s.depotCanSort && s.now - s.lastDepotSortMs > 60 * 60_000L) {
         list.add(new Chore(20, "it has not been sorted for an hour", new StepSpec("busy.sort", StepKind.DEPOT_SORT, "Sort the " + ctx.depotName,
            "Sorted chests make things quick to find.").icon("chest")));
      }

      list.add(new Chore(1, "nothing else needs doing", new StepSpec("busy.idle", StepKind.IDLE, "Wait at home", "I look for work again in a minute.")
         .arg("seconds", 60).icon("clock")));
      list.sort(Comparator.comparingInt(Chore::score).reversed().thenComparing(c -> c.spec.id));
      return list;
   }

   private static StepSpec food(GoalContext ctx) {
      return new StepSpec("busy.food", StepKind.FOOD, "Top up food", "Food keeps your health up.").arg("units", ctx.foodUnits).icon("bread");
   }

   private static String toolId(int tier, String kind) {
      String prefix = switch (tier) {
         case Tiers.WOOD -> "wooden";
         case Tiers.STONE -> "stone";
         case Tiers.IRON -> "iron";
         case Tiers.DIAMOND -> "diamond";
         default -> "netherite";
      };
      return prefix + "_" + kind;
   }

   private static int countAtLeast(Snapshot s, String kind, int tier) {
      int n = 0;
      for (Map.Entry<String, Integer> e : s.inventory.entrySet()) {
         if (kind.equals(Tiers.toolKind(e.getKey())) && Tiers.toolTier(e.getKey()) >= tier) {
            n += e.getValue();
         }
      }

      return n;
   }
}
