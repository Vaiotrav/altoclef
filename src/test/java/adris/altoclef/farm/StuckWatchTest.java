package adris.altoclef.farm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** When the farm's climbing tasks count as stuck: no work, no height, no getting closer, for the limit. */
class StuckWatchTest {
   private long now = 1_000_000L;

   private StuckWatch watch() {
      return new StuckWatch(45_000L, () -> this.now);
   }

   @Test
   void workAndHeightAreProgress() {
      StuckWatch w = this.watch();
      w.work(0, 64.0);
      this.now += 40_000L;
      w.work(1, 64.0);
      this.now += 40_000L;
      assertFalse(w.stuck(), "a block placed 40 s ago");
      w.work(1, 64.4);
      this.now += 10_000L;
      assertTrue(w.stuck(), "less than half a block higher isn't progress");
      w.work(1, 65.0);
      assertFalse(w.stuck(), "climbing is");
   }

   @Test
   void standingStillIsStuck() {
      StuckWatch w = this.watch();
      for (int t = 0; t < 46; t++) {
         w.work(3, 70.0);
         this.now += 1_000L;
      }

      assertTrue(w.stuck());
   }

   @Test
   void travelCountsOnlyWhileGettingCloser() {
      StuckWatch w = this.watch();
      String foot = "foot";
      double d = 300.0;
      for (int t = 0; t < 600; t++) {
         w.work(-1, 63.0);
         assertFalse(w.stuck(), "a long swim that keeps getting closer is never stuck (tick " + t + ")");
         w.travel(foot, d);
         d -= 0.4;
         this.now += 1_000L;
      }

      // Then it stops getting closer.
      for (int t = 0; t < 46; t++) {
         w.work(-1, 63.0);
         w.travel(foot, d);
         this.now += 1_000L;
      }

      w.work(-1, 63.0);
      assertTrue(w.stuck());
      assertTrue(w.wasTravelling());
      assertEquals(foot, w.target());
   }

   @Test
   void startingATripIsNotProgress() {
      // Going back and forth between working and setting off somewhere never makes progress by itself.
      StuckWatch w = this.watch();
      for (int t = 0; t < 100; t++) {
         w.work(5, 70.0);
         if (t % 2 == 0) {
            w.travel("spot", 10.0);
         }

         this.now += 1_000L;
      }

      w.work(5, 70.0);
      assertTrue(w.stuck());
   }

   @Test
   void aNewPlaceStartsFresh() {
      StuckWatch w = this.watch();
      w.work(0, 70.0);
      w.travel("a", 5.0);
      this.now += 1_000L;
      w.work(0, 70.0);
      w.travel("b", 50.0);
      this.now += 1_000L;
      w.work(0, 70.0);
      w.travel("b", 48.5);
      this.now += 44_500L;
      w.work(0, 70.0);
      assertFalse(w.stuck(), "a block and a half closer to b just now");
   }

   @Test
   void excusedTimeDoesNotCount() {
      StuckWatch w = this.watch();
      w.work(0, 70.0);
      this.now += 40_000L;
      w.excuse();
      this.now += 40_000L;
      w.work(0, 70.0);
      assertFalse(w.stuck());
      w.reset();
      this.now += 46_000L;
      assertTrue(w.stuck());
   }
}
