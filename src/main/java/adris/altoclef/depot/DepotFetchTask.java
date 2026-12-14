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
 * those. Whole stacks are taken, choosing the ones that overshoot least.
 */
public class DepotFetchTask extends DepotVisitTask {
   private final ItemTarget[] targets;
   private boolean quiet;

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
      for (ItemTarget t : this.targets) {
         mod.getBehaviour().addProtectedItems(t.getMatches());
      }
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
