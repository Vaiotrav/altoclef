package adris.altoclef.design;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Bill of materials of a grid (or some of its layers): items by namespaced id (most first), water and lava
 * placements, and the unobtainable blocks that will be skipped (by block id, with how many cells). Substitutions
 * replace a block id by another ({@code "skip"} or air leaves the cell out). Pure Java.
 */
public final class Bom {
   /** Substitution target that leaves a cell out. */
   public static final String SKIP = "skip";
   private final Map<String, Integer> items;
   private final Map<String, Integer> unobtainable;
   private final int water;
   private final int lava;
   private final int cells;

   private Bom(Map<String, Integer> items, Map<String, Integer> unobtainable, int water, int lava, int cells) {
      this.items = sortedByCount(items);
      this.unobtainable = sortedByCount(unobtainable);
      this.water = water;
      this.lava = lava;
      this.cells = cells;
   }

   /** The whole grid. */
   public static Bom of(BlockGrid grid, Map<String, String> substitutions, Predicate<String> itemExists) {
      return ofLayers(grid, 0, grid.height() - 1, substitutions, itemExists);
   }

   /** Layers y0..y1 (inclusive). */
   public static Bom ofLayers(BlockGrid grid, int y0, int y1, Map<String, String> substitutions, Predicate<String> itemExists) {
      BlockItems.Cost[] costs = costs(grid, substitutions, itemExists);
      int[] counts = new int[costs.length];
      for (int y = Math.max(0, y0); y <= Math.min(grid.height() - 1, y1); y++) {
         for (int z = 0; z < grid.length(); z++) {
            for (int x = 0; x < grid.width(); x++) {
               counts[grid.id(x, y, z)]++;
            }
         }
      }

      return fromCounts(grid, costs, counts);
   }

   /** Per palette index: the cost of one cell (after substitutions). */
   public static BlockItems.Cost[] costs(BlockGrid grid, Map<String, String> substitutions, Predicate<String> itemExists) {
      List<String> palette = grid.palette();
      BlockItems.Cost[] costs = new BlockItems.Cost[palette.size()];
      for (int i = 0; i < costs.length; i++) {
         BlockStateString s = substitute(BlockStateString.parse(palette.get(i)), substitutions);
         costs[i] = s == null ? BlockItems.Cost.NOTHING : BlockItems.cost(s, itemExists);
      }

      return costs;
   }

   /** Totals from per-palette-index cell counts. */
   public static Bom fromCounts(BlockGrid grid, BlockItems.Cost[] costs, int[] counts) {
      Map<String, Integer> items = new LinkedHashMap<>();
      Map<String, Integer> unobtainable = new LinkedHashMap<>();
      int water = 0;
      int lava = 0;
      int cells = 0;
      for (int i = 0; i < costs.length; i++) {
         int n = counts[i];
         BlockItems.Cost c = costs[i];
         if (n == 0 || c.skip()) {
            continue;
         }

         if (c.unobtainable() != null) {
            unobtainable.merge(c.unobtainable(), n, Integer::sum);
            continue;
         }

         cells += n;
         water += c.water() * n;
         lava += c.lava() * n;
         for (Map.Entry<String, Integer> e : c.items().entrySet()) {
            items.merge(e.getKey(), e.getValue() * n, Integer::sum);
         }
      }

      return new Bom(items, unobtainable, water, lava, cells);
   }

   /**
    * The state to build after substitutions, or null to leave the cell out (a "skip" or air substitution).
    * Substitution keys and values are block ids; properties are kept.
    */
   public static BlockStateString substitute(BlockStateString s, Map<String, String> substitutions) {
      if (substitutions == null || substitutions.isEmpty()) {
         return s;
      }

      String to = substitutions.get(s.block());
      if (to == null) {
         return s;
      }

      if (to.equals(SKIP) || BlockStateString.isAirId(BlockStateString.namespaced(to))) {
         return null;
      }

      return s.withBlock(to);
   }

   /** The design as it will be built: substitutions applied, skipped blocks turned into air. */
   public static BlockGrid substituted(BlockGrid grid, Map<String, String> substitutions) {
      if (substitutions == null || substitutions.isEmpty()) {
         return grid;
      }

      return grid.mapped(text -> {
         BlockStateString s = substitute(BlockStateString.parse(text), substitutions);
         return s == null ? null : s.toString();
      });
   }

   /** Items by namespaced id, most first. */
   public Map<String, Integer> items() {
      return this.items;
   }

   /** Unobtainable block ids and how many cells each (left out unless substituted), most first. */
   public Map<String, Integer> unobtainable() {
      return this.unobtainable;
   }

   /** Water source placements (water blocks and waterlogged blocks). */
   public int water() {
      return this.water;
   }

   /** Lava source placements. */
   public int lava() {
      return this.lava;
   }

   /** Cells that will be built (not air, not skipped, not unobtainable). */
   public int cells() {
      return this.cells;
   }

   public int totalItems() {
      int n = 0;
      for (int v : this.items.values()) {
         n += v;
      }

      return n;
   }

   /** Buckets to carry: one per placement, at most 8 (they are refilled). */
   public int bucketsNeeded(boolean lavaToo) {
      int n = Math.min(8, this.water);
      if (lavaToo) {
         n += Math.min(4, this.lava);
      }

      return n;
   }

   private static Map<String, Integer> sortedByCount(Map<String, Integer> m) {
      List<Map.Entry<String, Integer>> list = new ArrayList<>(m.entrySet());
      list.sort((a, b) -> b.getValue().equals(a.getValue()) ? a.getKey().compareTo(b.getKey()) : Integer.compare(b.getValue(), a.getValue()));
      Map<String, Integer> out = new LinkedHashMap<>();
      for (Map.Entry<String, Integer> e : list) {
         out.put(e.getKey(), e.getValue());
      }

      return java.util.Collections.unmodifiableMap(out);
   }
}
