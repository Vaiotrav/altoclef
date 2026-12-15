package adris.altoclef.world;

import java.util.List;
import java.util.function.Function;

/**
 * Is a saved depot here? Compares the saved containers with the blocks at their positions in the loaded world. Pure,
 * unit-tested.
 *
 * <p>Rule: wait until at least {@code min(3, containers)} positions are loaded. It is a match when at least that many
 * hold the same block as saved and at least 80% of the loaded ones do. It is not a match when fewer than half of the
 * loaded ones do, or when every position is loaded and it still is no match.</p>
 */
public final class DepotMatch {
   public static final int NEED = 3;

   private DepotMatch() {
   }

   /** A saved container: position and block id ("chest", "barrel", "minecraft:trapped_chest"...). */
   public record Expected(int x, int y, int z, String kind) {
   }

   public enum Verdict {
      MATCH,
      NO_MATCH,
      WAIT
   }

   public record Result(Verdict verdict, int checked, int matched, int total) {
   }

   /** {@code blockAt} gives the block id at a position, or null while its chunk is not loaded. */
   public static Result evaluate(List<Expected> boxes, Function<Expected, String> blockAt) {
      int total = boxes.size();
      if (total == 0) {
         return new Result(Verdict.NO_MATCH, 0, 0, 0);
      }

      int checked = 0;
      int matched = 0;
      for (Expected e : boxes) {
         String id = blockAt.apply(e);
         if (id != null) {
            checked++;
            if (sameBlock(id, e.kind)) {
               matched++;
            }
         }
      }

      int need = Math.min(NEED, total);
      Verdict v;
      if (checked < need) {
         v = Verdict.WAIT;
      } else if (matched >= need && matched * 5 >= checked * 4) {
         v = Verdict.MATCH;
      } else if (matched * 2 < checked || checked == total) {
         v = Verdict.NO_MATCH;
      } else {
         v = Verdict.WAIT;
      }

      return new Result(v, checked, matched, total);
   }

   /** "chest" and "minecraft:chest" are the same block. */
   public static boolean sameBlock(String a, String b) {
      return a != null && b != null && strip(a).equals(strip(b));
   }

   private static String strip(String id) {
      return id.startsWith("minecraft:") ? id.substring(10) : id;
   }
}
