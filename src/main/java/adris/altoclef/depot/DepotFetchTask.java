package adris.altoclef.depot;

import adris.altoclef.AltoClef;
import adris.altoclef.Debug;
import adris.altoclef.tasks.container.PickupFromContainerTask;
import adris.altoclef.tasksystem.Task;
import adris.altoclef.util.ItemTarget;
import adris.altoclef.util.helpers.ItemHelper;
import adris.altoclef.util.helpers.StorageHelper;
import adris.altoclef.util.slots.Slot;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * Takes items from the depot until the inventory holds the target counts (as far as the depot has them and they fit).
 * Visits the nearest container the cache says has them; if none does but some containers were never opened, looks in
 * those. Takes the stacks that overshoot least; from a stack bigger than what is missing it takes just the missing
 * amount (1 coal out of 64), putting the rest back.
 */
public class DepotFetchTask extends DepotVisitTask {
   private final ItemTarget[] targets;
   private boolean quiet;
   // Taking part of a stack: the stack is on the cursor; what is missing goes into the inventory, the rest back.
   private Slot partFrom;
   private ItemTarget partTarget;

   public DepotFetchTask(ItemTarget... targets) {
      this.targets = targets;
   }

   public DepotFetchTask quiet() {
      this.quiet = true;
      return this;
   }

   private int have(AltoClef mod, ItemTarget t) {
      return mod.getItemStorage().getItemCountInventoryOnly(t.getMatches());
   }

   private boolean satisfied(AltoClef mod) {
      for (ItemTarget t : this.targets) {
         if (this.have(mod, t) < t.getTargetCount()) {
            return false;
         }
      }

      return true;
   }

   private Item[] shortItems(AltoClef mod) {
      return Arrays.stream(this.targets).filter(t -> this.have(mod, t) < t.getTargetCount()).flatMap(t -> Arrays.stream(t.getMatches()))
         .toArray(Item[]::new);
   }

   @Override
   protected void onJobStart(AltoClef mod) {
      this.partFrom = null;
      this.partTarget = null;
      for (ItemTarget t : this.targets) {
         mod.getBehaviour().addProtectedItems(t.getMatches());
      }
   }

   @Override
   protected boolean workingWithCursor() {
      return this.partFrom != null;
   }

   /** Picks up a whole stack to take only {@code need} of it; false when there is no room for them. */
   private boolean startPart(AltoClef mod, ItemTarget t, Slot from, ItemStack stack, int need) {
      if (mod.getItemStorage().getSlotThatCanFitInPlayerInventory(stack.copyWithCount(need), false).isEmpty()) {
         return false;
      }

      this.partFrom = from;
      this.partTarget = t;
      this.click(from, 0, ContainerInput.PICKUP);
      return true;
   }

   /**
    * One click of a partial take: drop one item at a time into the inventory until the target is met, then put the rest
    * back (or, when fewer are left over than wanted, put the extra back one at a time and drop the rest in).
    */
   private void continuePart(AltoClef mod) {
      ItemStack cursor = StorageHelper.getItemStackInCursorSlot();
      if (cursor.isEmpty() || !this.partTarget.matches(cursor.getItem())) {
         this.partFrom = null;
         this.partTarget = null;
         return;
      }

      // The inventory count includes the cursor: take it out to see what is still missing from the slots.
      int still = this.partTarget.getTargetCount() - (this.have(mod, this.partTarget) - cursor.getCount());
      if (still <= 0) {
         this.click(this.partFrom, 0, ContainerInput.PICKUP);
      } else if (cursor.getCount() <= still) {
         this.click(mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor, false).orElse(this.partFrom), 0, ContainerInput.PICKUP);
      } else if (cursor.getCount() - still < still) {
         this.click(this.partFrom, 1, ContainerInput.PICKUP);
      } else {
         Optional<Slot> one = mod.getItemStorage().getSlotThatCanFitInPlayerInventory(cursor.copyWithCount(1), false);
         this.click(one.orElse(this.partFrom), one.isPresent() ? 1 : 0, ContainerInput.PICKUP);
      }
   }

   @Override
   protected void beforeClose(AltoClef mod) {
      // Stopped halfway through taking part of a stack: put the rest back instead of carrying it all off.
      if (this.partFrom != null && this.isOpen(this.current) && this.partTarget.matches(StorageHelper.getItemStackInCursorSlot().getItem())) {
         mod.getSlotHandler().forceAllowNextSlotAction();
         this.click(this.partFrom, 0, ContainerInput.PICKUP);
      }

      this.partFrom = null;
      this.partTarget = null;
   }

   @Override
   protected Depot.Box nextBox() {
      AltoClef mod = AltoClef.getInstance();
      if (this.satisfied(mod)) {
         return null;
      }

      Item[] wanted = this.shortItems(mod);
      Optional<Depot.Box> withItem = Depot.get().boxes().stream()
         .filter(b -> !this.done.contains(b) && Arrays.stream(wanted).anyMatch(i -> b.count(i) > 0))
         .min(Comparator.comparingDouble(DepotVisitTask::dist));
      if (withItem.isPresent()) {
         return withItem.get();
      }

      return Depot.get().boxes().stream().filter(b -> !this.done.contains(b) && !b.known()).min(Comparator.comparingDouble(DepotVisitTask::dist))
         .orElse(null);
   }

   @Override
   protected boolean workOpen(AltoClef mod, Depot.Box box) {
      if (this.partFrom != null) {
         this.continuePart(mod);
         return false;
      }

      for (ItemTarget t : this.targets) {
         int have = this.have(mod, t);
         if (have >= t.getTargetCount()) {
            continue;
         }

         List<Slot> slots = mod.getItemStorage().getSlotsWithItemContainer(t.getMatches());
         Optional<Slot> best = PickupFromContainerTask.getBestSlotToTransfer(mod, t, have, slots,
            stack -> mod.getItemStorage().getSlotThatCanFitInPlayerInventory(stack, true).isPresent());
         if (best.isEmpty()) {
            continue;
         }

         ItemStack stack = StorageHelper.getItemStackInSlot(best.get());
         int need = t.getTargetCount() - have;
         if (stack.getCount() > need && this.startPart(mod, t, best.get(), stack, need)) {
            return false;
         }

         if (mod.getItemStorage().getSlotThatCanFitInPlayerInventory(stack, true).isEmpty()) {
            this.fail("Inventory full: took what fits. Make room (" + mod.getModSettings().getCommandPrefix() + "depot deposit) and fetch again.");
            return true;
         }

         this.click(best.get(), 0, ContainerInput.QUICK_MOVE);
         return false;
      }

      return true;
   }

   @Override
   protected void onJobStop(AltoClef mod) {
      if (this.quiet) {
         return;
      }

      if (this.failure != null) {
         Debug.logWarning(this.failure);
         return;
      }

      String shortList = Arrays.stream(this.targets)
         .filter(t -> this.have(mod, t) < t.getTargetCount())
         .map(t -> (t.getTargetCount() - this.have(mod, t)) + " " + name(t))
         .collect(Collectors.joining(", "));
      if (shortList.isEmpty()) {
         Debug.logMessage("Fetched from the depot; you now have " + Arrays.stream(this.targets).map(t -> this.have(mod, t) + " " + name(t)).collect(Collectors.joining(", ")) + ".");
      } else if (this.isFinished()) {
         Debug.logMessage("The depot ran out: still missing " + shortList + ".");
      }
   }

   private static String name(ItemTarget t) {
      return t.getCatalogueName() != null ? t.getCatalogueName() : ItemHelper.stripItemName(t.getMatches()[0]);
   }

   public boolean gotEverything() {
      return this.satisfied(AltoClef.getInstance());
   }

   @Override
   protected String visitLabel() {
      return "Taking from";
   }

   @Override
   protected boolean isEqual(Task other) {
      return other instanceof DepotFetchTask t && Arrays.equals(t.targets, this.targets);
   }

   @Override
   protected String toDebugString() {
      return "Fetching from the depot: " + Arrays.toString(this.targets);
   }
}
