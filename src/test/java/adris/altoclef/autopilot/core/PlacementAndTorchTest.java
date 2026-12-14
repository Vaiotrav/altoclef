package adris.altoclef.autopilot.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlacementAndTorchTest {
   @Test
   void yawToFacing() {
      assertEquals(Placement.Facing.SOUTH, Placement.fromYaw(0));
      assertEquals(Placement.Facing.WEST, Placement.fromYaw(90));
      assertEquals(Placement.Facing.NORTH, Placement.fromYaw(180));
      assertEquals(Placement.Facing.NORTH, Placement.fromYaw(-180));
      assertEquals(Placement.Facing.EAST, Placement.fromYaw(-90));
      assertEquals(Placement.Facing.EAST, Placement.fromYaw(270));
      assertEquals(Placement.Facing.SOUTH, Placement.fromYaw(40));
      assertEquals(Placement.Facing.WEST, Placement.fromYaw(50));
      assertEquals(Placement.Facing.SOUTH, Placement.fromYaw(720));
   }

   @Test
   void buildStandsInFrontWithAGap() {
      // 5 wide (x) by 3 deep (z), player at 0 64 0, two free blocks between.
      int[] south = Placement.originInFront(0, 64, 0, Placement.Facing.SOUTH, 5, 3, 2);
      assertArrayEquals(new int[]{-2, 64, 3}, south);
      int[] north = Placement.originInFront(0, 64, 0, Placement.Facing.NORTH, 5, 3, 2);
      // Covers z -5..-3: the nearest row is 3 blocks away, so z -1 and -2 stay free.
      assertArrayEquals(new int[]{-2, 64, -5}, north);
      int[] east = Placement.originInFront(0, 64, 0, Placement.Facing.EAST, 5, 3, 2);
      assertArrayEquals(new int[]{3, 64, -1}, east);
      int[] west = Placement.originInFront(0, 64, 0, Placement.Facing.WEST, 5, 3, 2);
      // Covers x -7..-3.
      assertArrayEquals(new int[]{-7, 64, -1}, west);
   }

   @Test
   void playerIsNeverInsideTheBuild() {
      for (Placement.Facing f : Placement.Facing.values()) {
         for (int sx = 1; sx <= 9; sx++) {
            for (int sz = 1; sz <= 9; sz++) {
               int[] o = Placement.originInFront(10, 70, -4, f, sx, sz, 1);
               boolean insideX = 10 >= o[0] && 10 < o[0] + sx;
               boolean insideZ = -4 >= o[2] && -4 < o[2] + sz;
               assertTrue(!(insideX && insideZ), f + " " + sx + "x" + sz);
            }
         }
      }
   }

   @Test
   void torchesCoverEveryDarkSpot() {
      List<int[]> dark = new ArrayList<>();
      for (int x = -16; x <= 16; x++) {
         for (int z = -16; z <= 16; z++) {
            dark.add(new int[]{x, 64, z});
         }
      }

      List<int[]> torches = TorchPlanner.plan(dark, 0, 64, 0, TorchPlanner.DEFAULT_COVER);
      for (int[] d : dark) {
         boolean lit = false;
         for (int[] t : torches) {
            if (Math.abs(t[0] - d[0]) + Math.abs(t[1] - d[1]) + Math.abs(t[2] - d[2]) <= TorchPlanner.DEFAULT_COVER) {
               lit = true;
               break;
            }
         }

         assertTrue(lit, d[0] + " " + d[2]);
      }

      // Far fewer torches than spots, and the first one goes where it is darkest closest to home.
      assertTrue(torches.size() < 30, "torches: " + torches.size());
      assertArrayEquals(new int[]{0, 64, 0}, torches.get(0));
   }

   @Test
   void noDarkSpotsNoTorches() {
      assertTrue(TorchPlanner.plan(List.of(), 0, 64, 0, 11).isEmpty());
      assertEquals(1, TorchPlanner.plan(List.of(new int[]{5, 70, 5}), 0, 64, 0, 11).size());
   }

   @Test
   void nudgeFollowsWhereThePlayerLooks() {
      // Looking south (+z): farther is +z, right is west (-x).
      assertArrayEquals(new int[]{0, 0, 1}, Placement.nudge(Placement.Facing.SOUTH, "farther"));
      assertArrayEquals(new int[]{0, 0, -1}, Placement.nudge(Placement.Facing.SOUTH, "closer"));
      assertArrayEquals(new int[]{-1, 0, 0}, Placement.nudge(Placement.Facing.SOUTH, "right"));
      assertArrayEquals(new int[]{1, 0, 0}, Placement.nudge(Placement.Facing.SOUTH, "left"));
      // Looking north (-z): right is east (+x).
      assertArrayEquals(new int[]{1, 0, 0}, Placement.nudge(Placement.Facing.NORTH, "right"));
      // Looking east (+x): right is south (+z); looking west: right is north.
      assertArrayEquals(new int[]{0, 0, 1}, Placement.nudge(Placement.Facing.EAST, "right"));
      assertArrayEquals(new int[]{0, 0, -1}, Placement.nudge(Placement.Facing.WEST, "right"));
      assertArrayEquals(new int[]{-1, 0, 0}, Placement.nudge(Placement.Facing.WEST, "farther"));
      assertArrayEquals(new int[]{0, 1, 0}, Placement.nudge(Placement.Facing.EAST, "up"));
      assertArrayEquals(new int[]{0, -1, 0}, Placement.nudge(Placement.Facing.EAST, "down"));
      assertArrayEquals(new int[]{0, 0, 0}, Placement.nudge(Placement.Facing.EAST, "sideways"));
   }
}
