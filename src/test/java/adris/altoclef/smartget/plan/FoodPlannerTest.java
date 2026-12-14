package adris.altoclef.smartget.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class FoodPlannerTest {
   private static final double FAR = 200.0;
   private static final double AT_DEPOT = 5.0;

   private static FoodPlanner.Decision decide(int food, float health, int carried, int depotFood, double depotDist) {
      return FoodPlanner.decide(new FoodPlanner.State(food, health, carried, depotFood, depotDist, 10, 20));
   }

   @Test
   void carryingFoodNeverLeavesTheTask() {
      // Even starving: it eats what it carries (autoEat) instead of going anywhere.
      assertEquals(FoodPlanner.Action.NONE, decide(4, 20, 9, 0, FAR).action());
      assertEquals(FoodPlanner.Action.NONE, decide(20, 20, 9, 100, FAR).action());
   }

   @Test
   void topsUpWhenStandingAtTheDepot() {
      FoodPlanner.Decision d = decide(20, 20, 9, 100, AT_DEPOT);
      assertEquals(FoodPlanner.Action.TOP_UP_FROM_DEPOT, d.action());
      assertEquals(11, d.units(), "up to foodUnitsToCollect (20)");
      assertFalse(d.emergency());
   }

   @Test
   void noHuntingWhileNotHungry() {
      assertEquals(FoodPlanner.Action.NONE, decide(20, 20, 0, 0, FAR).action());
      assertEquals(FoodPlanner.Action.NONE, decide(10, 20, 0, 0, FAR).action());
      assertEquals(FoodPlanner.Action.NONE, decide(10, 20, 0, 50, FAR).action(), "depot far, not starving: keep working");
   }

   @Test
   void starvingGoesToTheDepotFirst() {
      FoodPlanner.Decision d = decide(6, 20, 0, 50, FAR);
      assertEquals(FoodPlanner.Action.FETCH_FROM_DEPOT, d.action());
      assertTrue(d.emergency());
   }

   @Test
   void starvingWithNoFoodAnywhereHuntsNearby() {
      FoodPlanner.Decision d = decide(3, 20, 0, 0, FAR);
      assertEquals(FoodPlanner.Action.HUNT_NEARBY, d.action());
      assertTrue(d.emergency());
      assertEquals(FoodPlanner.HUNT_CAP, d.units(), "a short hunt, then back to the task");
   }

   @Test
   void neverEatsTheGoldenApplesOrPoisonFromTheDepot() {
      Map<String, Integer> take = FoodPlanner.pickFromDepot(
         List.of(new FoodPlanner.Food("golden_apple", 5, 4), new FoodPlanner.Food("chicken", 9, 2), new FoodPlanner.Food("bread", 1, 5)), 20,
         FoodPlanner.NOT_FROM_DEPOT
      );
      assertEquals(Map.of("bread", 1), take);
   }

   @Test
   void lowHealthThatCannotHealIsAnEmergency() {
      assertTrue(FoodPlanner.emergency(12, 6));
      assertFalse(FoodPlanner.emergency(18, 6), "hunger 18 heals by itself");
      assertFalse(FoodPlanner.emergency(12, 20));
      assertEquals(FoodPlanner.Action.HUNT_NEARBY, decide(12, 6, 0, 0, FAR).action());
   }

   @Test
   void minimumZeroDisablesTopUpsButNotEmergencies() {
      FoodPlanner.State calm = new FoodPlanner.State(20, 20, 0, 100, AT_DEPOT, 0, 30);
      assertEquals(FoodPlanner.Action.NONE, FoodPlanner.decide(calm).action());
      FoodPlanner.State starving = new FoodPlanner.State(5, 20, 0, 100, AT_DEPOT, 0, 30);
      assertEquals(FoodPlanner.Action.FETCH_FROM_DEPOT, FoodPlanner.decide(starving).action());
   }

   @Test
   void picksTheMostFillingFoodAndSkipsJunk() {
      List<FoodPlanner.Food> stored = List.of(
         new FoodPlanner.Food("carrot", 10, 3), new FoodPlanner.Food("cooked_beef", 2, 8), new FoodPlanner.Food("rotten_flesh", 30, 4),
         new FoodPlanner.Food("bread", 5, 5)
      );
      Map<String, Integer> take = FoodPlanner.pickFromDepot(stored, 20, Set.of("rotten_flesh"));
      assertEquals(Map.of("cooked_beef", 2, "bread", 1), take, "16 + 5 = 21 points");
   }

   @Test
   void takesWhatThereIsWhenShort() {
      Map<String, Integer> take = FoodPlanner.pickFromDepot(List.of(new FoodPlanner.Food("apple", 2, 4)), 20, Set.of());
      assertEquals(Map.of("apple", 2), take);
   }
}
