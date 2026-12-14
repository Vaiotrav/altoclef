package adris.altoclef.farm;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.journal.JobJournal;
import adris.altoclef.tasksystem.Task;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * {@code @farm afk}: up to the AFK platform and stand there so the farm runs (creepers spawn 24 to 128 blocks from the
 * player). With auto-collect on ({@code @farm options collect <minutes>}), every so often it empties the farm chests
 * into the depot ({@link FarmCollectTask}) and comes back. Runs until stopped; the job journal resumes it.
 */
public class FarmAfkTask extends Task {
   private FarmCollectTask collect;
   private final FarmTrips.Trip trip = new FarmTrips.Trip();
   private long nextCollectMs;
   private int minutesSeen = -1;
   private int ticks;
   private boolean finished;

   @Override
   protected void onStart() {
      AltoClef mod = AltoClef.getInstance();
      mod.getBehaviour().push();
      // The way up and down is the ladder: no digging through the farm or building in it.
      FarmSite.site().ifPresent(site -> FarmTrips.protect(mod, site.design()));
      this.collect = null;
      this.minutesSeen = -1;
      this.finished = false;
   }

   @Override
   protected void onStop(Task interruptTask) {
      AltoClef.getInstance().getBehaviour().pop();
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (this.finished) {
         return null;
      }

      FarmSite.Site site = FarmSite.site().orElse(null);
      if (site == null) {
         Debug.logMessage("No farm site in this world: " + mod.getModSettings().getCommandPrefix() + "farm site first.");
         this.finished = true;
         return null;
      }

      CreeperFarmDesign d = site.design();
      long now = System.currentTimeMillis();
      int minutes = Math.max(0, site.collectMinutes);
      if (minutes != this.minutesSeen) {
         this.minutesSeen = minutes;
         this.nextCollectMs = AfkSchedule.nextDue(now, minutes);
      }

      if (this.collect != null) {
         if (!this.collect.isFinished()) {
            return this.collect;
         }

         String failure = this.collect.failure();
         Debug.logMessage(failure != null ? "Farm collect: " + failure + " Back to AFK."
            : this.collect.total() > 0 ? "Farm collect: stored " + this.collect.summary() + ". Back to AFK." : "Farm collect: the chests were empty. Back to AFK.");
         this.collect = null;
         this.nextCollectMs = AfkSchedule.nextDue(now, minutes);
      }

      if (minutes > 0 && now >= this.nextCollectMs) {
         if (!FarmTrips.ladderBuilt(site, d)) {
            // The loot couldn't be taken down: skip until there is a ladder.
            Debug.logMessage("Farm AFK: auto-collect needs the ladder from the sea to take the loot down (" + mod.getModSettings().getCommandPrefix()
               + "farm build builds it). Skipped this time.");
            this.nextCollectMs = AfkSchedule.nextDue(now, minutes);
         } else {
            this.collect = new FarmCollectTask();
            return this.collect;
         }
      }

      BlockPos spot = d.afkSpot();
      if (!FarmTrips.at(mod, spot)) {
         if (!FarmTrips.reachable(mod, site, d)) {
            Debug.logMessage(FarmTrips.unreachable(mod, site));
            this.finished = true;
            return null;
         }

         this.setDebugState("Going to the AFK spot " + spot.toShortString());
         Task go = this.trip.toward(mod, d, spot);
         if (go == null) {
            Debug.logMessage("Farm AFK: " + this.trip.failure());
            this.finished = true;
         }

         return go;
      }

      this.setDebugState("AFK at the creeper farm");
      if (this.ticks++ % 100 == 0) {
         String next = minutes <= 0 ? "" : " - collecting in " + AfkSchedule.minutesLeft(this.nextCollectMs, now) + " min";
         JobJournal.get().progress("AFK at the creeper farm", next.isEmpty() ? "" : next.substring(3));
         try {
            mod.getPlayer().sendOverlayMessage(Component.literal("AFK at the creeper farm" + next + " (" + mod.getModSettings().getCommandPrefix() + "stop to end)"));
         } catch (Exception e) {
            Debug.logInternal("overlay: " + e.getMessage());
         }
      }

      return null;
   }

   @Override
   public boolean isFinished() {
      return this.finished;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof FarmAfkTask;
   }

   @Override
   protected String toDebugString() {
      return "AFK at the creeper farm";
   }
}
