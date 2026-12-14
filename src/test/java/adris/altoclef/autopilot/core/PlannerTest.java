package adris.altoclef.autopilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.autopilot.core.goals.GoalContext;
import adris.altoclef.autopilot.core.goals.GoalDefinition;
import adris.altoclef.autopilot.core.goals.Goals;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PlannerTest {
   private final GoalContext ctx = GoalContext.defaults();
   private final GoalDefinition progress = Goals.byId("progress").orElseThrow();

   @Test
   void freshWorldStartsWithFood() {
      Snapshot s = Worlds.fresh();
      Plan plan = Planner.create(this.progress, Map.of(), s, this.ctx);
      assertEquals("progress", plan.goalId);
      assertEquals("progress.food", plan.current().orElseThrow().id());
      assertEquals(StepStatus.PENDING, plan.byId("progress.iron_tools").orElseThrow().status);
      assertFalse(plan.isComplete());
   }

   @Test
   void stepsTheWorldAlreadySatisfiesAreDone() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 40;
      Worlds.with(s, "diamond_pickaxe", 1);
      Worlds.with(s, "stone_axe", 1);
      Worlds.with(s, "stone_sword", 1);
      Plan plan = Planner.create(this.progress, Map.of(), s, this.ctx);
      assertEquals(StepStatus.DONE, plan.byId("progress.food").orElseThrow().status);
      assertEquals(StepStatus.DONE, plan.byId("progress.stone_tools").orElseThrow().status);
      assertEquals("Already done.", plan.byId("progress.stone_tools").orElseThrow().note);
      // The bed is next.
      assertEquals("progress.bed", plan.current().orElseThrow().id());
   }

   @Test
   void foodReopensOnlyBelowTheLowerBar() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 20;
      Plan plan = Planner.create(this.progress, Map.of(), s, this.ctx);
      Step food = plan.byId("progress.food").orElseThrow();
      assertEquals(StepStatus.DONE, food.status);
      // Eating a little does not send the bot off for food again...
      s.foodUnits = 12;
      Planner.updateStatuses(plan, s);
      assertEquals(StepStatus.DONE, food.status);
      // ...but running low does.
      s.foodUnits = 3;
      Planner.updateStatuses(plan, s);
      assertEquals(StepStatus.PENDING, food.status);
      assertEquals("Needed again.", food.note);
      assertEquals("progress.food", plan.current().orElseThrow().id());
   }

   @Test
   void brokenToolReopensButUsedUpMaterialsDoNot() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 40;
      Worlds.with(s, "stone_pickaxe", 1);
      Worlds.with(s, "stone_axe", 1);
      Worlds.with(s, "stone_sword", 1);
      Plan plan = Planner.create(this.progress, Map.of(), s, this.ctx);
      assertEquals(StepStatus.DONE, plan.byId("progress.stone_tools").orElseThrow().status);
      s.inventory.remove("stone_pickaxe");
      Planner.updateStatuses(plan, s);
      assertEquals(StepStatus.PENDING, plan.byId("progress.stone_tools").orElseThrow().status);

      // Build goal: gathered materials are used up by the build; the gather step stays done.
      Snapshot b = Worlds.fresh();
      Snapshot.ProjectView p = project("hut", "build", Map.of("oak_planks", 64, "glass", 8));
      b.projects.put("hut", p);
      Worlds.with(b, "oak_planks", 64);
      Plan plan2 = Planner.create(Goals.byId("build").orElseThrow(), Map.of("project", "hut"), b, this.ctx);
      Step planks = plan2.byId("build.hut.gather.oak_planks").orElseThrow();
      assertEquals(StepStatus.DONE, planks.status);
      b.inventory.clear();
      Planner.updateStatuses(plan2, b);
      assertEquals(StepStatus.DONE, planks.status);
   }

   @Test
   void refreshKeepsSkipsOrderAndFinishedSteps() {
      Snapshot s = Worlds.fresh();
      Plan plan = Planner.create(this.progress, Map.of(), s, this.ctx);
      assertTrue(plan.skip("progress.bed", "I don't want a bed"));
      assertTrue(plan.moveUp("progress.iron_tools"));
      int before = plan.version;
      Planner.refresh(plan, this.progress, s, this.ctx);
      assertTrue(plan.version > before);
      assertEquals(StepStatus.SKIPPED, plan.byId("progress.bed").orElseThrow().status);
      List<String> ids = plan.steps.stream().map(Step::id).toList();
      assertTrue(ids.indexOf("progress.iron_tools") < ids.indexOf("progress.bed"));
      // Move up on a skipped step brings it back.
      assertTrue(plan.moveUp("progress.bed"));
      assertEquals(StepStatus.PENDING, plan.byId("progress.bed").orElseThrow().status);
   }

   @Test
   void refreshAddsNewStepsAfterTheirPredecessorAndRetiresOldOnes() {
      Snapshot s = Worlds.fresh();
      Snapshot.ProjectView p = project("hut", "build", Map.of("oak_planks", 64));
      s.projects.put("hut", p);
      GoalDefinition build = Goals.byId("build").orElseThrow();
      Plan plan = Planner.create(build, Map.of("project", "hut"), s, this.ctx);
      Worlds.with(s, "oak_planks", 64);
      Planner.updateStatuses(plan, s);
      assertEquals(StepStatus.DONE, plan.byId("build.hut.gather.oak_planks").orElseThrow().status);
      // The project now also needs glass (e.g. the schematic was counted again).
      p.materials.put("glass", 10);
      Planner.refresh(plan, build, s, this.ctx);
      List<String> ids = plan.steps.stream().map(Step::id).toList();
      assertTrue(ids.contains("build.hut.gather.glass"));
      assertTrue(ids.indexOf("build.hut.gather.glass") < ids.indexOf("build.hut.build"));
      // Planks no longer needed: the done step stays as a record and is not checked again.
      p.materials.remove("oak_planks");
      Planner.refresh(plan, build, s, this.ctx);
      Step planks = plan.byId("build.hut.gather.oak_planks").orElseThrow();
      assertTrue(planks.retired);
      assertEquals(StepStatus.DONE, planks.status);
   }

   @Test
   void stepsThatNeedThePlayerAreBlockedNotRun() {
      Snapshot s = Worlds.fresh();
      Plan plan = Planner.create(Goals.byId("build").orElseThrow(), Map.of(), s, this.ctx);
      Step pick = plan.steps.get(0);
      assertEquals(StepKind.NEEDS_USER, pick.spec.kind);
      assertEquals(StepStatus.BLOCKED, pick.status);
      assertTrue(plan.current().isEmpty());
      assertEquals(pick, plan.currentOrBlocked().orElseThrow());
      assertFalse(plan.isComplete());
      s.flags.add("build:picked");
      Planner.updateStatuses(plan, s);
      assertEquals(StepStatus.DONE, pick.status);
      assertTrue(plan.isComplete());
   }

   @Test
   void materialsAutoPilotCannotMakeWaitForThePlayer() {
      Snapshot s = Worlds.fresh();
      s.projects.put("farm", project("farm", "farm", Map.of("cobblestone", 100, "name_tag", 2)));
      s.unobtainable.add("name_tag");
      Plan plan = Planner.create(Goals.byId("build").orElseThrow(), Map.of("project", "farm"), s, this.ctx);
      Step tags = plan.byId("build.farm.gather.name_tag").orElseThrow();
      assertEquals(StepStatus.BLOCKED, tags.status);
      assertTrue(tags.spec.title.startsWith("Bring 2"));
      // The cobblestone step still runs first.
      assertEquals("build.farm.gather.cobblestone", plan.current().orElseThrow().id());
   }

   @Test
   void farmProjectsAddRegisterAndRequirements() {
      Snapshot s = Worlds.fresh();
      Snapshot.ProjectView p = project("iron", "farm", Map.of("hopper", 4));
      p.requirements.add("3 villagers");
      s.projects.put("iron", p);
      Plan plan = Planner.create(Goals.byId("build").orElseThrow(), Map.of("project", "iron"), s, this.ctx);
      List<String> ids = plan.steps.stream().map(Step::id).toList();
      assertEquals(List.of("build.iron.gather.hopper", "build.iron.build", "build.iron.register", "build.iron.requirements"), ids);
   }

   @Test
   void oneShotStepsStayOpenUntilRun() {
      Snapshot s = Worlds.fresh();
      s.depotExists = true;
      s.baseSet = true;
      s.furnaceBankExists = true;
      s.craftingTableNearBase = true;
      s.spawnBedKnown = true;
      s.darkSpotsNearBase = 0;
      Plan plan = Planner.create(Goals.byId("base").orElseThrow(), Map.of(), s, this.ctx);
      assertEquals("base.store", plan.current().orElseThrow().id());
      plan.byId("base.store").orElseThrow().status = StepStatus.DONE;
      Planner.updateStatuses(plan, s);
      assertTrue(plan.isComplete());
   }

   static Snapshot.ProjectView project(String id, String category, Map<String, Integer> materials) {
      Snapshot.ProjectView p = new Snapshot.ProjectView();
      p.id = id;
      p.name = id;
      p.category = category;
      p.materials.putAll(materials);
      return p;
   }
}
