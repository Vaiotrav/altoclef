package adris.altoclef.catalog;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import adris.altoclef.design.Footprint;
import org.junit.jupiter.api.Test;

/** The words the Get it arrows send are ones AltoClef's placement understands, relative to where the player looks. */
class NudgeWordsTest {
   @Test
   void arrowsMoveRelativeToTheLook() {
      // Looking south (+z): away is +z, closer is -z, right is west (-x), left is east (+x).
      assertEquals("south", Footprint.direction("away", "south"));
      assertEquals("north", Footprint.direction("closer", "south"));
      assertEquals("west", Footprint.direction("right", "south"));
      assertEquals("east", Footprint.direction("left", "south"));
      assertArrayEquals(new int[]{0, 1}, Footprint.step(Footprint.direction("away", "south")));
      assertArrayEquals(new int[]{-1, 0}, Footprint.step(Footprint.direction("right", "south")));
      // Looking east (+x): right is south (+z).
      assertEquals("south", Footprint.direction("right", "east"));
      assertEquals("west", Footprint.direction("closer", "east"));
   }
}
