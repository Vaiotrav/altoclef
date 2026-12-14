package adris.altoclef.autopilot.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class WatchdogTest {
   private static Watchdog.Observation at(long t, double x, double z, long inv) {
      return new Watchdog.Observation(t, x, 64, z, inv);
   }

   /** Feeds one observation per second from {@code from} to {@code to} seconds; returns the first detection. */
   private static Optional<Watchdog.Detection> run(Watchdog w, int from, int to, java.util.function.IntFunction<Watchdog.Observation> obs) {
      for (int i = from; i <= to; i++) {
         Optional<Watchdog.Detection> d = w.observe(obs.apply(i));
         if (d.isPresent()) {
            return d;
         }
      }

      return Optional.empty();
   }

   @Test
   void standingStillWithNothingHappeningIsStuck() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.GET, 0);
      Optional<Watchdog.Detection> d = run(w, 0, 100, i -> at(i * 1000L, 0, 0, 1));
      assertEquals(Watchdog.Problem.STUCK, d.orElseThrow().problem());
   }

   @Test
   void gainingItemsWhileStandingStillIsFine() {
      // e.g. mining a tall vein from one spot, or crafting.
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.GET, 0);
      assertTrue(run(w, 0, 200, i -> at(i * 1000L, 0, 0, i / 20)).isEmpty());
   }

   @Test
   void walkingWithoutGainingAnythingIsNoProgressEventually() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.GET, 0);
      // Walks in a straight line (no loop), never gains anything.
      Optional<Watchdog.Detection> d = run(w, 0, 400, i -> at(i * 1000L, i * 4.0, 0, 7));
      assertEquals(Watchdog.Problem.NO_PROGRESS, d.orElseThrow().problem());
   }

   @Test
   void walkingInCirclesIsALoop() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.GATHER, 0);
      // Circle of radius 5, one lap every 8 s: lots of walking, never leaving the circle.
      Optional<Watchdog.Detection> d = run(w, 0, 200, i -> {
         double a = i * Math.PI * 2 / 8;
         return at(i * 1000L, 5 * Math.cos(a), 5 * Math.sin(a), 3);
      });
      assertEquals(Watchdog.Problem.PATH_LOOP, d.orElseThrow().problem());
   }

   @Test
   void fullInventoryWhileCollecting() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.GATHER, 0);
      Optional<Watchdog.Detection> d = run(w, 0, 30, i -> {
         Watchdog.Observation o = at(i * 1000L, i, 0, i);
         o.emptySlots = 0;
         return o;
      });
      assertEquals(Watchdog.Problem.INVENTORY_FULL, d.orElseThrow().problem());
      assertTrue(d.get().sentence().startsWith("The inventory is full"));
   }

   @Test
   void fullInventoryDoesNotMatterWhenBuilding() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.BUILD_PROJECT, 0);
      assertTrue(run(w, 0, 60, i -> {
         Watchdog.Observation o = at(i * 1000L, i, 0, i);
         o.emptySlots = 0;
         return o;
      }).isEmpty());
   }

   @Test
   void missingToolIsReportedAtOnce() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.BUILD_PROJECT, 0);
      Watchdog.Observation o = at(0, 0, 0, 0);
      o.missingTool = "pickaxe";
      Watchdog.Detection d = w.observe(o).orElseThrow();
      assertEquals(Watchdog.Problem.MISSING_TOOL, d.problem());
      assertEquals("A tool is missing (no pickaxe).", d.sentence());
   }

   @Test
   void farmsAndIdlingAreNotJudgedForStandingStill() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.RUN_FARM, 0);
      assertTrue(run(w, 0, 900, i -> at(i * 1000L, 0, 0, 0)).isEmpty());
   }

   @Test
   void menusAndDeathDoNotCount() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.GET, 0);
      assertTrue(run(w, 0, 200, i -> {
         Watchdog.Observation o = at(i * 1000L, 0, 0, 0);
         o.frozen = true;
         return o;
      }).isEmpty());
   }

   @Test
   void afterADetectionTheFixGetsTime() {
      Watchdog w = new Watchdog(new Watchdog.Limits());
      w.begin("s", StepKind.GET, 0);
      Optional<Watchdog.Detection> first = run(w, 0, 100, i -> at(i * 1000L, 0, 0, 1));
      assertTrue(first.isPresent());
      // Next detection only after another full stuck period, not on the next tick.
      int detectedAt = 45;
      Optional<Watchdog.Detection> next = run(w, detectedAt + 1, detectedAt + 30, i -> at(i * 1000L, 0, 0, 1));
      assertTrue(next.isEmpty());
      assertTrue(run(w, detectedAt + 31, detectedAt + 120, i -> at(i * 1000L, 0, 0, 1)).isPresent());
   }

   @Test
   void fixesEscalateAndSkipAfterThreeFailures() {
      assertEquals(Watchdog.Fix.WANDER_THEN_RESTART, Watchdog.fixFor(Watchdog.Problem.STUCK, 1, true, 3));
      assertEquals(Watchdog.Fix.RESTART, Watchdog.fixFor(Watchdog.Problem.STUCK, 2, true, 3));
      assertEquals(Watchdog.Fix.WANDER_THEN_RESTART, Watchdog.fixFor(Watchdog.Problem.STUCK, 3, true, 3));
      assertEquals(Watchdog.Fix.SKIP, Watchdog.fixFor(Watchdog.Problem.STUCK, 4, true, 3));
      assertEquals(Watchdog.Fix.RESTART, Watchdog.fixFor(Watchdog.Problem.TASK_ERROR, 1, true, 3));
      assertEquals(Watchdog.Fix.STORE_THEN_RETRY, Watchdog.fixFor(Watchdog.Problem.INVENTORY_FULL, 1, true, 3));
      assertEquals(Watchdog.Fix.FREE_SLOTS_THEN_RETRY, Watchdog.fixFor(Watchdog.Problem.INVENTORY_FULL, 1, false, 3));
      assertEquals(Watchdog.Fix.FREE_SLOTS_THEN_RETRY, Watchdog.fixFor(Watchdog.Problem.INVENTORY_FULL, 3, true, 3));
      assertEquals(Watchdog.Fix.GET_TOOL_THEN_RETRY, Watchdog.fixFor(Watchdog.Problem.MISSING_TOOL, 2, true, 3));
      assertEquals("Skipped after 3 tries: I keep walking in circles.", Watchdog.skipReason(Watchdog.Problem.PATH_LOOP, 3));
   }

   @Test
   void settingsFeedTheLimits() {
      AutopilotSettings s = new AutopilotSettings();
      s.stuckSeconds = 2;
      s.maxFixAttempts = 99;
      s.clamp();
      assertEquals(10, s.limits().stuckSeconds);
      assertEquals(10, s.limits().maxFixAttempts);
   }
}
