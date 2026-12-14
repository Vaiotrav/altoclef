package adris.altoclef.design;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class FootprintTest {
   @Test
   void frontFacesThePlayer() {
      for (String facing : Footprint.HORIZONTAL) {
         Transform t = new Transform(Footprint.turnsToFace(facing), false, false);
         // The design's front is its north side; after turning it must point back at the player.
         assertEquals(Footprint.opposite(facing), t.direction("north"), "facing " + facing);
      }
   }

   @Test
   void footprintStartsAtTheAnchorAndRunsAway() {
      int w = 5;
      int l = 3;
      for (String facing : Footprint.HORIZONTAL) {
         int[] c = Footprint.inFront(100, 200, facing, w, l);
         int[] step = Footprint.step(facing);
         boolean anchorInside = 100 >= c[0] && 100 < c[0] + w && 200 >= c[1] && 200 < c[1] + l;
         assertEquals(true, anchorInside, facing + ": anchor inside");
         // One step back toward the player is outside the footprint.
         int bx = 100 - step[0];
         int bz = 200 - step[1];
         boolean backInside = bx >= c[0] && bx < c[0] + w && bz >= c[1] && bz < c[1] + l;
         assertEquals(false, backInside, facing + ": the block toward the player is outside");
      }

      assertArrayEquals(new int[]{98, 200}, Footprint.inFront(100, 200, "south", 5, 3));
      assertArrayEquals(new int[]{98, 198}, Footprint.inFront(100, 200, "north", 5, 3));
      assertArrayEquals(new int[]{100, 199}, Footprint.inFront(100, 200, "east", 5, 3));
      assertArrayEquals(new int[]{96, 199}, Footprint.inFront(100, 200, "west", 5, 3));
   }

   @Test
   void turningFourTimesComesBack() {
      int w = 7;
      int l = 4;
      int[] start = Footprint.inFront(10, -3, "east", w, l);
      int cw = w;
      int cl = l;
      int[] c = start;
      for (int i = 0; i < 4; i++) {
         int tmp = cw;
         cw = cl;
         cl = tmp;
         c = Footprint.inFront(10, -3, "east", cw, cl);
      }

      assertArrayEquals(start, c);
   }

   @Test
   void relativeWords() {
      assertEquals("south", Footprint.direction("forward", "south"));
      assertEquals("north", Footprint.direction("back", "south"));
      assertEquals("west", Footprint.direction("right", "south"));
      assertEquals("east", Footprint.direction("left", "south"));
      assertEquals("east", Footprint.direction("right", "north"));
      assertEquals("west", Footprint.direction("W", "north"));
      assertNull(Footprint.direction("up", "north"));
      assertNull(Footprint.direction("sideways", "north"));
   }

   @Test
   void yaw() {
      assertEquals("south", Footprint.fromYaw(0));
      assertEquals("west", Footprint.fromYaw(90));
      assertEquals("north", Footprint.fromYaw(180));
      assertEquals("north", Footprint.fromYaw(-180));
      assertEquals("east", Footprint.fromYaw(-90));
      assertEquals("east", Footprint.fromYaw(270));
      assertEquals("south", Footprint.fromYaw(44));
      assertEquals("west", Footprint.fromYaw(46));
      assertEquals("south", Footprint.fromYaw(-44));
      assertEquals("south", Footprint.fromYaw(720.5));
   }
}
