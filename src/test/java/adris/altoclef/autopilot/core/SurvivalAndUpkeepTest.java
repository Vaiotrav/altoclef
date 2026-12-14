package adris.altoclef.autopilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import adris.altoclef.autopilot.core.goals.GoalContext;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SurvivalAndUpkeepTest {
   private final AutopilotSettings settings = new AutopilotSettings();

   @Test
   void lowHealthWithMonstersRunsAwayThenHeals() {
      Snapshot s = Worlds.fresh();
      s.health = 5;
      s.hostilesNear = true;
      s.foodUnits = 10;
      Survival.Action a = Survival.decide(s, this.settings, Survival.Action.NONE, StepKind.GET, -1);
      assertEquals(Survival.Action.RETREAT, a);
      s.hostilesNear = false;
      a = Survival.decide(s, this.settings, a, StepKind.GET, -1);
      assertEquals(Survival.Action.HEAL, a);
      // Healing continues past the retreat line, up to healTo.
      s.health = 10;
      a = Survival.decide(s, this.settings, a, StepKind.GET, -1);
      assertEquals(Survival.Action.HEAL, a);
      s.health = 14;
      assertEquals(Survival.Action.NONE, Survival.decide(s, this.settings, a, StepKind.GET, -1));
   }

   @Test
   void healingWithoutFoodIsPointless() {
      Snapshot s = Worlds.fresh();
      s.health = 4;
      s.hunger = 6;
      s.foodUnits = 0;
      assertEquals(Survival.Action.NONE, Survival.decide(s, this.settings, Survival.Action.NONE, StepKind.GET, -1));
   }

   @Test
   void sleepsAtNightOnlyWithAKnownBedNearby() {
      Snapshot s = Worlds.fresh();
      s.timeOfDay = 14000;
      assertEquals(Survival.Action.NONE, Survival.decide(s, this.settings, Survival.Action.NONE, StepKind.GET, -1));
      assertEquals(Survival.Action.SLEEP, Survival.decide(s, this.settings, Survival.Action.NONE, StepKind.GET, 20));
      assertEquals(Survival.Action.NONE, Survival.decide(s, this.settings, Survival.Action.NONE, StepKind.GET, 500));
      s.dimension = "nether";
      assertEquals(Survival.Action.NONE, Survival.decide(s, this.settings, Survival.Action.NONE, StepKind.GET, 20));
      s.dimension = "overworld";
      this.settings.sleepAtNight = false;
      assertEquals(Survival.Action.NONE, Survival.decide(s, this.settings, Survival.Action.NONE, StepKind.GET, 20));
      this.settings.sleepAtNight = true;
      s.timeOfDay = 1000;
      assertEquals(Survival.Action.NONE, Survival.decide(s, this.settings, Survival.Action.SLEEP, StepKind.GET, 20));
   }

   @Test
   void upkeepInterruptsForAMissingPickaxeButNotWhenTheNextStepMakesOne() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 100;
      GoalContext ctx = GoalContext.defaults();
      StepSpec build = new StepSpec("build.x.build", StepKind.BUILD_PROJECT, "Build", "why");
      Optional<StepSpec> d = Upkeep.detour(s, ctx, build, Set.of());
      assertEquals("upkeep.busy.pickaxe", d.orElseThrow().id);
      StepSpec ironTools = new StepSpec("progress.iron_tools", StepKind.GET, "Iron tools", "why").item("iron_pickaxe", 1);
      assertTrue(Upkeep.detour(s, ctx, ironTools, Set.of()).isEmpty());
      // A detour that failed a moment ago is not tried again right away.
      assertTrue(Upkeep.detour(s, ctx, build, Set.of("upkeep.busy.pickaxe")).isEmpty());
   }

   @Test
   void upkeepLeavesRoutineChoresToTheGoals() {
      Snapshot s = Worlds.fresh();
      s.foodUnits = 100;
      Worlds.with(s, "iron_pickaxe", 1);
      s.depotExists = true;
      s.emptySlots = 1;
      assertTrue(Upkeep.detour(s, GoalContext.defaults(), null, Set.of()).isEmpty());
   }

   @Test
   void etaFromMeasuredProgress() {
      Eta eta = new Eta();
      StepSpec spec = new StepSpec("g", StepKind.GATHER, "Gather", "why").item("cobblestone", 640);
      eta.begin(spec, 0, 0.0);
      // Typical time before anything can be measured.
      assertTrue(eta.remainingMs(1000) > 0);
      eta.sample(60_000, 0.25);
      assertEquals(180_000L, eta.remainingMs(60_000));
      assertEquals("about 3 min", Eta.text(eta.remainingMs(60_000)));
      assertEquals("less than a minute", Eta.text(30_000));
      assertEquals("about 1 h 20 min", Eta.text(80 * 60_000L));
      assertEquals("about 2 h", Eta.text(120 * 60_000L));
      assertEquals("", Eta.text(-1));
   }

   @Test
   void typicalDurationsAreSensible() {
      StepSpec iron = new StepSpec("a", StepKind.GET, "t", "w").item("iron_pickaxe", 1);
      StepSpec diamond = new StepSpec("b", StepKind.GET, "t", "w").item("diamond_pickaxe", 1);
      assertTrue(Eta.typicalMs(diamond) > Eta.typicalMs(iron));
      assertEquals(-1L, Eta.typicalMs(new StepSpec("c", StepKind.NEEDS_USER, "t", "w")));
      assertEquals(5 * 60_000L, Eta.typicalMs(new StepSpec("d", StepKind.RUN_FARM, "t", "w").arg("minutes", 5)));
   }
}
