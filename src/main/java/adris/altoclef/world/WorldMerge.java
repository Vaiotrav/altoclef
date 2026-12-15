package adris.altoclef.world;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;

/**
 * Merging one world's saved entry into another's, for stores that keep one thing per world (or per world and
 * dimension). Nothing is thrown away: when both worlds have one, the newer is filed under the target and the older stays
 * under the old key. Pure, unit-tested.
 */
public final class WorldMerge {
   public enum Outcome {
      /** The old world had nothing. */
      NOTHING,
      /** The target had nothing (or an empty one): moved over. */
      MOVED,
      /** Both had one; the target's was newer and stays; the old one stays under the old key. */
      KEPT_TARGET,
      /** Both had one; the old world's was newer: swapped (the target's older one now sits under the old key). */
      SWAPPED
   }

   private WorldMerge() {
   }

   /** One value per world. {@code empty} marks values that count as nothing (e.g. a farm entry with no site). */
   public static <V> Outcome mergeSingle(Map<String, V> worlds, String from, String to, Predicate<V> empty, ToLongFunction<V> time) {
      V a = worlds.get(from);
      if (a == null || empty.test(a) || from.equals(to)) {
         return Outcome.NOTHING;
      }

      V b = worlds.get(to);
      if (b == null || empty.test(b)) {
         worlds.put(to, a);
         worlds.remove(from);
         return Outcome.MOVED;
      }

      if (time.applyAsLong(a) > time.applyAsLong(b)) {
         worlds.put(to, a);
         worlds.put(from, b);
         return Outcome.SWAPPED;
      }

      return Outcome.KEPT_TARGET;
   }

   /** Counts per outcome of {@link #mergePerDimension}. */
   public record DimResult(int moved, int keptTarget, int swapped) {
      public int changed() {
         return this.moved + this.swapped;
      }
   }

   /** World -> dimension -> value (the depot): each dimension merged as in {@link #mergeSingle}. */
   public static <V> DimResult mergePerDimension(Map<String, Map<String, V>> worlds, String from, String to, ToLongFunction<V> time) {
      Map<String, V> a = worlds.get(from);
      if (a == null || a.isEmpty() || from.equals(to)) {
         return new DimResult(0, 0, 0);
      }

      Map<String, V> b = worlds.computeIfAbsent(to, k -> new LinkedHashMap<>());
      int moved = 0;
      int kept = 0;
      int swapped = 0;
      for (String dim : new java.util.ArrayList<>(a.keySet())) {
         switch (mergeSingle(dimView(a, b, dim), "from", "to", v -> false, time)) {
            case MOVED -> moved++;
            case KEPT_TARGET -> kept++;
            case SWAPPED -> swapped++;
            default -> {
            }
         }
      }

      if (a.isEmpty()) {
         worlds.remove(from);
      }

      if (b.isEmpty()) {
         worlds.remove(to);
      }

      return new DimResult(moved, kept, swapped);
   }

   /** A two-entry map view ("from", "to") over one dimension of two worlds, so mergeSingle can work on it. */
   private static <V> Map<String, V> dimView(Map<String, V> a, Map<String, V> b, String dim) {
      return new java.util.AbstractMap<>() {
         @Override
         public V get(Object key) {
            return "from".equals(key) ? a.get(dim) : "to".equals(key) ? b.get(dim) : null;
         }

         @Override
         public V put(String key, V value) {
            return "from".equals(key) ? a.put(dim, value) : b.put(dim, value);
         }

         @Override
         public V remove(Object key) {
            return "from".equals(key) ? a.remove(dim) : "to".equals(key) ? b.remove(dim) : null;
         }

         @Override
         public java.util.Set<Map.Entry<String, V>> entrySet() {
            throw new UnsupportedOperationException();
         }
      };
   }
}
