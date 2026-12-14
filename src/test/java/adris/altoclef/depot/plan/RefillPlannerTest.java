package adris.altoclef.depot.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RefillPlannerTest {
   private static Map<String, Integer> m(Object... kv) {
      Map<String, Integer> map = new LinkedHashMap<>();
      for (int i = 0; i < kv.length; i += 2) {
         map.put((String)kv[i], (Integer)kv[i + 1]);
      }

      return map;
   }

   @Test
   void loadsWholeStagesThatFitThenFillsTheRest() {
      List<Map<String, Integer>> stages = List.of(m("stone_bricks", 128), m("stone_bricks", 128, "lantern", 4), m("stone_bricks", 640));
      RefillPlanner.Plan p = RefillPlanner.plan(stages, m("cobblestone", 64), m(), m("stone_bricks", 5000, "lantern", 10, "cobblestone", 300),
         10, 2, id -> 64);
      // budget 8 slots: cobblestone 1 + stage 1 (2) + stage 2 (2 + 1) = 6; stage 3 fills the last 2 slots.
      assertEquals(2, p.stagesCovered());
      assertTrue(p.partial());
      assertEquals(64, p.take().get("cobblestone"));
      assertEquals(4, p.take().get("lantern"));
      assertEquals(256 + 128, p.take().get("stone_bricks"));
      assertTrue(p.missing().isEmpty());
   }

   @Test
   void countsWhatTheInventoryHasAndReportsMissing() {
      List<Map<String, Integer>> stages = List.of(m("glass", 100, "cobblestone", 30));
      RefillPlanner.Plan p = RefillPlanner.plan(stages, m(), m("glass", 40, "cobblestone", 30), m("glass", 20), 20, 2, id -> 64);
      assertEquals(m("glass", 20), p.take());
      assertEquals(m("glass", 40), p.missing());
      assertEquals(1, p.stagesCovered());
   }

   @Test
   void partlyFilledLastStackNeedsNoNewSlot() {
      List<Map<String, Integer>> stages = List.of(m("dirt", 60));
      RefillPlanner.Plan p = RefillPlanner.plan(stages, m(), m("dirt", 10), m("dirt", 500), 2, 2, id -> 64);
      // No free slot to spare, but the dirt stack has room for 54 more.
      assertEquals(m("dirt", 50), p.take());
      assertEquals(1, p.stagesCovered());
   }

   @Test
   void firstStageTooBigTakesWhatFits() {
      List<Map<String, Integer>> stages = List.of(m("stone", 1000));
      RefillPlanner.Plan p = RefillPlanner.plan(stages, m(), m(), m("stone", 2000), 5, 1, id -> 64);
      assertEquals(m("stone", 256), p.take());
      assertEquals(0, p.stagesCovered());
      assertTrue(p.partial());
   }
}
