package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.tasksystem.Task;
import java.util.Comparator;

/** {@code @depot scan}: look for containers in the depot radius again, then open each one to read what it holds. */
public class DepotScanTask extends DepotVisitTask {
   private final boolean onlyUnknown;
   private int opened;
   private boolean redetected;

   public DepotScanTask(boolean onlyUnknown) {
      this.onlyUnknown = onlyUnknown;
   }

   @Override
   protected void onJobStart(AltoClef mod) {
      this.opened = 0;
      this.redetected = this.onlyUnknown;
   }

   @Override
   protected Depot.Box nextBox() {
      // Look for new or removed containers once the depot area is loaded (from far away it is not).
      if (!this.redetected && Depot.get().distance() < 32) {
         java.util.Set<net.minecraft.core.BlockPos> seen = new java.util.HashSet<>();
         this.done.forEach(b -> seen.add(b.blockPos()));
         if (Depot.get().redetect(AltoClef.getInstance())) {
            this.redetected = true;
            // The containers are new objects now: keep the ones already read as done.
            this.done.clear();
            Depot.get().boxes().stream().filter(b -> seen.contains(b.blockPos())).forEach(this.done::add);
         }
      }

      return Depot.get().boxes().stream()
         .filter(b -> !this.done.contains(b) && (!this.onlyUnknown || !b.known()))
         .min(Comparator.comparingDouble(DepotVisitTask::dist))
         .orElse(null);
   }

   @Override
   protected boolean workOpen(AltoClef mod, Depot.Box box) {
      // The base class already copied the contents.
      this.opened++;
      return true;
   }

   @Override
   protected String visitLabel() {
      return "Reading";
   }

   public int opened() {
      return this.opened;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DepotScanTask t && t.onlyUnknown == this.onlyUnknown;
   }

   @Override
   protected String toDebugString() {
      return "Scanning the depot";
   }
}
