package adris.altoclef.autopilot.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class TorchPlannerTest {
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
}
