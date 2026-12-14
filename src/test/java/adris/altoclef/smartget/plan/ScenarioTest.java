package adris.altoclef.smartget.plan;

import static adris.altoclef.smartget.plan.GetPlannerTest.book;
import static adris.altoclef.smartget.plan.GetPlannerTest.m;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** The two reported cases, replayed through the planning logic. See docs/smart-get/FINDINGS.md. */
class ScenarioTest {
   /**
    * Case 1: "@depot fetch wooden_pickaxe 64" from the H-screen; the depot holds exactly 1. The player carries a few
    * carrots and is not hungry. Old settings: minimumFoodAllowed 10, foodUnitsToCollect 30.
    */
   @Test
   void case1_fetchTakesTheOnePickaxeAndNothingHuntsChickens() {
      // The H-screen now suggests 1 for a tool instead of the remembered "64".
      assertEquals(1, FetchAmounts.defaultAmount(1, 1, 0));

      // Asked for 64 anyway: it takes the 1 there is and says so; it never gathers the rest.
      FetchAmounts.Decision fetch = FetchAmounts.decide(64, 1, 0);
      assertEquals(1, fetch.take());
      assertTrue(fetch.shortfall());
      assertEquals("The depot has only 1 wooden pickaxe (you asked for 64): taking 1.", fetch.shortfallText("wooden pickaxe"));

      // Three carrots (9 points) is below minimumFoodAllowed 10, but carrying food never sends it hunting.
      FoodPlanner.State walking = new FoodPlanner.State(17, 20.0F, 9, 0, 120.0, 10, 30);
      assertEquals(FoodPlanner.Action.NONE, FoodPlanner.decide(walking).action());
      assertFalse(FoodPlanner.decide(walking).interruptsTask());

      // Even with nothing carried it doesn't hunt while hunger is fine.
      FoodPlanner.State noFood = new FoodPlanner.State(14, 20.0F, 0, 0, 120.0, 10, 30);
      assertEquals(FoodPlanner.Action.NONE, FoodPlanner.decide(noFood).action());

      // And "@get wooden_pickaxe" with that depot takes the stored one: nothing to gather or craft.
      GetPlanner.Plan get = GetPlanner.plan(m("wooden_pickaxe", 1), m("carrot", 3), m("wooden_pickaxe", 1), book(), new GetPlanner.Options());
      assertEquals(m("wooden_pickaxe", 1), get.take());
      assertTrue(get.gather().isEmpty());
      assertTrue(get.make().isEmpty());
   }

   /**
    * Case 2: "@get iron_pickaxe 1" with a stone pickaxe on hand and a depot holding coal 72 and raw_iron 3 (the leftovers
    * of the bad run). Expected: take 3 raw iron and 1 coal, smelt, craft. No coal mining.
    */
   @Test
   void case2_ironPickaxeFromDepotRawIronAndOneCoal() {
      GetPlanner.Options o = new GetPlanner.Options().pickaxe(2);
      GetPlanner.Plan p = GetPlanner.plan(m("iron_pickaxe", 1), m("stone_pickaxe", 1, "carrot", 5), m("coal", 72, "raw_iron", 3), book(), o);

      assertEquals(m("raw_iron", 3, "coal", 1), p.take(), "one coal smelts 3 raw iron, not a stack");
      assertEquals(m("log", 1), p.exactGather(), "only the sticks' log is missing");
      assertFalse(p.gather().containsKey("coal"));
      assertFalse(p.gather().containsKey("raw_iron"));
      assertEquals(3, p.smelts());
      assertTrue(p.tools().isEmpty(), "the stone pickaxe on hand is enough; no iron is mined anyway");
      assertEquals(
         List.of(
            new GetPlanner.Step(GetPlanner.StepKind.SMELT, "iron_ingot", 3),
            new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "planks", 4),
            new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "stick", 4),
            new GetPlanner.Step(GetPlanner.StepKind.CRAFT, "iron_pickaxe", 1)
         ),
         p.make()
      );
      assertEquals("take 3 raw iron, 1 coal from the depot; gather 1 log; smelt 3 iron ingot; craft 4 planks, 4 stick, 1 iron pickaxe", p.describe());
   }

   /** Case 2 with sticks on hand: nothing at all to gather. */
   @Test
   void case2_withSticksNothingIsGathered() {
      GetPlanner.Plan p = GetPlanner.plan(
         m("iron_pickaxe", 1), m("stone_pickaxe", 1, "stick", 2), m("coal", 72, "raw_iron", 3), book(), new GetPlanner.Options().pickaxe(2)
      );
      assertEquals(m("raw_iron", 3, "coal", 1), p.take());
      assertFalse(p.needsGathering());
   }

   /** Case 2 after the bad run: the stack of coal it brought back is used, only the raw iron comes from the depot. */
   @Test
   void case2_coalCarriedIsUsedFirst() {
      GetPlanner.Plan p = GetPlanner.plan(
         m("iron_pickaxe", 1), m("stone_pickaxe", 1, "stick", 2, "coal", 64), m("coal", 72, "raw_iron", 3), book(), new GetPlanner.Options().pickaxe(2)
      );
      assertEquals(m("raw_iron", 3), p.take());
      assertEquals(1, p.fromInventory().get("coal"));
   }

   /** Case 2 with one raw iron short: mine exactly one more (the stone pickaxe can), still no coal mining. */
   @Test
   void case2_mineOnlyTheMissingIron() {
      GetPlanner.Plan p = GetPlanner.plan(
         m("iron_pickaxe", 1), m("stone_pickaxe", 1, "stick", 2), m("coal", 72, "raw_iron", 2), book(), new GetPlanner.Options().pickaxe(2)
      );
      assertEquals(m("raw_iron", 2, "coal", 1), p.take());
      assertEquals(m("raw_iron", 1), p.exactGather());
      assertTrue(p.tools().isEmpty());
   }
}
