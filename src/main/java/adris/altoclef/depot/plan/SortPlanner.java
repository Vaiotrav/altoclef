package adris.altoclef.depot.plan;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * Decides which depot container holds which {@link ItemCategory}. Pure logic, unit tested.
 *
 * <p>Labels are sticky: a container keeps its category while that category still needs it, so sorting twice moves
 * nothing the second time and a small change in counts never reshuffles the whole depot. A category that needs more
 * room takes the free container closest (in wall order) to its other containers; with no free container left it takes
 * one from a category that has more room than it needs. Containers nobody needs stay unlabelled (spare room).</p>
 */
public final class SortPlanner {
   private SortPlanner() {
   }

   /**
    * A container. {@code order} is its place along the depot wall (neighbours have neighbouring numbers).
    * {@code label} is its current category, or null.
    */
   public record Box(int id, int order, int slots, ItemCategory label) {
   }

   /** {@code labels}: container id to category (null = spare). {@code shortSlots}: slots still missing (0 = all fits). */
   public record Result(Map<Integer, ItemCategory> labels, int shortSlots) {
   }

   /** Slots needed to hold these item counts (whole stacks). */
   public static int slotsFor(Map<String, Integer> counts, ToIntFunction<String> stackSize) {
      int slots = 0;
      for (Map.Entry<String, Integer> e : counts.entrySet()) {
         int size = Math.max(1, stackSize.applyAsInt(e.getKey()));
         slots += (Math.max(0, e.getValue()) + size - 1) / size;
      }

      return slots;
   }

   /** Slots needed per category for these depot + inventory totals. */
   public static Map<ItemCategory, Integer> needs(Map<String, Integer> totals, java.util.function.Function<String, ItemCategory> category,
      ToIntFunction<String> stackSize) {
      Map<ItemCategory, Map<String, Integer>> split = new EnumMap<>(ItemCategory.class);
      totals.forEach((id, n) -> {
         if (n > 0) {
            split.computeIfAbsent(category.apply(id), k -> new LinkedHashMap<>()).merge(id, n, Integer::sum);
         }
      });
      Map<ItemCategory, Integer> needs = new EnumMap<>(ItemCategory.class);
      split.forEach((c, m) -> needs.put(c, slotsFor(m, stackSize)));
      return needs;
   }

   public static Result assign(List<Box> boxes, Map<ItemCategory, Integer> needSlots) {
      List<Box> sorted = new ArrayList<>(boxes);
      sorted.sort((a, b) -> a.order != b.order ? Integer.compare(a.order, b.order) : Integer.compare(a.id, b.id));
      Map<Integer, ItemCategory> labels = new LinkedHashMap<>();
      Map<Integer, Box> byId = new LinkedHashMap<>();
      for (Box b : sorted) {
         labels.put(b.id, b.label);
         byId.put(b.id, b);
      }

      int shortSlots = 0;
      for (ItemCategory c : ItemCategory.values()) {
         int need = needSlots.getOrDefault(c, 0);
         if (need <= 0) {
            continue;
         }

         while (capacity(labels, byId, c) < need) {
            Integer pick = closestFree(sorted, labels, c);
            if (pick == null) {
               pick = steal(sorted, labels, byId, needSlots, c);
            }

            if (pick == null) {
               shortSlots += need - capacity(labels, byId, c);
               break;
            }

            labels.put(pick, c);
         }
      }

      return new Result(labels, shortSlots);
   }

   private static int capacity(Map<Integer, ItemCategory> labels, Map<Integer, Box> byId, ItemCategory c) {
      int cap = 0;
      for (Map.Entry<Integer, ItemCategory> e : labels.entrySet()) {
         if (e.getValue() == c) {
            cap += byId.get(e.getKey()).slots;
         }
      }

      return cap;
   }

   /** The free container nearest to this category's containers; with none yet, the first free one after the
    * containers of earlier categories (so a first sort lays the categories out in order along the wall). */
   private static Integer closestFree(List<Box> sorted, Map<Integer, ItemCategory> labels, ItemCategory c) {
      List<Integer> own = new ArrayList<>();
      int lastEarlier = Integer.MIN_VALUE;
      for (Box b : sorted) {
         ItemCategory l = labels.get(b.id);
         if (l == c) {
            own.add(b.order);
         } else if (l != null && l.ordinal() < c.ordinal()) {
            lastEarlier = Math.max(lastEarlier, b.order);
         }
      }

      Integer best = null;
      long bestScore = Long.MAX_VALUE;
      for (Box b : sorted) {
         if (labels.get(b.id) != null) {
            continue;
         }

         long score;
         if (!own.isEmpty()) {
            int d = Integer.MAX_VALUE;
            for (int o : own) {
               d = Math.min(d, Math.abs(o - b.order));
            }

            score = d;
         } else {
            // After the earlier categories first, in order; then wrap around to anything before them.
            score = b.order > lastEarlier ? (long)b.order - lastEarlier : 1_000_000L + (lastEarlier - (long)b.order);
         }

         if (score < bestScore) {
            bestScore = score;
            best = b.id;
         }
      }

      return best;
   }

   /** Take a container from the category with the most room to spare (only if it can spare a whole container). */
   private static Integer steal(List<Box> sorted, Map<Integer, ItemCategory> labels, Map<Integer, Box> byId,
      Map<ItemCategory, Integer> needSlots, ItemCategory forCategory) {
      Integer best = null;
      int bestSpare = 0;
      for (int i = sorted.size() - 1; i >= 0; i--) {
         Box b = sorted.get(i);
         ItemCategory l = labels.get(b.id);
         if (l == null || l == forCategory) {
            continue;
         }

         int spare = capacity(labels, byId, l) - needSlots.getOrDefault(l, 0);
         if (spare >= b.slots && spare > bestSpare) {
            bestSpare = spare;
            best = b.id;
         }
      }

      return best;
   }
}
