package adris.altoclef.depot.plan;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class WallPlannerTest {
   /** Flat ground at y = 63 (blocks at y <= 63 are solid), plus extra solid blocks. */
   private static class Flat implements WallPlanner.World {
      final Set<String> blocks = new HashSet<>();

      void put(int x, int y, int z) {
         this.blocks.add(x + "," + y + "," + z);
      }

      @Override
      public boolean free(int x, int y, int z) {
         return y > 63 && !this.blocks.contains(x + "," + y + "," + z);
      }

      @Override
      public boolean solid(int x, int y, int z) {
         return y <= 63 || this.blocks.contains(x + "," + y + "," + z);
      }
   }

   @Test
   void firstWallNorthOfDepotFacingIt() {
      Flat w = new Flat();
      WallPlanner.Plan p = WallPlanner.plan(w, 0, 5, 0, 3, 64, 2, null, 0);
      assertNotNull(p);
      assertEquals(2, p.pairs());
      assertEquals(new WallPlanner.Cell(0, 64, -3), p.wall().cell(0));
      assertEquals(new WallPlanner.Cell(3, 64, -3), p.wall().cell(3));
      assertEquals(1, p.wall().faceZ());
      assertEquals(new WallPlanner.Cell(0, 64, -1), p.wall().stand(0));
      assertEquals(0, p.groundFixes().size());
   }

   @Test
   void blockedSideIsSkipped() {
      Flat w = new Flat();
      // A tree trunk right where the north wall would start.
      w.put(1, 64, -3);
      w.put(1, 65, -3);
      WallPlanner.Plan p = WallPlanner.plan(w, 0, 5, 0, 3, 64, 2, null, 0);
      assertNotNull(p);
      assertEquals(2, p.pairs());
      // The north wall from the other end has cells 5,4,3,2 free: chosen before the south side.
      assertEquals(new WallPlanner.Cell(5, 64, -3), p.wall().cell(0));
      assertEquals(-1, p.wall().dirX());
   }

   @Test
   void continuesTheExistingWall() {
      Flat w = new Flat();
      WallPlanner.Wall wall = new WallPlanner.Wall(0, -3, 64, 1, 0, 0, 1);
      for (int i = 0; i < 4; i++) {
         WallPlanner.Cell c = wall.cell(i);
         w.put(c.x(), c.y(), c.z());
      }

      WallPlanner.Plan p = WallPlanner.plan(w, 0, 5, 0, 3, 64, 1, wall, 4);
      assertEquals(wall, p.wall());
      assertEquals(4, p.firstIndex());
      assertEquals(1, p.pairs());
   }

   @Test
   void prefersNoGroundFixesButFillsGapsWhenContinuing() {
      Flat w = new Flat() {
         @Override
         public boolean solid(int x, int y, int z) {
            if (x == 1 && y == 63 && z == -3) {
               return false;
            }

            return super.solid(x, y, z);
         }
      };
      WallPlanner.Plan fresh = WallPlanner.plan(w, 0, 5, 0, 3, 64, 1, null, 0);
      assertNotNull(fresh);
      assertEquals(0, fresh.groundFixes().size());
      assertEquals(5, fresh.wall().cell(0).x());

      WallPlanner.Wall wall = new WallPlanner.Wall(0, -3, 64, 1, 0, 0, 1);
      WallPlanner.Plan cont = WallPlanner.plan(w, 0, 5, 0, 3, 64, 1, wall, 0);
      assertEquals(wall, cont.wall());
      assertEquals(1, cont.groundFixes().size());
      assertEquals(new WallPlanner.Cell(1, 63, -3), cont.groundFixes().get(0));
   }

   @Test
   void noRoomAnywhere() {
      WallPlanner.World walled = new WallPlanner.World() {
         @Override
         public boolean free(int x, int y, int z) {
            return x >= 0 && x <= 5 && z >= 0 && z <= 3;
         }

         @Override
         public boolean solid(int x, int y, int z) {
            return true;
         }
      };
      assertNull(WallPlanner.plan(walled, 0, 5, 0, 3, 64, 1, null, 0));
   }
}
