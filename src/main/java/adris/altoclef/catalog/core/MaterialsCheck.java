package adris.altoclef.catalog.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** What a build needs compared with what you have (inventory + depot). */
public final class MaterialsCheck {
   /** One material. {@code obtainable}: AltoClef can get it by itself. */
   public record Row(String item, int need, int inInventory, int inDepot, boolean obtainable) {
      public int have() {
         return this.inInventory + this.inDepot;
      }

      public int missing() {
         return Math.max(0, this.need - this.have());
      }

      public boolean ready() {
         return this.missing() == 0;
      }
   }

   public record Summary(List<Row> rows, int needTotal, int haveTotal, int missingTotal, List<String> mustBring) {
      /** 0..1: share of all blocks you already have. */
      public double readyFraction() {
         return this.needTotal <= 0 ? 1.0 : (double)this.haveTotal / this.needTotal;
      }

      public boolean allReady() {
         return this.missingTotal == 0;
      }
   }

   private MaterialsCheck() {
   }

   /**
    * @param need bare item id -> count the build uses
    * @param inventory bare item id -> count in the inventory
    * @param depot bare item id -> count in the depot
    * @param cantGet items AltoClef has no way to get by itself (bare ids)
    */
   public static Summary compare(Map<String, Integer> need, Map<String, Integer> inventory, Map<String, Integer> depot, Set<String> cantGet) {
      List<Row> rows = new ArrayList<>();
      int needTotal = 0;
      int haveTotal = 0;
      int missingTotal = 0;
      List<String> bring = new ArrayList<>();
      for (Map.Entry<String, Integer> e : need.entrySet()) {
         int n = e.getValue() == null ? 0 : e.getValue();
         if (n <= 0) {
            continue;
         }

         String item = IndexParser.bare(e.getKey());
         int inv = Math.max(0, inventory.getOrDefault(item, 0));
         // What the inventory covers is not taken from the depot.
         int dep = Math.max(0, Math.min(depot.getOrDefault(item, 0), n - Math.min(n, inv)));
         boolean obtainable = cantGet == null || !cantGet.contains(item);
         Row row = new Row(item, n, Math.min(inv, n), dep, obtainable);
         rows.add(row);
         needTotal += n;
         haveTotal += Math.min(n, row.have());
         missingTotal += row.missing();
         if (!obtainable && row.missing() > 0) {
            bring.add(item);
         }
      }

      // Missing first (most missing on top), then the rest by amount.
      rows.sort(Comparator.<Row>comparingInt(r -> r.missing() > 0 ? 0 : 1)
         .thenComparing(Comparator.comparingInt(Row::missing).reversed())
         .thenComparing(Comparator.comparingInt(Row::need).reversed())
         .thenComparing(Row::item));
      return new Summary(rows, needTotal, haveTotal, missingTotal, bring);
   }
}
