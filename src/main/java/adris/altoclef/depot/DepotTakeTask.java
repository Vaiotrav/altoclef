package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.Slot;
import java.util.function.Predicate;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/** Sorting helper: open one depot container and take out the stacks that belong elsewhere (keeps 1 inventory slot free). */
public class DepotTakeTask extends DepotVisitTask {
   private final Depot.Box box;
   private final Predicate<ItemStack> take;
   private int taken;

   public DepotTakeTask(Depot.Box box, Predicate<ItemStack> take) {
      this.box = box;
      this.take = take;
   }

   public int taken() {
      return this.taken;
   }

   @Override
   protected Depot.Box nextBox() {
      return this.done.contains(this.box) ? null : this.box;
   }

   @Override
   protected boolean workOpen(AltoClef mod, Depot.Box open) {
      int free = 0;
      for (int i = 0; i < 36; i++) {
         if (mod.getPlayer().getInventory().getItem(i).isEmpty()) {
            free++;
         }
      }

      if (free <= 1) {
         return true;
      }

      int containerSlots = mod.getPlayer().containerMenu.slots.size() - 36;
      for (int i = 0; i < containerSlots; i++) {
         ItemStack stack = mod.getPlayer().containerMenu.getSlot(i).getItem();
         if (!stack.isEmpty() && this.take.test(stack)) {
            Slot slot = Slot.getFromCurrentScreen(i);
            if (slot != null) {
               this.taken++;
               this.click(slot, 0, ContainerInput.QUICK_MOVE);
               return false;
            }
         }
      }

      return true;
   }

   @Override
   protected String visitLabel() {
      return "Sorting";
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DepotTakeTask t && t.box == this.box;
   }

   @Override
   protected String toDebugString() {
      return "Taking misplaced items out of " + this.box.describe();
   }
}
