package adris.altoclef.autopilot.tasks;

import adris.altoclef.AltoClef;
import adris.altoclef.autopilot.McItems;
import adris.altoclef.tasks.slot.EnsureFreeInventorySlotTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.StorageHelper;

/** Throws away junk (AltoClef's garbage rules) until a few slots are free, or nothing more can go. */
public final class FreeSlotsTask extends Task {
   private final int wanted;
   private boolean gaveUp;

   public FreeSlotsTask(int wanted) {
      this.wanted = wanted;
   }

   @Override
   protected void onStart() {
      this.gaveUp = false;
   }

   @Override
   protected Task onTick() {
      AltoClef mod = AltoClef.getInstance();
      if (McItems.emptySlots(mod.getPlayer()) >= this.wanted) {
         return null;
      }

      if (StorageHelper.getGarbageSlot(mod).isEmpty() && StorageHelper.getItemStackInCursorSlot().isEmpty()) {
         this.gaveUp = true;
         return null;
      }

      this.setDebugState("Throwing away junk");
      return new EnsureFreeInventorySlotTask();
   }

   @Override
   protected void onStop(Task interruptTask) {
   }

   @Override
   public boolean isFinished() {
      AltoClef mod = AltoClef.getInstance();
      return this.gaveUp || mod.getPlayer() != null && McItems.emptySlots(mod.getPlayer()) >= this.wanted;
   }

   @Override
   protected boolean isEqual(Task other) {
      return other == this;
   }

   @Override
   protected String toDebugString() {
      return "Making room in the inventory";
   }
}
