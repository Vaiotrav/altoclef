package adris.altoclef.farm;

import java.util.Objects;
import java.util.function.LongSupplier;

/**
 * Notices when one of the farm's climbing tasks stops getting anywhere. Progress is work done (a count that only goes
 * up, like blocks placed), height gained, or getting a block closer to where it is going than at any point since that
 * trip began; with none of these for the limit, it is stuck. A trip beginning is not progress by itself, so a spot
 * Baritone can't reach (or a loop between going somewhere and working) ends in a message instead of going on forever.
 *
 * <p>Call {@link #work} at the top of every tick, then {@link #travel} on ticks spent going somewhere. No Minecraft
 * classes, so it is unit-tested.</p>
 */
final class StuckWatch {
   private final long limitMs;
   private final LongSupplier clock;
   private long lastMs;
   private int steps;
   private double bestY;
   private Object target;
   private double bestDistance;
   private boolean travelling;
   private boolean wasTravelling;

   StuckWatch(long limitMs) {
      this(limitMs, System::currentTimeMillis);
   }

   StuckWatch(long limitMs, LongSupplier clock) {
      this.limitMs = limitMs;
      this.clock = clock;
      this.reset();
   }

   void reset() {
      this.lastMs = this.clock.getAsLong();
      this.steps = -1;
      this.bestY = Double.NEGATIVE_INFINITY;
      this.target = null;
      this.bestDistance = Double.MAX_VALUE;
      this.travelling = false;
      this.wasTravelling = false;
   }

   /** At the top of every tick: the work done so far and the height now. */
   void work(int steps, double y) {
      this.wasTravelling = this.travelling;
      this.travelling = false;
      if (steps > this.steps) {
         this.steps = steps;
         this.bestY = y;
         this.lastMs = this.clock.getAsLong();
      } else if (y > this.bestY + 0.5) {
         this.bestY = y;
         this.lastMs = this.clock.getAsLong();
      }
   }

   /** On a tick spent going to {@code to}, now {@code distance} away: each block closer than before on this trip is progress. */
   void travel(Object to, double distance) {
      if (!this.wasTravelling || !Objects.equals(to, this.target)) {
         this.target = to;
         this.bestDistance = distance;
      } else if (distance < this.bestDistance - 1.0) {
         this.bestDistance = distance;
         this.lastMs = this.clock.getAsLong();
      }

      this.travelling = true;
   }

   /** Time that doesn't count (a child task watches its own progress meanwhile). */
   void excuse() {
      this.lastMs = this.clock.getAsLong();
   }

   boolean stuck() {
      return this.clock.getAsLong() - this.lastMs > this.limitMs;
   }

   /** Whether the tick before this one was spent going somewhere (to {@link #target()}). */
   boolean wasTravelling() {
      return this.wasTravelling;
   }

   Object target() {
      return this.target;
   }
}
