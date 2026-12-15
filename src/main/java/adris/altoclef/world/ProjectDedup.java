package adris.altoclef.world;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Finds copies: items with the same signature; the best of each group (by {@code better}, first wins) is kept. Pure. */
public final class ProjectDedup {
   private ProjectDedup() {
   }

   /** The items to remove (every copy but the best of its group). Items with a null signature are never copies. */
   public static <T> List<T> duplicates(List<T> items, Function<T, String> signature, Comparator<T> better) {
      Map<String, List<T>> groups = new LinkedHashMap<>();
      for (T t : items) {
         String s = signature.apply(t);
         if (s != null) {
            groups.computeIfAbsent(s, k -> new ArrayList<>()).add(t);
         }
      }

      List<T> out = new ArrayList<>();
      for (List<T> g : groups.values()) {
         if (g.size() > 1) {
            List<T> sorted = new ArrayList<>(g);
            sorted.sort(better);
            out.addAll(sorted.subList(1, sorted.size()));
         }
      }

      return out;
   }

   /** A placement's signature: same design, same place, same turn = the same project. */
   public static String signature(String kind, String source, String name, String dim, int x, int y, int z, int rotation, String mirror) {
      return kind + "|" + source + "|" + name + "|" + dim + "|" + x + "," + y + "," + z + "|" + Math.floorMod(rotation, 4) + "|" + (mirror == null ? "" : mirror);
   }
}
