package adris.altoclef.smartget.plan;

import static adris.altoclef.smartget.plan.GetPlannerTest.m;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FuelMathTest {
   @Test
   void vanillaBurnTimesByKey() {
      assertEquals(1600, FuelMath.ticksForKey("cooking/time_coal"));
      assertEquals(1600, FuelMath.ticksForKey("minecraft:cooking/time_coal"));
      assertEquals(16000, FuelMath.ticksForKey("cooking/time_coal_block"));
      assertEquals(300, FuelMath.ticksForKey("cooking/time_wood_blocks"));
      assertEquals(20000, FuelMath.ticksForKey("cooking/time_lava_bucket"));
      assertEquals(-1, FuelMath.ticksForKey("cooking/unknown"));
      assertEquals(-1, FuelMath.ticksForKey(null));
   }

   @Test
   void smeltsPerItem() {
      assertEquals(8.0, FuelMath.smeltsFor(1600));
      assertEquals(80.0, FuelMath.smeltsFor(16000));
      assertEquals(1.5, FuelMath.smeltsFor(300));
      assertEquals(0.0, FuelMath.smeltsFor(0));
   }

   @Test
   void oneCoalPerEightSmelts() {
      assertEquals(0, FuelMath.coalFor(0));
      assertEquals(1, FuelMath.coalFor(1));
      assertEquals(1, FuelMath.coalFor(3));
      assertEquals(1, FuelMath.coalFor(8));
      assertEquals(2, FuelMath.coalFor(9));
      assertEquals(8, FuelMath.coalFor(64));
   }

   @Test
   void coalStillNeededCountsWhatIsCarried() {
      assertEquals(0, FuelMath.coalStillNeeded(3, 8.0), "one coal carried covers 3 smelts");
      assertEquals(1, FuelMath.coalStillNeeded(3, 0.0));
      assertEquals(1, FuelMath.coalStillNeeded(10, 8.0));
      assertEquals(0, FuelMath.coalStillNeeded(10, 10.5));
      assertEquals(2, FuelMath.coalStillNeeded(17, 1.5));
   }

   @Test
   void payTakesOneCoalForThreeSmeltsNotAStack() {
      FuelMath.FuelPlan p = FuelMath.pay(3, m(), m("coal", 72));
      assertTrue(p.fromInventory().isEmpty());
      assertEquals(m("coal", 1), p.fromDepot());
      assertEquals(0, p.coalToGather());
   }

   @Test
   void payUsesInventoryThenDepotThenGathers() {
      FuelMath.FuelPlan p = FuelMath.pay(30, m("coal", 1), m("charcoal", 2));
      assertEquals(m("coal", 1), p.fromInventory());
      assertEquals(m("charcoal", 2), p.fromDepot());
      assertEquals(1, p.coalToGather(), "30 - 8 - 16 = 6 smelts left: 1 coal");
   }

   @Test
   void coalBlockOnlyWhenCoalRunsShort() {
      FuelMath.FuelPlan small = FuelMath.pay(5, m("coal", 1, "coal_block", 1), m());
      assertEquals(m("coal", 1), small.fromInventory());
      FuelMath.FuelPlan big = FuelMath.pay(50, m("coal", 1, "coal_block", 1), m());
      assertEquals(m("coal", 1, "coal_block", 1), big.fromInventory());
      assertEquals(0, big.coalToGather());
   }

   @Test
   void nothingToPay() {
      FuelMath.FuelPlan p = FuelMath.pay(0, m("coal", 5), m("coal", 5));
      assertTrue(p.fromInventory().isEmpty());
      assertTrue(p.fromDepot().isEmpty());
      assertEquals(0, p.coalToGather());
   }
}
