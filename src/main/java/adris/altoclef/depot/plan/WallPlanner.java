package adris.altoclef.depot.plan;

import java.util.ArrayList;
import java.util.List;

/**
 * Where {@code @depot expand} puts new double chests: a straight wall of chests next to the depot, with a 2-block aisle
 * between it and the depot, the chests facing the aisle. Later expansions continue the same wall. Pure logic (the world
 * is asked through {@link World}), unit tested.
 */
public final class WallPlanner {
   private WallPlanner() {
   }

   /** What the planner needs to know about the world. */
   public interface World {
      /** Air or something a placed block replaces (grass, snow layer, flowers). */
      boolean free(int x, int y, int z);

      /** A full block to stand on / place against. */
      boolean solid(int x, int y, int z);
   }

   public record Cell(int x, int y, int z) {
      public Cell offset(int dx, int dy, int dz) {
         return new Cell(this.x + dx, this.y + dy, this.z + dz);
      }
   }

   /**
    * A wall: cell i is at start + i * dir (at height y); chests face {@code face} (towards the aisle). Each double chest
    * takes cells 2k and 2k+1.
    */
   public record Wall(int startX, int startZ, int y, int dirX, int dirZ, int faceX, int faceZ) {
      public Cell cell(int i) {
         return new Cell(this.startX + this.dirX * i, this.y, this.startZ + this.dirZ * i);
      }

      /** Where to stand to place / open cell i: two blocks in front of it, in the aisle. */
      public Cell stand(int i) {
         return this.cell(i).offset(this.faceX * 2, 0, this.faceZ * 2);
      }
   }

   /** {@code firstIndex}: first cell to fill; {@code pairs}: how many double chests fit there (maybe fewer than asked). */
   public record Plan(Wall wall, int firstIndex, int pairs, List<Cell> groundFixes) {
   }

   public static final int MAX_CELLS = 32;

   /**
    * @param minX..maxZ bounding box of the depot's containers; {@code floorY} the lowest container level
    * @param existing   the wall used before (or null) and how many cells of it are filled
    */
   public static Plan plan(World world, int minX, int maxX, int minZ, int maxZ, int floorY, int pairs, Wall existing, int existingCells) {
      if (existing != null) {
         Plan p = evaluate(world, existing, existingCells, pairs);
         if (p.pairs > 0) {
            return p;
         }
      }

      Plan best = null;
      for (Wall w : candidates(minX, maxX, minZ, maxZ, floorY)) {
         Plan p = evaluate(world, w, 0, pairs);
         if (p.pairs == 0) {
            continue;
         }

         if (best == null || p.pairs > best.pairs || p.pairs == best.pairs && p.groundFixes.size() < best.groundFixes.size()) {
            best = p;
         }
      }

      return best;
   }

   static List<Wall> candidates(int minX, int maxX, int minZ, int maxZ, int y) {
      List<Wall> out = new ArrayList<>();
      // North of the depot, facing south (towards it); then south, west, east. Each from either end.
      out.add(new Wall(minX, minZ - 3, y, 1, 0, 0, 1));
      out.add(new Wall(maxX, minZ - 3, y, -1, 0, 0, 1));
      out.add(new Wall(minX, maxZ + 3, y, 1, 0, 0, -1));
      out.add(new Wall(maxX, maxZ + 3, y, -1, 0, 0, -1));
      out.add(new Wall(minX - 3, minZ, y, 0, 1, 1, 0));
      out.add(new Wall(minX - 3, maxZ, y, 0, -1, 1, 0));
      out.add(new Wall(maxX + 3, minZ, y, 0, 1, -1, 0));
      out.add(new Wall(maxX + 3, maxZ, y, 0, -1, -1, 0));
      return out;
   }

   private static Plan evaluate(World world, Wall w, int from, int pairs) {
      List<Cell> fixes = new ArrayList<>();
      int ok = 0;
      int end = Math.min(MAX_CELLS, from + pairs * 2);
      for (int i = from; i < end; i++) {
         Cell c = w.cell(i);
         if (!cellOk(world, w, c)) {
            break;
         }

         ok++;
      }

      int fitPairs = ok / 2;
      for (int i = from; i < from + fitPairs * 2; i++) {
         Cell c = w.cell(i);
         if (!world.solid(c.x, c.y - 1, c.z)) {
            fixes.add(c.offset(0, -1, 0));
         }
      }

      return new Plan(w, from, fitPairs, fixes);
   }

   private static boolean cellOk(World world, Wall w, Cell c) {
      // The chest spot, room above it (to open it and for a label), and the two aisle cells in front (feet + head).
      if (!world.free(c.x, c.y, c.z) || !world.free(c.x, c.y + 1, c.z)) {
         return false;
      }

      for (int d = 1; d <= 2; d++) {
         int ax = c.x + w.faceX * d;
         int az = c.z + w.faceZ * d;
         if (!world.free(ax, c.y, az) || !world.free(ax, c.y + 1, az)) {
            return false;
         }
      }

      // Ground below must be solid or at least placeable against (we fill it); not a long drop.
      return world.solid(c.x, c.y - 1, c.z) || world.solid(c.x, c.y - 2, c.z);
   }
}
