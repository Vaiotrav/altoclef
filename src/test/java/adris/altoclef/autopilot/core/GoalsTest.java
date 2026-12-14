package adris.altoclef.autopilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.autopilot.core.goals.GoalContext;
import adris.altoclef.autopilot.core.goals.GoalDefinition;
import adris.altoclef.autopilot.core.goals.Goals;
import adris.altoclef.autopilot.core.goals.KeepBusyGoal;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class GoalsTest {
   private final GoalContext ctx = GoalContext.defaults();

   @Test
   void everyGoalHasUniqueStepIdsAndWhy() {
      Snapshot s = Worlds.fresh();
      s.projects.put("hut", PlannerTest.project("hut", "farm", Map.of("oak_planks", 10)));
      for (GoalDefinition g : Goals.all()) {
         List<StepSpec> steps = g.steps(s, Map.of("project", "hut"), this.ctx);
         assertFalse(steps.isEmpty(), g.id());
         Set<String> ids = new HashSet<>();
         for (StepSpec step : steps) {
            assertTrue(ids.add(step.id), "duplicate id " + step.id);
            assertTrue(step.why != null && !step.why.isBlank(), step.id);
            assertTrue(step.title != null && !step.title.isBlank(), step.id);
            assertTrue(step.icon != null && !step.icon.isBlank(), step.id);
         }
      }
   }

   @Test
   void goalOrder() {
      assertEquals(List.of("progress", "base", "farms", "build", "busy"), Goals.all().stream().map(GoalDefinition::id).toList());
      assertTrue(Goals.byId(" Progress ").isPresent());
   }

   @Test
   void progressEndsWithDiamondArmor() {
      Snapshot s = Worlds.wearing(Worlds.fresh(), "diamond");
      s.foodUnits = 50;
      s.spawnBedKnown = true;
      s.darkSpotsNearBase = 0;
      for (String t : new String[]{"diamond_pickaxe", "diamond_sword", "diamond_axe", "iron_shovel"}) {
         Worlds.with(s, t, 1);
      }

      Plan plan = Planner.create(Goals.byId("progress").orElseThrow(), Map.of(), s, this.ctx);
      // Only the optional enchanting table is left.
      assertEquals("progress.enchanting", plan.current().orElseThrow().id());
      assertTrue(plan.current().orElseThrow().spec.optional);
   }

   @Test
   void baseSkipsSeparateDepotWhenTheFurnaceBankIsTheDepot() {
      Snapshot s = Worlds.fresh();
      GoalContext c = GoalContext.defaults();
      c.depotIsFurnaceBank = true;
      List<String> ids = Goals.byId("base").orElseThrow().steps(s, Map.of(), c).stream().map(st -> st.id).toList();
      assertFalse(ids.contains("base.depot"));
      assertTrue(ids.contains("base.furnaces"));
      List<String> ids2 = Goals.byId("base").orElseThrow().steps(s, Map.of(), this.ctx).stream().map(st -> st.id).toList();
      assertTrue(ids2.contains("base.depot"));
   }

   @Test
   void farmsGoalCollectsDueFarmsThenStores() {
      Snapshot s = Worlds.fresh();
      s.depotExists = true;
      s.farms.put("a", farm("a", s.now - 2 * 3600_000L));
      s.farms.put("b", farm("b", s.now - 5 * 60_000L));
      List<StepSpec> steps = Goals.byId("farms").orElseThrow().steps(s, Map.of(), this.ctx);
      assertEquals(List.of("farms.collect.a", "farms.store"), steps.stream().map(st -> st.id).toList());
   }

   @Test
   void farmsGoalWaitsNearTheNextFarmWhenNothingIsDue() {
      Snapshot s = Worlds.fresh();
      s.farms.put("a", farm("a", s.now - 55 * 60_000L));
      List<StepSpec> steps = Goals.byId("farms").orElseThrow().steps(s, Map.of(), this.ctx);
      assertEquals(1, steps.size());
      assertEquals(StepKind.RUN_FARM, steps.get(0).kind);
      // Due in 5 minutes: wait 5, not the full 10.
      assertEquals(5, steps.get(0).intArg("minutes", -1));
   }

   @Test
   void farmsGoalAsksForAFarmWhenThereIsNone() {
      List<StepSpec> steps = Goals.byId("farms").orElseThrow().steps(Worlds.fresh(), Map.of(), this.ctx);
      assertEquals(StepKind.NEEDS_USER, steps.get(0).kind);
   }

   @Test
   void keepBusyPicksTheMostUrgentChore() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 100;
      Worlds.with(s, "iron_pickaxe", 1);
      List<KeepBusyGoal.Chore> chores = KeepBusyGoal.chores(s, this.ctx);
      assertEquals("busy.idle", chores.get(0).spec().id);

      s.foodUnits = 2;
      assertEquals("busy.food", KeepBusyGoal.chores(s, this.ctx).get(0).spec().id);

      s.inventory.remove("iron_pickaxe");
      assertEquals("busy.pickaxe", KeepBusyGoal.chores(s, this.ctx).get(0).spec().id);
      // With iron at hand it makes an iron pickaxe, otherwise a stone one.
      assertTrue(KeepBusyGoal.chores(s, this.ctx).get(0).spec().items.containsKey("stone_pickaxe"));
      s.depot.put("iron_ingot", 3);
      assertTrue(KeepBusyGoal.chores(s, this.ctx).get(0).spec().items.containsKey("iron_pickaxe"));
   }

   @Test
   void keepBusyReplacesWornTools() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 100;
      Worlds.with(s, "iron_pickaxe", 1);
      s.durability.put("iron_pickaxe", 0.05);
      KeepBusyGoal.Chore top = KeepBusyGoal.chores(s, this.ctx).get(0);
      assertEquals("busy.replace.pickaxe", top.spec().id);
      assertEquals(2, top.spec().items.get("iron_pickaxe"));
   }

   @Test
   void keepBusySmeltsRawOreAtTheFurnaceBank() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 100;
      Worlds.with(s, "iron_pickaxe", 1);
      s.furnaceBankExists = true;
      s.depot.put("raw_iron", 40);
      s.depot.put("iron_ingot", 5);
      StepSpec smelt = KeepBusyGoal.chores(s, this.ctx).get(0).spec();
      assertEquals(StepKind.SMELT, smelt.kind);
      assertEquals(45, smelt.intArg("target", 0));
      assertEquals("iron_ingot", smelt.arg("output"));
   }

   @Test
   void keepBusyStepNamesItsReason() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 2;
      Worlds.with(s, "iron_pickaxe", 1);
      List<StepSpec> steps = Goals.byId("busy").orElseThrow().steps(s, Map.of(), this.ctx);
      assertEquals(1, steps.size());
      assertTrue(steps.get(0).why.contains("almost no food left"));
   }

   static Snapshot.FarmView farm(String id, long lastCollected) {
      Snapshot.FarmView f = new Snapshot.FarmView();
      f.id = id;
      f.name = "Farm " + id;
      f.registered = true;
      f.built = true;
      f.containers = 2;
      f.lastCollectedMs = lastCollected;
      return f;
   }
}
