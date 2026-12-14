package adris.altoclef.smartget.plan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * When the bot should go for food, and where from. Eating what it carries is handled elsewhere ({@code autoEat}); this
 * decides about getting more:
 *
 * <ol>
 *    <li>Food it carries comes first: with something to eat it never leaves its task for food.</li>
 *    <li>The depot next: a quick top-up when the bot is at the depot anyway and carries less than
 *    {@code minimumFoodAllowed}; a trip there when it is starving.</li>
 *    <li>Hunting or gathering last: only when hunger is really low, nothing is carried and the depot has none, and then
 *    only nearby.</li>
 * </ol>
 *
 * <p>Getting food interrupts the player's task only in an emergency (starving, or low health that can't heal because
 * hunger is too low). Plain Java, no Minecraft classes.</p>
 */
public final class FoodPlanner {
   /** At or below this hunger level the player can't sprint: hunger is really low. */
   public static final int LOW_HUNGER = 6;
   /** Health regenerates only at this hunger level or above. */
   public static final int REGEN_HUNGER = 18;
   /** Health (half hearts) at or below which not healing is an emergency. */
   public static final float LOW_HEALTH = 8.0F;
   /** "At the depot": close enough that a top-up is a few steps, not a trip. */
   public static final double NEAR_DEPOT = 24.0;
   /** A starving hunt brings back at most this many points: enough to get going again, then back to the task. */
   public static final int HUNT_CAP = 12;
   /**
    * Never taken from the depot to eat: food that hurts (raw chicken, rotten flesh, spider eyes, poisonous potatoes,
    * pufferfish, suspicious stew), teleports (chorus fruit), or is precious (golden apples).
    */
   public static final Set<String> NOT_FROM_DEPOT = Set.of(
      "rotten_flesh", "spider_eye", "poisonous_potato", "pufferfish", "chicken", "suspicious_stew", "chorus_fruit", "golden_apple",
      "enchanted_golden_apple"
   );

   private FoodPlanner() {
   }

   public enum Action {
      /** Nothing to do (eat what is carried when hungry). */
      NONE,
      /** At the depot anyway: take some food along. */
      TOP_UP_FROM_DEPOT,
      /** Starving and nothing to eat: go to the depot for food. */
      FETCH_FROM_DEPOT,
      /** Starving, nothing carried, none in the depot: hunt or gather nearby. */
      HUNT_NEARBY
   }

   /**
    * @param foodLevel          hunger bar, 0..20
    * @param health             half hearts, 0..20
    * @param carriedFood        hunger points of the food carried
    * @param depotFood          hunger points of the food in the depot (0 when there is no usable depot)
    * @param depotDistance      blocks to the depot (infinite when none)
    * @param minimumFoodAllowed top up below this many points carried (0 = never top up)
    * @param foodUnitsToCollect how many points to bring back when getting food
    */
   public record State(int foodLevel, float health, int carriedFood, int depotFood, double depotDistance, int minimumFoodAllowed, int foodUnitsToCollect) {
   }

   /** What to do, and how many hunger points to get. */
   public record Decision(Action action, int units, boolean emergency) {
      public static final Decision NOTHING = new Decision(Action.NONE, 0, false);

      public boolean interruptsTask() {
         return this.action != Action.NONE;
      }
   }

   /** Starving, or hurt and too hungry to heal. */
   public static boolean emergency(int foodLevel, float health) {
      return foodLevel <= LOW_HUNGER || health <= LOW_HEALTH && foodLevel < REGEN_HUNGER;
   }

   public static Decision decide(State s) {
      boolean emergency = emergency(s.foodLevel(), s.health());
      int wanted = Math.max(s.foodUnitsToCollect(), 1);
      if (s.carriedFood() > 0) {
         // Something to eat: never leave the task for more, but fill up when standing at the depot.
         if (s.carriedFood() < s.minimumFoodAllowed() && s.depotFood() > 0 && s.depotDistance() <= NEAR_DEPOT) {
            return new Decision(Action.TOP_UP_FROM_DEPOT, Math.max(1, Math.max(wanted, s.minimumFoodAllowed()) - s.carriedFood()), false);
         }

         return Decision.NOTHING;
      }

      if (s.depotFood() > 0) {
         if (emergency) {
            return new Decision(Action.FETCH_FROM_DEPOT, wanted, true);
         }

         if (s.minimumFoodAllowed() > 0 && s.depotDistance() <= NEAR_DEPOT) {
            return new Decision(Action.TOP_UP_FROM_DEPOT, Math.max(wanted, s.minimumFoodAllowed()), false);
         }

         return Decision.NOTHING;
      }

      if (emergency) {
         return new Decision(Action.HUNT_NEARBY, Math.min(wanted, HUNT_CAP), true);
      }

      return Decision.NOTHING;
   }

   /** A food the depot holds: id, how many, hunger points each. */
   public record Food(String id, int count, int nutrition) {
   }

   /**
    * Which foods to take from the depot for {@code units} hunger points: the most filling first, never the junk ones
    * (raw chicken, rotten flesh, spider eyes ...), whole items, stopping as soon as there is enough.
    */
   public static Map<String, Integer> pickFromDepot(List<Food> stored, int units, Set<String> junk) {
      List<Food> foods = new ArrayList<>();
      for (Food f : stored) {
         if (f.count() > 0 && f.nutrition() > 0 && (junk == null || !junk.contains(f.id()))) {
            foods.add(f);
         }
      }

      foods.sort(Comparator.comparingInt(Food::nutrition).reversed().thenComparing(Food::id));
      Map<String, Integer> take = new LinkedHashMap<>();
      int left = units;
      for (Food f : foods) {
         if (left <= 0) {
            break;
         }

         int n = Math.min(f.count(), (left + f.nutrition() - 1) / f.nutrition());
         if (n > 0) {
            take.put(f.id(), n);
            left -= n * f.nutrition();
         }
      }

      return take;
   }
}
