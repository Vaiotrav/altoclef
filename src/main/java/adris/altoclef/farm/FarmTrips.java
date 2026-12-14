package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.tasks.movement.GetToBlockTask;
import adris.altoclef.tasksystem.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/** Getting to a spot up in the farm (the collection room, the AFK platform): up its ladder from the sea, or within it. */
public final class FarmTrips {
   private FarmTrips() {
   }

   /** Up in the farm: inside its area, from just under the collection room upwards. */
   public static boolean inFarm(AltoClef mod, CreeperFarmDesign d) {
      BlockPos o = d.origin();
      Vec3 p = mod.getPlayer().position();
      return p.x >= o.getX() - 1 && p.x <= o.getX() + CreeperFarmDesign.WIDTH_X + 1 && p.z >= o.getZ() - 1 && p.z <= o.getZ() + CreeperFarmDesign.LENGTH_Z + 1
         && p.y >= o.getY() - 2;
   }

   /** The ladder from the sea and its hatch into the corridor are built: the way up and down without flying. */
   public static boolean ladderBuilt(FarmSite.Site site, CreeperFarmDesign d) {
      return d.access && site.accessBuilt && site.hatchOpen;
   }

   /** Whether the bot can walk and climb there: it is up in the farm already, or the access ladder and its hatch are built. */
   public static boolean reachable(AltoClef mod, FarmSite.Site site, CreeperFarmDesign d) {
      return inFarm(mod, d) || ladderBuilt(site, d);
   }

   /** What to do when it isn't. */
   public static String unreachable(AltoClef mod, FarmSite.Site site) {
      String p = mod.getModSettings().getCommandPrefix();
      if (!site.wantsAccess()) {
         return "The bot can't get up to the farm: there is no ladder from the sea (" + p + "farm options access ladder, then " + p + "farm build builds it). "
            + "Or go up to the collection room yourself and try again.";
      }

      return "The bot can't get up to the farm yet: the ladder from the sea isn't finished. " + p + "farm build builds it. "
         + "Or go up to the collection room yourself and try again.";
   }

   /** At the spot: in its block, or within a step of it on the same level. */
   public static boolean at(AltoClef mod, BlockPos spot) {
      Vec3 p = mod.getPlayer().position();
      double dx = p.x - (spot.getX() + 0.5);
      double dz = p.z - (spot.getZ() + 0.5);
      return dx * dx + dz * dz < 1.0 && Math.abs(p.y - spot.getY()) < 0.8;
   }

   /**
    * Keep Baritone from breaking or placing blocks in the farm and its access column while going to and from it (the
    * way in and out is the ladder). Call after the behaviour's push(); its pop() undoes it.
    */
   public static void protect(AltoClef mod, CreeperFarmDesign d) {
      mod.getBehaviour().avoidBlockBreaking(d::contains);
      mod.getBehaviour().avoidBlockPlacing(d::contains);
   }

   /**
    * A trip to a spot up in the farm: the ladder up to its level, then a walk. Keeps the climb, to report a failure, and
    * gives up on a walk that stops getting closer. Reusable: a call after a pause starts a new trip.
    */
   public static final class Trip {
      private static final long STUCK_MS = 60_000L;
      private final StuckWatch walk = new StuckWatch(STUCK_MS);
      private FarmLadderTask climb;
      private String failure;
      private long lastCallMs;

      /** Why the trip failed, or null. */
      public String failure() {
         return this.failure;
      }

      /** The next task toward the spot, or null when the trip has failed (see {@link #failure()}). */
      public Task toward(AltoClef mod, CreeperFarmDesign d, BlockPos spot) {
         long now = System.currentTimeMillis();
         if (now - this.lastCallMs > 2_000L) {
            this.walk.reset();
         }

         this.lastCallMs = now;
         this.failure = null;
         FarmLadderTask.Exit exit = spot.getY() > d.hatch().getY() + 6 ? FarmLadderTask.Exit.PLATFORM : FarmLadderTask.Exit.ROOM;
         if (FarmLadderTask.arrived(mod, d, exit)) {
            this.climb = null;
            this.walk.work(0, mod.getPlayer().getY());
            if (this.walk.stuck()) {
               this.failure = "couldn't walk to " + spot.toShortString() + " in the farm (something in the way?). Clear the way and try again.";
               return null;
            }

            this.walk.travel(spot, LadderMoves.distance(mod, spot));
            return new GetToBlockTask(spot, false);
         }

         // The walk's watch starts when the climb is done.
         this.walk.reset();
         if (this.climb == null || this.climb.exit() != exit || this.climb.isFinished() && this.climb.failure() == null) {
            this.climb = new FarmLadderTask(d, exit);
         }

         if (this.climb.isFinished()) {
            this.failure = this.climb.failure();
            this.climb = null;
            return null;
         }

         return this.climb;
      }
   }
}
