package adris.altoclef.depot.plan;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Plans a builder's refill trip to storage: the materials of the current stage and the following ones, as much as fits
 * in the free inventory slots, keeping some slots free (for scaffold blocks picked up while building). Pure logic (keys
 * are material names, e.g. item ids), unit tested.
 */
public final class RefillPlanner {
   private RefillPlanner() {
   }

   /**
    * @param take          how many of each material to take from storage
    * @param missing       what the covered stages still lack after taking everything storage has
    * @param stagesCovered whole stages (from the first one given) the inventory will hold
    * @param partial       true if a stage after those was partly loaded to fill the room left
    */
   public record Plan(Map<String, Integer> take, Map<String, Integer> missing, int stagesCovered, boolean partial) {
      public boolean isEmpty() {
         return this.take.isEmpty();
      }
   }

   /**
    * @param stageNeeds    what each stage still needs, the current stage first
    * @param carryAlways   carried on top of the first stage (e.g. 64 scaffold blocks)
    * @param inventory     what the inventory holds now (by material)
    * @param storage       what storage holds (by material)
    * @param freeSlots     empty inventory slots
    * @param reserveSlots  slots to leave empty
    * @param stackSize     stack size per material
    */
   public static Plan plan(List<Map<String, Integer>> stageNeeds, Map<String, Integer> carryAlways, Map<String, Integer> inventory,
      Map<String, Integer> storage, int freeSlots, int reserveSlots, ToIntFunction<String> stackSize) {
      int budget = Math.max(0, freeSlots - reserveSlots);
      Map<String, Integer> want = new LinkedHashMap<>(carryAlways);
      Map<String, Integer> take = takeFor(want, inventory, storage);
      int covered = 0;
      boolean partial = false;
      if (slotsFor(take, inventory, stackSize) > budget) {
         // Not even the always-carried part fits: as much of it as fits.
         take = fill(new LinkedHashMap<>(), want, inventory, storage, budget, stackSize);
         return new Plan(take, missingFor(want, inventory, storage), 0, true);
      }

      for (Map<String, Integer> stage : stageNeeds) {
         Map<String, Integer> next = new LinkedHashMap<>(want);
         stage.forEach((k, v) -> next.merge(k, Math.max(0, v), Integer::sum));
         Map<String, Integer> nextTake = takeFor(next, inventory, storage);
         if (slotsFor(nextTake, inventory, stackSize) <= budget) {
            want = next;
            take = nextTake;
            covered++;
            continue;
         }

         // This stage only partly fits: add what fits, in the stage's own order.
         Map<String, Integer> filled = fill(new LinkedHashMap<>(take), next, inventory, storage, budget, stackSize);
         partial = !filled.equals(take);
         if (covered == 0) {
            // The current stage itself: report what it lacks.
            want = next;
         }

         take = filled;
         break;
      }

      Map<String, Integer> cleaned = new LinkedHashMap<>();
      take.forEach((k, v) -> {
         if (v > 0) {
            cleaned.put(k, v);
         }
      });
      return new Plan(cleaned, missingFor(want, inventory, storage), covered, partial);
   }

   private static Map<String, Integer> takeFor(Map<String, Integer> want, Map<String, Integer> inventory, Map<String, Integer> storage) {
      Map<String, Integer> take = new LinkedHashMap<>();
      want.forEach((k, v) -> {
         int short_ = v - inventory.getOrDefault(k, 0);
         int n = Math.min(Math.max(0, short_), Math.max(0, storage.getOrDefault(k, 0)));
         if (n > 0) {
            take.put(k, n);
         }
      });
      return take;
   }

   private static Map<String, Integer> missingFor(Map<String, Integer> want, Map<String, Integer> inventory, Map<String, Integer> storage) {
      Map<String, Integer> missing = new LinkedHashMap<>();
      want.forEach((k, v) -> {
         int m = v - inventory.getOrDefault(k, 0) - Math.max(0, storage.getOrDefault(k, 0));
         if (m > 0) {
            missing.put(k, m);
         }
      });
      return missing;
   }

   /** New slots the taken amounts need on top of what the inventory already uses. */
   static int slotsFor(Map<String, Integer> take, Map<String, Integer> inventory, ToIntFunction<String> stackSize) {
      int slots = 0;
      for (Map.Entry<String, Integer> e : take.entrySet()) {
         int size = Math.max(1, stackSize.applyAsInt(e.getKey()));
         int inv = inventory.getOrDefault(e.getKey(), 0);
         slots += ceil(inv + e.getValue(), size) - ceil(inv, size);
      }

      return slots;
   }

   /** Add to {@code take} what {@code want} still needs, in order, within the slot budget. */
   private static Map<String, Integer> fill(Map<String, Integer> take, Map<String, Integer> want, Map<String, Integer> inventory,
      Map<String, Integer> storage, int budget, ToIntFunction<String> stackSize) {
      int used = slotsFor(take, inventory, stackSize);
      for (Map.Entry<String, Integer> e : want.entrySet()) {
         String k = e.getKey();
         int size = Math.max(1, stackSize.applyAsInt(k));
         int inv = inventory.getOrDefault(k, 0);
         int already = take.getOrDefault(k, 0);
         int extraWanted = Math.max(0, e.getValue() - inv - already);
         int extraAvail = Math.max(0, storage.getOrDefault(k, 0) - already);
         int extra = Math.min(extraWanted, extraAvail);
         if (extra <= 0) {
            continue;
         }

         int carry = inv + already;
         int roomInLastStack = (size - carry % size) % size;
         int room = roomInLastStack + Math.max(0, budget - used) * size;
         int add = Math.min(extra, room);
         if (add <= 0) {
            continue;
         }

         used += ceil(carry + add, size) - ceil(carry, size);
         take.put(k, already + add);
      }

      return take;
   }

   private static int ceil(int n, int size) {
      return (n + size - 1) / size;
   }
}
